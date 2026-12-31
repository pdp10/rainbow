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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.StackedBarChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import org.rainbow.config.StatsColumnPreset;
import org.rainbow.config.StatsDefaultTab;
import org.rainbow.config.UiSettings;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;
import org.rainbow.fx.util.FxIcons;
import org.rainbow.fx.util.FxSnapshot;
import org.rainbow.fx.util.I18n;
import org.rainbow.language.Language;
import org.rainbow.simulation.DiagnosticFinding;
import org.rainbow.simulation.DiagnosticSeverity;
import org.rainbow.simulation.ProcessStatistics;
import org.rainbow.simulation.Statistics;

/**
 * Full-height analytics panel organized into four non-redundant tabs:
 * <ol>
 * <li><b>Summary</b> — structured KPI table (one row per KPI across Efficiency, Latency,
 * Contention, Fairness, Overhead, and Real-Time / SLO).</li>
 * <li><b>Processes</b> — sortable per-process analytics table with configurable column presets.</li>
 * <li><b>Time Breakdown</b> — stacked bar chart decomposing each process into productive CPU work,
 * ready-queue waiting, and lock-blocked contention.</li>
 * <li><b>Active Priority</b> — step-function active priority trajectory over simulation ticks.</li>
 * </ol>
 */
public class StatisticsPane extends BorderPane {

	private static final DecimalFormat FMT = new DecimalFormat("0.00");

	private final TableView<StatisticsKpiRow> summaryTable = new TableView<>();
	private final TableView<ProcessStatistics> processTable = new TableView<>();
	private final TableView<DiagnosticFinding> insightsTable = new TableView<>();

	private final CategoryAxis xAxis = new CategoryAxis();
	private final NumberAxis yAxis = new NumberAxis();
	private final StackedBarChart<String, Number> breakdownChart = new StackedBarChart<String, Number>(xAxis, yAxis);

	private final NumberAxis prioXAxis = new NumberAxis();
	private final NumberAxis prioYAxis = new NumberAxis();
	private final LineChart<Number, Number> priorityChart = new LineChart<Number, Number>(prioXAxis, prioYAxis);

	private final RadioMenuItem optColsFull = new RadioMenuItem("Processes: Full Analytics");
	private final RadioMenuItem optColsBasic = new RadioMenuItem("Processes: Basic OS");
	private final RadioMenuItem optColsRealtime = new RadioMenuItem("Processes: Real-Time / SLO");
	private final RadioMenuItem optTabAuto = new RadioMenuItem("Default Tab: Auto (Insights on Alerts)");
	private final RadioMenuItem optTabSummary = new RadioMenuItem("Default Tab: Always Summary");
	private final RadioMenuItem optTabInsights = new RadioMenuItem("Default Tab: Always Insights");
	private final CheckMenuItem optSeriesCpu = new CheckMenuItem("Breakdown: CPU Executed");
	private final CheckMenuItem optSeriesReady = new CheckMenuItem("Breakdown: Ready Wait");
	private final CheckMenuItem optSeriesBlocked = new CheckMenuItem("Breakdown: Blocked Wait");

	private TableColumn<ProcessStatistics, String> colReadyWait;
	private TableColumn<ProcessStatistics, String> colBlockedWait;
	private TableColumn<ProcessStatistics, String> colTurn;
	private TableColumn<ProcessStatistics, String> colSlow;
	private TableColumn<ProcessStatistics, String> colCpuPct;
	private TableColumn<ProcessStatistics, String> colPre;
	private TableColumn<ProcessStatistics, String> colDeadline;

	private Statistics lastStats;
	private List<SimulatedProcess> lastPriorityProcesses = List.of();
	private List<State> lastPriorityStates = List.of();
	private boolean breakdownDirty = false;
	private boolean priorityChartDirty = false;
	private Tab summaryTab;
	private Tab breakdownTab;
	private Tab priorityTab;
	private Tab insightsTab;
	private TabPane tabs;
	private UiSettings uiSettings = new UiSettings();
	private Runnable onSettingsChanged;
	private IntConsumer onTickSelected;
	private Consumer<String> onProcessSelected;
	private Consumer<String> onStatusMessage;
	private String highlightedProcessName = null;
	private boolean syncingSettings = false;
	private boolean programmaticTabChange = false;
	private boolean userSelectedTabManually = false;

