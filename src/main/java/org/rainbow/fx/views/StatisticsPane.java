package org.rainbow.fx.views;

import java.text.DecimalFormat;
import java.util.List;
import java.util.function.Supplier;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Label;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;
import org.rainbow.fx.util.I18n;
import org.rainbow.language.Language;
import org.rainbow.simulation.ProcessStatistics;
import org.rainbow.simulation.Statistics;

/**
 * Modern analytics panel displaying summary KPI cards (CPU utilization, throughput,
 * Jain's fairness, context switches, tail latencies, slowdown, and deadline compliance),
 * a detailed per-process metrics table, a metrics bar chart, and an active-priority trajectory chart.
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

	private final Tooltip cpuUtilTip = new Tooltip();
	private final Tooltip switchesTip = new Tooltip();
	private final Tooltip waitTip = new Tooltip();
	private final Tooltip turnTip = new Tooltip();

	private final CategoryAxis xAxis = new CategoryAxis();
	private final NumberAxis yAxis = new NumberAxis();
	private final BarChart<String, Number> barChart = new BarChart<String, Number>(xAxis, yAxis);

	private final NumberAxis prioXAxis = new NumberAxis();
	private final NumberAxis prioYAxis = new NumberAxis();
	private final LineChart<Number, Number> priorityChart = new LineChart<Number, Number>(prioXAxis, prioYAxis);

	private final TableView<ProcessStatistics> table = new TableView<ProcessStatistics>();

	/**
	 * Creates the Statistics panel combining KPI cards, per-process table, metrics chart,
	 * and active-priority timeline chart.
	 */
	@SuppressWarnings("unchecked")
	public StatisticsPane() {
		setPadding(new Insets(8));

		GridPane kpiGrid = new GridPane();
		kpiGrid.setHgap(8);
		kpiGrid.setVgap(8);
		kpiGrid.setPadding(new Insets(0, 0, 10, 0));
		for (int c = 0; c < 4; c++) {
			ColumnConstraints cc = new ColumnConstraints();
			cc.setPercentWidth(25);
			cc.setHgrow(Priority.ALWAYS);
			kpiGrid.getColumnConstraints().add(cc);
		}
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

		kpiGrid.addRow(0, cCpu, cThru, cFair, cSw);
		kpiGrid.addRow(1, cWait, cResp, cTurn, cDl);
		setTop(kpiGrid);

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

		TableColumn<ProcessStatistics, String> colReadyWait = new TableColumn<ProcessStatistics, String>();
		I18n.bind(colReadyWait.textProperty(), Language::getReadyWait);
		colReadyWait.setCellValueFactory(c -> new SimpleStringProperty(
				String.valueOf(c.getValue().getReadyWaitTime())));

		TableColumn<ProcessStatistics, String> colBlockedWait = new TableColumn<ProcessStatistics, String>();
		I18n.bind(colBlockedWait.textProperty(), Language::getBlockedWait);
		colBlockedWait.setCellValueFactory(c -> new SimpleStringProperty(
				String.valueOf(c.getValue().getBlockedWaitTime())));

		TableColumn<ProcessStatistics, String> colTurn = new TableColumn<ProcessStatistics, String>();
		I18n.bind(colTurn.textProperty(), Language::getTurnAround);
		colTurn.setCellValueFactory(c -> new SimpleStringProperty(
				c.getValue().getTurnAround() < 0 ? "--" : String.valueOf(c.getValue().getTurnAround())));

		TableColumn<ProcessStatistics, String> colSlow = new TableColumn<ProcessStatistics, String>();
		I18n.bind(colSlow.textProperty(), Language::getSlowdown);
		colSlow.setCellValueFactory(c -> new SimpleStringProperty(
				c.getValue().getNormalizedTurnAround() < 0
						? "--"
						: FMT.format(c.getValue().getNormalizedTurnAround()) + "x"));

		TableColumn<ProcessStatistics, String> colCpuPct = new TableColumn<ProcessStatistics, String>();
		I18n.bind(colCpuPct.textProperty(), Language::getCpuUsagePercentage);
		colCpuPct.setCellValueFactory(c -> new SimpleStringProperty(
				FMT.format(c.getValue().getCPUUsagePercent()) + "%"));

		TableColumn<ProcessStatistics, String> colPre = new TableColumn<ProcessStatistics, String>();
		I18n.bind(colPre.textProperty(), Language::getPreemptions);
		colPre.setCellValueFactory(c -> new SimpleStringProperty(
				String.valueOf(c.getValue().getPreemptions())));

		TableColumn<ProcessStatistics, String> colDeadline = new TableColumn<ProcessStatistics, String>();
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

		Tab metricsTab = new Tab();
		I18n.bind(metricsTab.textProperty(), Language::getStatistics);
		metricsTab.setContent(barChart);

		Tab priorityTab = new Tab();
		I18n.bind(priorityTab.textProperty(), Language::getPriorityChartTitle);
		priorityTab.setContent(priorityChart);

		TabPane chartTabs = new TabPane(metricsTab, priorityTab);
		chartTabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

		SplitPane split = new SplitPane(table, chartTabs);
		split.setDividerPositions(0.56);
		setCenter(split);
	}

	private static VBox kpiCard(Supplier<String> titleSupplier, Label valueLabel) {
		Label title = new Label();
		I18n.bind(title.textProperty(), titleSupplier);
		title.getStyleClass().add("kpi-title");
		valueLabel.getStyleClass().add("kpi-value");
		VBox card = new VBox(3, title, valueLabel);
		card.getStyleClass().add("kpi-card");
		card.setMaxWidth(Double.MAX_VALUE);
		return card;
	}

	/**
	 * Clears all KPI values, table rows, and chart series.
	 */
	public void clear() {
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
	 * Plots each process's active priority trajectory across simulation ticks, highlighting
	 * dynamic priority boosts (Windows AutoBoost, Linux PI, ICPP) and decay (macOS XNU, MLFQ).
	 *
	 * @param processes configured processes in the simulation
	 * @param states    per-tick state snapshots executed so far
	 */
	public void updatePriorityHistory(List<SimulatedProcess> processes, List<State> states) {
		priorityChart.getData().clear();
		if (processes == null || processes.isEmpty() || states == null || states.isEmpty()) {
			return;
		}
		for (SimulatedProcess p : processes) {
			XYChart.Series<Number, Number> series = new XYChart.Series<Number, Number>();
			series.setName(p.getName());
			int lastVal = Integer.MIN_VALUE;
			for (int t = 0; t < states.size(); t++) {
				State st = states.get(t);
				if (st == null) {
					continue;
				}
				Integer active = st.getActivePriorities().get(p.getId());
				if (active != null) {
					int val = active.intValue();
					if (lastVal != Integer.MIN_VALUE && val != lastVal) {
						series.getData().add(new XYChart.Data<Number, Number>(t, lastVal));
					}
					series.getData().add(new XYChart.Data<Number, Number>(t, val));
					lastVal = val;
				}
			}
			if (!series.getData().isEmpty()) {
				priorityChart.getData().add(series);
			}
		}
	}

	/**
	 * Updates KPI cards, per-process metrics table, and bar chart from {@code stats}.
	 *
	 * @param stats computed {@link Statistics}, or {@code null} to clear the view
	 */
	@SuppressWarnings("unchecked")
	public void updateStatistics(Statistics stats) {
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

		String swText = String.valueOf(stats.getContextSwitches());
		if (stats.getTotalPreemptions() > 0) {
			swText += " (" + stats.getTotalPreemptions() + " pre)";
		}
		switchesVal.setText(swText);
		switchesTip.setText("Context switches: " + stats.getContextSwitches()
				+ "\nInvoluntary preemptions: " + stats.getTotalPreemptions()
				+ "\nSMP core migrations: " + stats.getTotalMigrations()
				+ "\nPriority-boost ticks: " + stats.getPriorityBoostTicks());

		avgWaitVal.setText(FMT.format(stats.getAverageWaitingTime()) + " (max " + stats.getMaxWaitingTime() + ")");
		waitTip.setText("Total ready-queue wait: " + stats.getTotalReadyWaitTime()
				+ " ticks\nTotal lock-blocked wait: " + stats.getTotalBlockedWaitTime() + " ticks");

		String maxR = stats.getMaxResponseTime() >= 0 ? " (max " + stats.getMaxResponseTime() + ")" : "";
		avgRespVal.setText(FMT.format(stats.getAverageResponseTime()) + maxR);

		String sdText = stats.getAverageSlowdown() > 0 ? " (" + FMT.format(stats.getAverageSlowdown()) + "x)" : "";
		avgTurnVal.setText(FMT.format(stats.getAverageTurnAround()) + sdText);
		turnTip.setText("Avg slowdown: " + FMT.format(stats.getAverageSlowdown()) + "x"
				+ "\nMax slowdown: " + FMT.format(stats.getMaxSlowdown()) + "x");

		if (stats.getDeadlinesTotal() > 0) {
			String tardy = stats.getMaxDeadlineTardiness() > 0
					? " (+" + stats.getMaxDeadlineTardiness() + " max)"
					: "";
			deadlinesVal.setText(stats.getDeadlinesMet() + "/" + stats.getDeadlinesTotal()
					+ " (" + FMT.format(stats.getDeadlineHitRatePercent()) + "%)" + tardy);
		} else {
			deadlinesVal.setText("--");
		}

		table.setItems(FXCollections.observableArrayList(stats.getProcessesStatistics()));

		XYChart.Series<String, Number> waitSeries = new XYChart.Series<String, Number>();
		waitSeries.setName(Language.getWaitingTime());
		XYChart.Series<String, Number> respSeries = new XYChart.Series<String, Number>();
		respSeries.setName(Language.getResponseTime());
		XYChart.Series<String, Number> turnSeries = new XYChart.Series<String, Number>();
		turnSeries.setName(Language.getTurnAround());

		for (ProcessStatistics ps : stats.getProcessesStatistics()) {
			String name = ps.getProcess().getName();
			waitSeries.getData().add(new XYChart.Data<String, Number>(name, Math.max(0, ps.getWaitingTime())));
			respSeries.getData().add(new XYChart.Data<String, Number>(name, Math.max(0, ps.getResponseTime())));
			turnSeries.getData().add(new XYChart.Data<String, Number>(name, Math.max(0, ps.getTurnAround())));
		}
		barChart.getData().setAll(waitSeries, respSeries, turnSeries);
	}
}
