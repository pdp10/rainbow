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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.IntConsumer;
import javafx.application.Platform;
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
import org.rainbow.config.RowDensity;
import org.rainbow.config.UiSettings;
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

	private final Label statusBanner = new Label();
	private final ToggleGroup viewModeGroup = new ToggleGroup();
	private final ToggleButton processLanesToggle = new ToggleButton();
	private final ToggleButton coreLanesToggle = new ToggleButton();
	private final ToggleButton heatmapToggle = new ToggleButton("Heatmap");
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
	private final CheckMenuItem optHandoffs = new CheckMenuItem("Lock-Handoff Arrows (curved teal)");
	private final CheckMenuItem optPreemptions = new CheckMenuItem("Preemption Markers (amber \u25BC)");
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
	private double cachedProcessLeftMargin = 64.0;
	private Map<Integer, Integer> idToRow = new HashMap<>();
	private Map<Integer, ProcessStatistics> statsByProcessId = new HashMap<>();
	private int[] timeline = new int[0];
	private List<int[]> multiCoreRows = new ArrayList<>();
	private List<State> stateTimeline = new ArrayList<>();
	private List<State> fullStateTrace = List.of();
	private int configuredCores = 1;
	private int totalDuration = 0;
	private int currentTick = 0;
	private boolean darkMode = false;
	private boolean updatingScrollBars = false;
	private boolean syncingSettings = false;
	private boolean userManuallyOverrodeMode = false;
	private boolean programmaticModeChange = false;
	private List<GanttHeatmapBucket> cachedHeatmapBuckets = List.of();
	private int cachedHeatmapBucketCount = -1;
	private double lastHeatmapPlotW = 400.0;
	private double lastHeatmapContentW = 400.0;
	private int hoveredHeatmapBucket = -1;
	private UiSettings uiSettings = new UiSettings();
	private Runnable onSettingsChanged;
	private IntConsumer onTickClicked;
	private DoubleConsumer onHorizontalScrollChanged;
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

		processLanesToggle.setToggleGroup(viewModeGroup);
		processLanesToggle.setFocusTraversable(false);
		I18n.bind(processLanesToggle.textProperty(), Language::getProcessLanes);
		processLanesToggle.setTooltip(I18n.tooltip("One horizontal lane per process with wait, handoff, preemption, and deadline overlays"));
		processLanesToggle.setStyle("-fx-background-radius: 5 0 0 5; -fx-border-radius: 5 0 0 5;");
		processLanesToggle.setMinWidth(Region.USE_PREF_SIZE);

		coreLanesToggle.setToggleGroup(viewModeGroup);
		coreLanesToggle.setFocusTraversable(false);
		I18n.bind(coreLanesToggle.textProperty(), Language::getCoreLanes);
		coreLanesToggle.setTooltip(I18n.tooltip("One horizontal lane per CPU core showing active process placement"));
		coreLanesToggle.setStyle("-fx-background-radius: 0; -fx-border-radius: 0;");
		coreLanesToggle.setMinWidth(Region.USE_PREF_SIZE);

		heatmapToggle.setToggleGroup(viewModeGroup);
		heatmapToggle.setFocusTraversable(false);
		heatmapToggle.setTooltip(I18n.tooltip(
				"Time-bucketed density heatmap (click to seek, double-click a bucket to open and highlight its window in Gantt lanes)"));
		heatmapToggle.setStyle("-fx-background-radius: 0 5 5 0; -fx-border-radius: 0 5 5 0;");
		heatmapToggle.setMinWidth(Region.USE_PREF_SIZE);

		processLanesToggle.setSelected(true);
		viewModeGroup.selectedToggleProperty().addListener((obs, oldToggle, newToggle) -> {
			if (newToggle == null && oldToggle != null) {
				oldToggle.setSelected(true);
				return;
			}
			if (!programmaticModeChange) {
				userManuallyOverrodeMode = true;
			}
			hoveredHeatmapBucket = -1;
			hoverTooltip.hide();
			redraw();
		});
		HBox modeSegmentBar = new HBox(0, processLanesToggle, coreLanesToggle, heatmapToggle);
		modeSegmentBar.setAlignment(Pos.CENTER_LEFT);
		modeSegmentBar.setMinWidth(Region.USE_PREF_SIZE);

		Region spacer = new Region();
		HBox.setHgrow(spacer, Priority.ALWAYS);

		fitZoomBtn.setGraphic(FxIcons.vector("fit", 14));
		fitZoomBtn.setFocusTraversable(false);
		fitZoomBtn.setMinWidth(Region.USE_PREF_SIZE);
		fitZoomBtn.setTooltip(I18n.tooltip("Fit timeline to viewport width"));
		fitZoomBtn.setOnAction(e -> fitZoomToViewport());

		zoomSlider.setMinWidth(68);
		zoomSlider.setPrefWidth(88);
		zoomLabel.setMinWidth(Region.USE_PREF_SIZE);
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
		optionsMenuBtn.setMinWidth(Region.USE_PREF_SIZE);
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
		zoomTitle.setMinWidth(Region.USE_PREF_SIZE);
		statusBanner.setMinWidth(0);
		HBox header = new HBox(6, statusBanner, spacer, modeSegmentBar, zoomTitle, zoomSlider, zoomLabel, fitZoomBtn, optionsMenuBtn);
		header.setAlignment(Pos.CENTER_LEFT);
		header.setPadding(new Insets(0, 0, 6, 0));
		this.headerBar = header;
		setTop(header);

		hScroll.setOrientation(Orientation.HORIZONTAL);
		vScroll.setOrientation(Orientation.VERTICAL);
		hScroll.valueProperty().addListener((obs, o, n) -> {
			if (!updatingScrollBars) {
				redraw();
				if (onHorizontalScrollChanged != null && n != null) {
					onHorizontalScrollChanged.accept(n.doubleValue());
				}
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
		canvas.setOnMouseExited(e -> {
			hoverTooltip.hide();
			if (hoveredHeatmapBucket >= 0) {
				hoveredHeatmapBucket = -1;
				redraw();
			}
		});
		canvas.setOnMousePressed(e -> {
			if (getViewMode() != TimelineViewMode.HEATMAP
					&& e.isPrimaryButtonDown() && e.getX() >= leftMargin && e.getY() >= TOP_MARGIN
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
			if (getViewMode() == TimelineViewMode.HEATMAP) {
				handleHeatmapClick(e.getX(), e.getClickCount() >= 2);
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
		return GanttTimelineModel.pixelXToTick(mx, leftMargin, scrollX, tickWidth);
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

	/**
	 * Returns the currently active timeline visualization mode.
	 *
	 * @return active {@link TimelineViewMode}
	 */
	public TimelineViewMode getViewMode() {
		if (heatmapToggle.isSelected()) {
			return TimelineViewMode.HEATMAP;
		}
		return coreLanesToggle.isSelected() ? TimelineViewMode.CORE_LANES : TimelineViewMode.PROCESS_LANES;
	}

	/**
	 * Switches the timeline visualization mode explicitly.
	 *
	 * @param mode target {@link TimelineViewMode} (ignored if {@code null})
	 */
	public void setViewMode(TimelineViewMode mode) {
		if (mode == null) {
			return;
		}
		programmaticModeChange = true;
		try {
			switch (mode) {
			case HEATMAP -> heatmapToggle.setSelected(true);
			case CORE_LANES -> coreLanesToggle.setSelected(true);
			case PROCESS_LANES -> processLanesToggle.setSelected(true);
			}
		} finally {
			programmaticModeChange = false;
		}
		hoveredHeatmapBucket = -1;
		hoverTooltip.hide();
		redraw();
	}

	private void handleHeatmapClick(double mx, boolean drillDown) {
		double hmScrollX = hScroll.isVisible() ? hScroll.getValue() : 0.0;
		if (mx < leftMargin || mx >= leftMargin + lastHeatmapPlotW) {
			return;
		}
		int idx = GanttHeatmapModel.bucketIndexFromX(
				mx + hmScrollX, leftMargin, lastHeatmapContentW, cachedHeatmapBuckets.size());
		if (idx < 0 || idx >= cachedHeatmapBuckets.size()) {
			return;
		}
		GanttHeatmapBucket bucket = cachedHeatmapBuckets.get(idx);
		int traceLimit = Math.max(totalDuration, activeHeatmapTrace().size());
		if (drillDown) {
			drillDownToWindow(bucket.startTick(), bucket.endTick());
		} else if (onTickClicked != null) {
			int targetTick = Math.max(0, Math.min(Math.max(0, traceLimit), bucket.startTick()));
			onTickClicked.accept(targetTick);
		}
	}

	/**
	 * Drills down from Heatmap into detailed Process/Core Gantt lanes for the tick window
	 * {@code [startTick, endTick)}, advancing playback through at least {@code endTick} without
	 * rewinding past already-executed ticks, highlighting the drilled window, and scrolling the
	 * horizontal X-axis viewport cleanly onto {@code startTick}.
	 *
	 * @param startTick inclusive start tick of the bucket window
	 * @param endTick   exclusive end tick of the bucket window
	 */
	public void drillDownToWindow(int startTick, int endTick) {
		int traceLimit = Math.max(Math.max(totalDuration, maxExecutedTicks()), activeHeatmapTrace().size());
		int safeStart = Math.max(0, Math.min(Math.max(0, traceLimit), startTick));
		int safeEnd = Math.max(safeStart + 1, Math.min(Math.max(safeStart + 1, traceLimit), endTick));

		userManuallyOverrodeMode = true;
		setViewMode(configuredCores > 1 ? TimelineViewMode.CORE_LANES : TimelineViewMode.PROCESS_LANES);
		if (onTickClicked != null && currentTick < safeEnd) {
			onTickClicked.accept(Math.min(traceLimit, safeEnd));
		}
		if (traceLimit > 0) {
			selectionStartTick = Math.min(safeStart, Math.max(0, traceLimit - 1));
			selectionEndTick = Math.max(selectionStartTick + 1, Math.min(traceLimit, safeEnd));
		}
		scrollTickIntoView(safeStart);
		Platform.runLater(() -> scrollTickIntoView(safeStart));
	}

	/**
	 * Scrolls the horizontal X-axis viewport in Process/Core lanes mode so {@code tick}
	 * is clearly visible near the leading edge of the viewport.
	 *
	 * @param tick target simulation tick
	 */
	public void scrollTickIntoView(int tick) {
		if (getViewMode() == TimelineViewMode.HEATMAP) {
			return;
		}
		double viewW = canvasHolder.getWidth() > 1 ? canvasHolder.getWidth() : 600.0;
		double plotW = Math.max(40.0, Math.min(MAX_CANVAS_DIM, viewW) - leftMargin);
		int executedTicks = maxExecutedTicks();
		int maxTicksVisible = Math.max(totalDuration, executedTicks);
		int ticks = Math.max(12, maxTicksVisible + 2);
		double contentW = ticks * tickWidth + 32.0;
		double maxX = Math.max(0.0, contentW - plotW);
		if (maxX <= 0.0) {
			hScroll.setValue(0.0);
			redraw();
			return;
		}
		double targetScrollX = Math.max(0.0, tick * tickWidth - plotW * 0.15);
		double clamped = Math.max(0.0, Math.min(maxX, targetScrollX));
		updatingScrollBars = true;
		try {
			hScroll.setMin(0.0);
			hScroll.setMax(maxX);
			hScroll.setVisible(true);
			hScroll.setManaged(true);
			hScroll.setValue(clamped);
		} finally {
			updatingScrollBars = false;
		}
		redraw();
	}

	/**
	 * Returns the current horizontal scroll offset in pixels (used for synchronization and tests).
	 *
	 * @return horizontal scroll offset
	 */
	public double getHorizontalScrollValue() {
		return hScroll.getValue();
	}

	/**
	 * Registers a listener notified whenever the user scrolls this timeline horizontally.
	 *
	 * @param listener scroll offset callback (pixels)
	 */
	public void setOnHorizontalScrollChanged(DoubleConsumer listener) {
		this.onHorizontalScrollChanged = listener;
	}

	/**
	 * Sets the horizontal scroll offset programmatically without firing {@link #onHorizontalScrollChanged}.
	 *
	 * @param value target scroll offset in pixels
	 */
	public void setHorizontalScrollValue(double value) {
		if (!hScroll.isVisible() || hScroll.getMax() <= hScroll.getMin()) {
			return;
		}
		double clamped = Math.max(hScroll.getMin(), Math.min(hScroll.getMax(), value));
		if (Math.abs(hScroll.getValue() - clamped) < 0.5) {
			return;
		}
		updatingScrollBars = true;
		try {
			hScroll.setValue(clamped);
		} finally {
			updatingScrollBars = false;
		}
		redraw();
	}

	private List<State> activeHeatmapTrace() {
		return !fullStateTrace.isEmpty() ? fullStateTrace : stateTimeline;
	}

	private void handleCanvasClick(double mx, double my) {
		if (mx < leftMargin && my >= lastContentTop && my <= lastPlotBottom) {
			if (onProcessSelected != null && getViewMode() == TimelineViewMode.PROCESS_LANES && !processNames.isEmpty()) {
				double scrollY = vScroll.isVisible() ? vScroll.getValue() : 0;
				int procIdx = GanttTimelineModel.processRowFromY(
						my, lastContentTop, scrollY, rowHeight, processNames.size());
				if (procIdx >= 0) {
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
		if (getViewMode() == TimelineViewMode.HEATMAP) {
			zoomSlider.setValue(1.0);
			return;
		}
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
		cachedProcessLeftMargin = computeMaxLabelWidth(processNames);
		timeline = new int[0];
		multiCoreRows = new ArrayList<>();
		stateTimeline = new ArrayList<>();
		fullStateTrace = List.of();
		configuredCores = 1;
		currentTick = 0;
		selectionStartTick = -1;
		selectionEndTick = -1;
		userManuallyOverrodeMode = false;
		cachedHeatmapBuckets = List.of();
		cachedHeatmapBucketCount = -1;
		hoveredHeatmapBucket = -1;
		if (heatmapToggle.isSelected()) {
			programmaticModeChange = true;
			processLanesToggle.setSelected(true);
			programmaticModeChange = false;
		}
		updatingScrollBars = true;
		hScroll.setValue(0);
		vScroll.setValue(0);
		updatingScrollBars = false;
		redraw();
	}

	/**
	 * Configures the number of CPU cores for SMP core-lane and Heatmap rendering before
	 * playback begins (for example at tick 0).
	 *
	 * @param cores configured CPU core count ({@code >= 1})
	 */
	public void setConfiguredCores(int cores) {
		int clamped = Math.max(1, cores);
		if (this.configuredCores != clamped) {
			this.configuredCores = clamped;
			cachedHeatmapBuckets = List.of();
			cachedHeatmapBucketCount = -1;
			redraw();
		}
	}

	/**
	 * Resets only playback progress back to tick 0 (for example when scrubbing the tick slider
	 * to 0 or pressing Start) while preserving the active view mode ({@code By Process},
	 * {@code By Core}, or {@code Heatmap}), manual mode overrides, configured core count, and
	 * the cached full simulation trace used by Heatmap mode.
	 */
	public void resetPlayback() {
		timeline = new int[0];
		multiCoreRows = new ArrayList<>();
		stateTimeline = new ArrayList<>();
		currentTick = 0;
		selectionStartTick = -1;
		selectionEndTick = -1;
		hoveredHeatmapBucket = -1;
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
	 * Supplies the full immutable simulation state trace for Heatmap aggregation so seeking the
	 * playhead backward never truncates or rescales the Heatmap X-axis.
	 *
	 * @param fullTrace complete simulation trace states
	 */
	public void setFullStateTrace(List<State> fullTrace) {
		this.fullStateTrace = (fullTrace == null) ? List.of() : fullTrace;
		cachedHeatmapBuckets = List.of();
		cachedHeatmapBucketCount = -1;
		hoveredHeatmapBucket = -1;
		if (!userManuallyOverrodeMode && !this.fullStateTrace.isEmpty()
				&& GanttHeatmapModel.shouldAutoEnableHeatmap(
						processNames.size(),
						Math.max(totalDuration, this.fullStateTrace.size()),
						uiSettings.getGanttAutoHeatmapProcesses(),
						uiSettings.getGanttAutoHeatmapTicks())) {
			programmaticModeChange = true;
			try {
				heatmapToggle.setSelected(true);
			} finally {
				programmaticModeChange = false;
			}
		}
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
		if (fullStateTrace.isEmpty()) {
			cachedHeatmapBuckets = List.of();
			cachedHeatmapBucketCount = -1;
			hoveredHeatmapBucket = -1;
			if (!userManuallyOverrodeMode && !this.stateTimeline.isEmpty()
					&& GanttHeatmapModel.shouldAutoEnableHeatmap(
							processNames.size(),
							Math.max(totalDuration, this.stateTimeline.size()),
							uiSettings.getGanttAutoHeatmapProcesses(),
							uiSettings.getGanttAutoHeatmapTicks())) {
				programmaticModeChange = true;
				try {
					heatmapToggle.setSelected(true);
				} finally {
					programmaticModeChange = false;
				}
			}
		}
		redraw();
	}

	private boolean isCoreLanesMode() {
		return coreLanesToggle.isSelected();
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
			for (int c = coreCount - 1; c >= 0; c--) {
				yLabels.add("Core " + c);
			}
		} else {
			yLabels.addAll(processNames);
		}

		Font labelFont = Font.font("SansSerif", FontWeight.SEMI_BOLD, 12);
		leftMargin = coreMode ? computeMaxLabelWidth(yLabels) : cachedProcessLeftMargin;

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

		if (getViewMode() == TimelineViewMode.HEATMAP) {
			leftMargin = 96.0;
			double hmPlotW = Math.max(40.0, canvasW - leftMargin - 14.0);
			double hmContentW = Math.max(hmPlotW, hmPlotW * zoom);
			lastHeatmapPlotW = hmPlotW;
			lastHeatmapContentW = hmContentW;
			lastContentTop = GanttHeatmapRenderer.LEGEND_HEIGHT + 6.0;
			lastPlotBottom = Math.max(lastContentTop + 40.0, canvasH - GanttHeatmapRenderer.AXIS_HEIGHT);
			updateScrollBarRanges(hmPlotW, hmContentW, plotH, 0);
			double hmScrollX = hScroll.isVisible() ? hScroll.getValue() : 0.0;
			int targetBuckets = Math.max(24, Math.min(480, (int) Math.floor(hmContentW / 3.0)));
			List<State> hmTrace = activeHeatmapTrace();
			if (cachedHeatmapBucketCount != targetBuckets || cachedHeatmapBuckets.isEmpty()) {
				cachedHeatmapBuckets = GanttHeatmapModel.buildBuckets(
						hmTrace, Math.max(1, configuredCores), targetBuckets);
				cachedHeatmapBucketCount = targetBuckets;
			}
			GanttHeatmapRenderer.render(
					gc,
					cachedHeatmapBuckets,
					Math.max(1, configuredCores),
					Math.max(totalDuration, hmTrace.size()),
					currentTick,
					hoveredHeatmapBucket,
					leftMargin,
					hmContentW,
					hmScrollX,
					canvasW,
					canvasH,
					darkMode);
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
		int maxDigits = String.valueOf(Math.max(1, lastTick)).length();
		double minLabelGapPx = Math.max(36.0, maxDigits * 7.5 + 14.0);
		int rawStep = Math.max(1, (int) Math.ceil(minLabelGapPx / Math.max(1.0, tickWidth)));
		int labelStep = (rawStep <= 1) ? 1 : (rawStep <= 2 ? 2 : (rawStep <= 5 ? 5 : ((rawStep + 4) / 5) * 5));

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

		GanttViewport vp = new GanttViewport(
				leftMargin, TOP_MARGIN, rowHeight, tickWidth, scrollX, scrollY,
				contentTop, plotRight, plotBottom, rows, firstTick, lastTick, darkMode);

		if (coreMode) {
			drawCoreLanes(gc, vp, coreCount);
		} else {
			if (optReadyOverlay.isSelected() || optBlockedOverlay.isSelected()) {
				GanttOverlayRenderer.drawWaitOverlays(gc, vp, stateTimeline, processModels,
						optReadyOverlay.isSelected(), optBlockedOverlay.isSelected());
			}
			drawProcessLanes(gc, vp);
			if (optPreemptions.isSelected()) {
				GanttOverlayRenderer.drawPreemptionMarkers(gc, vp, stateTimeline, processModels,
						configuredCores, timeline, multiCoreRows, maxExecutedTicks());
			}
			if (optHandoffs.isSelected()) {
				GanttOverlayRenderer.drawLockHandoffArrows(gc, vp, stateTimeline, processNames,
						idToRow, highlightedProcessName);
			}
			if (optDeadlines.isSelected()) {
				GanttOverlayRenderer.drawDeadlineMarkers(gc, vp, processModels, currentTick,
						configuredCores, timeline, multiCoreRows, stateTimeline);
			}
		}

		// Perfetto-style drag-to-measure selection window
		if (hasSelection()) {
			GanttOverlayRenderer.drawSelectionWindow(gc, vp, selectionStartTick, selectionEndTick,
					configuredCores, timeline, multiCoreRows);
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
				gc.fillText(GanttTooltipFormatter.truncate(lbl, 18), 10, y + rowHeight * 0.63);
			}
		}
		gc.restore();

		// Axes
		gc.setStroke(axisColor);
		gc.setLineWidth(1.6);
		gc.strokeLine(leftMargin, TOP_MARGIN, leftMargin, plotBottom);
		gc.strokeLine(leftMargin, plotBottom, plotRight, plotBottom);
	}

	private static double computeMaxLabelWidth(List<String> labels) {
		double maxLabelWidth = 64.0;
		if (labels == null || labels.isEmpty()) {
			return maxLabelWidth;
		}
		Font labelFont = Font.font("SansSerif", FontWeight.SEMI_BOLD, 12);
		int longestLen = 0;
		String longest = null;
		for (String name : labels) {
			String trunc = GanttTooltipFormatter.truncate(name, 18);
			if (trunc.length() > longestLen) {
				longestLen = trunc.length();
				longest = trunc;
			}
		}
		if (longest != null) {
			Text probe = new Text(longest);
			probe.setFont(labelFont);
			maxLabelWidth = Math.max(maxLabelWidth, probe.getLayoutBounds().getWidth() + 28.0);
		}
		return maxLabelWidth;
	}

	private void drawProcessLanes(GraphicsContext gc, GanttViewport vp) {
		int minVisVisual = Math.max(0,
				(int) Math.floor((vp.topMargin() + vp.scrollY() - vp.contentTop()) / vp.rowHeight()) - 1);
		int maxVisVisual = Math.min(vp.rows() - 1,
				(int) Math.ceil((vp.plotBottom() + vp.scrollY() - vp.contentTop()) / vp.rowHeight()) + 1);
		int minRow = Math.max(0, vp.rows() - 1 - maxVisVisual);
		int maxRow = Math.min(processNames.size() - 1, vp.rows() - 1 - minVisVisual);
		if (minRow > maxRow) {
			return;
		}

		if (configuredCores > 1 && !multiCoreRows.isEmpty()) {
			int startTick = Math.max(0, vp.firstTick());
			int endLimit = Math.min(multiCoreRows.size(), vp.lastTick() + 1);
			for (int r = minRow; r <= maxRow; r++) {
				int i = startTick;
				while (i < endLimit) {
					int core = coreForRowAtTick(r, i);
					if (core < 0) {
						i++;
						continue;
					}
					int start = i;
					while (i < endLimit && coreForRowAtTick(r, i) == core) {
						i++;
					}
					int end = i;
					Color color = adjustHighlightColor(
							ProcessColorPalette.colorForIndex(r, processNames.size()),
							processNames.get(r));
					GanttOverlayRenderer.drawExecutionBlock(gc, vp, r, start, end, color, "C" + core,
							optBlockLabels.isSelected());
				}
			}
		} else {
			int startTick = Math.max(0, vp.firstTick());
			int endLimit = Math.min(timeline.length, vp.lastTick() + 1);
			int i = startTick;
			while (i < endLimit) {
				int row = timeline[i];
				if (row < minRow || row > maxRow) {
					i++;
					continue;
				}
				int start = i;
				while (i < endLimit && timeline[i] == row) {
					i++;
				}
				int end = i;
				Color color = adjustHighlightColor(
						ProcessColorPalette.colorForIndex(row, processNames.size()),
						processNames.get(row));
				GanttOverlayRenderer.drawExecutionBlock(gc, vp, row, start, end, color, null,
						optBlockLabels.isSelected());
			}
		}
	}

	private void drawCoreLanes(GraphicsContext gc, GanttViewport vp, int coreCount) {
		int traceLen = maxExecutedTicks();
		int startTick = Math.max(0, vp.firstTick());
		int endLimit = Math.min(traceLen, vp.lastTick() + 1);
		for (int c = 0; c < coreCount; c++) {
			int rowIdx = coreCount - 1 - c;
			int i = startTick;
			while (i < endLimit) {
				int proc = procForCoreAtTick(c, i);
				if (proc < 0 || proc >= processNames.size()) {
					i++;
					continue;
				}
				int start = i;
				while (i < endLimit && procForCoreAtTick(c, i) == proc) {
					i++;
				}
				int end = i;
				Color color = adjustHighlightColor(
						ProcessColorPalette.colorForIndex(proc, processNames.size()),
						processNames.get(proc));
				GanttOverlayRenderer.drawExecutionBlock(gc, vp, rowIdx, start, end, color, processNames.get(proc),
						optBlockLabels.isSelected());
			}
		}
	}

	private int procForCoreAtTick(int core, int tick) {
		return GanttTimelineModel.procForCoreAtTick(core, tick, configuredCores, timeline, multiCoreRows);
	}

	private int coreForRowAtTick(int row, int tick) {
		return GanttTimelineModel.coreForRowAtTick(row, tick, multiCoreRows);
	}

	private Color adjustHighlightColor(Color base, String procName) {
		if (highlightedProcessName == null || highlightedProcessName.equals(procName)) {
			return base;
		}
		return new Color(base.getRed(), base.getGreen(), base.getBlue(), 0.25);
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
		if (getViewMode() == TimelineViewMode.HEATMAP) {
			if (my < lastContentTop || my > lastPlotBottom
					|| mx < leftMargin || mx >= leftMargin + lastHeatmapPlotW
					|| cachedHeatmapBuckets.isEmpty()) {
				if (hoveredHeatmapBucket >= 0) {
					hoveredHeatmapBucket = -1;
					redraw();
				}
				hoverTooltip.hide();
				return;
			}
			double hmScrollX = hScroll.isVisible() ? hScroll.getValue() : 0.0;
			int idx = GanttHeatmapModel.bucketIndexFromX(
					mx + hmScrollX, leftMargin, lastHeatmapContentW, cachedHeatmapBuckets.size());
			if (idx != hoveredHeatmapBucket) {
				hoveredHeatmapBucket = idx;
				redraw();
			}
			if (idx < 0 || idx >= cachedHeatmapBuckets.size()) {
				hoverTooltip.hide();
				return;
			}
			showOrMoveHoverTooltip(
					GanttHeatmapModel.formatBucketTooltip(
							cachedHeatmapBuckets.get(idx),
							cachedHeatmapBuckets.size(),
							Math.max(totalDuration, activeHeatmapTrace().size())),
					screenX, screenY);
			return;
		}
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
			int procRow = GanttTimelineModel.processRowFromY(
					my, lastContentTop, scrollY, rowHeight, processNames.size());
			if (procRow < 0 || procRow >= processModels.size()) {
				hoverTooltip.hide();
				return;
			}
			SimulatedProcess proc = processModels.get(procRow);
			int traceLen = maxExecutedTicks();
			showOrMoveHoverTooltip(
					GanttTooltipFormatter.buildProcessSummaryTooltip(
							proc, executedTicksForProcess(proc, traceLen), statsByProcessId.get(proc.getId())),
					screenX, screenY);
			return;
		}

		int tick = GanttTimelineModel.pixelXToTick(mx, leftMargin, scrollX, tickWidth);
		int totalTicks = maxExecutedTicks();
		if (tick < 0 || tick >= totalTicks) {
			hoverTooltip.hide();
			return;
		}

		State st = (tick < stateTimeline.size()) ? stateTimeline.get(tick) : null;
		if (isCoreLanesMode()) {
			int coreCount = Math.max(1, configuredCores);
			int visualRow = GanttTimelineModel.coreRowFromY(my, lastContentTop, scrollY, rowHeight, coreCount);
			if (visualRow < 0) {
				hoverTooltip.hide();
				return;
			}
			int procRow = procForCoreAtTick(visualRow, tick);
			if (procRow >= 0 && procRow < processModels.size()) {
				SimulatedProcess proc = processModels.get(procRow);
				showOrMoveHoverTooltip(GanttTooltipFormatter.buildTickProcessTooltip(
						proc, tick, executedTicksForProcess(proc, tick + 1),
						"Core " + visualRow + " (" + Language.getExecutingState() + ")",
						st, statsByProcessId.get(proc.getId())),
						screenX, screenY);
			} else {
				String reason = (st != null && !st.getDecisionReason().isBlank()) ? "\n" + st.getDecisionReason() : "";
				showOrMoveHoverTooltip("Core " + visualRow + "  •  " + Language.getTickWord() + " " + tick
						+ "  •  " + Language.getCpuIdle() + reason, screenX, screenY);
			}
			return;
		}

		int procRow = GanttTimelineModel.processRowFromY(
				my, lastContentTop, scrollY, rowHeight, processNames.size());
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
					: GanttTooltipFormatter.describeNonRunningState(proc, st);
		} else {
			int runningRow = timeline[tick];
			stateText = (runningRow == procRow)
					? Language.getExecutingState()
					: GanttTooltipFormatter.describeNonRunningState(proc, st);
		}
		List<String> overlayNotes = GanttTooltipFormatter.describeOverlayEvents(
				proc, procRow, tick, configuredCores, timeline, multiCoreRows,
				stateTimeline, processNames, idToRow,
				optPreemptions.isSelected(), optHandoffs.isSelected(), optDeadlines.isSelected());
		showOrMoveHoverTooltip(GanttTooltipFormatter.buildTickProcessTooltip(
				proc, tick, executedTicksForProcess(proc, tick + 1),
				stateText, st, statsByProcessId.get(proc.getId()), overlayNotes),
				screenX, screenY);
	}

	private int executedTicksForProcess(SimulatedProcess proc, int upToTickExclusive) {
		Integer row = idToRow.get(proc.getId());
		if (row == null) {
			return 0;
		}
		return GanttTimelineModel.executedTicksForRow(
				row.intValue(), upToTickExclusive, configuredCores, timeline, multiCoreRows);
	}
}
