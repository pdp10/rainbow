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
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Slider;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import org.rainbow.config.UiSettings;
import org.rainbow.config.UiSettings.RowDensity;
import org.rainbow.data.ResourceAttribution;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;
import org.rainbow.fx.util.FxIcons;
import org.rainbow.fx.util.FxSnapshot;
import org.rainbow.fx.util.I18n;
import org.rainbow.fx.util.ProcessColorPalette;
import org.rainbow.language.Language;
import org.rainbow.simulation.ProcessStatistics;
import org.rainbow.simulation.Statistics;

/**
 * Virtualized interactive JavaFX Gantt timeline for process execution over discrete ticks.
 * Supports process-lane and SMP core-lane modes, blocked/ready wait overlays, explicit deadline
 * markers, click-to-seek navigation, and bounded {@link Canvas} viewport rendering.
 */
public class RunningGraphPane extends BorderPane {

	private static final double MAX_CANVAS_DIM = 4096.0;
	private static final DecimalFormat FMT = new DecimalFormat("0.00");

	private final Label statusBanner = new Label();
	private final ToggleButton coreViewToggle = new ToggleButton();
	private final Button fitZoomBtn = new Button();
	private final Slider zoomSlider = new Slider(0.6, 2.5, 1.0);
	private final Label zoomLabel = new Label("100%");
	private final MenuButton optionsMenuBtn = new MenuButton();

	private final CheckMenuItem optReadyOverlay = new CheckMenuItem("Ready Wait Overlay");
	private final CheckMenuItem optBlockedOverlay = new CheckMenuItem("Blocked Wait Overlay");
	private final CheckMenuItem optDeadlines = new CheckMenuItem("Deadline Markers");
	private final CheckMenuItem optTickCursor = new CheckMenuItem("Active Tick Cursor");
	private final CheckMenuItem optGridLines = new CheckMenuItem("Grid Lines");
	private final CheckMenuItem optBlockLabels = new CheckMenuItem("Block Labels");
	private final CheckMenuItem optHandoffs = new CheckMenuItem("Lock-Handoff Arrows");
	private final CheckMenuItem optPreemptions = new CheckMenuItem("Preemption Markers");
	private final RadioMenuItem optCompactRows = new RadioMenuItem("Compact Rows");
	private final RadioMenuItem optNormalRows = new RadioMenuItem("Normal Rows");
	private final RadioMenuItem optSpaciousRows = new RadioMenuItem("Spacious Rows");

	private final Pane canvasHolder = new Pane();
	private final Canvas canvas = new Canvas(600, 260);
	private final ScrollBar hScroll = new ScrollBar();
	private final ScrollBar vScroll = new ScrollBar();
	private final Tooltip hoverTooltip = I18n.configureTooltip(new Tooltip());

	private List<SimulatedProcess> processModels = new ArrayList<>();
	private List<String> processNames = new ArrayList<>();
	private Map<Integer, Integer> idToRow = new HashMap<>();
	private Map<Integer, ProcessStatistics> statsByProcessId = new HashMap<>();
	private int[] timeline = new int[0];
	private List<int[]> multiCoreRows = new ArrayList<>();
	private List<State> stateTimeline = new ArrayList<>();
	private int configuredCores = 1;
	private int totalDuration = 0;
	private int currentTick = 0;
	private boolean darkMode = false;
	private boolean updatingScrollBars = false;
	private boolean syncingSettings = false;
	private UiSettings uiSettings = new UiSettings();
	private Runnable onSettingsChanged;
	private IntConsumer onTickClicked;
	private Consumer<String> onProcessSelected;
	private Consumer<String> onStatusMessage;
	private String highlightedProcessName = null;
	private HBox headerBar;

	// Perfetto-style drag-to-measure selection window [selectionStartTick..selectionEndTick)
	private double dragPressX = -1;
	private int dragAnchorTick = -1;
	private boolean isDraggingSelection = false;
	private boolean suppressNextClick = false;
	private int selectionStartTick = -1;
	private int selectionEndTick = -1;

	private double leftMargin = 100;
	private double rowHeight = 28;
	private double tickWidth = 26;
	private static final double TOP_MARGIN = 12;
	private static final double BOTTOM_MARGIN = 24;
	private double lastContentTop = 12;
	private double lastPlotBottom = 220;