	/**
	 * Creates the full-height Statistics panel with Summary KPI table, Processes table,
	 * Time Breakdown stacked chart, Active Priority chart, and compact options popover.
	 */
	@SuppressWarnings("unchecked")
	public StatisticsPane() {
		setPadding(new Insets(4));

		ToggleGroup colGroup = new ToggleGroup();
		optColsFull.setToggleGroup(colGroup);
		optColsBasic.setToggleGroup(colGroup);
		optColsRealtime.setToggleGroup(colGroup);
		optColsFull.setSelected(true);

		ToggleGroup defaultTabGroup = new ToggleGroup();
		optTabAuto.setToggleGroup(defaultTabGroup);
		optTabSummary.setToggleGroup(defaultTabGroup);
		optTabInsights.setToggleGroup(defaultTabGroup);
		optTabAuto.setSelected(true);

		optSeriesCpu.setSelected(true);
		optSeriesReady.setSelected(true);
		optSeriesBlocked.setSelected(true);

		Runnable syncOpts = () -> {
			if (syncingSettings) {
				return;
			}
			if (optColsBasic.isSelected()) {
				uiSettings.setStatsColumnPreset(StatsColumnPreset.BASIC);
			} else if (optColsRealtime.isSelected()) {
				uiSettings.setStatsColumnPreset(StatsColumnPreset.REALTIME);
			} else {
				uiSettings.setStatsColumnPreset(StatsColumnPreset.FULL);
			}
			if (optTabSummary.isSelected()) {
				uiSettings.setStatsDefaultTab(StatsDefaultTab.SUMMARY);
			} else if (optTabInsights.isSelected()) {
				uiSettings.setStatsDefaultTab(StatsDefaultTab.INSIGHTS);
			} else {
				uiSettings.setStatsDefaultTab(StatsDefaultTab.AUTO_ON_ALERTS);
			}
			uiSettings.setStatsShowTurnaroundSeries(optSeriesCpu.isSelected());
			uiSettings.setStatsShowWaitSeries(optSeriesReady.isSelected());
			uiSettings.setStatsShowResponseSeries(optSeriesBlocked.isSelected());
			applyOptionsToUi();
			if (onSettingsChanged != null) {
				onSettingsChanged.run();
			}
		};
		optColsFull.setOnAction(e -> syncOpts.run());
		optColsBasic.setOnAction(e -> syncOpts.run());
		optColsRealtime.setOnAction(e -> syncOpts.run());
		optTabAuto.setOnAction(e -> syncOpts.run());
		optTabSummary.setOnAction(e -> syncOpts.run());
		optTabInsights.setOnAction(e -> syncOpts.run());
		optSeriesCpu.setOnAction(e -> syncOpts.run());
		optSeriesReady.setOnAction(e -> syncOpts.run());
		optSeriesBlocked.setOnAction(e -> syncOpts.run());

		MenuItem mniExportPng = new MenuItem("Export Active Tab as PNG...");
		mniExportPng.setOnAction(e -> exportActiveTabPng());
		MenuItem mniCopyImg = new MenuItem("Copy Active Tab to Clipboard");
		mniCopyImg.setOnAction(e -> copyActiveTabToClipboard());

		MenuButton optsBtn = new MenuButton("", FxIcons.vector("gear", 14));
		optsBtn.setFocusTraversable(false);
		optsBtn.setTooltip(I18n.tooltip("Statistics view options"));
		optsBtn.getItems().addAll(
				optColsFull, optColsBasic, optColsRealtime,
				new SeparatorMenuItem(),
				optTabAuto, optTabSummary, optTabInsights,
				new SeparatorMenuItem(),
				optSeriesCpu, optSeriesReady, optSeriesBlocked,
				new SeparatorMenuItem(),
				mniExportPng, mniCopyImg);

		setupSummaryTable();
		setupProcessesTable();
		setupInsightsTable();

		breakdownChart.setAnimated(false);
		breakdownChart.setLegendVisible(true);
		breakdownChart.getStyleClass().add("time-breakdown-chart");
		breakdownChart.setTitle("Time Breakdown (CPU vs. Ready Wait vs. Lock Blocked)");
		I18n.bind(xAxis.labelProperty(), Language::getProcess);
		I18n.bind(yAxis.labelProperty(), Language::getTicksUnit);

		priorityChart.setAnimated(false);
		priorityChart.setCreateSymbols(false);
		priorityChart.setLegendVisible(true);
		I18n.bind(priorityChart.titleProperty(), Language::getPriorityChartTitle);
		I18n.bind(prioXAxis.labelProperty(), Language::getTickWord);
		I18n.bind(prioYAxis.labelProperty(), Language::getBasePriority);

		summaryTab = new Tab("Summary", summaryTable);

		Tab procsTab = new Tab();
		I18n.bind(procsTab.textProperty(), Language::getProcesses);
		procsTab.setContent(processTable);

		breakdownTab = new Tab("Time Breakdown", breakdownChart);

		priorityTab = new Tab();
		I18n.bind(priorityTab.textProperty(), Language::getPriorityChartTitle);
		priorityTab.setContent(priorityChart);

		insightsTab = new Tab("Insights", insightsTable);

		tabs = new TabPane(summaryTab, procsTab, breakdownTab, priorityTab, insightsTab);
		tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
		tabs.getSelectionModel().selectedItemProperty().addListener((obs, oldTab, newTab) -> {
			if (!programmaticTabChange && oldTab != null && newTab != null) {
				userSelectedTabManually = true;
			}
			if (newTab == breakdownTab && breakdownDirty) {
				rebuildBreakdownChart(lastStats);
			} else if (newTab == priorityTab && priorityChartDirty) {
				rebuildPriorityChart();
			}
		});

		StackPane rootStack = new StackPane(tabs, optsBtn);
		StackPane.setAlignment(optsBtn, Pos.TOP_RIGHT);
		StackPane.setMargin(optsBtn, new Insets(2, 4, 0, 0));
		setCenter(rootStack);
	}

