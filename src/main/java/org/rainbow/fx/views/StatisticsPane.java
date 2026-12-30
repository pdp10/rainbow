package org.rainbow.fx.views;

import java.text.DecimalFormat;
import java.util.List;
import java.util.function.Supplier;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.rainbow.config.UiSettings;
import org.rainbow.config.UiSettings.StatsColumnPreset;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;
import org.rainbow.fx.util.FxIcons;
import org.rainbow.fx.util.I18n;
import org.rainbow.language.Language;
import org.rainbow.simulation.ProcessStatistics;
import org.rainbow.simulation.Statistics;

/**
 * Uncluttered analytics panel combining a single slim KPI summary strip with
 * full-width internal tabs for the per-process metrics table, comparison bar chart,
 * and active-priority trajectory chart.
 */
public class StatisticsPane extends BorderPane {

	private static final DecimalFormat FMT = new DecimalFormat("0.00");

	private final Label cpuUtilVal = new Label("0.00%");
	private final Label throughputVal = new Label("0.00%");
	private final Label fairnessVal = new Label("1.00");
	private final Label switchesVal = new Label("0");
	private final Label avgWaitVal = new Label("0.00");
	private final Label avgRespVal = new Label("0.00");
	private final Label avgTurnVal = new Label("0.00");
	private final Label deadlinesVal = new Label("--");

	private final Tooltip cpuUtilTip = I18n.configureTooltip(new Tooltip());
	private final Tooltip switchesTip = I18n.configureTooltip(new Tooltip());
	private final Tooltip waitTip = I18n.configureTooltip(new Tooltip());
	private final Tooltip turnTip = I18n.configureTooltip(new Tooltip());

	private final CategoryAxis xAxis = new CategoryAxis();
	private final NumberAxis yAxis = new NumberAxis();
	private final BarChart<String, Number> barChart = new BarChart<String, Number>(xAxis, yAxis);

	private final NumberAxis prioXAxis = new NumberAxis();
	private final NumberAxis prioYAxis = new NumberAxis();
	private final LineChart<Number, Number> priorityChart = new LineChart<Number, Number>(prioXAxis, prioYAxis);

	private final TableView<ProcessStatistics> table = new TableView<ProcessStatistics>();
	private final HBox kpiCardsBox = new HBox(6);
	private final CheckMenuItem optShowKpi = new CheckMenuItem("Show KPI Summary Strip");
	private final RadioMenuItem optColsFull = new RadioMenuItem("Columns: Full Analytics");
	private final RadioMenuItem optColsBasic = new RadioMenuItem("Columns: Basic OS");
	private final RadioMenuItem optColsRealtime = new RadioMenuItem("Columns: Real-Time / SLO");
	private final CheckMenuItem optSeriesWait = new CheckMenuItem("Chart: Waiting Time");
	private final CheckMenuItem optSeriesResp = new CheckMenuItem("Chart: Response Time");
	private final CheckMenuItem optSeriesTurn = new CheckMenuItem("Chart: Turnaround Time");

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
	private boolean barChartDirty = false;
	private boolean priorityChartDirty = false;
	private Tab metricsTab;
	private Tab priorityTab;
	private TabPane tabs;
	private UiSettings uiSettings = new UiSettings();
	private Runnable onSettingsChanged;
	private boolean syncingSettings = false;