	/**
	 * Creates the Gantt timeline pane with mode/overlay controls, zoom slider,
	 * virtualized scrollbars, click-to-seek, and hover inspection tooltips.
	 */
	public RunningGraphPane() {
		getStyleClass().add("card-pane");
		statusBanner.setStyle("-fx-font-weight: bold;");

		coreViewToggle.setFocusTraversable(false);
		I18n.bind(coreViewToggle.textProperty(),
				() -> coreViewToggle.isSelected() ? Language.getProcessLanes() : Language.getCoreLanes());
		coreViewToggle.selectedProperty().addListener((obs, o, n) -> {
			coreViewToggle.setText(n ? Language.getProcessLanes() : Language.getCoreLanes());
			redraw();
		});

		Region spacer = new Region();
		HBox.setHgrow(spacer, Priority.ALWAYS);

		fitZoomBtn.setGraphic(FxIcons.vector("fit", 14));
		fitZoomBtn.setFocusTraversable(false);
		fitZoomBtn.setTooltip(I18n.tooltip("Fit timeline to viewport width"));
		fitZoomBtn.setOnAction(e -> fitZoomToViewport());

		zoomSlider.setPrefWidth(100);
		zoomSlider.valueProperty().addListener((obs, o, n) -> {
			zoomLabel.setText(Math.round(n.doubleValue() * 100) + "%");
			if (!syncingSettings) {
				uiSettings.setGanttZoom(n.doubleValue());
				notifySettingsChanged();
			}
			redraw();
		});

		optReadyOverlay.setSelected(true);
		optBlockedOverlay.setSelected(true);
		optDeadlines.setSelected(true);
		optTickCursor.setSelected(true);
		optGridLines.setSelected(true);
		optBlockLabels.setSelected(true);
		optHandoffs.setSelected(true);
		optPreemptions.setSelected(true);
		ToggleGroup densityGroup = new ToggleGroup();
		optCompactRows.setToggleGroup(densityGroup);
		optNormalRows.setToggleGroup(densityGroup);
		optSpaciousRows.setToggleGroup(densityGroup);
		optNormalRows.setSelected(true);

		Runnable syncOptsToSettings = () -> {
			if (syncingSettings) {
				return;
			}
			uiSettings.setGanttShowReadyOverlay(optReadyOverlay.isSelected());
			uiSettings.setGanttShowBlockedOverlay(optBlockedOverlay.isSelected());
			uiSettings.setGanttShowDeadlines(optDeadlines.isSelected());
			uiSettings.setGanttShowTickCursor(optTickCursor.isSelected());
			uiSettings.setGanttShowGridLines(optGridLines.isSelected());
			uiSettings.setGanttShowBlockLabels(optBlockLabels.isSelected());
			uiSettings.setGanttShowHandoffs(optHandoffs.isSelected());
			uiSettings.setGanttShowPreemptions(optPreemptions.isSelected());
			if (optCompactRows.isSelected()) {
				uiSettings.setGanttRowDensity(RowDensity.COMPACT);
			} else if (optSpaciousRows.isSelected()) {
				uiSettings.setGanttRowDensity(RowDensity.SPACIOUS);
			} else {
				uiSettings.setGanttRowDensity(RowDensity.NORMAL);
			}
			notifySettingsChanged();
			redraw();
		};
		optReadyOverlay.setOnAction(e -> syncOptsToSettings.run());
		optBlockedOverlay.setOnAction(e -> syncOptsToSettings.run());
		optDeadlines.setOnAction(e -> syncOptsToSettings.run());
		optTickCursor.setOnAction(e -> syncOptsToSettings.run());
		optGridLines.setOnAction(e -> syncOptsToSettings.run());
		optBlockLabels.setOnAction(e -> syncOptsToSettings.run());
		optHandoffs.setOnAction(e -> syncOptsToSettings.run());
		optPreemptions.setOnAction(e -> syncOptsToSettings.run());
		optCompactRows.setOnAction(e -> syncOptsToSettings.run());
		optNormalRows.setOnAction(e -> syncOptsToSettings.run());
		optSpaciousRows.setOnAction(e -> syncOptsToSettings.run());

		MenuItem mniExportPng = new MenuItem("Export Timeline as PNG...");
		mniExportPng.setOnAction(e -> exportTimelinePng());
		MenuItem mniCopyImg = new MenuItem("Copy Timeline to Clipboard");
		mniCopyImg.setOnAction(e -> copyTimelineToClipboard());

		optionsMenuBtn.setGraphic(FxIcons.vector("gear", 14));
		optionsMenuBtn.setFocusTraversable(false);
		optionsMenuBtn.setTooltip(I18n.tooltip("Gantt visualization options"));
		optionsMenuBtn.getItems().addAll(
				optReadyOverlay, optBlockedOverlay, optDeadlines,
				optHandoffs, optPreemptions,
				optTickCursor, optGridLines, optBlockLabels,
				new SeparatorMenuItem(),
				optCompactRows, optNormalRows, optSpaciousRows,
				new SeparatorMenuItem(),
				mniExportPng, mniCopyImg);

		Label zoomTitle = new Label();
		I18n.bind(zoomTitle.textProperty(), Language::getZoom);
		HBox header = new HBox(8, statusBanner, spacer, coreViewToggle, zoomTitle, zoomSlider, zoomLabel, fitZoomBtn, optionsMenuBtn);
		header.setAlignment(Pos.CENTER_LEFT);
		header.setPadding(new Insets(0, 0, 6, 0));
		this.headerBar = header;
		setTop(header);

		hScroll.setOrientation(Orientation.HORIZONTAL);
		vScroll.setOrientation(Orientation.VERTICAL);
		hScroll.valueProperty().addListener((obs, o, n) -> {
			if (!updatingScrollBars) {
				redraw();
			}
		});
		vScroll.valueProperty().addListener((obs, o, n) -> {
			if (!updatingScrollBars) {
				redraw();
			}
		});

		canvasHolder.setMinSize(0, 0);
		canvasHolder.getChildren().add(canvas);
		canvasHolder.widthProperty().addListener((obs, o, n) -> redraw());
		canvasHolder.heightProperty().addListener((obs, o, n) -> redraw());

		canvasHolder.setOnScroll(e -> {
			double dx = e.getDeltaX();
			double dy = e.getDeltaY();
			if (e.isShiftDown() || Math.abs(dx) > Math.abs(dy)) {
				double delta = Math.abs(dx) > 0 ? -dx : -dy;
				adjustScroll(hScroll, delta);
			} else if (vScroll.isVisible()) {
				adjustScroll(vScroll, -dy);
			} else {
				adjustScroll(hScroll, -dy);
			}
			e.consume();
		});

		BorderPane chartArea = new BorderPane();
		chartArea.setCenter(canvasHolder);
		chartArea.setBottom(hScroll);
		chartArea.setRight(vScroll);
		setCenter(chartArea);

		hoverTooltip.setAutoHide(false);
		hoverTooltip.setConsumeAutoHidingEvents(false);
		canvas.setOnMouseMoved(e -> updateHoverTooltip(e.getX(), e.getY(), e.getScreenX(), e.getScreenY()));
		canvas.setOnMouseExited(e -> hoverTooltip.hide());
		canvas.setOnMousePressed(e -> {
			if (e.isPrimaryButtonDown() && e.getX() >= leftMargin && e.getY() >= TOP_MARGIN
					&& e.getY() <= lastPlotBottom && maxExecutedTicks() > 0) {
				dragPressX = e.getX();
				dragAnchorTick = pixelXToTick(e.getX());
				isDraggingSelection = false;
			} else {
				dragPressX = -1;
				isDraggingSelection = false;
			}
		});
		canvas.setOnMouseDragged(e -> {
			if (dragPressX >= 0 && Math.abs(e.getX() - dragPressX) >= 5.0) {
				isDraggingSelection = true;
				hoverTooltip.hide();
				int curTick = pixelXToTick(e.getX());
				int maxT = Math.max(1, maxExecutedTicks());
				selectionStartTick = Math.max(0, Math.min(maxT - 1, Math.min(dragAnchorTick, curTick)));
				selectionEndTick = Math.max(selectionStartTick + 1, Math.min(maxT, Math.max(dragAnchorTick, curTick) + 1));
				redraw();
			}
		});
		canvas.setOnMouseReleased(e -> {
			if (isDraggingSelection) {
				suppressNextClick = true;
				isDraggingSelection = false;
				dragPressX = -1;
				redraw();
			} else {
				dragPressX = -1;
			}
		});
		canvas.setOnMouseClicked(e -> {
			if (suppressNextClick) {
				suppressNextClick = false;
				return;
			}
			if (e.getClickCount() >= 2 && hasSelection()) {
				clearSelection();
				return;
			}
			handleCanvasClick(e.getX(), e.getY());
		});
	}

	private int maxExecutedTicks() {
		return (configuredCores > 1 && !multiCoreRows.isEmpty())
				? multiCoreRows.size()
				: timeline.length;
	}

	private int pixelXToTick(double mx) {
		double scrollX = hScroll.isVisible() ? hScroll.getValue() : 0;
		return (int) Math.floor((mx - leftMargin + scrollX) / tickWidth);
	}

	/**
	 * Returns whether a Perfetto-style drag measurement window is currently active.
	 *
	 * @return {@code true} if a tick window is selected
	 */
	public boolean hasSelection() {
		return selectionStartTick >= 0 && selectionEndTick > selectionStartTick;
	}

	/**
	 * Clears the active drag-to-measure tick selection band.
	 */
	public void clearSelection() {
		if (hasSelection()) {
			selectionStartTick = -1;
			selectionEndTick = -1;
			redraw();
		}
	}

	/**
	 * Registers a callback for reporting export/clipboard status messages to the main status bar.
	 *
	 * @param listener status message callback
	 */
	public void setOnStatusMessage(Consumer<String> listener) {
		this.onStatusMessage = listener;
	}

	private void exportTimelinePng() {
		try {
			File saved = FxSnapshot.exportPngWithDialog(
					this,
					getScene() != null ? getScene().getWindow() : null,
					"Export Execution Timeline as PNG",
					"rainbow-execution-timeline");
			if (saved != null && onStatusMessage != null) {
				onStatusMessage.accept("Exported PNG: " + saved.getName());
			}
		} catch (IOException ex) {
			if (onStatusMessage != null) {
				onStatusMessage.accept("PNG export failed: " + ex.getMessage());
			}
		}
	}

	private void copyTimelineToClipboard() {
		if (FxSnapshot.copyToClipboard(this) && onStatusMessage != null) {
			onStatusMessage.accept("Copied Execution timeline image to clipboard");
		}
	}

	private void handleCanvasClick(double mx, double my) {
		if (mx < leftMargin && my >= lastContentTop && my <= lastPlotBottom) {
			if (onProcessSelected != null && !coreViewToggle.isSelected() && !processNames.isEmpty()) {
				double scrollY = vScroll.isVisible() ? vScroll.getValue() : 0;
				int rows = processNames.size();
				int visualRow = (int) Math.floor((my - lastContentTop + scrollY) / rowHeight);
				int procIdx = rows - 1 - visualRow;
				if (procIdx >= 0 && procIdx < processNames.size()) {
					onProcessSelected.accept(processNames.get(procIdx));
				}
			}
			return;
		}
		if (onTickClicked == null || totalDuration <= 0 || mx < leftMargin || my < TOP_MARGIN || my > lastPlotBottom) {
			return;
		}
		double scrollX = hScroll.isVisible() ? hScroll.getValue() : 0;
		int clickedTick = (int) Math.floor((mx - leftMargin + scrollX) / tickWidth) + 1;
		int clamped = Math.max(0, Math.min(totalDuration, clickedTick));
		onTickClicked.accept(clamped);
	}

