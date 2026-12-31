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

import java.io.File;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.control.Button;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.CubicCurve;
import javafx.scene.shape.Polygon;
import org.rainbow.config.RagViewMode;
import org.rainbow.config.UiSettings;
import org.rainbow.data.AccessMode;
import org.rainbow.data.NoPreemptiveResource;
import org.rainbow.data.PreemptiveResource;
import org.rainbow.data.Resource;
import org.rainbow.data.ResourceAttribution;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;
import org.rainbow.fx.util.FxIcons;
import org.rainbow.fx.util.FxSnapshot;
import org.rainbow.fx.util.I18n;
import org.rainbow.fx.util.ProcessColorPalette;
import org.rainbow.language.Language;

/**
 * Interactive Resource Allocation Graph and Lock Contention Cards view showing resources,
 * multiplicity slots, holders, ordered waiting queues, priority boosts, and deadlock cycles.
 */
public class ResourcesGraphPane extends BorderPane {

	private static final int MAX_LOCK_CARDS = 80;
	private static final int MAX_GRAPH_NODES = 60;

	private final Pane graphCanvas = new Pane();
	private final VBox cardsBox = new VBox(8);
	private final ScrollPane scrollPane = new ScrollPane(cardsBox);
	private final Label legendCycle = new Label();
	private final Label deadlockBanner = new Label();
	private final ToggleButton btnModeCards = new ToggleButton("Cards");
	private final ToggleButton btnModeGraph = new ToggleButton("Graph");
	private final ToggleButton btnModeProfiler = new ToggleButton("Profiler");
	private final CheckMenuItem optHideUninvolved = new CheckMenuItem("Hide Idle Items");
	private final CheckMenuItem optPriorityBadges = new CheckMenuItem("Priority Boost Badges");
	private final CheckMenuItem optAccessModes = new CheckMenuItem("Access Mode Labels (R/W)");
	private final CheckMenuItem optResourceMeta = new CheckMenuItem("Resource Multiplicity / Ceiling");

	private final TableView<LockContentionEntry> profilerTable = new TableView<>();
	private final Label profilerSummaryLabel = new Label();
	private final Button btnFocusDeadlock = new Button("Deadlock Cycle");
	private final Button btnJumpContention = new Button("Jump to Contention");
	private final Label subgraphHeaderLabel = new Label("Select a lock above to inspect its focused subgraph");
	private final VBox subgraphCardsBox = new VBox(8);
	private final ScrollPane subgraphScroll = new ScrollPane(subgraphCardsBox);
	private final SplitPane profilerSplit = new SplitPane();

	private List<Resource> resources = new ArrayList<>();
	private List<SimulatedProcess> processes = new ArrayList<>();
	private Map<Integer, Integer> processIndexById = new HashMap<>();
	private List<State> stateTimeline = List.of();
	private List<LockContentionEntry> cachedProfile = List.of();
	private boolean profileDirty = true;
	private boolean focusDeadlockCycle = false;
	private State currentState;
	private boolean darkMode = false;
	private boolean syncingSettings = false;
	private boolean rebuilding = false;
	private boolean pendingResizeRebuild = false;
	private UiSettings uiSettings = new UiSettings();
	private RagViewMode activeMode = RagViewMode.CARDS;
	private Runnable onSettingsChanged;
	private String highlightedProcessName = null;
	private Consumer<String> onProcessSelected;
	private IntConsumer onTickSelected;
	private Consumer<String> onStatusMessage;
	private double lastViewportW = -1;
	private double lastViewportH = -1;

	/**
	 * Creates the Resource Allocation Graph pane with adaptive auto-fit Graph mode
	 * and 1-click Lock Contention Cards mode.
	 */
	public ResourcesGraphPane() {
		getStyleClass().add("card-pane");
		Label legendAlloc = new Label();
		I18n.bind(legendAlloc.textProperty(), () -> "\u25CF " + Language.getAttributedHeld());
		legendAlloc.setStyle("-fx-text-fill: #2563eb; -fx-font-weight: bold; -fx-font-size: 11px;");
		legendAlloc.setTooltip(I18n.tooltip(Language::getAttributedHeld));
		Label legendRequest = new Label();
		I18n.bind(legendRequest.textProperty(), () -> "\u25CF " + Language.getRequestBlocked());
		legendRequest.setStyle("-fx-text-fill: #d97706; -fx-font-weight: bold; -fx-font-size: 11px;");
		legendRequest.setTooltip(I18n.tooltip(Language::getRequestBlocked));
		I18n.bind(legendCycle.textProperty(), () -> "\u25CF " + Language.getDeadlock());
		legendCycle.setStyle("-fx-text-fill: #dc2626; -fx-font-weight: bold; -fx-font-size: 11px;");
		legendCycle.setVisible(false);
		legendCycle.setManaged(false);

		optHideUninvolved.setSelected(true);
		optPriorityBadges.setSelected(true);
		optAccessModes.setSelected(true);
		optResourceMeta.setSelected(true);

		ToggleGroup modeGroup = new ToggleGroup();
		btnModeCards.setToggleGroup(modeGroup);
		btnModeGraph.setToggleGroup(modeGroup);
		btnModeProfiler.setToggleGroup(modeGroup);
		btnModeCards.setSelected(true);
		btnModeCards.setFocusTraversable(false);
		btnModeGraph.setFocusTraversable(false);
		btnModeProfiler.setFocusTraversable(false);
		btnModeCards.setStyle("-fx-padding: 2 8 2 8; -fx-font-size: 11px; -fx-background-radius: 5 0 0 5; -fx-border-radius: 5 0 0 5;");
		btnModeGraph.setStyle("-fx-padding: 2 8 2 8; -fx-font-size: 11px; -fx-background-radius: 0; -fx-border-radius: 0;");
		btnModeProfiler.setStyle("-fx-padding: 2 8 2 8; -fx-font-size: 11px; -fx-background-radius: 0 5 5 0; -fx-border-radius: 0 5 5 0;");
		btnModeCards.setMinWidth(Region.USE_PREF_SIZE);
		btnModeGraph.setMinWidth(Region.USE_PREF_SIZE);
		btnModeProfiler.setMinWidth(Region.USE_PREF_SIZE);
		btnModeCards.setTooltip(I18n.tooltip("Lock Contention Cards view (holders & ordered wait queues)"));
		btnModeGraph.setTooltip(I18n.tooltip("Adaptive Resource Allocation Graph diagram"));
		btnModeProfiler.setTooltip(I18n.tooltip("Lockstat-style Top-K Contention Profiler & on-demand hotspot/deadlock subgraph (auto-enable threshold configurable in Preferences)"));
		modeGroup.selectedToggleProperty().addListener((obs, oldT, newT) -> {
			if (newT == null) {
				if (oldT != null) {
					oldT.setSelected(true);
				}
				return;
			}
			if (syncingSettings) {
				return;
			}
			RagViewMode next = (newT == btnModeGraph) ? RagViewMode.GRAPH
					: (newT == btnModeProfiler ? RagViewMode.PROFILER : RagViewMode.CARDS);
			activeMode = next;
			uiSettings.setRagViewMode(next);
			notifySettingsChanged();
			rebuild();
		});
		HBox modeToggleBox = new HBox(0, btnModeCards, btnModeGraph, btnModeProfiler);
		modeToggleBox.setAlignment(Pos.CENTER_RIGHT);
		modeToggleBox.setMinWidth(Region.USE_PREF_SIZE);

		setupProfilerPane();

		Runnable syncOpts = () -> {
			if (syncingSettings) {
				return;
			}
			uiSettings.setRagHideUninvolvedProcesses(optHideUninvolved.isSelected());
			uiSettings.setRagShowPriorityBadges(optPriorityBadges.isSelected());
			uiSettings.setRagShowAccessModes(optAccessModes.isSelected());
			uiSettings.setRagShowResourceMeta(optResourceMeta.isSelected());
			notifySettingsChanged();
			rebuild();
		};
		optHideUninvolved.setOnAction(e -> syncOpts.run());
		optPriorityBadges.setOnAction(e -> syncOpts.run());
		optAccessModes.setOnAction(e -> syncOpts.run());
		optResourceMeta.setOnAction(e -> syncOpts.run());

		MenuItem mniExportPng = new MenuItem("Export Resource View as PNG...");
		mniExportPng.setOnAction(e -> exportResourcePng());
		MenuItem mniCopyImg = new MenuItem("Copy Resource View to Clipboard");
		mniCopyImg.setOnAction(e -> copyResourceToClipboard());

		MenuButton optsBtn = new MenuButton("", FxIcons.vector("gear", 14));
		optsBtn.setFocusTraversable(false);
		optsBtn.setMinWidth(Region.USE_PREF_SIZE);
		optsBtn.setTooltip(I18n.tooltip("Resource graph options"));
		optsBtn.getItems().addAll(
				optHideUninvolved, optPriorityBadges, optAccessModes, optResourceMeta,
				new SeparatorMenuItem(),
				mniExportPng, mniCopyImg);

		Region spacer = new Region();
		HBox.setHgrow(spacer, Priority.ALWAYS);
		HBox legend = new HBox(8, legendAlloc, legendRequest, legendCycle, spacer, modeToggleBox, optsBtn);
		legend.setAlignment(Pos.CENTER_LEFT);
		legend.setPadding(new Insets(0, 0, 6, 0));

		deadlockBanner.getStyleClass().add("rag-deadlock-banner");
		deadlockBanner.setWrapText(true);
		deadlockBanner.setMaxWidth(Double.MAX_VALUE);
		deadlockBanner.setVisible(false);
		deadlockBanner.setManaged(false);

		VBox topBox = new VBox(4, legend, deadlockBanner);
		setTop(topBox);

		cardsBox.setPadding(new Insets(4, 6, 8, 4));
		cardsBox.setFillWidth(true);

		scrollPane.setFitToWidth(true);
		scrollPane.setFitToHeight(false);
		scrollPane.viewportBoundsProperty().addListener((obs, oldB, newB) -> {
			if (newB == null || rebuilding || activeMode != RagViewMode.GRAPH) {
				return;
			}
			if (Math.abs(newB.getWidth() - lastViewportW) >= 8.0
					|| Math.abs(newB.getHeight() - lastViewportH) >= 8.0) {
				lastViewportW = newB.getWidth();
				lastViewportH = newB.getHeight();
				if (!pendingResizeRebuild) {
					pendingResizeRebuild = true;
					Platform.runLater(() -> {
						pendingResizeRebuild = false;
						if (activeMode == RagViewMode.GRAPH) {
							rebuild();
						}
					});
				}
			}
		});
		setCenter(scrollPane);
	}