	/**
	 * Creates the Statistics panel with a compact single-row KPI strip and full-width sub-tabs
	 * for Table, Metrics Bar Chart, and Active Priority Over Time.
	 */
	@SuppressWarnings("unchecked")
	public StatisticsPane() {
		setPadding(new Insets(6));

		VBox cCpu = kpiCard(Language::getCpuUtilization, cpuUtilVal);
		Tooltip.install(cCpu, cpuUtilTip);
		VBox cThru = kpiCard(Language::getThroughput, throughputVal);
		VBox cFair = kpiCard(Language::getJainsFairness, fairnessVal);
		VBox cSw = kpiCard(Language::getContextSwitches, switchesVal);
		Tooltip.install(cSw, switchesTip);
		VBox cWait = kpiCard(Language::getAverageWaitingTime, avgWaitVal);
		Tooltip.install(cWait, waitTip);
		VBox cResp = kpiCard(Language::getAverageResponseTime, avgRespVal);
		VBox cTurn = kpiCard(Language::getAverageTurnAround, avgTurnVal);
		Tooltip.install(cTurn, turnTip);
		VBox cDl = kpiCard(Language::getDeadline, deadlinesVal);

		kpiCardsBox.getChildren().addAll(cCpu, cThru, cFair, cSw, cWait, cResp, cTurn, cDl);
		HBox.setHgrow(kpiCardsBox, Priority.ALWAYS);

		optShowKpi.setSelected(true);
		ToggleGroup colGroup = new ToggleGroup();
		optColsFull.setToggleGroup(colGroup);
		optColsBasic.setToggleGroup(colGroup);
		optColsRealtime.setToggleGroup(colGroup);
		optColsFull.setSelected(true);
		optSeriesWait.setSelected(true);
		optSeriesResp.setSelected(true);
		optSeriesTurn.setSelected(true);

		Runnable syncOpts = () -> {
			if (syncingSettings) {
				return;
			}
			uiSettings.setStatsShowKpiStrip(optShowKpi.isSelected());
			if (optColsBasic.isSelected()) {
				uiSettings.setStatsColumnPreset(StatsColumnPreset.BASIC);
			} else if (optColsRealtime.isSelected()) {
				uiSettings.setStatsColumnPreset(StatsColumnPreset.REALTIME);
			} else {
				uiSettings.setStatsColumnPreset(StatsColumnPreset.FULL);
			}
			uiSettings.setStatsShowWaitSeries(optSeriesWait.isSelected());
			uiSettings.setStatsShowResponseSeries(optSeriesResp.isSelected());
			uiSettings.setStatsShowTurnaroundSeries(optSeriesTurn.isSelected());
			applyOptionsToUi();
			if (onSettingsChanged != null) {
				onSettingsChanged.run();
			}
		};
		optShowKpi.setOnAction(e -> syncOpts.run());
		optColsFull.setOnAction(e -> syncOpts.run());
		optColsBasic.setOnAction(e -> syncOpts.run());
		optColsRealtime.setOnAction(e -> syncOpts.run());
		optSeriesWait.setOnAction(e -> syncOpts.run());
		optSeriesResp.setOnAction(e -> syncOpts.run());
		optSeriesTurn.setOnAction(e -> syncOpts.run());

		MenuButton optsBtn = new MenuButton("", FxIcons.vector("gear", 14));
		optsBtn.setFocusTraversable(false);
		optsBtn.setTooltip(I18n.tooltip("Statistics view options"));
		optsBtn.getItems().addAll(
				optShowKpi,
				new SeparatorMenuItem(),
				optColsFull, optColsBasic, optColsRealtime,
				new SeparatorMenuItem(),
				optSeriesWait, optSeriesResp, optSeriesTurn);

		HBox topBar = new HBox(6, kpiCardsBox, optsBtn);
		topBar.setAlignment(Pos.CENTER_RIGHT);
		topBar.setPadding(new Insets(0, 0, 6, 0));
		setTop(topBar);

		barChart.setAnimated(false);
		barChart.setLegendVisible(true);
		I18n.bind(barChart.titleProperty(), Language::getStatisticsOfProcesses);
		I18n.bind(xAxis.labelProperty(), Language::getProcess);
		I18n.bind(yAxis.labelProperty(), Language::getTicksUnit);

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

		table.getColumns().addAll(
				colName, colResp, colReadyWait, colBlockedWait, colTurn, colSlow, colCpuPct, colPre, colDeadline);
		table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

		priorityChart.setAnimated(false);
		priorityChart.setCreateSymbols(false);
		priorityChart.setLegendVisible(true);
		I18n.bind(priorityChart.titleProperty(), Language::getPriorityChartTitle);
		I18n.bind(prioXAxis.labelProperty(), Language::getTickWord);
		I18n.bind(prioYAxis.labelProperty(), Language::getBasePriority);

		Tab tableTab = new Tab();
		I18n.bind(tableTab.textProperty(), Language::getProcesses);
		tableTab.setContent(table);

		metricsTab = new Tab();
		I18n.bind(metricsTab.textProperty(), Language::getStatisticsOfProcesses);
		metricsTab.setContent(barChart);

		priorityTab = new Tab();
		I18n.bind(priorityTab.textProperty(), Language::getPriorityChartTitle);
		priorityTab.setContent(priorityChart);

		tabs = new TabPane(tableTab, metricsTab, priorityTab);
		tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
		tabs.getSelectionModel().selectedItemProperty().addListener((obs, oldTab, newTab) -> {
			if (newTab == metricsTab && barChartDirty) {
				rebuildBarChartSeries(lastStats);
			} else if (newTab == priorityTab && priorityChartDirty) {
				rebuildPriorityChart();
			}
		});
		setCenter(tabs);
	}

	private static VBox kpiCard(Supplier<String> titleSupplier, Label valueLabel) {
		Label title = new Label();
		I18n.bind(title.textProperty(), titleSupplier);
		title.getStyleClass().add("kpi-title");
		valueLabel.getStyleClass().add("kpi-value");
		VBox card = new VBox(2, title, valueLabel);
		card.getStyleClass().add("kpi-card");
		HBox.setHgrow(card, Priority.ALWAYS);
		card.setMinWidth(0);
		card.setMaxWidth(Double.MAX_VALUE);
		return card;
	}