	private static void adjustScroll(ScrollBar bar, double delta) {
		if (!bar.isVisible() || bar.getMax() <= bar.getMin()) {
			return;
		}
		double next = Math.max(bar.getMin(), Math.min(bar.getMax(), bar.getValue() + delta));
		bar.setValue(next);
	}

	/**
	 * Registers a callback invoked with the target tick index when the user clicks on the Gantt timeline.
	 *
	 * @param listener tick seek handler (receives tick in {@code 0..totalDuration})
	 */
	public void setOnTickClicked(IntConsumer listener) {
		this.onTickClicked = listener;
	}

	/**
	 * Registers a callback invoked when the user clicks a process lane label on the left axis.
	 *
	 * @param listener process selection handler
	 */
	public void setOnProcessSelected(Consumer<String> listener) {
		this.onProcessSelected = listener;
	}

	/**
	 * Highlights the named process across Gantt bars and axis labels, dimming unrelated processes.
	 * Pass {@code null} to clear highlighting.
	 *
	 * @param processName process name to highlight, or {@code null}
	 */
	public void setHighlightedProcess(String processName) {
		this.highlightedProcessName = (processName != null && !processName.isBlank()) ? processName : null;
		redraw();
	}

	/**
	 * Toggles compact headerless presentation suitable for embedded side-by-side comparisons.
	 *
	 * @param compact {@code true} to hide the top controls bar
	 */
	public void setCompactMode(boolean compact) {
		if (headerBar != null) {
			headerBar.setVisible(!compact);
			headerBar.setManaged(!compact);
		}
		redraw();
	}

	/**
	 * Binds persistent {@link UiSettings} and a change listener to this Gantt pane.
	 *
	 * @param settings persistent settings object
	 * @param onChange callback invoked whenever the user changes a visualization option
	 */
	public void bindSettings(UiSettings settings, Runnable onChange) {
		this.uiSettings = (settings != null) ? settings : new UiSettings();
		this.onSettingsChanged = onChange;
		syncingSettings = true;
		try {
			optReadyOverlay.setSelected(uiSettings.isGanttShowReadyOverlay());
			optBlockedOverlay.setSelected(uiSettings.isGanttShowBlockedOverlay());
			optDeadlines.setSelected(uiSettings.isGanttShowDeadlines());
			optTickCursor.setSelected(uiSettings.isGanttShowTickCursor());
			optGridLines.setSelected(uiSettings.isGanttShowGridLines());
			optBlockLabels.setSelected(uiSettings.isGanttShowBlockLabels());
			optHandoffs.setSelected(uiSettings.isGanttShowHandoffs());
			optPreemptions.setSelected(uiSettings.isGanttShowPreemptions());
			switch (uiSettings.getGanttRowDensity()) {
			case COMPACT -> optCompactRows.setSelected(true);
			case SPACIOUS -> optSpaciousRows.setSelected(true);
			default -> optNormalRows.setSelected(true);
			}
			zoomSlider.setValue(uiSettings.getGanttZoom());
			zoomLabel.setText(Math.round(zoomSlider.getValue() * 100) + "%");
		} finally {
			syncingSettings = false;
		}
		redraw();
	}

	private void notifySettingsChanged() {
		if (onSettingsChanged != null) {
			onSettingsChanged.run();
		}
	}

	private void fitZoomToViewport() {
		int maxTicks = Math.max(12, Math.max(totalDuration,
				(configuredCores > 1 && !multiCoreRows.isEmpty()) ? multiCoreRows.size() : timeline.length) + 1);
		double availW = Math.max(80.0, (canvasHolder.getWidth() > 1 ? canvasHolder.getWidth() : 600.0) - leftMargin - 24.0);
		double desiredTickW = availW / maxTicks;
		double targetZoom = Math.max(0.6, Math.min(2.5, desiredTickW / 26.0));
		zoomSlider.setValue(targetZoom);
	}

	/**
	 * Supplies live {@link Statistics} so hovering over Gantt process labels or bars displays
	 * per-process metrics (response, wait, slowdown, preemptions, deadline margin).
	 *
	 * @param stats latest computed simulation statistics, or {@code null} to clear
	 */
	public void updateStatistics(Statistics stats) {
		statsByProcessId.clear();
		if (stats != null) {
			for (ProcessStatistics ps : stats.getProcessesStatistics()) {
				if (ps != null && ps.getProcess() != null) {
					statsByProcessId.put(ps.getProcess().getId(), ps);
				}
			}
		}
	}

	/**
	 * Sets total precomputed simulation duration so deadlines and click-to-seek cover the full range.
	 *
	 * @param totalDuration total simulation ticks
	 */
	public void setTotalDuration(int totalDuration) {
		this.totalDuration = Math.max(0, totalDuration);
		redraw();
	}

	/**
	 * Updates the active tick cursor drawn on the timeline.
	 *
	 * @param currentTick current simulation tick
	 */
	public void setCurrentTick(int currentTick) {
		this.currentTick = Math.max(0, currentTick);
		redraw();
	}

	/**
	 * Forces an immediate redraw of the Gantt canvas (for example after changing palette settings).
	 */
	public void refreshView() {
		redraw();
	}

	/**
	 * Switches canvas styling between light and dark theme palettes.
	 *
	 * @param darkMode {@code true} for dark mode, {@code false} for light mode
	 */
	public void setDarkMode(boolean darkMode) {
		this.darkMode = darkMode;
		redraw();
	}

	/**
	 * Updates the banner label and inline CSS style displayed above the Gantt chart.
	 *
	 * @param text  status message, or {@code null} to clear
	 * @param style optional inline CSS string, or {@code null} for default bold style
	 */
	public void setStatusText(String text, String style) {
		statusBanner.setText(text == null ? "" : text);
		statusBanner.setStyle(style == null ? "-fx-font-weight: bold;" : style);
	}

	/**
	 * Initializes row labels and color mapping for the configured processes.
	 *
	 * @param processes configured simulation processes
	 */
	public void initialize(List<SimulatedProcess> processes) {
		processModels = new ArrayList<>();
		processNames = new ArrayList<>();
		idToRow = new HashMap<>();
		if (processes != null) {
			for (int i = 0; i < processes.size(); i++) {
				SimulatedProcess p = processes.get(i);
				processModels.add(p);
				processNames.add(p.getName());
				idToRow.put(p.getId(), i);
			}
		}
		timeline = new int[0];
		multiCoreRows = new ArrayList<>();
		stateTimeline = new ArrayList<>();
		configuredCores = 1;
		currentTick = 0;
		selectionStartTick = -1;
		selectionEndTick = -1;
		updatingScrollBars = true;
		hScroll.setValue(0);
		vScroll.setValue(0);
		updatingScrollBars = false;
		redraw();
	}

	/**
	 * Redraws the Gantt chart from the tick-by-tick list of executed processes.
	 *
	 * @param executed ordered execution timeline (entries may be {@code null} for idle CPU ticks)
	 */
	public void updateTimeline(List<SimulatedProcess> executed) {
		if (executed == null) {
			timeline = new int[0];
		} else {
			int[] next = new int[executed.size()];
			int idx = 0;
			for (SimulatedProcess p : executed) {
				if (p == null) {
					next[idx++] = -1;
				} else {
					Integer row = idToRow.get(p.getId());
					next[idx++] = (row != null) ? row : -1;
				}
			}
			timeline = next;
		}
		currentTick = timeline.length;
		if (configuredCores <= 1) {
			multiCoreRows.clear();
		}
		redraw();
		if (hScroll.isVisible() && currentTick >= totalDuration) {
			hScroll.setValue(hScroll.getMax());
		}
	}

