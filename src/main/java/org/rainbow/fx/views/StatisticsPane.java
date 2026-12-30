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
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;
import org.rainbow.fx.util.I18n;
import org.rainbow.language.Language;
import org.rainbow.simulation.ProcessStatistics;
import org.rainbow.simulation.Statistics;

/**
 * Modern analytics panel displaying summary KPI cards, a per-process bar chart,
 * and a detailed statistics table.
 */
public class StatisticsPane extends BorderPane {

	private static final DecimalFormat FMT = new DecimalFormat("0.00");

	private final Label throughputVal = new Label("0.00%");
	private final Label avgWaitVal = new Label("0.00");
	private final Label avgRespVal = new Label("0.00");
	private final Label avgTurnVal = new Label("0.00");

	private final CategoryAxis xAxis = new CategoryAxis();
	private final NumberAxis yAxis = new NumberAxis();
	private final BarChart<String, Number> barChart = new BarChart<String, Number>(xAxis, yAxis);

	private final NumberAxis prioXAxis = new NumberAxis();
	private final NumberAxis prioYAxis = new NumberAxis();
	private final LineChart<Number, Number> priorityChart = new LineChart<Number, Number>(prioXAxis, prioYAxis);

	private final TableView<ProcessStatistics> table = new TableView<ProcessStatistics>();

	/**
	 * Creates the Statistics panel combining KPI cards, per-process table, and bar chart.
	 */
	@SuppressWarnings("unchecked")
	public StatisticsPane() {
		setPadding(new Insets(8));

		HBox kpis = new HBox(10,
				kpiCard(Language::getThroughput, throughputVal),
				kpiCard(Language::getAverageWaitingTime, avgWaitVal),
				kpiCard(Language::getAverageResponseTime, avgRespVal),
				kpiCard(Language::getAverageTurnAround, avgTurnVal));
		kpis.setPadding(new Insets(0, 0, 10, 0));
		setTop(kpis);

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

		TableColumn<ProcessStatistics, String> colWait = new TableColumn<ProcessStatistics, String>();
		I18n.bind(colWait.textProperty(), Language::getWaitingTime);
		colWait.setCellValueFactory(c -> new SimpleStringProperty(
				String.valueOf(c.getValue().getWaitingTime())));

		TableColumn<ProcessStatistics, String> colTurn = new TableColumn<ProcessStatistics, String>();
		I18n.bind(colTurn.textProperty(), Language::getTurnAround);
		colTurn.setCellValueFactory(c -> new SimpleStringProperty(
				c.getValue().getTurnAround() < 0 ? "--" : String.valueOf(c.getValue().getTurnAround())));

		TableColumn<ProcessStatistics, String> colCpu = new TableColumn<ProcessStatistics, String>();
		I18n.bind(colCpu.textProperty(), Language::getCpuUsage);
		colCpu.setCellValueFactory(c -> new SimpleStringProperty(
				String.valueOf(c.getValue().getCPUUsage())));

		TableColumn<ProcessStatistics, String> colCpuPct = new TableColumn<ProcessStatistics, String>();
		I18n.bind(colCpuPct.textProperty(), Language::getCpuUsagePercentage);
		colCpuPct.setCellValueFactory(c -> new SimpleStringProperty(
				FMT.format(c.getValue().getCPUUsagePercent()) + "%"));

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
			return new SimpleStringProperty(mark + " (" + ps.getCompletionTick() + "/" + ps.getAbsoluteDeadline() + ")");
		});

		table.getColumns().addAll(colName, colResp, colWait, colTurn, colCpu, colCpuPct, colDeadline);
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
		split.setDividerPositions(0.52);
		setCenter(split);
	}

	private static VBox kpiCard(Supplier<String> titleSupplier, Label valueLabel) {
		Label title = new Label();
		I18n.bind(title.textProperty(), titleSupplier);
		title.getStyleClass().add("kpi-title");
		valueLabel.getStyleClass().add("kpi-value");
		VBox card = new VBox(4, title, valueLabel);
		card.getStyleClass().add("kpi-card");
		HBox.setHgrow(card, Priority.ALWAYS);
		card.setMaxWidth(Double.MAX_VALUE);
		return card;
	}

	/**
	 * Clears all KPI values, table rows, and chart series.
	 */
	public void clear() {
		throughputVal.setText("0.00%");
		avgWaitVal.setText("0.00");
		avgRespVal.setText("0.00");
		avgTurnVal.setText("0.00");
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
						// Step transition for crisp visual jumps on boost/release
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
		throughputVal.setText(FMT.format(stats.getThroughput()) + "%");
		avgWaitVal.setText(FMT.format(stats.getAverageWaitingTime()));
		avgRespVal.setText(FMT.format(stats.getAverageResponseTime()));
		avgTurnVal.setText(FMT.format(stats.getAverageTurnAround()));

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