	/**
	 * Binds persistent {@link UiSettings} and a change listener to this Statistics pane.
	 *
	 * @param settings persistent settings object
	 * @param onChange callback invoked whenever the user changes a visualization option
	 */
	public void bindSettings(UiSettings settings, Runnable onChange) {
		this.uiSettings = (settings != null) ? settings : new UiSettings();
		this.onSettingsChanged = onChange;
		syncingSettings = true;
		try {
			optShowKpi.setSelected(uiSettings.isStatsShowKpiStrip());
			switch (uiSettings.getStatsColumnPreset()) {
			case BASIC -> optColsBasic.setSelected(true);
			case REALTIME -> optColsRealtime.setSelected(true);
			default -> optColsFull.setSelected(true);
			}
			optSeriesWait.setSelected(uiSettings.isStatsShowWaitSeries());
			optSeriesResp.setSelected(uiSettings.isStatsShowResponseSeries());
			optSeriesTurn.setSelected(uiSettings.isStatsShowTurnaroundSeries());
		} finally {
			syncingSettings = false;
		}
		applyOptionsToUi();
	}

	private void applyOptionsToUi() {
		boolean showKpi = optShowKpi.isSelected();
		kpiCardsBox.setVisible(showKpi);
		kpiCardsBox.setManaged(showKpi);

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
		if (tabs != null && tabs.getSelectionModel().getSelectedItem() == metricsTab) {
			rebuildBarChartSeries(lastStats);
		} else {
			barChartDirty = true;
		}
	}

	/**
	 * Clears all KPI values, table rows, and chart series.
	 */
	public void clear() {
		lastStats = null;
		lastPriorityProcesses = List.of();
		lastPriorityStates = List.of();
		barChartDirty = false;
		priorityChartDirty = false;
		cpuUtilVal.setText("0.00%");
		throughputVal.setText("0.00%");
		fairnessVal.setText("1.00");
		switchesVal.setText("0");
		avgWaitVal.setText("0.00");
		avgRespVal.setText("0.00");
		avgTurnVal.setText("0.00");
		deadlinesVal.setText("--");
		table.getItems().clear();
		barChart.getData().clear();
		priorityChart.getData().clear();
	}