	/**
	 * Redraws the Gantt chart from multi-core SMP execution traces where multiple
	 * processes run simultaneously on distinct CPU cores.
	 *
	 * @param perTickRunning tick-ordered list of active processes per core
	 */
	public void updateMultiCoreTimeline(List<List<SimulatedProcess>> perTickRunning) {
		if (perTickRunning == null || perTickRunning.isEmpty()) {
			multiCoreRows = new ArrayList<>();
			configuredCores = 1;
			return;
		}
		int maxCores = 1;
		List<int[]> rowsPerTick = new ArrayList<>(perTickRunning.size());
		for (List<SimulatedProcess> slot : perTickRunning) {
			if (slot == null || slot.isEmpty()) {
				rowsPerTick.add(new int[0]);
				continue;
			}
			maxCores = Math.max(maxCores, slot.size());
			int[] rowIdx = new int[slot.size()];
			for (int c = 0; c < slot.size(); c++) {
				SimulatedProcess p = slot.get(c);
				Integer row = (p != null) ? idToRow.get(p.getId()) : null;
				rowIdx[c] = (row != null) ? row : -1;
			}
			rowsPerTick.add(rowIdx);
		}
		this.configuredCores = maxCores;
		this.multiCoreRows = rowsPerTick;
		this.currentTick = multiCoreRows.size();
		redraw();
	}

	/**
	 * Updates tick-level state history used for ready and blocked resource-wait overlays.
	 *
	 * @param states tick-ordered list of discrete scheduler states
	 */
	public void updateStateTimeline(List<State> states) {
		this.stateTimeline = (states == null)
				? new ArrayList<State>()
				: new ArrayList<State>(states);
		redraw();
	}

	private boolean isCoreLanesMode() {
		return coreViewToggle.isSelected();
	}

	private void redraw() {
		double zoom = zoomSlider.getValue();
		double baseRow = uiSettings.getGanttRowDensity().rowHeight();
		rowHeight = Math.max(18, baseRow * Math.max(0.85, Math.min(1.35, zoom)));
		tickWidth = Math.max(14, 26 * zoom);

		boolean coreMode = isCoreLanesMode();
		int coreCount = Math.max(1, configuredCores);
		List<String> yLabels = new ArrayList<>();
		if (coreMode) {
			for (int c = 0; c < coreCount; c++) {
				yLabels.add("Core " + c);
			}
		} else {
			yLabels.addAll(processNames);
		}

		double maxLabelWidth = 64;
		Font labelFont = Font.font("SansSerif", FontWeight.SEMI_BOLD, 12);
		for (String name : yLabels) {
			Text probe = new Text(truncate(name, 18));
			probe.setFont(labelFont);
			maxLabelWidth = Math.max(maxLabelWidth, probe.getLayoutBounds().getWidth() + 24);
		}
		leftMargin = maxLabelWidth;

		double viewW = canvasHolder.getWidth() > 1 ? canvasHolder.getWidth() : 600;
		double viewH = canvasHolder.getHeight() > 1 ? canvasHolder.getHeight() : 260;
		double canvasW = Math.min(MAX_CANVAS_DIM, Math.max(1, Math.floor(viewW)));
		double canvasH = Math.min(MAX_CANVAS_DIM, Math.max(1, Math.floor(viewH)));
		if (canvas.getWidth() != canvasW) {
			canvas.setWidth(canvasW);
		}
		if (canvas.getHeight() != canvasH) {
			canvas.setHeight(canvasH);
		}

		int rows = Math.max(1, yLabels.size());
		int executedTicks = (configuredCores > 1 && !multiCoreRows.isEmpty())
				? multiCoreRows.size()
				: timeline.length;
		int maxTicksVisible = Math.max(totalDuration, executedTicks);
		int ticks = Math.max(12, maxTicksVisible + 2);
		double plotW = Math.max(40, canvasW - leftMargin);
		double plotH = Math.max(40, canvasH - TOP_MARGIN - BOTTOM_MARGIN);
		double contentW = ticks * tickWidth + 32;
		double contentH = rows * rowHeight;

		updateScrollBarRanges(plotW, contentW, plotH, contentH);
		double scrollX = hScroll.isVisible() ? hScroll.getValue() : 0;
		double scrollY = vScroll.isVisible() ? vScroll.getValue() : 0;

		GraphicsContext gc = canvas.getGraphicsContext2D();
		Color bg = darkMode ? Color.web("#1e1e1e") : Color.web("#ffffff");
		Color rowAlt = darkMode ? Color.web("#252526") : Color.web("#f8fafc");
		Color gridColor = darkMode ? Color.web("#333335") : Color.web("#e2e8f0");
		Color axisColor = darkMode ? Color.web("#98989d") : Color.web("#475569");
		Color textColor = darkMode ? Color.web("#e5e5e7") : Color.web("#0f172a");

		gc.setFill(bg);
		gc.fillRect(0, 0, canvasW, canvasH);

		if (processNames.isEmpty()) {
			updateScrollBarRanges(canvasW, 0, canvasH, 0);
			String msg = Language.getNoContentConfigured();
			Font emptyFont = Font.font("SansSerif", 13);
			gc.setFont(emptyFont);
			gc.setFill(axisColor);
			Text probe = new Text(msg);
			probe.setFont(emptyFont);
			double tw = probe.getLayoutBounds().getWidth();
			gc.fillText(msg, Math.max(16, (canvasW - tw) / 2.0), Math.max(24, canvasH / 2.0));
			return;
		}

		// Pin the X-axis cleanly near the bottom of the viewport and anchor lanes right above it
		// so there is never an empty gap beneath the X-axis when there are few processes.
		double plotBottom = TOP_MARGIN + plotH;
		double contentTop = (contentH < plotH) ? (plotBottom - contentH) : TOP_MARGIN;
		lastContentTop = contentTop;
		lastPlotBottom = plotBottom;
		double plotRight = Math.min(canvasW, leftMargin + plotW);

		int firstTick = Math.max(0, (int) Math.floor(scrollX / tickWidth) - 1);
		int lastTick = Math.min(ticks, (int) Math.ceil((scrollX + plotW) / tickWidth) + 1);
		int labelStep = tickWidth < 22 ? 5 : (tickWidth < 30 ? 2 : 1);

		gc.save();
		gc.beginPath();
		gc.rect(leftMargin, TOP_MARGIN, Math.max(0, plotRight - leftMargin), plotH);
		gc.clip();

		for (int r = 0; r < rows; r++) {
			double y = contentTop + (rows - 1 - r) * rowHeight - scrollY;
			if (y + rowHeight < TOP_MARGIN || y > plotBottom) {
				continue;
			}
			if ((r & 1) != 0) {
				gc.setFill(rowAlt);
				gc.fillRect(leftMargin, y, plotRight - leftMargin, rowHeight);
			}
			if (optGridLines.isSelected()) {
				gc.setStroke(gridColor);
				gc.setLineWidth(1);
				gc.strokeLine(leftMargin, y, plotRight, y);
			}
		}

		if (optGridLines.isSelected()) {
			for (int t = firstTick; t <= lastTick; t++) {
				double x = leftMargin + t * tickWidth - scrollX;
				gc.setStroke(gridColor);
				gc.setLineWidth(t % 5 == 0 ? 1.2 : 0.7);
				gc.strokeLine(x, TOP_MARGIN, x, plotBottom);
			}
		}

		if (coreMode) {
			drawCoreLanes(gc, rows, coreCount, firstTick, lastTick, scrollX, scrollY, contentTop, plotBottom);
		} else {
			if (optReadyOverlay.isSelected() || optBlockedOverlay.isSelected()) {
				drawWaitOverlays(gc, rows, firstTick, Math.min(lastTick, stateTimeline.size()),
						scrollX, scrollY, contentTop, plotBottom);
			}
			drawProcessLanes(gc, rows, firstTick, lastTick, scrollX, scrollY, contentTop, plotBottom);
			if (optPreemptions.isSelected()) {
				drawPreemptionMarkers(gc, rows, firstTick, lastTick, scrollX, scrollY, contentTop, plotBottom);
			}
			if (optHandoffs.isSelected()) {
				drawLockHandoffArrows(gc, rows, firstTick, lastTick, scrollX, scrollY, contentTop, plotBottom);
			}
			if (optDeadlines.isSelected()) {
				drawDeadlineMarkers(gc, rows, firstTick, lastTick, scrollX, scrollY, contentTop, plotBottom);
			}
		}

		// Perfetto-style drag-to-measure selection window
		if (hasSelection()) {
			drawSelectionWindow(gc, scrollX, plotRight, plotBottom);
		}

		// Current simulation tick cursor
		if (optTickCursor.isSelected() && currentTick > 0) {
			double cursorX = leftMargin + currentTick * tickWidth - scrollX;
			if (cursorX >= leftMargin && cursorX <= plotRight) {
				gc.setStroke(darkMode ? Color.web("#38bdf8") : Color.web("#2563eb"));
				gc.setLineWidth(1.6);
				gc.strokeLine(cursorX, TOP_MARGIN, cursorX, plotBottom);
			}
		}
		gc.restore();

		// Draw tick axis labels close to the bottom of the view
		gc.save();
		gc.beginPath();
		gc.rect(leftMargin - 8, plotBottom, Math.max(0, canvasW - leftMargin + 8), BOTTOM_MARGIN);
		gc.clip();
		gc.setFont(Font.font("SansSerif", 11));
		gc.setFill(axisColor);
		for (int t = firstTick; t <= lastTick; t++) {
			if (t % labelStep == 0) {
				double x = leftMargin + t * tickWidth - scrollX;
				String ts = String.valueOf(t);
				gc.fillText(ts, x - ts.length() * 3.0, plotBottom + 15);
			}
		}
		gc.restore();

		// Draw pinned left axis labels
		gc.save();
		gc.beginPath();
		gc.rect(0, TOP_MARGIN, leftMargin, plotH);
		gc.clip();
		gc.setFill(textColor);
		gc.setFont(labelFont);
		for (int r = 0; r < rows; r++) {
			double y = contentTop + (rows - 1 - r) * rowHeight - scrollY;
			if (y + rowHeight < TOP_MARGIN || y > plotBottom) {
				continue;
			}
			if (r < yLabels.size()) {
				String lbl = yLabels.get(r);
				boolean isHl = highlightedProcessName != null && !coreMode && highlightedProcessName.equals(lbl);
				gc.setFill(isHl ? (darkMode ? Color.web("#38bdf8") : Color.web("#2563eb")) : textColor);
				gc.setFont(isHl ? Font.font("SansSerif", FontWeight.BOLD, 12) : labelFont);
				gc.fillText(truncate(lbl, 18), 10, y + rowHeight * 0.63);
			}
		}
		gc.restore();

		// Axes
		gc.setStroke(axisColor);
		gc.setLineWidth(1.6);
		gc.strokeLine(leftMargin, TOP_MARGIN, leftMargin, plotBottom);
		gc.strokeLine(leftMargin, plotBottom, plotRight, plotBottom);
	}

