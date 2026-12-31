/*
 * Rainbow - A simulator for process scheduling algorithms
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */
package org.rainbow.fx.views;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import org.rainbow.config.UiSettings;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;
import org.rainbow.fx.util.FxIcons;
import org.rainbow.fx.util.I18n;
import org.rainbow.language.Language;

/**
 * Dockable tick-by-tick simulation event trace displaying running processes,
 * scheduler decision reasons, and alert flags with filtering and click-to-seek navigation.
 */
public class EventLogPane extends BorderPane {

	/**
	 * Immutable trace row representing a single simulation tick.
	 *
	 * @param tick          simulation time tick
	 * @param running       running process label (or idle marker)
	 * @param flags         formatted alert/event flag summary
	 * @param reason        human-readable scheduler decision explanation
	 * @param contextSwitch whether a context switch occurred on this tick
	 * @param priorityBoost whether a priority inheritance/ceiling boost occurred
	 * @param icppViolation whether an ICPP ceiling violation occurred
	 * @param deadlineMiss  whether a real-time deadline miss occurred
	 * @param deadlock      whether deadlock was detected on this tick
	 */
	public record EventRow(
			int tick,
			String running,
			String flags,
			String reason,
			boolean contextSwitch,
			boolean priorityBoost,
			boolean icppViolation,
			boolean deadlineMiss,
			boolean deadlock) {
	}

	private enum TraceFilter {
		ALL("All Ticks"),
		SWITCHES("Dispatches & Switches"),
		BOOSTS("Priority Boosts"),
		DEADLINES("Deadline Misses"),
		ALERTS("Alerts (ICPP / Deadlock)");

		private final String label;

		TraceFilter(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return label;
		}
	}

	private final ComboBox<TraceFilter> filterCombo = new ComboBox<>();
	private final TextField searchField = new TextField();
	private final Label countLabel = new Label("0");
	private final CheckMenuItem optHideIdle = new CheckMenuItem("Hide Idle Ticks");
	private final CheckMenuItem optAutoFollow = new CheckMenuItem("Auto-Follow Playhead");
	private final TableView<EventRow> table = new TableView<>();

	private final List<EventRow> allRows = new ArrayList<>();
	private IntConsumer onTickSelected;
	private boolean syncingSelection = false;
	private boolean syncingSettings = false;
	private UiSettings uiSettings = new UiSettings();
	private Runnable onSettingsChanged;