	@SuppressWarnings("unchecked")
	private void setupSummaryTable() {
		TableColumn<StatisticsKpiRow, String> cCat = new TableColumn<StatisticsKpiRow, String>("Category");
		cCat.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().category()));
		cCat.setPrefWidth(105);
		cCat.setMaxWidth(135);
		cCat.setCellFactory(col -> new TableCell<StatisticsKpiRow, String>() {
			@Override
			protected void updateItem(String item, boolean empty) {
				super.updateItem(item, empty);
				if (empty || item == null) {
					setText(null);
					setStyle("");
				} else {
					setText(item);
					setStyle("-fx-font-weight: bold; -fx-opacity: 0.78;");
				}
			}
		});

		TableColumn<StatisticsKpiRow, String> cMetric = new TableColumn<StatisticsKpiRow, String>("Metric");
		cMetric.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().metric()));
		cMetric.setPrefWidth(195);

		TableColumn<StatisticsKpiRow, String> cValue = new TableColumn<StatisticsKpiRow, String>("Value");
		cValue.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().value()));
		cValue.setPrefWidth(135);
		cValue.setCellFactory(col -> new TableCell<StatisticsKpiRow, String>() {
			@Override
			protected void updateItem(String item, boolean empty) {
				super.updateItem(item, empty);
				if (empty || item == null) {
					setText(null);
					setStyle("");
				} else {
					setText(item);
					setStyle("-fx-font-weight: bold;");
				}
			}
		});

		TableColumn<StatisticsKpiRow, String> cDetail = new TableColumn<StatisticsKpiRow, String>("Detail");
		cDetail.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().detail()));
		cDetail.setPrefWidth(320);

		summaryTable.getColumns().addAll(cCat, cMetric, cValue, cDetail);
		summaryTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
	}

	@SuppressWarnings("unchecked")
	private void setupProcessesTable() {
		TableColumn<ProcessStatistics, String> colName = new TableColumn<ProcessStatistics, String>();
		I18n.bind(colName.textProperty(), Language::getName);
		colName.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getProcess().getName()));

		TableColumn<ProcessStatistics, String> colResp = new TableColumn<ProcessStatistics, String>();
		I18n.bind(colResp.textProperty(), Language::getResponseTime);
		colResp.setCellValueFactory(c -> new SimpleStringProperty(
				c.getValue().getResponseTime() < 0 ? "--" : String.valueOf(c.getValue().getResponseTime())));

		colReadyWait = new TableColumn<ProcessStatistics, String>();
		I18n.bind(colReadyWait.textProperty(), Language::getReadyWait);
		colReadyWait.setCellValueFactory(c -> new SimpleStringProperty(
				String.valueOf(c.getValue().getReadyWaitTime())));

		colBlockedWait = new TableColumn<ProcessStatistics, String>();
		I18n.bind(colBlockedWait.textProperty(), Language::getBlockedWait);
		colBlockedWait.setCellValueFactory(c -> new SimpleStringProperty(
				String.valueOf(c.getValue().getBlockedWaitTime())));

		colTurn = new TableColumn<ProcessStatistics, String>();
		I18n.bind(colTurn.textProperty(), Language::getTurnAround);
		colTurn.setCellValueFactory(c -> new SimpleStringProperty(
				c.getValue().getTurnAround() < 0 ? "--" : String.valueOf(c.getValue().getTurnAround())));

		colSlow = new TableColumn<ProcessStatistics, String>();
		I18n.bind(colSlow.textProperty(), Language::getSlowdown);
		colSlow.setCellValueFactory(c -> new SimpleStringProperty(
				c.getValue().getNormalizedTurnAround() < 0
						? "--"
						: FMT.format(c.getValue().getNormalizedTurnAround()) + "x"));

		colCpuPct = new TableColumn<ProcessStatistics, String>();
		I18n.bind(colCpuPct.textProperty(), Language::getCpuUsagePercentage);
		colCpuPct.setCellValueFactory(c -> new SimpleStringProperty(
				FMT.format(c.getValue().getCPUUsagePercent()) + "%"));

		colPre = new TableColumn<ProcessStatistics, String>();
		I18n.bind(colPre.textProperty(), Language::getPreemptions);
		colPre.setCellValueFactory(c -> new SimpleStringProperty(
				String.valueOf(c.getValue().getPreemptions())));

		colDeadline = new TableColumn<ProcessStatistics, String>();
		I18n.bind(colDeadline.textProperty(), Language::getDeadline);
		colDeadline.setCellValueFactory(c -> {
			ProcessStatistics ps = c.getValue();
			if (!ps.isDeadlineConfigured()) {
				return new SimpleStringProperty("--");
			}
			if (ps.getCompletionTick() < 0) {
				return new SimpleStringProperty("D=" + ps.getAbsoluteDeadline() + " (...)");
			}
			String mark = ps.isDeadlineMet() ? Language.getDeadlineMet() : Language.getDeadlineMissed();
			int lateness = ps.getDeadlineLateness();
			String margin = (lateness <= 0 ? "" : "+") + lateness;
			return new SimpleStringProperty(mark + " (" + margin + ")");
		});

		processTable.getColumns().addAll(
				colName, colResp, colReadyWait, colBlockedWait, colTurn, colSlow, colCpuPct, colPre, colDeadline);
		processTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
		processTable.setRowFactory(tv -> {
			TableRow<ProcessStatistics> row = new TableRow<ProcessStatistics>() {
				@Override
				protected void updateItem(ProcessStatistics item, boolean empty) {
					super.updateItem(item, empty);
					if (empty || item == null || item.getProcess() == null || highlightedProcessName == null) {
						setStyle("");
					} else if (highlightedProcessName.equals(item.getProcess().getName())) {
						setStyle("-fx-background-color: rgba(53, 132, 228, 0.22); -fx-font-weight: bold;");
					} else {
						setStyle("");
					}
				}
			};
			row.setOnMouseClicked(e -> {
				if (!row.isEmpty() && row.getItem() != null && row.getItem().getProcess() != null
						&& onProcessSelected != null) {
					onProcessSelected.accept(row.getItem().getProcess().getName());
				}
			});
			return row;
		});
	}

	@SuppressWarnings("unchecked")
	private void setupInsightsTable() {
		insightsTable.setPlaceholder(new javafx.scene.control.Label("Run a simulation to inspect automated diagnostics."));

		TableColumn<DiagnosticFinding, DiagnosticSeverity> cSev = new TableColumn<DiagnosticFinding, DiagnosticSeverity>("Severity");
		cSev.setCellValueFactory(c -> new javafx.beans.property.SimpleObjectProperty<DiagnosticSeverity>(c.getValue().severity()));
		cSev.setPrefWidth(88);
		cSev.setMaxWidth(100);
		cSev.setCellFactory(col -> new TableCell<DiagnosticFinding, DiagnosticSeverity>() {
			@Override
			protected void updateItem(DiagnosticSeverity item, boolean empty) {
				super.updateItem(item, empty);
				if (empty || item == null) {
					setText(null);
					setStyle("");
				} else {
					setText(item.getBadge());
					String color = switch (item) {
					case CRITICAL -> "#dc2626";
					case WARNING -> "#d97706";
					case INFO -> "#2563eb";
					case OK -> "#16a34a";
					};
					setStyle("-fx-font-weight: bold; -fx-text-fill: " + color + ";");
				}
			}
		});

		TableColumn<DiagnosticFinding, String> cCat = new TableColumn<DiagnosticFinding, String>("Category");
		cCat.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().category()));
		cCat.setPrefWidth(120);
		cCat.setMaxWidth(150);

		TableColumn<DiagnosticFinding, String> cTitle = new TableColumn<DiagnosticFinding, String>("Finding & Root Cause");
		cTitle.setCellValueFactory(c -> new SimpleStringProperty(
				c.getValue().title() + " — " + c.getValue().explanation()));
		cTitle.setPrefWidth(320);

		TableColumn<DiagnosticFinding, String> cRec = new TableColumn<DiagnosticFinding, String>("Recommendation");
		cRec.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().recommendation()));
		cRec.setPrefWidth(250);

		TableColumn<DiagnosticFinding, String> cTick = new TableColumn<DiagnosticFinding, String>("Tick");
		cTick.setCellValueFactory(c -> new SimpleStringProperty(
				c.getValue().jumpTick() >= 0 ? "t=" + c.getValue().jumpTick() : "--"));
		cTick.setPrefWidth(68);
		cTick.setMaxWidth(84);
		cTick.setCellFactory(col -> new TableCell<DiagnosticFinding, String>() {
			@Override
			protected void updateItem(String item, boolean empty) {
				super.updateItem(item, empty);
				if (empty || item == null) {
					setText(null);
					setStyle("");
				} else {
					setText(item);
					setStyle(item.startsWith("t=") ? "-fx-font-weight: bold; -fx-text-fill: #3584e4;" : "-fx-opacity: 0.6;");
				}
			}
		});

		insightsTable.getColumns().addAll(cSev, cCat, cTitle, cRec, cTick);
		insightsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
		insightsTable.setRowFactory(tv -> {
			TableRow<DiagnosticFinding> row = new TableRow<DiagnosticFinding>();
			row.itemProperty().addListener((obs, o, n) -> {
				if (n == null) {
					row.setTooltip(null);
				} else {
					String jumpHint = n.jumpTick() >= 0 ? "\n\nClick row to jump to tick " + n.jumpTick() : "";
					row.setTooltip(I18n.tooltip(
							"[" + n.severity().getBadge() + "] " + n.title() + "\n"
									+ n.explanation() + "\n\nRecommendation: " + n.recommendation() + jumpHint));
				}
			});
			row.setOnMouseClicked(e -> {
				if (!row.isEmpty() && row.getItem() != null && row.getItem().jumpTick() >= 0 && onTickSelected != null) {
					onTickSelected.accept(row.getItem().jumpTick());
				}
			});
			return row;
		});
	}

	/**
	 * Registers a callback invoked when the user clicks an Insight row with a jump tick.
	 *
	 * @param listener tick seek handler
	 */
	public void setOnTickSelected(IntConsumer listener) {
		this.onTickSelected = listener;
	}

	/**
	 * Registers a callback invoked when the user clicks a process row in the Processes tab.
	 *
	 * @param listener process highlight handler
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

	/**
	 * Highlights the named process row in the Processes analytics table.
	 *
	 * @param processName process name to highlight, or {@code null} to clear
	 */
	public void setHighlightedProcess(String processName) {
		this.highlightedProcessName = (processName != null && !processName.isBlank()) ? processName : null;
		processTable.refresh();
	}

	/**
	 * Populates the automated Diagnostics / Insights tab and updates its alert count badge.
	 *
	 * @param findings list of diagnostic findings (may be {@code null} or empty)
	 */
	public void updateDiagnostics(List<DiagnosticFinding> findings) {
		if (findings == null || findings.isEmpty()) {
			insightsTable.getItems().clear();
			if (insightsTab != null) {
				insightsTab.setText("Insights");
			}
			return;
		}
		insightsTable.setItems(FXCollections.observableArrayList(findings));
		int alerts = 0;
		for (DiagnosticFinding f : findings) {
			if (f.severity() == DiagnosticSeverity.CRITICAL || f.severity() == DiagnosticSeverity.WARNING) {
				alerts++;
			}
		}
		if (insightsTab != null) {
			insightsTab.setText(alerts > 0 ? "Insights (" + alerts + ")" : "Insights");
		}
		if (!userSelectedTabManually && tabs != null) {
			StatsDefaultTab strategy = uiSettings.getStatsDefaultTab();
			Tab target = switch (strategy) {
			case INSIGHTS -> insightsTab;
			case SUMMARY -> summaryTab;
			case AUTO_ON_ALERTS -> (alerts > 0) ? insightsTab : summaryTab;
			};
			if (target != null && tabs.getSelectionModel().getSelectedItem() != target) {
				programmaticTabChange = true;
				try {
					tabs.getSelectionModel().select(target);
				} finally {
					programmaticTabChange = false;
				}
			}
		}
	}

	/**
	 * Returns whether the Insights diagnostics tab is currently selected.
	 *
	 * @return {@code true} if Insights is active
	 */
	public boolean isInsightsTabSelected() {
		return tabs != null && tabs.getSelectionModel().getSelectedItem() == insightsTab;
	}

	private Node getActiveTabContent() {
		Tab sel = (tabs != null) ? tabs.getSelectionModel().getSelectedItem() : null;
		return (sel != null && sel.getContent() != null) ? sel.getContent() : this;
	}

	private void exportActiveTabPng() {
		Node target = getActiveTabContent();
		Tab sel = (tabs != null) ? tabs.getSelectionModel().getSelectedItem() : null;
		String base = (sel != null && sel.getText() != null)
				? "rainbow-" + sel.getText().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-")
				: "rainbow-statistics";
		try {
			File saved = FxSnapshot.exportPngWithDialog(
					target,
					getScene() != null ? getScene().getWindow() : null,
					"Export Statistics View as PNG",
					base);
			if (saved != null && onStatusMessage != null) {
				onStatusMessage.accept("Exported PNG: " + saved.getName());
			}
		} catch (IOException ex) {
			if (onStatusMessage != null) {
				onStatusMessage.accept("PNG export failed: " + ex.getMessage());
			}
		}
	}

	private void copyActiveTabToClipboard() {
		if (FxSnapshot.copyToClipboard(getActiveTabContent()) && onStatusMessage != null) {
			onStatusMessage.accept("Copied Statistics view image to clipboard");
		}
	}

	/**
	 * Binds persistent {@link UiSettings} and a change listener to this Statistics pane.
	 *
	 * @param settings persistent settings object
	 * @param onChange callback invoked whenever a visualization option changes
	 */
	public void bindSettings(UiSettings settings, Runnable onChange) {
		this.uiSettings = (settings != null) ? settings : new UiSettings();
		this.onSettingsChanged = onChange;
		syncingSettings = true;
		try {
			switch (uiSettings.getStatsColumnPreset()) {
			case BASIC -> optColsBasic.setSelected(true);
			case REALTIME -> optColsRealtime.setSelected(true);
			default -> optColsFull.setSelected(true);
			}
			switch (uiSettings.getStatsDefaultTab()) {
			case SUMMARY -> optTabSummary.setSelected(true);
			case INSIGHTS -> optTabInsights.setSelected(true);
			default -> optTabAuto.setSelected(true);
			}
			optSeriesCpu.setSelected(uiSettings.isStatsShowTurnaroundSeries());
			optSeriesReady.setSelected(uiSettings.isStatsShowWaitSeries());
			optSeriesBlocked.setSelected(uiSettings.isStatsShowResponseSeries());
		} finally {
			syncingSettings = false;
		}
		applyOptionsToUi();
	}

	private void applyOptionsToUi() {
		StatsColumnPreset preset = uiSettings.getStatsColumnPreset();
		if (colReadyWait != null) {
			colReadyWait.setVisible(preset != StatsColumnPreset.REALTIME);
			colBlockedWait.setVisible(preset != StatsColumnPreset.BASIC);
			colTurn.setVisible(preset != StatsColumnPreset.REALTIME);
			colSlow.setVisible(preset == StatsColumnPreset.FULL);
			colCpuPct.setVisible(preset != StatsColumnPreset.REALTIME);
			colPre.setVisible(preset != StatsColumnPreset.BASIC);
			colDeadline.setVisible(preset != StatsColumnPreset.BASIC);
		}
		if (tabs != null && tabs.getSelectionModel().getSelectedItem() == breakdownTab) {
			rebuildBreakdownChart(lastStats);
		} else {
			breakdownDirty = true;
		}
	}

	/**
	 * Clears all KPI summary rows, per-process rows, and chart series.
	 */
	public void clear() {
		lastStats = null;
		lastPriorityProcesses = List.of();
		lastPriorityStates = List.of();
		breakdownDirty = false;
		priorityChartDirty = false;
		userSelectedTabManually = false;
		summaryTable.getItems().clear();
		processTable.getItems().clear();
		insightsTable.getItems().clear();
		if (insightsTab != null) {
			insightsTab.setText("Insights");
		}
		breakdownChart.getData().clear();
		priorityChart.getData().clear();
	}

	/**
	 * Records each process's active priority trajectory across simulation ticks, highlighting
	 * dynamic priority boosts (Windows AutoBoost, Linux PI, ICPP) and decay (macOS XNU, MLFQ).
	 * Uses step-function run-length compression and lazy tab rendering so large workloads
	 * never stall the UI thread.
	 *
	 * @param processes configured processes in the simulation
	 * @param states    per-tick state snapshots executed so far
	 */
	public void updatePriorityHistory(List<SimulatedProcess> processes, List<State> states) {
		this.lastPriorityProcesses = (processes != null) ? processes : List.of();
		this.lastPriorityStates = (states != null) ? states : List.of();
		this.priorityChartDirty = true;
		if (tabs != null && tabs.getSelectionModel().getSelectedItem() == priorityTab) {
			rebuildPriorityChart();
		}
	}

	private void rebuildPriorityChart() {
		priorityChartDirty = false;
		priorityChart.getData().clear();
		if (lastPriorityProcesses.isEmpty() || lastPriorityStates.isEmpty()) {
			return;
		}
		final int maxSeries = 24;
		final int maxTracked = Math.min(lastPriorityProcesses.size(), 128);
		List<SimulatedProcess> candidates = lastPriorityProcesses.subList(0, maxTracked);
		Map<Integer, List<int[]>> compressedByPid = new HashMap<>(maxTracked);
		Map<Integer, Integer> lastValByPid = new HashMap<>(maxTracked);
		Map<Integer, Integer> lastTickByPid = new HashMap<>(maxTracked);
		Map<Integer, Boolean> changedByPid = new HashMap<>(maxTracked);
		for (SimulatedProcess p : candidates) {
			compressedByPid.put(p.getId(), new ArrayList<>());
			changedByPid.put(p.getId(), Boolean.FALSE);
		}

		// Single pass over distinct state intervals (skipping repeated State references in O(1))
		int totalStates = lastPriorityStates.size();
		java.util.Set<Integer> terminatedIds = new java.util.HashSet<>();
		int prevTermSize = 0;
		int t = 0;
		while (t < totalStates) {
			State st = lastPriorityStates.get(t);
			int runEnd = t + 1;
			while (runEnd < totalStates && lastPriorityStates.get(runEnd) == st) {
				runEnd++;
			}
			int endTick = runEnd - 1;
			if (st != null) {
				Map<Integer, Integer> prios = st.getActivePriorities();
				List<SimulatedProcess> termList = st.getTerminated();
				if (termList.size() < prevTermSize) {
					terminatedIds.clear();
					prevTermSize = 0;
				}
				for (int ti = prevTermSize; ti < termList.size(); ti++) {
					SimulatedProcess tp = termList.get(ti);
					if (tp != null) {
						terminatedIds.add(tp.getId());
					}
				}
				prevTermSize = termList.size();
				for (SimulatedProcess p : candidates) {
					Integer pid = p.getId();
					Integer active = prios.get(pid);
					if (active == null) {
						if (t < p.getActivationTime() || terminatedIds.contains(pid)) {
							continue;
						}
						active = Integer.valueOf(p.getInitialPriority());
					}
					int val = active.intValue();
					List<int[]> pts = compressedByPid.get(pid);
					Integer prevValObj = lastValByPid.get(pid);
					if (prevValObj == null) {
						pts.add(new int[] { t, val });
					} else if (val != prevValObj.intValue()) {
						changedByPid.put(pid, Boolean.TRUE);
						int prevTick = lastTickByPid.getOrDefault(pid, -1).intValue();
						if (prevTick >= 0 && prevTick != t - 1) {
							pts.add(new int[] { prevTick, prevValObj.intValue() });
						}
						pts.add(new int[] { t, prevValObj.intValue() });
						pts.add(new int[] { t, val });
					}
					lastValByPid.put(pid, active);
					lastTickByPid.put(pid, Integer.valueOf(endTick));
				}
			}
			t = runEnd;
		}

		List<SimulatedProcess> dynamicProcs = new ArrayList<>();
		List<SimulatedProcess> staticProcs = new ArrayList<>();
		for (SimulatedProcess p : candidates) {
			Integer pid = p.getId();
			Integer lastVal = lastValByPid.get(pid);
			Integer lastTick = lastTickByPid.get(pid);
			if (lastVal != null && lastTick != null) {
				List<int[]> pts = compressedByPid.get(pid);
				if (pts.isEmpty() || pts.get(pts.size() - 1)[0] != lastTick.intValue()) {
					pts.add(new int[] { lastTick.intValue(), lastVal.intValue() });
				}
				if (Boolean.TRUE.equals(changedByPid.get(pid))) {
					dynamicProcs.add(p);
				} else {
					staticProcs.add(p);
				}
			}
		}

		List<SimulatedProcess> chosen = new ArrayList<>(maxSeries);
		for (SimulatedProcess p : dynamicProcs) {
			if (chosen.size() >= maxSeries) {
				break;
			}
			chosen.add(p);
		}
		for (SimulatedProcess p : staticProcs) {
			if (chosen.size() >= maxSeries) {
				break;
			}
			chosen.add(p);
		}
		for (SimulatedProcess p : chosen) {
			List<int[]> pts = compressedByPid.get(p.getId());
			if (pts == null || pts.isEmpty()) {
				continue;
			}
			XYChart.Series<Number, Number> series = new XYChart.Series<Number, Number>();
			series.setName(p.getName());
			for (int[] pt : pts) {
				series.getData().add(new XYChart.Data<Number, Number>(pt[0], pt[1]));
			}
			priorityChart.getData().add(series);
		}
	}

	/**
	 * Updates the Summary KPI table, per-process metrics table, and Time Breakdown stacked chart
	 * from {@code stats}.
	 *
	 * @param stats computed {@link Statistics}, or {@code null} to clear the view
	 */
	public void updateStatistics(Statistics stats) {
		this.lastStats = stats;
		if (stats == null) {
			clear();
			return;
		}
		summaryTable.setItems(FXCollections.observableArrayList(buildStatisticsKpiRows(stats)));
		processTable.setItems(FXCollections.observableArrayList(stats.getProcessesStatistics()));
		breakdownDirty = true;
		if (tabs != null && tabs.getSelectionModel().getSelectedItem() == breakdownTab) {
			rebuildBreakdownChart(stats);
		}
	}

	private static List<StatisticsKpiRow> buildStatisticsKpiRows(Statistics stats) {
		List<StatisticsKpiRow> rows = new ArrayList<>(14);
		List<Double> cores = stats.getPerCoreUtilizationPercent();

		// Efficiency
		String coreDetail = "Idle: " + FMT.format(stats.getCpuIdlePercent()) + "%";
		if (cores.size() > 1) {
			StringBuilder cb = new StringBuilder(coreDetail).append("  |  ");
			for (int c = 0; c < cores.size(); c++) {
				if (c > 0) {
					cb.append(", ");
				}
				cb.append("C").append(c).append(": ").append(FMT.format(cores.get(c))).append('%');
			}
			coreDetail = cb.toString();
		}
		rows.add(new StatisticsKpiRow("Efficiency", Language.getCpuUtilization(),
				FMT.format(stats.getCpuUtilizationPercent()) + "%", coreDetail));
		if (cores.size() > 1) {
			rows.add(new StatisticsKpiRow("Efficiency", "SMP Core Load Balance",
					FMT.format(stats.getCoreLoadBalancePercent()) + "%",
					"Jain's balance across " + cores.size() + " cores (100% = perfectly balanced)"));
		}
		rows.add(new StatisticsKpiRow("Efficiency", Language.getThroughput(),
				FMT.format(stats.getThroughput()) + "%",
				"Completed " + stats.getCompletedProcesses() + " / " + stats.getProcessesStatistics().size()
						+ " processes in " + stats.getTotalSimulatedTicks() + " ticks"));

		// Latency & Tail Latency
		rows.add(new StatisticsKpiRow("Latency", Language.getWaitingTime(),
				"Avg " + FMT.format(stats.getAverageWaitingTime()) + "t",
				"P95: " + stats.getP95WaitingTime() + "t  \u00B7  Max: " + stats.getMaxWaitingTime() + "t"));
		String p95Resp = stats.getP95ResponseTime() >= 0 ? stats.getP95ResponseTime() + "t" : "--";
		String maxResp = stats.getMaxResponseTime() >= 0 ? stats.getMaxResponseTime() + "t" : "--";
		rows.add(new StatisticsKpiRow("Latency", Language.getResponseTime(),
				"Avg " + FMT.format(stats.getAverageResponseTime()) + "t",
				"P95: " + p95Resp + "  \u00B7  Max: " + maxResp));
		String p95Turn = stats.getP95TurnAround() >= 0 ? stats.getP95TurnAround() + "t" : "--";
		rows.add(new StatisticsKpiRow("Latency", Language.getTurnAround(),
				"Avg " + FMT.format(stats.getAverageTurnAround()) + "t",
				"P95: " + p95Turn));
		rows.add(new StatisticsKpiRow("Latency", "Slowdown (Stretch)",
				FMT.format(stats.getAverageSlowdown()) + "x",
				"Max: " + FMT.format(stats.getMaxSlowdown()) + "x  (Turnaround / Execution time)"));

		// Lock Contention
		int totalSplitWait = stats.getTotalReadyWaitTime() + stats.getTotalBlockedWaitTime();
		rows.add(new StatisticsKpiRow("Contention", "Ready vs. Blocked Wait",
				stats.getTotalReadyWaitTime() + "t / " + stats.getTotalBlockedWaitTime() + "t",
				totalSplitWait > 0
						? FMT.format(stats.getBlockedWaitRatioPercent()) + "% of total wait spent blocked on locks"
						: "No waiting recorded"));

		// Fairness
		rows.add(new StatisticsKpiRow("Fairness", Language.getJainsFairness(),
				FMT.format(stats.getJainsFairnessIndex()),
				"Scale 0.00 (unfair) \u2013 1.00 (perfectly fair CPU progress share)"));

		// Overhead
		rows.add(new StatisticsKpiRow("Overhead", Language.getContextSwitches(),
				String.valueOf(stats.getContextSwitches()),
				"Involuntary preemptions: " + stats.getTotalPreemptions()));
		if (cores.size() > 1 || stats.getTotalMigrations() > 0) {
			rows.add(new StatisticsKpiRow("Overhead", "SMP Core Migrations",
					String.valueOf(stats.getTotalMigrations()),
					"Cross-core dispatches"));
		}
		rows.add(new StatisticsKpiRow("Overhead", "Priority-Boost Ticks",
				stats.getPriorityBoostTicks() + "t",
				"Ticks with active priority elevation (PI / ICPP / AutoBoost)"));

		// Real-Time / SLO
		if (stats.getDeadlinesTotal() > 0) {
			rows.add(new StatisticsKpiRow("Real-Time", "Deadlines Met (SLO)",
					stats.getDeadlinesMet() + " / " + stats.getDeadlinesTotal()
							+ " (" + FMT.format(stats.getDeadlineHitRatePercent()) + "%)",
					stats.getMaxDeadlineTardiness() > 0
							? "Max tardiness: +" + stats.getMaxDeadlineTardiness() + "t"
							: "All deadlines met within budget"));
		} else {
			rows.add(new StatisticsKpiRow("Real-Time", "Deadlines Met (SLO)", "--",
					"No explicit deadlines configured"));
		}
		return rows;
	}

	@SuppressWarnings("unchecked")
	private void rebuildBreakdownChart(Statistics stats) {
		breakdownDirty = false;
		breakdownChart.getData().clear();
		if (stats == null) {
			return;
		}
		XYChart.Series<String, Number> cpuSeries = new XYChart.Series<String, Number>();
		cpuSeries.setName("CPU Executed");
		XYChart.Series<String, Number> readySeries = new XYChart.Series<String, Number>();
		readySeries.setName(Language.getReadyWait());
		XYChart.Series<String, Number> blockedSeries = new XYChart.Series<String, Number>();
		blockedSeries.setName(Language.getBlockedWait());

		List<ProcessStatistics> rows = stats.getProcessesStatistics();
		if (rows.size() > 40) {
			rows = new ArrayList<>(rows);
			rows.sort((a, b) -> Integer.compare(
					b.getCPUUsage() + b.getWaitingTime(),
					a.getCPUUsage() + a.getWaitingTime()));
			rows = rows.subList(0, 40);
		}
		for (ProcessStatistics ps : rows) {
			String name = ps.getProcess().getName();
			int cpu = Math.max(0, ps.getCPUUsage());
			int ready = Math.max(0, ps.getReadyWaitTime());
			int blocked = Math.max(0, ps.getBlockedWaitTime());
			int total = cpu + ready + blocked;

			XYChart.Data<String, Number> cpuDatum = new XYChart.Data<String, Number>(name, cpu);
			XYChart.Data<String, Number> readyDatum = new XYChart.Data<String, Number>(name, ready);
			XYChart.Data<String, Number> blockedDatum = new XYChart.Data<String, Number>(name, blocked);

			installBarTooltip(cpuDatum, formatBreakdownTooltip(name, "CPU Executed", cpu, cpu, ready, blocked, total));
			installBarTooltip(readyDatum, formatBreakdownTooltip(name, Language.getReadyWait(), ready, cpu, ready, blocked, total));
			installBarTooltip(blockedDatum, formatBreakdownTooltip(name, Language.getBlockedWait(), blocked, cpu, ready, blocked, total));

			cpuSeries.getData().add(cpuDatum);
			readySeries.getData().add(readyDatum);
			blockedSeries.getData().add(blockedDatum);
		}
		if (optSeriesCpu.isSelected()) {
			breakdownChart.getData().add(cpuSeries);
		}
		if (optSeriesReady.isSelected()) {
			breakdownChart.getData().add(readySeries);
		}
		if (optSeriesBlocked.isSelected()) {
			breakdownChart.getData().add(blockedSeries);
		}
	}

	private static String formatBreakdownTooltip(
			String processName, String segmentLabel, int segmentValue,
			int cpu, int ready, int blocked, int total) {
		double segPct = (total > 0) ? (100.0 * segmentValue / total) : 0.0;
		double cpuPct = (total > 0) ? (100.0 * cpu / total) : 0.0;
		double readyPct = (total > 0) ? (100.0 * ready / total) : 0.0;
		double blockedPct = (total > 0) ? (100.0 * blocked / total) : 0.0;
		return processName + " \u2014 " + segmentLabel + ": " + segmentValue + " ticks (" + FMT.format(segPct) + "%)\n\n"
				+ "CPU Executed: " + cpu + " ticks (" + FMT.format(cpuPct) + "%)\n"
				+ Language.getReadyWait() + ": " + ready + " ticks (" + FMT.format(readyPct) + "%)\n"
				+ Language.getBlockedWait() + ": " + blocked + " ticks (" + FMT.format(blockedPct) + "%)\n"
				+ "Total: " + total + " ticks";
	}

	private static void installBarTooltip(XYChart.Data<String, Number> datum, String text) {
		Tooltip tooltip = I18n.tooltip(text);
		Node existing = datum.getNode();
		if (existing != null) {
			Tooltip.install(existing, tooltip);
		}
		datum.nodeProperty().addListener((obs, oldNode, newNode) -> {
			if (oldNode != null) {
				Tooltip.uninstall(oldNode, tooltip);
			}
			if (newNode != null) {
				Tooltip.install(newNode, tooltip);
			}
		});
	}
}