	private void drawProcessLanes(GraphicsContext gc, int rows, int firstTick, int lastTick,
			double scrollX, double scrollY, double contentTop, double plotBottom) {
		if (configuredCores > 1 && !multiCoreRows.isEmpty()) {
			for (int r = 0; r < processNames.size(); r++) {
				int i = 0;
				while (i < multiCoreRows.size()) {
					int core = coreForRowAtTick(r, i);
					if (core < 0) {
						i++;
						continue;
					}
					int start = i;
					while (i < multiCoreRows.size() && coreForRowAtTick(r, i) == core) {
						i++;
					}
					int end = i;
					Color color = adjustHighlightColor(
							ProcessColorPalette.colorForIndex(r, processNames.size()),
							processNames.get(r));
					drawExecutionBlock(gc, r, rows, start, end, firstTick, lastTick,
							scrollX, scrollY, contentTop, plotBottom, color, "C" + core);
				}
			}
		} else {
			int i = 0;
			while (i < timeline.length) {
				int row = timeline[i];
				if (row < 0 || row >= processNames.size()) {
					i++;
					continue;
				}
				int start = i;
				while (i < timeline.length && timeline[i] == row) {
					i++;
				}
				int end = i;
				Color color = adjustHighlightColor(
						ProcessColorPalette.colorForIndex(row, processNames.size()),
						processNames.get(row));
				drawExecutionBlock(gc, row, rows, start, end, firstTick, lastTick,
						scrollX, scrollY, contentTop, plotBottom, color, null);
			}
		}
	}

	private void drawCoreLanes(GraphicsContext gc, int rows, int coreCount, int firstTick, int lastTick,
			double scrollX, double scrollY, double contentTop, double plotBottom) {
		int traceLen = (configuredCores > 1 && !multiCoreRows.isEmpty())
				? multiCoreRows.size()
				: timeline.length;
		for (int c = 0; c < coreCount; c++) {
			int rowIdx = coreCount - 1 - c;
			int i = 0;
			while (i < traceLen) {
				int proc = procForCoreAtTick(c, i);
				if (proc < 0 || proc >= processNames.size()) {
					i++;
					continue;
				}
				int start = i;
				while (i < traceLen && procForCoreAtTick(c, i) == proc) {
					i++;
				}
				int end = i;
				Color color = adjustHighlightColor(
						ProcessColorPalette.colorForIndex(proc, processNames.size()),
						processNames.get(proc));
				drawExecutionBlock(gc, rowIdx, rows, start, end, firstTick, lastTick,
						scrollX, scrollY, contentTop, plotBottom, color, processNames.get(proc));
			}
		}
	}

	private void drawWaitOverlays(GraphicsContext gc, int rows, int firstTick, int maxStateTick,
			double scrollX, double scrollY, double contentTop, double plotBottom) {
		if (stateTimeline.isEmpty() || firstTick >= maxStateTick) {
			return;
		}
		Color readyBand = darkMode ? Color.rgb(175, 175, 180, 0.20) : Color.rgb(148, 163, 184, 0.28);
		Color blockedBand = darkMode ? Color.rgb(245, 158, 11, 0.32) : Color.rgb(245, 158, 11, 0.30);

		for (int t = Math.max(0, firstTick); t < maxStateTick; t++) {
			State st = stateTimeline.get(t);
			if (st == null) {
				continue;
			}
			double x = leftMargin + t * tickWidth - scrollX + 1;
			double w = Math.max(2, tickWidth - 2);
			Set<Integer> readyIds = collectIds(st.getReady());
			Set<Integer> blockedIds = collectBlockedIds(st);

			for (int r = 0; r < processModels.size(); r++) {
				int pid = processModels.get(r).getId();
				boolean isBlocked = optBlockedOverlay.isSelected() && blockedIds.contains(pid);
				boolean isReady = optReadyOverlay.isSelected() && !blockedIds.contains(pid) && readyIds.contains(pid);
				if (!isBlocked && !isReady) {
					continue;
				}
				double y = contentTop + (rows - 1 - r) * rowHeight - scrollY + rowHeight * 0.28;
				double h = Math.max(4, rowHeight * 0.44);
				if (y + h < TOP_MARGIN || y > plotBottom) {
					continue;
				}
				gc.setFill(isBlocked ? blockedBand : readyBand);
				gc.fillRect(x, y, w, h);
			}
		}
	}

	private void drawPreemptionMarkers(GraphicsContext gc, int rows, int firstTick, int lastTick,
			double scrollX, double scrollY, double contentTop, double plotBottom) {
		if (stateTimeline.size() < 2) {
			return;
		}
		int maxT = Math.min(lastTick, Math.min(maxExecutedTicks(), stateTimeline.size()) - 1);
		int minT = Math.max(1, firstTick);
		Color markerColor = darkMode ? Color.web("#fbbf24") : Color.web("#d97706");

		for (int t = minT; t <= maxT; t++) {
			State curr = stateTimeline.get(t);
			if (curr == null) {
				continue;
			}
			Set<Integer> readyNow = collectIds(curr.getReady());
			if (readyNow.isEmpty()) {
				continue;
			}
			double x = leftMargin + t * tickWidth - scrollX;
			for (int r = 0; r < processModels.size(); r++) {
				if (!wasRowRunningAtTick(r, t - 1) || wasRowRunningAtTick(r, t)) {
					continue;
				}
				if (!readyNow.contains(processModels.get(r).getId())) {
					continue;
				}
				double y = contentTop + (rows - 1 - r) * rowHeight - scrollY + 2;
				if (y + 8 < TOP_MARGIN || y > plotBottom) {
					continue;
				}
				gc.setFill(markerColor);
				double[] xs = { x - 3.5, x + 3.5, x };
				double[] ys = { y, y, y + 6.0 };
				gc.fillPolygon(xs, ys, 3);
			}
		}
	}