	/**
	 * Records each process's active priority trajectory across simulation ticks, highlighting
	 * dynamic priority boosts (Windows AutoBoost, Linux PI, ICPP) and decay (macOS XNU, MLFQ).
	 * Uses step-function run-length compression and lazy tab rendering so large workloads
	 * (such as 80+ processes over thousands of ticks) never stall the UI thread.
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
		java.util.List<SimulatedProcess> dynamicProcs = new java.util.ArrayList<SimulatedProcess>();
		java.util.List<SimulatedProcess> staticProcs = new java.util.ArrayList<SimulatedProcess>();
		java.util.Map<Integer, java.util.List<int[]>> compressedByPid = new java.util.HashMap<Integer, java.util.List<int[]>>();

		for (SimulatedProcess p : lastPriorityProcesses) {
			java.util.List<int[]> pts = new java.util.ArrayList<int[]>();
			int lastVal = Integer.MIN_VALUE;
			int lastTick = -1;
			boolean changed = false;
			for (int t = 0; t < lastPriorityStates.size(); t++) {
				State st = lastPriorityStates.get(t);
				if (st == null) {
					continue;
				}
				Integer active = st.getActivePriorities().get(p.getId());
				if (active != null) {
					int val = active.intValue();
					if (lastVal == Integer.MIN_VALUE) {
						pts.add(new int[] { t, val });
					} else if (val != lastVal) {
						changed = true;
						if (lastTick >= 0 && lastTick != t - 1) {
							pts.add(new int[] { lastTick, lastVal });
						}
						pts.add(new int[] { t, lastVal });
						pts.add(new int[] { t, val });
					}
					lastVal = val;
					lastTick = t;
				}
			}
			if (lastVal != Integer.MIN_VALUE && lastTick >= 0) {
				if (pts.isEmpty() || pts.get(pts.size() - 1)[0] != lastTick) {
					pts.add(new int[] { lastTick, lastVal });
				}
				compressedByPid.put(p.getId(), pts);
				if (changed) {
					dynamicProcs.add(p);
				} else {
					staticProcs.add(p);
				}
			}
		}

		java.util.List<SimulatedProcess> chosen = new java.util.ArrayList<SimulatedProcess>(maxSeries);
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
			java.util.List<int[]> pts = compressedByPid.get(p.getId());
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
	 * Updates KPI cards, per-process metrics table, and bar chart from {@code stats}.
	 *
	 * @param stats computed {@link Statistics}, or {@code null} to clear the view
	 */
	@SuppressWarnings("unchecked")
	public void updateStatistics(Statistics stats) {
		this.lastStats = stats;
		if (stats == null) {
			clear();
			return;
		}
		cpuUtilVal.setText(FMT.format(stats.getCpuUtilizationPercent()) + "%");
		List<Double> cores = stats.getPerCoreUtilizationPercent();
		if (cores.size() > 1) {
			StringBuilder tip = new StringBuilder("Per-core utilization:\n");
			for (int c = 0; c < cores.size(); c++) {
				tip.append("Core ").append(c).append(": ").append(FMT.format(cores.get(c))).append("%\n");
			}
			cpuUtilTip.setText(tip.toString().trim());
		} else {
			cpuUtilTip.setText("Active CPU utilization across simulation ticks.");
		}

		throughputVal.setText(FMT.format(stats.getThroughput()) + "%");
		fairnessVal.setText(FMT.format(stats.getJainsFairnessIndex()));

		switchesVal.setText(String.valueOf(stats.getContextSwitches()));
		switchesTip.setText("Context switches: " + stats.getContextSwitches()
				+ "\nInvoluntary preemptions: " + stats.getTotalPreemptions()
				+ "\nSMP core migrations: " + stats.getTotalMigrations()
				+ "\nPriority-boost ticks: " + stats.getPriorityBoostTicks());

		avgWaitVal.setText(FMT.format(stats.getAverageWaitingTime()) + " / " + stats.getMaxWaitingTime());
		waitTip.setText("Avg wait: " + FMT.format(stats.getAverageWaitingTime())
				+ " | Max wait: " + stats.getMaxWaitingTime()
				+ "\nReady-queue wait: " + stats.getTotalReadyWaitTime()
				+ " ticks\nLock-blocked wait: " + stats.getTotalBlockedWaitTime() + " ticks");

		String maxR = stats.getMaxResponseTime() >= 0 ? " / " + stats.getMaxResponseTime() : "";
		avgRespVal.setText(FMT.format(stats.getAverageResponseTime()) + maxR);

		String sdText = stats.getAverageSlowdown() > 0 ? " (" + FMT.format(stats.getAverageSlowdown()) + "x)" : "";
		avgTurnVal.setText(FMT.format(stats.getAverageTurnAround()) + sdText);
		turnTip.setText("Avg turnaround: " + FMT.format(stats.getAverageTurnAround())
				+ "\nAvg slowdown: " + FMT.format(stats.getAverageSlowdown()) + "x"
				+ "\nMax slowdown: " + FMT.format(stats.getMaxSlowdown()) + "x");

		if (stats.getDeadlinesTotal() > 0) {
			String tardy = stats.getMaxDeadlineTardiness() > 0
					? " (+" + stats.getMaxDeadlineTardiness() + ")"
					: "";
			deadlinesVal.setText(stats.getDeadlinesMet() + "/" + stats.getDeadlinesTotal() + tardy);
		} else {
			deadlinesVal.setText("--");
		}

		table.setItems(FXCollections.observableArrayList(stats.getProcessesStatistics()));
		barChartDirty = true;
		if (tabs != null && tabs.getSelectionModel().getSelectedItem() == metricsTab) {
			rebuildBarChartSeries(stats);
		}
	}

	@SuppressWarnings("unchecked")
	private void rebuildBarChartSeries(Statistics stats) {
		barChartDirty = false;
		barChart.getData().clear();
		if (stats == null) {
			return;
		}
		XYChart.Series<String, Number> waitSeries = new XYChart.Series<String, Number>();
		waitSeries.setName(Language.getWaitingTime());
		XYChart.Series<String, Number> respSeries = new XYChart.Series<String, Number>();
		respSeries.setName(Language.getResponseTime());
		XYChart.Series<String, Number> turnSeries = new XYChart.Series<String, Number>();
		turnSeries.setName(Language.getTurnAround());

		List<ProcessStatistics> rows = stats.getProcessesStatistics();
		if (rows.size() > 40) {
			rows = new java.util.ArrayList<ProcessStatistics>(rows);
			rows.sort((a, b) -> Integer.compare(b.getWaitingTime(), a.getWaitingTime()));
			rows = rows.subList(0, 40);
		}
		for (ProcessStatistics ps : rows) {
			String name = ps.getProcess().getName();
			waitSeries.getData().add(new XYChart.Data<String, Number>(name, Math.max(0, ps.getWaitingTime())));
			respSeries.getData().add(new XYChart.Data<String, Number>(name, Math.max(0, ps.getResponseTime())));
			turnSeries.getData().add(new XYChart.Data<String, Number>(name, Math.max(0, ps.getTurnAround())));
		}
		if (optSeriesWait.isSelected()) {
			barChart.getData().add(waitSeries);
		}
		if (optSeriesResp.isSelected()) {
			barChart.getData().add(respSeries);
		}
		if (optSeriesTurn.isSelected()) {
			barChart.getData().add(turnSeries);
		}
	}
}