	@SuppressWarnings("unchecked")
	private void setupProfilerPane() {
		TableColumn<LockContentionEntry, String> cRes = new TableColumn<>("Resource");
		cRes.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().resourceName()));
		cRes.setPrefWidth(130);

		TableColumn<LockContentionEntry, String> cWait = new TableColumn<>("Blocked (t)");
		cWait.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().totalBlockedWaitTicks())));
		cWait.setPrefWidth(85);

		TableColumn<LockContentionEntry, String> cPeak = new TableColumn<>("Peak Wait");
		cPeak.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().peakWaiters())));
		cPeak.setPrefWidth(78);

		TableColumn<LockContentionEntry, String> cCont = new TableColumn<>("Contended (t)");
		cCont.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().contentionTicks())));
		cCont.setPrefWidth(92);

		TableColumn<LockContentionEntry, String> cHeld = new TableColumn<>("Held (t)");
		cHeld.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().totalHeldTicks())));
		cHeld.setPrefWidth(74);

		TableColumn<LockContentionEntry, String> cBoost = new TableColumn<>("Boost (t)");
		cBoost.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().boostOverlapTicks())));
		cBoost.setPrefWidth(74);

		TableColumn<LockContentionEntry, String> cStatus = new TableColumn<>("Trace Status");
		cStatus.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().statusLabel()));
		cStatus.setPrefWidth(98);
		cStatus.setCellFactory(col -> new TableCell<>() {
			@Override
			protected void updateItem(String item, boolean empty) {
				super.updateItem(item, empty);
				if (empty || item == null) {
					setText(null);
					setTooltip(null);
				} else {
					setText(item);
					setTooltip(I18n.tooltip(
							"Whole-trace status across the full simulation: " + item
									+ " (live state at the current tick is shown in the card below)"));
				}
			}
		});

		profilerTable.getColumns().addAll(cRes, cWait, cPeak, cCont, cHeld, cBoost, cStatus);
		profilerTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
		profilerTable.setPlaceholder(new Label("No shared resources configured."));
		profilerTable.getSelectionModel().selectedItemProperty().addListener((obs, o, sel) -> {
			if (sel != null) {
				focusDeadlockCycle = false;
				btnJumpContention.setDisable(sel.firstContentionTick() < 0);
				rebuildProfilerSubgraph();
			}
		});
		profilerTable.setRowFactory(tv -> {
			TableRow<LockContentionEntry> row = new TableRow<>();
			row.setOnMouseClicked(ev -> {
				if (ev.getClickCount() >= 2 && !row.isEmpty()) {
					LockContentionEntry entry = row.getItem();
					if (entry != null && entry.firstContentionTick() >= 0 && onTickSelected != null) {
						onTickSelected.accept(entry.firstContentionTick());
					}
				}
			});
			return row;
		});

		profilerSummaryLabel.setStyle("-fx-font-size: 11px; -fx-opacity: 0.78;");
		btnFocusDeadlock.setFocusTraversable(false);
		btnFocusDeadlock.setStyle("-fx-font-size: 11px; -fx-padding: 2 8 2 8; -fx-text-fill: #dc2626; -fx-font-weight: bold;");
		btnFocusDeadlock.setVisible(false);
		btnFocusDeadlock.setManaged(false);
		btnFocusDeadlock.setOnAction(e -> {
			focusDeadlockCycle = true;
			profilerTable.getSelectionModel().clearSelection();
			rebuildProfilerSubgraph();
		});

		btnJumpContention.setFocusTraversable(false);
		btnJumpContention.setStyle("-fx-font-size: 11px; -fx-padding: 2 8 2 8;");
		btnJumpContention.setDisable(true);
		btnJumpContention.setOnAction(e -> {
			LockContentionEntry sel = profilerTable.getSelectionModel().getSelectedItem();
			if (sel != null && sel.firstContentionTick() >= 0 && onTickSelected != null) {
				onTickSelected.accept(sel.firstContentionTick());
			}
		});

		Region pSpacer = new Region();
		HBox.setHgrow(pSpacer, Priority.ALWAYS);
		HBox profilerBar = new HBox(6, profilerSummaryLabel, pSpacer, btnFocusDeadlock, btnJumpContention);
		profilerBar.setAlignment(Pos.CENTER_LEFT);
		profilerBar.setPadding(new Insets(0, 2, 4, 2));

		VBox topPane = new VBox(4, profilerBar, profilerTable);
		VBox.setVgrow(profilerTable, Priority.ALWAYS);

		subgraphHeaderLabel.setStyle("-fx-font-weight: bold; -fx-font-size: 11.5px;");
		subgraphCardsBox.setPadding(new Insets(4, 6, 6, 4));
		subgraphCardsBox.setFillWidth(true);
		subgraphScroll.setFitToWidth(true);
		VBox bottomPane = new VBox(4, subgraphHeaderLabel, subgraphScroll);
		bottomPane.setPadding(new Insets(6, 0, 0, 0));
		VBox.setVgrow(subgraphScroll, Priority.ALWAYS);

		profilerSplit.setOrientation(Orientation.VERTICAL);
		profilerSplit.getItems().setAll(topPane, bottomPane);
		profilerSplit.setDividerPositions(0.58);
	}

	/**
	 * Binds persistent {@link UiSettings} and a change listener to this Resource Graph pane.
	 *
	 * @param settings persistent settings object
	 * @param onChange callback invoked whenever a visualization option changes
	 */
	public void bindSettings(UiSettings settings, Runnable onChange) {
		this.uiSettings = (settings != null) ? settings : new UiSettings();
		this.onSettingsChanged = onChange;
		syncingSettings = true;
		try {
			activeMode = uiSettings.getRagViewMode();
			selectModeButton(activeMode);
			optHideUninvolved.setSelected(uiSettings.isRagHideUninvolvedProcesses());
			optPriorityBadges.setSelected(uiSettings.isRagShowPriorityBadges());
			optAccessModes.setSelected(uiSettings.isRagShowAccessModes());
			optResourceMeta.setSelected(uiSettings.isRagShowResourceMeta());
		} finally {
			syncingSettings = false;
		}
		rebuild();
	}

	private void selectModeButton(RagViewMode mode) {
		switch (mode) {
		case GRAPH -> btnModeGraph.setSelected(true);
		case PROFILER -> btnModeProfiler.setSelected(true);
		default -> btnModeCards.setSelected(true);
		}
	}

	/**
	 * Returns the currently displayed Resource Assignment view mode.
	 *
	 * @return active {@link RagViewMode}
	 */
	public RagViewMode getActiveViewMode() {
		return activeMode;
	}

	/**
	 * Returns the ordered column header titles of the Lock Contention Profiler table.
	 *
	 * @return immutable list of column header titles
	 */
	public List<String> getProfilerColumnTitles() {
		List<String> titles = new ArrayList<>(profilerTable.getColumns().size());
		for (TableColumn<LockContentionEntry, ?> col : profilerTable.getColumns()) {
			titles.add(col.getText());
		}
		return List.copyOf(titles);
	}

	/**
	 * Switches the displayed Resource Assignment view mode explicitly.
	 *
	 * @param mode target mode (ignored if {@code null})
	 */
	public void setActiveViewMode(RagViewMode mode) {
		if (mode == null) {
			return;
		}
		activeMode = mode;
		syncingSettings = true;
		try {
			selectModeButton(mode);
		} finally {
			syncingSettings = false;
		}
		rebuild();
	}

	private void notifySettingsChanged() {
		if (onSettingsChanged != null) {
			onSettingsChanged.run();
		}
	}

	/**
	 * Switches diagram colors between light and dark theme palettes.
	 *
	 * @param darkMode {@code true} for dark mode, {@code false} for light mode
	 */
	public void setDarkMode(boolean darkMode) {
		this.darkMode = darkMode;
		rebuild();
	}

	/**
	 * Binds configured resources and processes and resets the diagram to the initial state.
	 *
	 * @param resources configured system resources
	 * @param processes configured simulation processes
	 */
	public void initialize(List<Resource> resources, List<SimulatedProcess> processes) {
		this.resources = (resources == null) ? new ArrayList<Resource>() : new ArrayList<Resource>(resources);
		this.processes = (processes == null) ? new ArrayList<SimulatedProcess>() : new ArrayList<SimulatedProcess>(processes);
		this.processIndexById.clear();
		for (int i = 0; i < this.processes.size(); i++) {
			this.processIndexById.put(this.processes.get(i).getId(), i);
		}
		this.currentState = null;
		this.stateTimeline = List.of();
		this.cachedProfile = List.of();
		this.profileDirty = true;
		this.focusDeadlockCycle = false;
		if (LockContentionProfiler.shouldAutoEnableProfiler(
				this.resources.size(), uiSettings.getRagAutoProfilerResources())) {
			activeMode = RagViewMode.PROFILER;
		} else {
			activeMode = uiSettings.getRagViewMode();
		}
		syncingSettings = true;
		try {
			selectModeButton(activeMode);
		} finally {
			syncingSettings = false;
		}
		rebuild();
	}

	/**
	 * Supplies the full tick-ordered trace so the Lock Contention Profiler can rank hotspots
	 * across the entire simulation in one interval-skipping pass.
	 *
	 * @param states full simulation state trace
	 */
	public void updateStateTimeline(List<State> states) {
		this.stateTimeline = (states == null) ? List.of() : states;
		this.profileDirty = true;
		if (activeMode == RagViewMode.PROFILER) {
			rebuild();
		}
	}

	/**
	 * Registers a callback invoked when the user jumps to a lock's first contention tick from Profiler mode.
	 *
	 * @param listener tick seek handler
	 */
	public void setOnTickSelected(IntConsumer listener) {
		this.onTickSelected = listener;
	}

	/**
	 * Redraws allocation and request edges (or Lock Cards) for the supplied simulation state.
	 *
	 * @param state current simulation state snapshot, or {@code null} for initial state
	 */
	public void updateState(State state) {
		this.currentState = state;
		rebuild();
	}

	/**
	 * Registers a callback invoked when the user clicks a process card or chip in this pane.
	 *
	 * @param listener process selection handler
	 */
	public void setOnProcessSelected(Consumer<String> listener) {
		this.onProcessSelected = listener;
	}

	/**
	 * Registers a callback for reporting export/clipboard status messages to the main status bar.
	 *
	 * @param listener status message callback
	 */
	public void setOnStatusMessage(Consumer<String> listener) {
		this.onStatusMessage = listener;
	}

	private void exportResourcePng() {
		try {
			File saved = FxSnapshot.exportPngWithDialog(
					this,
					getScene() != null ? getScene().getWindow() : null,
					"Export Resource Assignment View as PNG",
					"rainbow-resource-assignment");
			if (saved != null && onStatusMessage != null) {
				onStatusMessage.accept("Exported PNG: " + saved.getName());
			}
		} catch (IOException ex) {
			if (onStatusMessage != null) {
				onStatusMessage.accept("PNG export failed: " + ex.getMessage());
			}
		}
	}

	private void copyResourceToClipboard() {
		if (FxSnapshot.copyToClipboard(this) && onStatusMessage != null) {
			onStatusMessage.accept("Copied Resource assignment image to clipboard");
		}
	}

	/**
	 * Highlights edges and node cards for {@code processName}, dimming unrelated items.
	 *
	 * @param processName process name to highlight, or {@code null} to clear
	 */
	public void setHighlightedProcess(String processName) {
		this.highlightedProcessName = (processName != null && !processName.isBlank()) ? processName : null;
		rebuild();
	}

	private void rebuild() {
		if (rebuilding) {
			return;
		}
		rebuilding = true;
		try {
			ResourceCycleAnalysis cycles = (currentState != null && currentState.isDeadlock())
					? analyzeDeadlockCycles(currentState)
					: ResourceCycleAnalysis.EMPTY;
			boolean showCycle = !cycles.cycleNodes().isEmpty();
			legendCycle.setVisible(showCycle);
			legendCycle.setManaged(showCycle);
			if (showCycle && !cycles.cycleTrail().isEmpty()) {
				List<String> trail = cycles.cycleTrail();
				String fullTrail = Language.getDeadlock() + ": " + String.join(" \u2192 ", trail);
				String displayTrail = (trail.size() > 6)
						? Language.getDeadlock() + " (" + trail.size() + " hops): "
								+ String.join(" \u2192 ", trail.subList(0, 4))
								+ " \u2192 \u2026 \u2192 " + trail.get(trail.size() - 1)
						: fullTrail;
				deadlockBanner.setText(displayTrail);
				Tooltip tip = I18n.tooltip(fullTrail.length() > 600
						? fullTrail.substring(0, 600) + "\u2026"
						: fullTrail);
				tip.setWrapText(true);
				tip.setMaxWidth(480);
				deadlockBanner.setTooltip(tip);
				deadlockBanner.setVisible(true);
				deadlockBanner.setManaged(true);
			} else {
				deadlockBanner.setTooltip(null);
				deadlockBanner.setVisible(false);
				deadlockBanner.setManaged(false);
			}

			if (resources.isEmpty() && processes.isEmpty()) {
				Label empty = new Label();
				I18n.bind(empty.textProperty(), Language::getNoContentConfigured);
				empty.setStyle("-fx-opacity: 0.72; -fx-font-size: 13px;");
				javafx.scene.layout.StackPane emptyBox = new javafx.scene.layout.StackPane(empty);
				emptyBox.setAlignment(Pos.CENTER);
				scrollPane.setFitToWidth(true);
				scrollPane.setFitToHeight(true);
				scrollPane.setContent(emptyBox);
				return;
			}

			if (activeMode == RagViewMode.PROFILER) {
				setCenter(profilerSplit);
				rebuildProfiler(cycles);
			} else {
				setCenter(scrollPane);
				if (activeMode == RagViewMode.CARDS) {
					rebuildLockCards(cycles);
				} else {
					rebuildAdaptiveGraph(cycles);
				}
			}
		} finally {
			rebuilding = false;
		}
	}

	private void rebuildProfiler(ResourceCycleAnalysis cycles) {
		if (profileDirty) {
			cachedProfile = LockContentionProfiler.profile(resources, stateTimeline);
			profileDirty = false;
		}
		int totalRes = cachedProfile.size();
		int shown = Math.min(totalRes, LockContentionProfiler.DEFAULT_TOP_K);
		List<LockContentionEntry> topK = cachedProfile.subList(0, shown);

		LockContentionEntry prevSel = profilerTable.getSelectionModel().getSelectedItem();
		String prevName = (prevSel != null) ? prevSel.resourceName() : null;
		profilerTable.setItems(FXCollections.observableArrayList(topK));

		boolean hasDeadlock = false;
		for (LockContentionEntry entry : cachedProfile) {
			if (entry.inDeadlockCycle()) {
				hasDeadlock = true;
				break;
			}
		}
		btnFocusDeadlock.setVisible(hasDeadlock);
		btnFocusDeadlock.setManaged(hasDeadlock);

		profilerSummaryLabel.setText(totalRes > shown
				? "Top " + shown + " of " + totalRes + " locks by contention (double-click to jump)"
				: totalRes + " lock" + (totalRes == 1 ? "" : "s") + " profiled (double-click to jump)");

		if (!focusDeadlockCycle && !topK.isEmpty()) {
			LockContentionEntry toSelect = topK.get(0);
			if (prevName != null) {
				for (LockContentionEntry e : topK) {
					if (prevName.equals(e.resourceName())) {
						toSelect = e;
						break;
					}
				}
			}
			profilerTable.getSelectionModel().select(toSelect);
			btnJumpContention.setDisable(toSelect.firstContentionTick() < 0);
		} else {
			btnJumpContention.setDisable(true);
		}
		rebuildProfilerSubgraph();
	}

	private void rebuildProfilerSubgraph() {
		subgraphCardsBox.getChildren().clear();
		State inspectState = currentState;
		if (inspectState == null && !stateTimeline.isEmpty()) {
			inspectState = stateTimeline.get(stateTimeline.size() - 1);
		}
		if (inspectState == null) {
			subgraphHeaderLabel.setText("Focused Subgraph — no active state snapshot yet");
			return;
		}
		ResourceCycleAnalysis cycles = inspectState.isDeadlock()
				? analyzeDeadlockCycles(inspectState)
				: ResourceCycleAnalysis.EMPTY;
		LockContentionEntry selected = profilerTable.getSelectionModel().getSelectedItem();
		String focusName = (selected != null) ? selected.resourceName() : null;
		Set<String> subResNames = LockContentionProfiler.extractSubgraphResources(
				inspectState, focusName, focusDeadlockCycle);

		if (focusDeadlockCycle) {
			subgraphHeaderLabel.setText("Deadlock Cycle Subgraph (current tick, " + subResNames.size() + " lock"
					+ (subResNames.size() == 1 ? "" : "s") + ")");
		} else if (focusName != null) {
			subgraphHeaderLabel.setText("Focused Subgraph (current tick): " + focusName + " (+ "
					+ Math.max(0, subResNames.size() - 1) + " coupled lock"
					+ (subResNames.size() - 1 == 1 ? "" : "s") + ")");
		} else {
			subgraphHeaderLabel.setText("Select a lock above to inspect its focused subgraph");
			return;
		}

		if (subResNames.isEmpty()) {
			Label none = new Label("No active holders or waiters in the selected subgraph at this tick.");
			none.setStyle("-fx-opacity: 0.72; -fx-padding: 8;");
			subgraphCardsBox.getChildren().add(none);
			return;
		}

		Map<String, ResourceAttribution> heldByRes = indexByResourceName(inspectState.getAttributedResources());
		Map<String, ResourceAttribution> waitByRes = indexByResourceName(inspectState.getBlockedQueues());
		Map<String, Resource> resByName = new HashMap<>(resources.size() * 2);
		for (Resource r : resources) {
			if (r != null) {
				resByName.put(r.getName(), r);
			}
		}
		for (String rName : subResNames) {
			Resource r = resByName.get(rName);
			if (r != null) {
				subgraphCardsBox.getChildren().add(
						buildLockCard(r, heldByRes.get(rName), waitByRes.get(rName), cycles));
			}
		}
	}

	private void rebuildLockCards(ResourceCycleAnalysis cycles) {
		cardsBox.getChildren().clear();
		Map<String, ResourceAttribution> heldByRes = indexByResourceName(
				currentState != null ? currentState.getAttributedResources() : null);
		Map<String, ResourceAttribution> waitByRes = indexByResourceName(
				currentState != null ? currentState.getBlockedQueues() : null);

		if (resources.isEmpty()) {
			Label msg = new Label("No shared resources configured in this scenario.");
			msg.setStyle("-fx-opacity: 0.7; -fx-padding: 12;");
			cardsBox.getChildren().add(msg);
		} else {
			// Sort resources by urgency so DEADLOCK -> CONTENDED -> HELD -> FREE appear first
			List<Resource> sorted = new ArrayList<>(resources);
			sorted.sort((a, b) -> Integer.compare(
					resourcePriorityRank(a, heldByRes, waitByRes, cycles),
					resourcePriorityRank(b, heldByRes, waitByRes, cycles)));

			boolean hideIdle = optHideUninvolved.isSelected();
			int hiddenFree = 0;
			int overflowHidden = 0;
			int activeShown = 0;
			for (Resource r : sorted) {
				int rank = resourcePriorityRank(r, heldByRes, waitByRes, cycles);
				if (hideIdle && rank == 3) {
					hiddenFree++;
					continue;
				}
				if (activeShown >= MAX_LOCK_CARDS) {
					overflowHidden++;
					continue;
				}
				cardsBox.getChildren().add(buildLockCard(r, heldByRes.get(r.getName()), waitByRes.get(r.getName()), cycles));
				activeShown++;
			}
			if (overflowHidden > 0) {
				Label overflowPill = new Label("+" + overflowHidden + " additional resource"
						+ (overflowHidden == 1 ? "" : "s") + " omitted (showing top " + MAX_LOCK_CARDS
						+ " by contention urgency)");
				overflowPill.getStyleClass().add("rag-idle-pill");
				cardsBox.getChildren().add(overflowPill);
			}
			if (hiddenFree > 0) {
				String pillText = (activeShown == 0)
						? "All " + hiddenFree + " resource" + (hiddenFree == 1 ? "" : "s") + " free \u00B7 Click to show all"
						: "+" + hiddenFree + " free resource" + (hiddenFree == 1 ? "" : "s") + " hidden \u00B7 Click to show all";
				Label morePill = new Label(pillText);
				morePill.getStyleClass().add("rag-idle-pill");
				morePill.setOnMouseClicked(e -> {
					optHideUninvolved.setSelected(false);
					uiSettings.setRagHideUninvolvedProcesses(false);
					notifySettingsChanged();
					rebuild();
				});
				cardsBox.getChildren().add(morePill);
			}
		}
		scrollPane.setFitToWidth(true);
		scrollPane.setFitToHeight(false);
		if (scrollPane.getContent() != cardsBox) {
			scrollPane.setContent(cardsBox);
		}
	}

	private static int resourcePriorityRank(Resource r, Map<String, ResourceAttribution> heldByRes,
			Map<String, ResourceAttribution> waitByRes, ResourceCycleAnalysis cycles) {
		if (cycles.cycleNodes().contains("R:" + r.getName())) {
			return 0; // Deadlocked first
		}
		ResourceAttribution wait = waitByRes.get(r.getName());
		if (wait != null && wait.getProcessList() != null && !wait.getProcessList().isEmpty()) {
			return 1; // Contended second
		}
		ResourceAttribution held = heldByRes.get(r.getName());
		if (held != null && held.getProcessList() != null && !held.getProcessList().isEmpty()) {
			return 2; // Held third
		}
		return 3; // Free last
	}

	private VBox buildLockCard(Resource r, ResourceAttribution heldAttr, ResourceAttribution waitAttr,
			ResourceCycleAnalysis cycles) {
		List<SimulatedProcess> holders = (heldAttr != null && heldAttr.getProcessList() != null)
				? heldAttr.getProcessList() : List.of();
		List<SimulatedProcess> waiters = (waitAttr != null && waitAttr.getProcessList() != null)
				? waitAttr.getProcessList() : List.of();
		boolean inDeadlock = cycles.cycleNodes().contains("R:" + r.getName());
		boolean contended = !waiters.isEmpty();
		boolean held = !holders.isEmpty();

		String accent = inDeadlock ? "#dc2626"
				: (contended ? "#d97706" : (held ? "#2563eb" : "#16a34a"));
		String statusText = inDeadlock ? "DEADLOCK"
				: (contended ? "CONTENDED" : (held ? "HELD" : "FREE"));
		String pillClass = inDeadlock ? "status-pill-danger"
				: (contended ? "status-pill-warn" : (held ? "status-pill-neutral" : "status-pill-ok"));

		Label nameLbl = new Label(r.getName());
		nameLbl.setStyle("-fx-font-weight: bold; -fx-font-size: 12.5px;");

		HBox pips = buildSlotPips(r.getMultiplicity(), holders.size(), accent);
		Label countLbl = new Label(holders.size() + "/" + r.getMultiplicity());
		countLbl.setStyle("-fx-font-size: 10.5px; -fx-opacity: 0.78;");

		Region sp = new Region();
		HBox.setHgrow(sp, Priority.ALWAYS);

		HBox header = new HBox(6, nameLbl, pips, countLbl);
		if (optResourceMeta.isSelected()) {
			String metaText = (r instanceof NoPreemptiveResource npr)
					? "C:" + npr.getCeilingPriority()
					: (r instanceof PreemptiveResource ? "Preemptive" : "");
			if (!metaText.isEmpty()) {
				Label metaLbl = new Label(metaText);
				metaLbl.setStyle("-fx-font-size: 10px; -fx-opacity: 0.75;");
				header.getChildren().add(metaLbl);
			}
		}
		Label statusPill = new Label(statusText);
		statusPill.getStyleClass().addAll("status-pill", pillClass);
		statusPill.setStyle("-fx-font-size: 9.5px; -fx-padding: 1 6 1 6;");
		header.getChildren().addAll(sp, statusPill);
		header.setAlignment(Pos.CENTER_LEFT);

		VBox card = new VBox(5, header);
		card.getStyleClass().add("rag-lock-card");
		card.setStyle("-fx-border-color: " + accent + "; -fx-border-width: 1 1 1 4;");
		Tooltip.install(card, I18n.tooltip(buildResourceTooltip(r, holders.size(), waiters.size())));

		// Held-by row
		FlowPane heldFlow = new FlowPane(5, 4);
		heldFlow.setAlignment(Pos.CENTER_LEFT);
		Label heldPrefix = new Label("Held:");
		heldPrefix.setStyle("-fx-font-size: 10.5px; -fx-font-weight: bold; -fx-opacity: 0.72;");
		heldFlow.getChildren().add(heldPrefix);
		if (holders.isEmpty()) {
			Label none = new Label("None (available)");
			none.setStyle("-fx-font-size: 10.5px; -fx-opacity: 0.6;");
			heldFlow.getChildren().add(none);
		} else {
			for (int i = 0; i < holders.size(); i++) {
				SimulatedProcess p = holders.get(i);
				AccessMode mode = heldAttr.getModeAt(i);
				boolean edgeCycle = cycles.cycleEdges().contains("R:" + r.getName() + "->P:" + p.getName());
				heldFlow.getChildren().add(buildProcessChip(p, 0, mode, false, edgeCycle));
			}
		}
		card.getChildren().add(heldFlow);

		// Ordered waiting queue row (only shown when waiters exist)
		if (!waiters.isEmpty()) {
			FlowPane waitFlow = new FlowPane(5, 4);
			waitFlow.setAlignment(Pos.CENTER_LEFT);
			Label waitPrefix = new Label("Queue:");
			waitPrefix.setStyle("-fx-font-size: 10.5px; -fx-font-weight: bold; -fx-text-fill: #d97706;");
			waitFlow.getChildren().add(waitPrefix);
			for (int i = 0; i < waiters.size(); i++) {
				SimulatedProcess p = waiters.get(i);
				AccessMode mode = waitAttr.getModeAt(i);
				boolean edgeCycle = cycles.cycleEdges().contains("P:" + p.getName() + "->R:" + r.getName());
				waitFlow.getChildren().add(buildProcessChip(p, i + 1, mode, true, edgeCycle));
			}
			card.getChildren().add(waitFlow);
		}

		return card;
	}

	private HBox buildProcessChip(SimulatedProcess p, int queuePos, AccessMode mode,
			boolean waiting, boolean inCycle) {
		Color pColor = colorForProcess(p);
		Circle dot = new Circle(4.0, pColor);
		StringBuilder text = new StringBuilder();
		if (queuePos > 0) {
			text.append(queuePos).append(". ");
		}
		text.append(p.getName());
		if (optAccessModes.isSelected() && mode != null) {
			text.append(mode == AccessMode.SHARED ? " [R]" : " [W]");
		}
		Label lbl = new Label(text.toString());
		lbl.setStyle("-fx-font-size: 11px; -fx-font-weight: bold;");

		HBox chip = new HBox(4, dot, lbl);
		chip.setAlignment(Pos.CENTER_LEFT);
		chip.getStyleClass().add("rag-chip");

		int basePrio = p.getInitialPriority();
		Integer activePrio = (currentState != null) ? currentState.getActivePriorities().get(p.getId()) : null;
		if (optPriorityBadges.isSelected() && activePrio != null && activePrio.intValue() != basePrio) {
			Label boost = new Label("\u2191" + activePrio);
			boost.setStyle("-fx-font-size: 10px; -fx-font-weight: bold; -fx-text-fill: #d97706;");
			chip.getChildren().add(boost);
		}

		boolean isHl = highlightedProcessName != null && highlightedProcessName.equals(p.getName());
		if (inCycle) {
			chip.setStyle("-fx-border-color: #dc2626; -fx-border-width: 1.5;");
		} else if (isHl) {
			chip.setStyle("-fx-border-color: #2563eb; -fx-border-width: 1.8;");
		} else if (waiting) {
			chip.setStyle("-fx-border-color: #d97706; -fx-border-style: dashed;");
		}
		if (highlightedProcessName != null && !isHl) {
			chip.setOpacity(0.4);
		}
		chip.setOnMouseClicked(ev -> {
			if (onProcessSelected != null) {
				onProcessSelected.accept(p.getName());
			}
		});
		Tooltip.install(chip, I18n.tooltip(buildProcessTooltip(p)));
		return chip;
	}

	private void rebuildAdaptiveGraph(ResourceCycleAnalysis cycles) {
		graphCanvas.getChildren().clear();

		Bounds vb = scrollPane.getViewportBounds();
		double vpW = (vb != null && vb.getWidth() > 40) ? vb.getWidth() : 360.0;
		double vpH = (vb != null && vb.getHeight() > 40) ? vb.getHeight() : 280.0;
		lastViewportW = vpW;
		lastViewportH = vpH;

		Map<String, ResourceAttribution> heldByRes = indexByResourceName(
				currentState != null ? currentState.getAttributedResources() : null);
		Map<String, ResourceAttribution> waitByRes = indexByResourceName(
				currentState != null ? currentState.getBlockedQueues() : null);

		List<Resource> visibleResources = new ArrayList<>();
		List<Resource> sortedResources = new ArrayList<>(resources);
		sortedResources.sort((a, b) -> Integer.compare(
				resourcePriorityRank(a, heldByRes, waitByRes, cycles),
				resourcePriorityRank(b, heldByRes, waitByRes, cycles)));
		for (Resource r : sortedResources) {
			int rank = resourcePriorityRank(r, heldByRes, waitByRes, cycles);
			if (optHideUninvolved.isSelected() && rank == 3) {
				continue;
			}
			if (visibleResources.size() < MAX_GRAPH_NODES) {
				visibleResources.add(r);
			}
		}
		if (visibleResources.isEmpty() && !sortedResources.isEmpty()) {
			visibleResources.addAll(sortedResources.subList(0, Math.min(MAX_GRAPH_NODES, sortedResources.size())));
		}

		Set<Integer> involvedProcIds = collectInvolvedProcessIds(currentState);
		List<SimulatedProcess> visibleProcs = new ArrayList<>();
		for (SimulatedProcess p : processes) {
			if (!optHideUninvolved.isSelected() || involvedProcIds.contains(p.getId())) {
				if (visibleProcs.size() < MAX_GRAPH_NODES) {
					visibleProcs.add(p);
				}
			}
		}
		int hiddenCount = processes.size() - visibleProcs.size();

		// Portrait / narrow side-pane -> Left (Resources) <-> Right (Processes)
		// Wide / horizontal pane -> Top (Resources) <-> Bottom (Processes)
		boolean leftToRight = vpW < vpH * 1.45;

		double pad = 12.0;
		double footerH = (hiddenCount > 0) ? 28.0 : 4.0;
		double usableH = Math.max(120.0, vpH - pad * 2 - footerH);
		double usableW = Math.max(220.0, vpW - pad * 2);

		Map<String, double[]> resAnchors = new LinkedHashMap<>();
		Map<String, double[]> procAnchors = new LinkedHashMap<>();

		double canvasW = vpW;
		double canvasH = vpH;

		if (leftToRight) {
			double resW = Math.max(106.0, Math.min(148.0, usableW * 0.40));
			double procW = Math.max(96.0, Math.min(138.0, usableW * 0.36));
			double resH = optResourceMeta.isSelected() ? 48.0 : 38.0;
			double procH = 38.0;
			double gapY = 10.0;

			double resTotalH = visibleResources.size() * resH + Math.max(0, visibleResources.size() - 1) * gapY;
			double procCount = Math.max(1, visibleProcs.size());
			double procTotalH = procCount * procH + Math.max(0, procCount - 1) * gapY;
			double contentH = Math.max(usableH, Math.max(resTotalH, procTotalH));
			canvasH = Math.max(vpH, contentH + pad * 2 + footerH);
			canvasW = Math.max(vpW, resW + procW + 64.0 + pad * 2);

			double resX = pad;
			double procX = canvasW - pad - procW;

			double resStartY = pad + Math.max(0, (contentH - resTotalH) / 2.0);
			for (int i = 0; i < visibleResources.size(); i++) {
				Resource r = visibleResources.get(i);
				double y = resStartY + i * (resH + gapY);
				VBox card = buildGraphResourceNode(r, heldByRes.get(r.getName()), waitByRes.get(r.getName()),
						cycles, resW, resH);
				card.setLayoutX(resX);
				card.setLayoutY(y);
				graphCanvas.getChildren().add(card);
				resAnchors.put(r.getName(), new double[] { resX + resW, y + resH / 2.0 });
			}

			if (visibleProcs.isEmpty()) {
				VBox emptyCard = buildAllFreeHintCard(hiddenCount, procW);
				emptyCard.setLayoutX(procX);
				emptyCard.setLayoutY(pad + Math.max(0, (contentH - 56.0) / 2.0));
				graphCanvas.getChildren().add(emptyCard);
			} else {
				double procStartY = pad + Math.max(0, (contentH - procTotalH) / 2.0);
				for (int i = 0; i < visibleProcs.size(); i++) {
					SimulatedProcess p = visibleProcs.get(i);
					double y = procStartY + i * (procH + gapY);
					VBox node = buildGraphProcessNode(p, cycles, procW, procH);
					node.setLayoutX(procX);
					node.setLayoutY(y);
					graphCanvas.getChildren().add(node);
					procAnchors.put(p.getName(), new double[] { procX, y + procH / 2.0 });
				}
			}
		} else {
			double gapX = 12.0;
			double resW = Math.max(108.0, Math.min(142.0,
					(usableW - Math.max(0, visibleResources.size() - 1) * gapX) / Math.max(1, visibleResources.size())));
			double procW = Math.max(94.0, Math.min(126.0,
					(usableW - Math.max(0, visibleProcs.size() - 1) * gapX) / Math.max(1, visibleProcs.size())));
			double resH = optResourceMeta.isSelected() ? 48.0 : 38.0;
			double procH = 38.0;

			double resRowW = visibleResources.size() * resW + Math.max(0, visibleResources.size() - 1) * gapX;
			double procRowW = Math.max(1, visibleProcs.size()) * procW
					+ Math.max(0, visibleProcs.size() - 1) * gapX;
			canvasW = Math.max(vpW, Math.max(resRowW, procRowW) + pad * 2);

			double vSpan = Math.max(58.0, Math.min(108.0, usableH - resH - procH));
			double totalH = resH + vSpan + procH;
			double topY = pad + Math.max(0, (usableH - totalH) / 2.0);
			double bottomY = topY + resH + vSpan;
			canvasH = Math.max(vpH, bottomY + procH + pad + footerH);

			double resStartX = Math.max(pad, (canvasW - resRowW) / 2.0);
			for (int i = 0; i < visibleResources.size(); i++) {
				Resource r = visibleResources.get(i);
				double x = resStartX + i * (resW + gapX);
				VBox card = buildGraphResourceNode(r, heldByRes.get(r.getName()), waitByRes.get(r.getName()),
						cycles, resW, resH);
				card.setLayoutX(x);
				card.setLayoutY(topY);
				graphCanvas.getChildren().add(card);
				resAnchors.put(r.getName(), new double[] { x + resW / 2.0, topY + resH });
			}

			if (visibleProcs.isEmpty()) {
				VBox emptyCard = buildAllFreeHintCard(hiddenCount, Math.min(240.0, usableW));
				emptyCard.setLayoutX(Math.max(pad, (canvasW - Math.min(240.0, usableW)) / 2.0));
				emptyCard.setLayoutY(bottomY - 6);
				graphCanvas.getChildren().add(emptyCard);
			} else {
				double procStartX = Math.max(pad, (canvasW - procRowW) / 2.0);
				for (int i = 0; i < visibleProcs.size(); i++) {
					SimulatedProcess p = visibleProcs.get(i);
					double x = procStartX + i * (procW + gapX);
					VBox node = buildGraphProcessNode(p, cycles, procW, procH);
					node.setLayoutX(x);
					node.setLayoutY(bottomY);
					graphCanvas.getChildren().add(node);
					procAnchors.put(p.getName(), new double[] { x + procW / 2.0, bottomY });
				}
			}
		}

		// Render smooth Bézier allocation & request edges behind/cleanly connected to nodes
		Group arrowsLayer = new Group();
		if (currentState != null) {
			Color allocColor = darkMode ? Color.web("#60a5fa") : Color.web("#2563eb");
			Color sharedColor = darkMode ? Color.web("#2dd4bf") : Color.web("#0d9488");
			Color reqColor = darkMode ? Color.web("#fbbf24") : Color.web("#d97706");

			// Track pair keys so dual alloc+request edges curve slightly apart
			Set<String> allocatedPairs = new HashSet<>();
			if (currentState.getAttributedResources() != null) {
				for (ResourceAttribution ra : currentState.getAttributedResources()) {
					if (ra == null || ra.getResource() == null || ra.getProcessList() == null) {
						continue;
					}
					double[] rPt = resAnchors.get(ra.getResource().getName());
					if (rPt == null) {
						continue;
					}
					List<SimulatedProcess> held = ra.getProcessList();
					for (int idx = 0; idx < held.size(); idx++) {
						SimulatedProcess p = held.get(idx);
						double[] pPt = procAnchors.get(p.getName());
						if (pPt != null) {
							allocatedPairs.add(ra.getResource().getName() + "|" + p.getName());
							AccessMode mode = ra.getModeAt(idx);
							boolean inCycle = cycles.cycleEdges().contains(
									"R:" + ra.getResource().getName() + "->P:" + p.getName());
							Color edgeColor = inCycle
									? Color.web("#dc2626")
									: (mode == AccessMode.SHARED ? sharedColor : allocColor);
							Group arrow = createCurvedArrow(
									rPt[0], rPt[1], pPt[0], pPt[1], leftToRight, -6.0,
									edgeColor, false, inCycle ? 3.0 : 2.0,
									optAccessModes.isSelected() ? (mode == AccessMode.SHARED ? "R" : "W") : null);
							if (highlightedProcessName != null && !highlightedProcessName.equals(p.getName())) {
								arrow.setOpacity(0.22);
							}
							Tooltip.install(arrow, I18n.tooltip(
									ra.getResource().getName() + " \u2192 " + p.getName()
											+ " (" + mode.getToken()
											+ (inCycle ? ", " + Language.getDeadlock() : "") + ")"));
							arrowsLayer.getChildren().add(arrow);
						}
					}
				}
			}

			if (currentState.getBlockedQueues() != null) {
				for (ResourceAttribution ra : currentState.getBlockedQueues()) {
					if (ra == null || ra.getResource() == null || ra.getProcessList() == null) {
						continue;
					}
					double[] rPt = resAnchors.get(ra.getResource().getName());
					if (rPt == null) {
						continue;
					}
					List<SimulatedProcess> blocked = ra.getProcessList();
					for (int idx = 0; idx < blocked.size(); idx++) {
						SimulatedProcess p = blocked.get(idx);
						double[] pPt = procAnchors.get(p.getName());
						if (pPt != null) {
							AccessMode mode = ra.getModeAt(idx);
							boolean inCycle = cycles.cycleEdges().contains(
									"P:" + p.getName() + "->R:" + ra.getResource().getName());
							double offset = allocatedPairs.contains(ra.getResource().getName() + "|" + p.getName())
									? 10.0 : 4.0;
							Color edgeColor = inCycle ? Color.web("#dc2626") : reqColor;
							Group arrow = createCurvedArrow(
									pPt[0], pPt[1], rPt[0], rPt[1], leftToRight, offset,
									edgeColor, true, inCycle ? 3.0 : 2.0,
									optAccessModes.isSelected() ? (mode == AccessMode.SHARED ? "R?" : "W?") : null);
							if (highlightedProcessName != null && !highlightedProcessName.equals(p.getName())) {
								arrow.setOpacity(0.22);
							}
							Tooltip.install(arrow, I18n.tooltip(
									p.getName() + " \u2192 " + ra.getResource().getName()
											+ " (#" + (idx + 1) + " in queue, " + mode.getToken() + ", "
											+ (inCycle ? Language.getDeadlock() : Language.getBlockedState()) + ")"));
							arrowsLayer.getChildren().add(arrow);
						}
					}
				}
			}
		}

		graphCanvas.getChildren().add(arrowsLayer);

		if (hiddenCount > 0 && !visibleProcs.isEmpty()) {
			Label idlePill = new Label("+" + hiddenCount + " idle process" + (hiddenCount == 1 ? "" : "es") + " hidden \u00B7 Show all");
			idlePill.getStyleClass().add("rag-idle-pill");
			idlePill.setOnMouseClicked(e -> {
				optHideUninvolved.setSelected(false);
				uiSettings.setRagHideUninvolvedProcesses(false);
				notifySettingsChanged();
				rebuild();
			});
			idlePill.setLayoutX(pad);
			idlePill.setLayoutY(canvasH - footerH + 2);
			graphCanvas.getChildren().add(idlePill);
		}

		graphCanvas.setPrefSize(Math.max(100, canvasW - 2), Math.max(100, canvasH - 2));
		scrollPane.setFitToWidth(canvasW <= vpW + 2);
		scrollPane.setFitToHeight(canvasH <= vpH + 2);
		if (scrollPane.getContent() != graphCanvas) {
			scrollPane.setContent(graphCanvas);
		}
	}

	private VBox buildAllFreeHintCard(int hiddenCount, double width) {
		Label l1 = new Label(currentState == null ? "Initial state (no locks held)" : "All resources free");
		l1.setStyle("-fx-font-weight: bold; -fx-font-size: 11px;");
		Label l2 = new Label(hiddenCount > 0
				? hiddenCount + " idle process" + (hiddenCount == 1 ? "" : "es") + " \u00B7 Click to show"
				: "No active requests");
		l2.setStyle("-fx-font-size: 10px; -fx-opacity: 0.75;");
		VBox box = new VBox(2, l1, l2);
		box.setAlignment(Pos.CENTER);
		box.setPrefWidth(width);
		box.setPadding(new Insets(8, 10, 8, 10));
		box.getStyleClass().add("rag-idle-pill");
		if (hiddenCount > 0) {
			box.setOnMouseClicked(e -> {
				optHideUninvolved.setSelected(false);
				uiSettings.setRagHideUninvolvedProcesses(false);
				notifySettingsChanged();
				rebuild();
			});
		}
		return box;
	}

	private VBox buildGraphResourceNode(Resource r, ResourceAttribution heldAttr, ResourceAttribution waitAttr,
			ResourceCycleAnalysis cycles, double width, double height) {
		int heldCount = (heldAttr != null && heldAttr.getProcessList() != null) ? heldAttr.getProcessList().size() : 0;
		int waitCount = (waitAttr != null && waitAttr.getProcessList() != null) ? waitAttr.getProcessList().size() : 0;
		boolean inCycle = cycles.cycleNodes().contains("R:" + r.getName());
		String border = inCycle ? "#dc2626"
				: (waitCount > 0 ? "#d97706" : (heldCount > 0 ? "#2563eb" : "#16a34a"));

		Label title = new Label(r.getName());
		title.setStyle("-fx-font-weight: bold; -fx-font-size: 11.5px;");
		HBox pips = buildSlotPips(r.getMultiplicity(), heldCount, border);
		HBox topRow = new HBox(5, title, pips);
		topRow.setAlignment(Pos.CENTER);

		VBox card = new VBox(2, topRow);
		card.setAlignment(Pos.CENTER);
		card.setPrefSize(width, height);
		card.setMinSize(width, height);
		card.setMaxSize(width, height);
		card.getStyleClass().add("rag-resource-card");
		card.setStyle("-fx-border-color: " + border + "; -fx-border-width: " + (inCycle ? "2.4;" : "1.6;")
				+ " -fx-padding: 4 8 4 8;");

		if (optResourceMeta.isSelected()) {
			String meta = heldCount + "/" + r.getMultiplicity();
			if (r instanceof NoPreemptiveResource npr) {
				meta += " \u00B7 C:" + npr.getCeilingPriority();
			} else if (r instanceof PreemptiveResource) {
				meta += " \u00B7 P";
			}
			Label sub = new Label(meta);
			sub.setStyle("-fx-font-size: 10px; -fx-opacity: 0.8;");
			card.getChildren().add(sub);
		}

		Tooltip.install(card, I18n.tooltip(buildResourceTooltip(r, heldCount, waitCount)));
		return card;
	}

	private VBox buildGraphProcessNode(SimulatedProcess p, ResourceCycleAnalysis cycles, double width, double height) {
		Color pColor = colorForProcess(p);
		Circle dot = new Circle(4.5, pColor);
		Label title = new Label(p.getName());
		title.setStyle("-fx-font-weight: bold; -fx-font-size: 11.5px;");

		HBox row1 = new HBox(5, dot, title);
		row1.setAlignment(Pos.CENTER);

		VBox node = new VBox(1, row1);
		node.setAlignment(Pos.CENTER);
		node.setPrefSize(width, height);
		node.setMinSize(width, height);
		node.setMaxSize(width, height);
		node.getStyleClass().add("rag-process-card");
		node.setStyle("-fx-padding: 3 8 3 8;");

		boolean isCycleNode = cycles.cycleNodes().contains("P:" + p.getName());
		boolean isHighlighted = highlightedProcessName != null && highlightedProcessName.equals(p.getName());
		if (isCycleNode) {
			node.setStyle("-fx-padding: 3 8 3 8; -fx-border-color: #dc2626; -fx-border-width: 2.4;");
		} else if (isHighlighted) {
			node.setStyle("-fx-padding: 3 8 3 8; -fx-border-color: #2563eb; -fx-border-width: 2.4;");
		} else if (highlightedProcessName != null) {
			node.setOpacity(0.42);
		}
		node.setOnMouseClicked(ev -> {
			if (onProcessSelected != null) {
				onProcessSelected.accept(p.getName());
			}
		});

		int basePrio = p.getInitialPriority();
		Integer activePrio = (currentState != null) ? currentState.getActivePriorities().get(p.getId()) : null;
		if (optPriorityBadges.isSelected() && activePrio != null && activePrio.intValue() != basePrio) {
			Label prioTag = new Label("P:" + basePrio + "\u2192" + activePrio + "\u2191");
			prioTag.setStyle("-fx-font-size: 9.5px; -fx-font-weight: bold; -fx-text-fill: #d97706;");
			node.getChildren().add(prioTag);
		}

		Tooltip.install(node, I18n.tooltip(buildProcessTooltip(p)));
		return node;
	}

	private HBox buildSlotPips(int multiplicity, int heldCount, String fillHex) {
		HBox pips = new HBox(3);
		pips.setAlignment(Pos.CENTER);
		int shown = Math.min(Math.max(1, multiplicity), 6);
		int filled = Math.min(shown, Math.max(0, heldCount));
		Color fill = Color.web(fillHex);
		Color emptyStroke = darkMode ? Color.web("#98989d") : Color.web("#64748b");
		for (int i = 0; i < shown; i++) {
			Circle c = new Circle(3.2);
			if (i < filled) {
				c.setFill(fill);
				c.setStroke(fill);
			} else {
				c.setFill(Color.TRANSPARENT);
				c.setStroke(emptyStroke);
				c.setStrokeWidth(1.1);
			}
			pips.getChildren().add(c);
		}
		return pips;
	}

	private Color colorForProcess(SimulatedProcess p) {
		int idx = processIndexById.getOrDefault(p.getId(), 0);
		return ProcessColorPalette.colorForIndex(idx, Math.max(1, processes.size()));
	}

	private String buildResourceTooltip(Resource r, int heldCount, int waitCount) {
		String tip = r.getName()
				+ "\n" + Language.getMultiplicity() + ": " + heldCount + " / " + r.getMultiplicity() + " held"
				+ (waitCount > 0 ? "  (" + waitCount + " waiting)" : "")
				+ "\n" + Language.getPreemptive() + ": " + (r instanceof PreemptiveResource);
		if (r instanceof NoPreemptiveResource npr) {
			tip += "\n" + Language.getCeilingPriority() + ": " + npr.getCeilingPriority();
		}
		return tip;
	}

	private String buildProcessTooltip(SimulatedProcess p) {
		int basePrio = p.getInitialPriority();
		Integer activePrio = (currentState != null) ? currentState.getActivePriorities().get(p.getId()) : null;
		String prioDesc = (activePrio != null && activePrio.intValue() != basePrio)
				? basePrio + " \u2192 " + activePrio + " \u2191"
				: String.valueOf(basePrio);
		return p.getName() + " (" + p.getSchedulingClass().getDisplayName() + ")"
				+ "\n" + Language.getActivationTime() + ": " + p.getActivationTime()
				+ "  |  " + Language.getExecutionTime() + ": " + p.getExecutionTime()
				+ "\n" + Language.getBasePriority() + ": " + prioDesc;
	}

	private static Map<String, ResourceAttribution> indexByResourceName(List<ResourceAttribution> list) {
		Map<String, ResourceAttribution> map = new HashMap<>();
		if (list != null) {
			for (ResourceAttribution ra : list) {
				if (ra != null && ra.getResource() != null) {
					map.put(ra.getResource().getName(), ra);
				}
			}
		}
		return map;
	}

	private static Set<Integer> collectInvolvedProcessIds(State state) {
		Set<Integer> ids = new HashSet<>();
		if (state == null) {
			return ids;
		}
		if (state.getAttributedResources() != null) {
			for (ResourceAttribution ra : state.getAttributedResources()) {
				if (ra != null && ra.getProcessList() != null) {
					for (SimulatedProcess p : ra.getProcessList()) {
						if (p != null) {
							ids.add(p.getId());
						}
					}
				}
			}
		}
		if (state.getBlockedQueues() != null) {
			for (ResourceAttribution ra : state.getBlockedQueues()) {
				if (ra != null && ra.getProcessList() != null) {
					for (SimulatedProcess p : ra.getProcessList()) {
						if (p != null) {
							ids.add(p.getId());
						}
					}
				}
			}
		}
		return ids;
	}

	private static ResourceCycleAnalysis analyzeDeadlockCycles(State state) {
		Map<String, List<String>> adj = new LinkedHashMap<String, List<String>>();
		if (state.getAttributedResources() != null) {
			for (ResourceAttribution ra : state.getAttributedResources()) {
				if (ra == null || ra.getResource() == null || ra.getProcessList() == null) {
					continue;
				}
				String rKey = "R:" + ra.getResource().getName();
				for (SimulatedProcess p : ra.getProcessList()) {
					if (p != null) {
						adj.computeIfAbsent(rKey, k -> new ArrayList<String>()).add("P:" + p.getName());
					}
				}
			}
		}
		if (state.getBlockedQueues() != null) {
			for (ResourceAttribution ra : state.getBlockedQueues()) {
				if (ra == null || ra.getResource() == null || ra.getProcessList() == null) {
					continue;
				}
				String rKey = "R:" + ra.getResource().getName();
				for (SimulatedProcess p : ra.getProcessList()) {
					if (p != null) {
						adj.computeIfAbsent("P:" + p.getName(), k -> new ArrayList<String>()).add(rKey);
					}
				}
			}
		}
		Set<String> cycleNodes = new LinkedHashSet<>();
		Set<String> cycleEdges = new HashSet<>();
		for (Map.Entry<String, List<String>> entry : adj.entrySet()) {
			String from = entry.getKey();
			for (String to : entry.getValue()) {
				if (canReach(adj, to, from)) {
					cycleNodes.add(from);
					cycleNodes.add(to);
					cycleEdges.add(from + "->" + to);
				}
			}
		}
		List<String> trail = extractReadableCycleTrail(adj, cycleNodes, cycleEdges);
		return new ResourceCycleAnalysis(cycleNodes, cycleEdges, trail);
	}

	private static List<String> extractReadableCycleTrail(Map<String, List<String>> adj,
			Set<String> cycleNodes, Set<String> cycleEdges) {
		if (cycleNodes.isEmpty()) {
			return List.of();
		}
		String start = cycleNodes.stream().filter(k -> k.startsWith("P:")).findFirst()
				.orElse(cycleNodes.iterator().next());
		List<String> path = new ArrayList<>();
		Set<String> visited = new HashSet<>();
		String curr = start;
		while (curr != null && visited.add(curr)) {
			path.add(stripPrefix(curr));
			String next = null;
			for (String cand : adj.getOrDefault(curr, List.of())) {
				if (cycleEdges.contains(curr + "->" + cand)) {
					if (cand.equals(start)) {
						path.add(stripPrefix(start));
						return path;
					}
					if (!visited.contains(cand)) {
						next = cand;
						break;
					}
				}
			}
			curr = next;
		}
		return path;
	}

	private static String stripPrefix(String key) {
		return (key != null && key.length() > 2 && key.charAt(1) == ':') ? key.substring(2) : key;
	}

	private static boolean canReach(Map<String, List<String>> adj, String start, String target) {
		Set<String> visited = new HashSet<>();
		Queue<String> queue = new ArrayDeque<>();
		queue.add(start);
		visited.add(start);
		while (!queue.isEmpty()) {
			String curr = queue.poll();
			if (curr.equals(target)) {
				return true;
			}
			List<String> nexts = adj.get(curr);
			if (nexts != null) {
				for (String next : nexts) {
					if (visited.add(next)) {
						queue.add(next);
					}
				}
			}
		}
		return false;
	}

	private static Group createCurvedArrow(double x1, double y1, double x2, double y2,
			boolean leftToRight, double curveOffset, Color color, boolean dashed,
			double strokeWidth, String badgeText) {
		double ctrl1X;
		double ctrl1Y;
		double ctrl2X;
		double ctrl2Y;
		if (leftToRight) {
			double span = Math.max(28.0, Math.abs(x2 - x1) * 0.45);
			double dir = (x2 >= x1) ? 1.0 : -1.0;
			ctrl1X = x1 + dir * span;
			ctrl1Y = y1 + curveOffset;
			ctrl2X = x2 - dir * span;
			ctrl2Y = y2 + curveOffset;
		} else {
			double span = Math.max(26.0, Math.abs(y2 - y1) * 0.45);
			double dir = (y2 >= y1) ? 1.0 : -1.0;
			ctrl1X = x1 + curveOffset;
			ctrl1Y = y1 + dir * span;
			ctrl2X = x2 + curveOffset;
			ctrl2Y = y2 - dir * span;
		}

		CubicCurve curve = new CubicCurve(x1, y1, ctrl1X, ctrl1Y, ctrl2X, ctrl2Y, x2, y2);
		curve.setFill(Color.TRANSPARENT);
		curve.setStroke(color);
		curve.setStrokeWidth(strokeWidth);
		if (dashed) {
			curve.getStrokeDashArray().addAll(5.5, 3.5);
		}

		double angle = Math.atan2(y2 - ctrl2Y, x2 - ctrl2X);
		double headLen = 8.5;
		double ax1 = x2 - headLen * Math.cos(angle - Math.PI / 7);
		double ay1 = y2 - headLen * Math.sin(angle - Math.PI / 7);
		double ax2 = x2 - headLen * Math.cos(angle + Math.PI / 7);
		double ay2 = y2 - headLen * Math.sin(angle + Math.PI / 7);

		Polygon head = new Polygon(x2, y2, ax1, ay1, ax2, ay2);
		head.setFill(color);

		Group group = new Group(curve, head);
		if (badgeText != null && !badgeText.isEmpty()) {
			// Cubic Bézier midpoint at t = 0.5
			double midX = 0.125 * x1 + 0.375 * ctrl1X + 0.375 * ctrl2X + 0.125 * x2;
			double midY = 0.125 * y1 + 0.375 * ctrl1Y + 0.375 * ctrl2Y + 0.125 * y2;
			Label tag = new Label(badgeText);
			tag.setStyle("-fx-font-size: 9px; -fx-font-weight: bold; -fx-padding: 0 3 0 3; "
					+ "-fx-background-color: rgba(30,30,32,0.88); -fx-text-fill: #f2f2f7; -fx-background-radius: 3;");
			tag.setLayoutX(midX - 8);
			tag.setLayoutY(midY - 7);
			group.getChildren().add(tag);
		}
		return group;
	}
}