	private boolean wasRowRunningAtTick(int row, int tick) {
		if (tick < 0) {
			return false;
		}
		if (configuredCores > 1 && !multiCoreRows.isEmpty()) {
			return coreForRowAtTick(row, tick) >= 0;
		}
		return tick < timeline.length && timeline[tick] == row;
	}

	private void drawLockHandoffArrows(GraphicsContext gc, int rows, int firstTick, int lastTick,
			double scrollX, double scrollY, double contentTop, double plotBottom) {
		if (stateTimeline.size() < 2) {
			return;
		}
		int maxT = Math.min(lastTick, stateTimeline.size() - 1);
		int minT = Math.max(1, firstTick);
		int drawn = 0;
		final int maxArrowsPerFrame = 80;

		for (int t = minT; t <= maxT && drawn < maxArrowsPerFrame; t++) {
			State prev = stateTimeline.get(t - 1);
			State curr = stateTimeline.get(t);
			if (prev == null || curr == null || prev.getBlockedQueues() == null
					|| prev.getAttributedResources() == null || curr.getAttributedResources() == null) {
				continue;
			}
			Map<String, Set<Integer>> prevHolders = mapResourceProcessIds(prev.getAttributedResources());
			Map<String, Set<Integer>> currHolders = mapResourceProcessIds(curr.getAttributedResources());
			Map<String, Set<Integer>> prevBlocked = mapResourceProcessIds(prev.getBlockedQueues());

			double x = leftMargin + t * tickWidth - scrollX;
			for (Map.Entry<String, Set<Integer>> be : prevBlocked.entrySet()) {
				String resName = be.getKey();
				Set<Integer> nowHeld = currHolders.get(resName);
				Set<Integer> wasHeld = prevHolders.get(resName);
				if (nowHeld == null || wasHeld == null) {
					continue;
				}
				for (Integer waiterId : be.getValue()) {
					if (!nowHeld.contains(waiterId)) {
						continue;
					}
					Integer toRow = idToRow.get(waiterId);
					if (toRow == null) {
						continue;
					}
					for (Integer oldHolderId : wasHeld) {
						if (oldHolderId.equals(waiterId) || nowHeld.contains(oldHolderId)) {
							continue;
						}
						Integer fromRow = idToRow.get(oldHolderId);
						if (fromRow == null) {
							continue;
						}
						double y1 = contentTop + (rows - 1 - fromRow) * rowHeight - scrollY + rowHeight * 0.5;
						double y2 = contentTop + (rows - 1 - toRow) * rowHeight - scrollY + rowHeight * 0.5;
						if ((y1 < TOP_MARGIN && y2 < TOP_MARGIN) || (y1 > plotBottom && y2 > plotBottom)) {
							continue;
						}
						boolean relevant = (highlightedProcessName == null)
								|| highlightedProcessName.equals(processNames.get(fromRow))
								|| highlightedProcessName.equals(processNames.get(toRow));
						Color arrowColor = darkMode
								? Color.rgb(45, 212, 191, relevant ? 0.85 : 0.22)
								: Color.rgb(13, 148, 136, relevant ? 0.85 : 0.22);
						double ctrlX = x + Math.min(18.0, Math.max(8.0, tickWidth * 0.55));
						double midY = (y1 + y2) * 0.5;

						gc.save();
						gc.setStroke(arrowColor);
						gc.setLineWidth(1.4);
						gc.beginPath();
						gc.moveTo(x, y1);
						gc.quadraticCurveTo(ctrlX, midY, x, y2);
						gc.stroke();

						double dir = (y2 >= y1) ? 1.0 : -1.0;
						gc.setFill(arrowColor);
						gc.fillPolygon(
								new double[] { x, x - 3.5, x + 3.5 },
								new double[] { y2, y2 - dir * 5.5, y2 - dir * 5.5 },
								3);
						gc.restore();
						drawn++;
						break;
					}
				}
			}
		}
	}

	private static Map<String, Set<Integer>> mapResourceProcessIds(List<ResourceAttribution> list) {
		Map<String, Set<Integer>> map = new HashMap<String, Set<Integer>>();
		if (list != null) {
			for (ResourceAttribution ra : list) {
				if (ra != null && ra.getResource() != null && ra.getProcessList() != null) {
					Set<Integer> ids = map.computeIfAbsent(ra.getResource().getName(), k -> new HashSet<Integer>());
					for (SimulatedProcess p : ra.getProcessList()) {
						if (p != null) {
							ids.add(p.getId());
						}
					}
				}
			}
		}
		return map;
	}

	private void drawSelectionWindow(GraphicsContext gc, double scrollX, double plotRight, double plotBottom) {
		double x1 = Math.max(leftMargin, leftMargin + selectionStartTick * tickWidth - scrollX);
		double x2 = Math.min(plotRight, leftMargin + selectionEndTick * tickWidth - scrollX);
		if (x2 <= x1) {
			return;
		}
		gc.setFill(darkMode ? Color.rgb(53, 132, 228, 0.18) : Color.rgb(37, 99, 235, 0.14));
		gc.fillRect(x1, TOP_MARGIN, x2 - x1, plotBottom - TOP_MARGIN);
		gc.setStroke(darkMode ? Color.web("#60a5fa") : Color.web("#2563eb"));
		gc.setLineWidth(1.4);
		gc.strokeLine(x1, TOP_MARGIN, x1, plotBottom);
		gc.strokeLine(x2, TOP_MARGIN, x2, plotBottom);

		// Compute live window metrics over [selectionStartTick .. selectionEndTick)
		int span = selectionEndTick - selectionStartTick;
		int cores = Math.max(1, configuredCores);
		int busy = 0;
		int switches = 0;
		int[] prevOwners = new int[cores];
		for (int c = 0; c < cores; c++) {
			prevOwners[c] = -1;
		}
		for (int t = selectionStartTick; t < selectionEndTick; t++) {
			for (int c = 0; c < cores; c++) {
				int proc = procForCoreAtTick(c, t);
				if (proc >= 0) {
					busy++;
					if (prevOwners[c] >= 0 && prevOwners[c] != proc) {
						switches++;
					}
					prevOwners[c] = proc;
				}
			}
		}
		double utilPct = (span > 0) ? (100.0 * busy / (span * cores)) : 0.0;
		String label = "[" + selectionStartTick + ".." + selectionEndTick + "] (\u0394" + span + "t)  \u00B7  CPU "
				+ FMT.format(utilPct) + "%  \u00B7  " + switches + " ctx sw";
		Font pillFont = Font.font("SansSerif", FontWeight.BOLD, 11);
		Text probe = new Text(label);
		probe.setFont(pillFont);
		double pillW = probe.getLayoutBounds().getWidth() + 14;
		double pillH = 20;
		double pillX = Math.max(leftMargin + 4, Math.min(plotRight - pillW - 4, (x1 + x2 - pillW) * 0.5));
		double pillY = TOP_MARGIN + 4;

		gc.setFill(darkMode ? Color.web("#1e3a5f", 0.94) : Color.web("#1d4ed8", 0.92));
		gc.fillRoundRect(pillX, pillY, pillW, pillH, 6, 6);
		gc.setFill(Color.WHITE);
		gc.setFont(pillFont);
		gc.fillText(label, pillX + 7, pillY + 14);
	}