	/**
	 * Creates the Event Trace dockable view with filter controls and click-to-seek table.
	 */
	@SuppressWarnings("unchecked")
	public EventLogPane() {
		setPadding(new Insets(6));

		filterCombo.getItems().setAll(TraceFilter.values());
		filterCombo.setValue(TraceFilter.ALL);
		filterCombo.setPrefWidth(175);
		filterCombo.valueProperty().addListener((obs, o, n) -> applyFilter());

		searchField.setPromptText("Filter process or reason...");
		HBox.setHgrow(searchField, Priority.ALWAYS);
		searchField.textProperty().addListener((obs, o, n) -> applyFilter());

		countLabel.setStyle("-fx-font-size: 11px; -fx-opacity: 0.75;");

		optHideIdle.setSelected(false);
		optAutoFollow.setSelected(true);
		Runnable syncOpts = () -> {
			if (syncingSettings) {
				return;
			}
			uiSettings.setEventLogHideIdleTicks(optHideIdle.isSelected());
			uiSettings.setEventLogAutoFollow(optAutoFollow.isSelected());
			if (onSettingsChanged != null) {
				onSettingsChanged.run();
			}
			applyFilter();
		};
		optHideIdle.setOnAction(e -> syncOpts.run());
		optAutoFollow.setOnAction(e -> syncOpts.run());

		MenuButton optsBtn = new MenuButton("", FxIcons.vector("gear", 14));
		optsBtn.setFocusTraversable(false);
		optsBtn.setTooltip(I18n.tooltip("Event Log options"));
		optsBtn.getItems().addAll(optHideIdle, optAutoFollow);

		HBox toolbar = new HBox(8, filterCombo, searchField, countLabel, optsBtn);
		toolbar.setAlignment(Pos.CENTER_LEFT);
		toolbar.setPadding(new Insets(0, 0, 6, 0));
		setTop(toolbar);

		TableColumn<EventRow, String> cTick = new TableColumn<EventRow, String>();
		I18n.bind(cTick.textProperty(), Language::getTickWord);
		cTick.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().tick())));
		cTick.setPrefWidth(56);
		cTick.setMaxWidth(72);

		TableColumn<EventRow, String> cRunning = new TableColumn<EventRow, String>();
		I18n.bind(cRunning.textProperty(), Language::getExecutingState);
		cRunning.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().running()));
		cRunning.setPrefWidth(135);

		TableColumn<EventRow, String> cFlags = new TableColumn<EventRow, String>();
		I18n.bind(cFlags.textProperty(), Language::getState);
		cFlags.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().flags()));
		cFlags.setPrefWidth(115);
		cFlags.setCellFactory(col -> new TableCell<EventRow, String>() {
			@Override
			protected void updateItem(String item, boolean empty) {
				super.updateItem(item, empty);
				if (empty || item == null || item.isEmpty()) {
					setText(null);
					setStyle("");
					return;
				}
				setText(item);
				if (item.contains("DEADLOCK") || item.contains("ICPP") || item.contains("MISS")) {
					setStyle("-fx-text-fill: #dc2626; -fx-font-weight: bold;");
				} else if (item.contains("BOOST")) {
					setStyle("-fx-text-fill: #d97706; -fx-font-weight: bold;");
				} else if (item.equals("Dispatch")) {
					setStyle("-fx-text-fill: #2563eb; -fx-font-weight: bold;");
				} else if (item.equals("Running")) {
					setStyle("-fx-text-fill: #16a34a;");
				} else if (item.equals("Idle")) {
					setStyle("-fx-text-fill: #64748b;");
				} else {
					setStyle("");
				}
			}
		});

		TableColumn<EventRow, String> cReason = new TableColumn<EventRow, String>();
		I18n.bind(cReason.textProperty(), Language::getEventLog);
		cReason.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().reason()));

		table.getColumns().addAll(cTick, cRunning, cFlags, cReason);
		table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
		table.getSelectionModel().selectedItemProperty().addListener((obs, oldRow, newRow) -> {
			if (!syncingSelection && newRow != null && onTickSelected != null) {
				onTickSelected.accept(newRow.tick());
			}
		});
		setCenter(table);
	}

	/**
	 * Binds persistent {@link UiSettings} and a change listener to this Event Log pane.
	 *
	 * @param settings persistent settings object
	 * @param onChange callback invoked whenever a visualization option changes
	 */
	public void bindSettings(UiSettings settings, Runnable onChange) {
		this.uiSettings = (settings != null) ? settings : new UiSettings();
		this.onSettingsChanged = onChange;
		syncingSettings = true;
		try {
			optHideIdle.setSelected(uiSettings.isEventLogHideIdleTicks());
			optAutoFollow.setSelected(uiSettings.isEventLogAutoFollow());
		} finally {
			syncingSettings = false;
		}
		applyFilter();
	}

	/**
	 * Registers a callback invoked when the user clicks an event row to seek to that tick.
	 *
	 * @param listener tick seek handler (1-based simulation tick index)
	 */
	public void setOnTickSelected(IntConsumer listener) {
		this.onTickSelected = listener;
	}

	/**
	 * Clears all recorded trace rows.
	 */
	public void clear() {
		allRows.clear();
		table.getItems().clear();
		countLabel.setText("0");
	}

	/**
	 * Rebuilds the event trace from the precomputed full list of per-tick states.
	 *
	 * @param states per-tick state snapshots ({@code index 0} = tick 1)
	 */
	public void setFullTrace(List<State> states) {
		allRows.clear();
		if (states != null) {
			String prevRunning = "";
			for (int i = 0; i < states.size(); i++) {
				State s = states.get(i);
				if (s == null) {
					continue;
				}
				String running = formatRunning(s);
				boolean sw = (i == 0) || !running.equals(prevRunning);
				prevRunning = running;

				StringBuilder flags = new StringBuilder();
				if (s.isDeadlock()) {
					appendFlag(flags, "DEADLOCK");
				}
				if (s.isCeilingPriorityViolation()) {
					appendFlag(flags, "ICPP");
				}
				if (s.isDeadlineMissed()) {
					appendFlag(flags, "MISS");
				}
				if (s.isPriorityInversion()) {
					appendFlag(flags, "BOOST");
				}
				if (flags.isEmpty()) {
					if ("(idle)".equals(running)) {
						flags.append("Idle");
					} else if (sw) {
						flags.append("Dispatch");
					} else {
						flags.append("Running");
					}
				}
				String reason = s.getDecisionReason().isBlank()
						? (sw ? "Dispatched " + running : "Continuing " + running)
						: s.getDecisionReason();
				allRows.add(new EventRow(
						i + 1,
						running,
						flags.toString(),
						reason,
						sw,
						s.isPriorityInversion(),
						s.isCeilingPriorityViolation(),
						s.isDeadlineMissed(),
						s.isDeadlock()));
			}
		}
		applyFilter();
	}

	/**
	 * Returns a concise single-line Event Log summary for {@code tick} suitable for the main
	 * window status bar, falling back to {@code state} if the precomputed trace does not contain it.
	 *
	 * @param tick  1-based simulation tick
	 * @param state fallback state snapshot (may be {@code null})
	 * @return single-line event summary string (never {@code null})
	 */
	public String getEventSummaryForTick(int tick, State state) {
		for (EventRow row : allRows) {
			if (row.tick() == tick) {
				return formatEventLine(row.running(), row.flags(), row.reason());
			}
		}
		if (state == null) {
			return "";
		}
		String running = formatRunning(state);
		StringBuilder flags = new StringBuilder();
		if (state.isDeadlock()) {
			appendFlag(flags, "DEADLOCK");
		}
		if (state.isCeilingPriorityViolation()) {
			appendFlag(flags, "ICPP");
		}
		if (state.isDeadlineMissed()) {
			appendFlag(flags, "MISS");
		}
		if (state.isPriorityInversion()) {
			appendFlag(flags, "BOOST");
		}
		String reason = state.getDecisionReason().isBlank() ? "" : state.getDecisionReason();
		return formatEventLine(running, flags.toString(), reason);
	}

	private static String formatEventLine(String running, String flags, String reason) {
		StringBuilder sb = new StringBuilder();
		if (flags != null && !flags.isBlank()) {
			sb.append('[').append(flags).append("] ");
		}
		if (running != null && !running.isBlank()) {
			sb.append(running);
		}
		if (reason != null && !reason.isBlank()) {
			if (!sb.isEmpty()) {
				sb.append(" \u2014 ");
			}
			sb.append(reason);
		}
		return sb.toString();
	}

	/**
	 * Highlights the row matching {@code tick} without triggering a seek loop.
	 *
	 * @param tick current simulation tick (1-based)
	 */
	public void highlightTick(int tick) {
		if (syncingSelection || !optAutoFollow.isSelected()) {
			return;
		}
		syncingSelection = true;
		try {
			List<EventRow> visible = table.getItems();
			for (int i = 0; i < visible.size(); i++) {
				if (visible.get(i).tick() == tick) {
					table.getSelectionModel().select(i);
					table.scrollTo(Math.max(0, i - 2));
					return;
				}
			}
			table.getSelectionModel().clearSelection();
		} finally {
			syncingSelection = false;
		}
	}

	private void applyFilter() {
		TraceFilter mode = (filterCombo.getValue() != null) ? filterCombo.getValue() : TraceFilter.ALL;
		String query = (searchField.getText() != null) ? searchField.getText().trim().toLowerCase(Locale.ROOT) : "";
		List<EventRow> filtered = new ArrayList<>();
		for (EventRow row : allRows) {
			if (optHideIdle.isSelected() && "(idle)".equals(row.running())) {
				continue;
			}
			boolean matchMode = switch (mode) {
			case ALL -> true;
			case SWITCHES -> row.contextSwitch();
			case BOOSTS -> row.priorityBoost();
			case DEADLINES -> row.deadlineMiss();
			case ALERTS -> row.icppViolation() || row.deadlock();
			};
			if (!matchMode) {
				continue;
			}
			if (!query.isEmpty()) {
				String hay = (row.running() + " " + row.flags() + " " + row.reason()).toLowerCase(Locale.ROOT);
				if (!hay.contains(query)) {
					continue;
				}
			}
			filtered.add(row);
		}
		syncingSelection = true;
		try {
			table.setItems(FXCollections.observableArrayList(filtered));
		} finally {
			syncingSelection = false;
		}
		countLabel.setText(filtered.size() + " / " + allRows.size());
	}

	private static String formatRunning(State s) {
		List<SimulatedProcess> cores = s.getRunningProcesses();
		if (cores != null && cores.size() > 1) {
			StringBuilder sb = new StringBuilder();
			for (int c = 0; c < cores.size(); c++) {
				if (c > 0) {
					sb.append(" | ");
				}
				SimulatedProcess p = cores.get(c);
				sb.append("C").append(c).append(":").append(p != null ? p.getName() : "idle");
			}
			return sb.toString();
		}
		SimulatedProcess r = s.getRunning();
		return (r != null) ? r.getName() : "(idle)";
	}

	private static void appendFlag(StringBuilder sb, String tag) {
		if (!sb.isEmpty()) {
			sb.append(' ');
		}
		sb.append(tag);
	}
}