	private void drawDeadlineMarkers(GraphicsContext gc, int rows, int firstTick, int lastTick,
			double scrollX, double scrollY, double contentTop, double plotBottom) {
		for (int r = 0; r < processModels.size(); r++) {
			SimulatedProcess p = processModels.get(r);
			if (!p.hasExplicitDeadline()) {
				continue;
			}
			int deadlineTick = p.getEffectiveAbsoluteDeadline();
			if (deadlineTick < firstTick || deadlineTick > lastTick) {
				continue;
			}
			double x = leftMargin + deadlineTick * tickWidth - scrollX;
			double y = contentTop + (rows - 1 - r) * rowHeight - scrollY + 2;
			double h = Math.max(10, rowHeight - 4);
			if (y + h < TOP_MARGIN || y > plotBottom) {
				continue;
			}

			int completion = findCompletionTick(r);
			boolean missed = (completion > deadlineTick) || (completion < 0 && currentTick > deadlineTick);
			boolean met = (completion >= 0 && completion <= deadlineTick);
			Color markerColor = missed
					? Color.web("#dc2626")
					: (met ? Color.web("#16a34a") : Color.web("#d97706"));

			gc.save();
			gc.setStroke(markerColor);
			gc.setLineWidth(2.0);
			gc.setLineDashes(4, 3);
			gc.strokeLine(x, y, x, y + h);
			gc.restore();

			gc.setFill(markerColor);
			gc.setFont(Font.font("SansSerif", FontWeight.BOLD, 10));
			gc.fillText("D", x + 3, y + 10);
		}
	}

	private int findCompletionTick(int row) {
		int lastActive = -1;
		if (configuredCores > 1 && !multiCoreRows.isEmpty()) {
			for (int t = 0; t < multiCoreRows.size(); t++) {
				if (coreForRowAtTick(row, t) >= 0) {
					lastActive = t + 1;
				}
			}
		} else {
			for (int t = 0; t < timeline.length; t++) {
				if (timeline[t] == row) {
					lastActive = t + 1;
				}
			}
		}
		if (lastActive < 0 || row >= processModels.size()) {
			return -1;
		}
		int pid = processModels.get(row).getId();
		if (lastActive - 1 < stateTimeline.size()) {
			State st = stateTimeline.get(stateTimeline.size() - 1);
			if (st != null && st.getTerminated() != null) {
				for (SimulatedProcess term : st.getTerminated()) {
					if (term != null && term.getId() == pid) {
						return lastActive;
					}
				}
			}
		}
		return -1;
	}

	private static Set<Integer> collectIds(List<SimulatedProcess> list) {
		Set<Integer> ids = new HashSet<>();
		if (list != null) {
			for (SimulatedProcess p : list) {
				if (p != null) {
					ids.add(p.getId());
				}
			}
		}
		return ids;
	}

	private static Set<Integer> collectBlockedIds(State st) {
		Set<Integer> ids = new HashSet<>();
		if (st.getBlockedQueues() != null) {
			for (ResourceAttribution ra : st.getBlockedQueues()) {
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

	private int procForCoreAtTick(int core, int tick) {
		if (configuredCores > 1 && !multiCoreRows.isEmpty()) {
			if (tick < 0 || tick >= multiCoreRows.size()) {
				return -1;
			}
			int[] slots = multiCoreRows.get(tick);
			return (core >= 0 && core < slots.length) ? slots[core] : -1;
		}
		return (core == 0 && tick >= 0 && tick < timeline.length) ? timeline[tick] : -1;
	}

	private int coreForRowAtTick(int row, int tick) {
		if (tick < 0 || tick >= multiCoreRows.size()) {
			return -1;
		}
		int[] slots = multiCoreRows.get(tick);
		for (int c = 0; c < slots.length; c++) {
			if (slots[c] == row) {
				return c;
			}
		}
		return -1;
	}

	private Color adjustHighlightColor(Color base, String procName) {
		if (highlightedProcessName == null || highlightedProcessName.equals(procName)) {
			return base;
		}
		return new Color(base.getRed(), base.getGreen(), base.getBlue(), 0.25);
	}

	private void drawExecutionBlock(GraphicsContext gc, int row, int totalRows, int start, int end,
			int firstTick, int lastTick, double scrollX, double scrollY, double contentTop, double plotBottom,
			Color barColor, String label) {
		if (end < firstTick || start > lastTick) {
			return;
		}
		double y = contentTop + (totalRows - 1 - row) * rowHeight - scrollY + 3;
		double h = Math.max(8, rowHeight - 6);
		if (y + h < TOP_MARGIN || y > plotBottom) {
			return;
		}
		double x = leftMargin + start * tickWidth - scrollX + 1;
		double w = (end - start) * tickWidth - 2;

		gc.setFill(barColor);
		gc.fillRoundRect(x, y, Math.max(4, w), h, 6, 6);
		gc.setStroke(barColor.darker());
		gc.setLineWidth(1);
		gc.strokeRoundRect(x, y, Math.max(4, w), h, 6, 6);

		if (optBlockLabels.isSelected() && label != null && w >= 22 && h >= 14) {
			gc.setFill(Color.WHITE);
			gc.setFont(Font.font("SansSerif", FontWeight.BOLD, 10));
			int maxChars = Math.max(2, (int) ((w - 8) / 6.2));
			gc.fillText(truncate(label, maxChars), x + 4, y + h * 0.72);
		}
	}

	private void updateScrollBarRanges(double plotW, double contentW, double plotH, double contentH) {
		updatingScrollBars = true;
		try {
			double maxX = Math.max(0, contentW - plotW);
			hScroll.setMin(0);
			hScroll.setMax(maxX);
			hScroll.setVisibleAmount(maxX > 0 ? Math.max(1, maxX * (plotW / contentW)) : 0);
			hScroll.setUnitIncrement(tickWidth * 2);
			hScroll.setBlockIncrement(Math.max(tickWidth * 4, plotW * 0.8));
			if (hScroll.getValue() > maxX) {
				hScroll.setValue(maxX);
			}
			boolean showH = maxX > 0;
			hScroll.setVisible(showH);
			hScroll.setManaged(showH);

			double maxY = Math.max(0, contentH - plotH);
			vScroll.setMin(0);
			vScroll.setMax(maxY);
			vScroll.setVisibleAmount(maxY > 0 ? Math.max(1, maxY * (plotH / contentH)) : 0);
			vScroll.setUnitIncrement(rowHeight);
			vScroll.setBlockIncrement(Math.max(rowHeight * 2, plotH * 0.8));
			if (vScroll.getValue() > maxY) {
				vScroll.setValue(maxY);
			}
			boolean showV = maxY > 0;
			vScroll.setVisible(showV);
			vScroll.setManaged(showV);
		} finally {
			updatingScrollBars = false;
		}
	}

	private void showOrMoveHoverTooltip(String text, double screenX, double screenY) {
		if (text == null || text.isBlank() || canvas.getScene() == null || canvas.getScene().getWindow() == null) {
			hoverTooltip.hide();
			return;
		}
		hoverTooltip.setText(text);
		double x = screenX + 14;
		double y = screenY + 16;
		if (!hoverTooltip.isShowing()) {
			hoverTooltip.show(canvas, x, y);
		} else {
			hoverTooltip.setAnchorX(x);
			hoverTooltip.setAnchorY(y);
		}
	}

	private void updateHoverTooltip(double mx, double my, double screenX, double screenY) {
		double scrollX = hScroll.isVisible() ? hScroll.getValue() : 0;
		double scrollY = vScroll.isVisible() ? vScroll.getValue() : 0;
		if (my < lastContentTop || my > lastPlotBottom) {
			hoverTooltip.hide();
			return;
		}
		// Hovering over left process label shows complete live per-process statistics card!
		if (mx < leftMargin) {
			if (isCoreLanesMode() || processModels.isEmpty()) {
				hoverTooltip.hide();
				return;
			}
			int rows = processNames.size();
			int visualRow = (int) Math.floor((my - lastContentTop + scrollY) / rowHeight);
			int procRow = rows - 1 - visualRow;
			if (procRow < 0 || procRow >= processModels.size()) {
				hoverTooltip.hide();
				return;
			}
			showOrMoveHoverTooltip(buildProcessSummaryTooltip(processModels.get(procRow)), screenX, screenY);
			return;
		}

		int tick = (int) ((mx - leftMargin + scrollX) / tickWidth);
		int totalTicks = (configuredCores > 1 && !multiCoreRows.isEmpty())
				? multiCoreRows.size()
				: timeline.length;
		if (tick < 0 || tick >= totalTicks) {
			hoverTooltip.hide();
			return;
		}

		State st = (tick < stateTimeline.size()) ? stateTimeline.get(tick) : null;
		if (isCoreLanesMode()) {
			int coreCount = Math.max(1, configuredCores);
			int visualRow = (int) Math.floor((my - lastContentTop + scrollY) / rowHeight);
			if (visualRow < 0 || visualRow >= coreCount) {
				hoverTooltip.hide();
				return;
			}
			int procRow = procForCoreAtTick(visualRow, tick);
			if (procRow >= 0 && procRow < processModels.size()) {
				showOrMoveHoverTooltip(buildTickProcessTooltip(
						processModels.get(procRow), tick, "Core " + visualRow + " (" + Language.getExecutingState() + ")", st),
						screenX, screenY);
			} else {
				String reason = (st != null && !st.getDecisionReason().isBlank()) ? "\n" + st.getDecisionReason() : "";
				showOrMoveHoverTooltip("Core " + visualRow + "  •  " + Language.getTickWord() + " " + tick
						+ "  •  " + Language.getCpuIdle() + reason, screenX, screenY);
			}
			return;
		}

		int rows = processNames.size();
		int visualRow = (int) Math.floor((my - lastContentTop + scrollY) / rowHeight);
		int procRow = rows - 1 - visualRow;
		if (procRow < 0 || procRow >= processModels.size()) {
			hoverTooltip.hide();
			return;
		}
		SimulatedProcess proc = processModels.get(procRow);
		String stateText;
		if (configuredCores > 1 && !multiCoreRows.isEmpty()) {
			int core = coreForRowAtTick(procRow, tick);
			stateText = (core >= 0)
					? "Core " + core + " (" + Language.getExecutingState() + ")"
					: describeNonRunningState(proc, st);
		} else {
			int runningRow = timeline[tick];
			stateText = (runningRow == procRow)
					? Language.getExecutingState()
					: describeNonRunningState(proc, st);
		}
		showOrMoveHoverTooltip(buildTickProcessTooltip(proc, tick, stateText, st), screenX, screenY);
	}

	private String describeNonRunningState(SimulatedProcess proc, State st) {
		if (st != null) {
			if (st.getBlockedQueues() != null) {
				for (ResourceAttribution ra : st.getBlockedQueues()) {
					if (ra != null && ra.getResource() != null && ra.getProcessList() != null) {
						for (SimulatedProcess p : ra.getProcessList()) {
							if (p != null && Objects.equals(p.getId(), proc.getId())) {
								return Language.getBlockedState() + " on " + ra.getResource().getName();
							}
						}
					}
				}
			}
			if (st.getReady() != null) {
				for (SimulatedProcess p : st.getReady()) {
					if (p != null && Objects.equals(p.getId(), proc.getId())) {
						return Language.getReadyState();
					}
				}
			}
			if (st.getTerminated() != null) {
				for (SimulatedProcess p : st.getTerminated()) {
					if (p != null && Objects.equals(p.getId(), proc.getId())) {
						return Language.getTerminatedState();
					}
				}
			}
		}
		return Language.getToActivateState();
	}

	private int executedTicksForProcess(SimulatedProcess proc, int upToTickExclusive) {
		Integer row = idToRow.get(proc.getId());
		if (row == null) {
			return 0;
		}
		int r = row.intValue();
		int count = 0;
		if (configuredCores > 1 && !multiCoreRows.isEmpty()) {
			int limit = Math.min(upToTickExclusive, multiCoreRows.size());
			for (int t = 0; t < limit; t++) {
				if (coreForRowAtTick(r, t) >= 0) {
					count++;
				}
			}
		} else {
			int limit = Math.min(upToTickExclusive, timeline.length);
			for (int t = 0; t < limit; t++) {
				if (timeline[t] == r) {
					count++;
				}
			}
		}
		return count;
	}

	private String buildTickProcessTooltip(SimulatedProcess proc, int tick, String stateDesc, State st) {
		StringBuilder sb = new StringBuilder();
		sb.append(proc.getName()).append("  \u2022  ").append(Language.getTickWord()).append(' ').append(tick)
				.append("  \u2022  ").append(stateDesc);
		int done = executedTicksForProcess(proc, tick + 1);
		int total = Math.max(0, proc.getExecutionTime());
		int rem = Math.max(0, total - done);
		sb.append("\n").append(Language.getActivationTime()).append(": ").append(proc.getActivationTime())
				.append("  |  ").append(Language.getExecutionTime()).append(": ").append(done).append('/').append(total)
				.append(" (").append(rem).append(" rem)");
		int basePrio = proc.getInitialPriority();
		Integer activePrio = (st != null) ? st.getActivePriorities().get(proc.getId()) : null;
		sb.append("\nClass: ").append(proc.getSchedulingClass().getDisplayName())
				.append("  |  Priority: ");
		if (activePrio != null && activePrio.intValue() != basePrio) {
			sb.append(basePrio).append(" \u2192 ").append(activePrio).append(" \u2191");
		} else {
			sb.append(basePrio);
		}
		if (proc.hasExplicitDeadline()) {
			sb.append("  |  Deadline: t=").append(proc.getEffectiveAbsoluteDeadline());
		}
		if (st != null && !st.getDecisionReason().isBlank()) {
			sb.append("\n").append(st.getDecisionReason());
		}
		appendStatsLines(sb, proc);
		return sb.toString();
	}

	private String buildProcessSummaryTooltip(SimulatedProcess proc) {
		StringBuilder sb = new StringBuilder();
		sb.append(proc.getName()).append("  (").append(proc.getSchedulingClass().getDisplayName()).append(')');
		int traceLen = (configuredCores > 1 && !multiCoreRows.isEmpty()) ? multiCoreRows.size() : timeline.length;
		int done = executedTicksForProcess(proc, traceLen);
		int total = Math.max(0, proc.getExecutionTime());
		int rem = Math.max(0, total - done);
		sb.append("\n").append(Language.getActivationTime()).append(": ").append(proc.getActivationTime())
				.append("  |  ").append(Language.getExecutionTime()).append(": ").append(done).append('/').append(total)
				.append(" (").append(rem).append(" rem)")
				.append("  |  ").append(Language.getBasePriority()).append(": ").append(proc.getInitialPriority());
		if (proc.hasExplicitDeadline()) {
			sb.append("  |  Deadline: t=").append(proc.getEffectiveAbsoluteDeadline());
		}
		appendStatsLines(sb, proc);
		return sb.toString();
	}

	private void appendStatsLines(StringBuilder sb, SimulatedProcess proc) {
		ProcessStatistics ps = statsByProcessId.get(proc.getId());
		if (ps == null) {
			return;
		}
		String resp = ps.getResponseTime() >= 0 ? ps.getResponseTime() + "t" : "--";
		String turn = ps.getTurnAround() >= 0
				? ps.getTurnAround() + "t (" + FMT.format(ps.getNormalizedTurnAround()) + "x)"
				: "--";
		sb.append("\nResp: ").append(resp)
				.append("  |  Wait: ").append(ps.getWaitingTime()).append("t (R:")
				.append(ps.getReadyWaitTime()).append(" B:").append(ps.getBlockedWaitTime()).append(')')
				.append("  |  Turn: ").append(turn);
		sb.append("\nCPU: ").append(ps.getCPUUsage()).append("t (")
				.append(FMT.format(ps.getCPUUsagePercent())).append("%)")
				.append("  |  Preemptions: ").append(ps.getPreemptions());
		if (ps.getMigrations() > 0) {
			sb.append("  |  Migrations: ").append(ps.getMigrations());
		}
		if (ps.isDeadlineConfigured()) {
			if (ps.getCompletionTick() >= 0) {
				int lat = ps.getDeadlineLateness();
				sb.append("  |  DL: ").append(ps.isDeadlineMet() ? Language.getDeadlineMet() : Language.getDeadlineMissed())
						.append(" (").append(lat <= 0 ? "" : "+").append(lat).append("t)");
			} else {
				sb.append("  |  DL: t=").append(ps.getAbsoluteDeadline());
			}
		}
	}

	private static String truncate(String s, int max) {
		if (s == null || s.length() <= max) {
			return s == null ? "" : s;
		}
		return s.substring(0, max - 2) + "..";
	}
}
