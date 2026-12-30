package org.rainbow.fx.dialogs;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import org.rainbow.data.Configuration;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;
import org.rainbow.fx.views.RunningGraphPane;
import org.rainbow.language.Language;
import org.rainbow.simulation.PolicyComparator;
import org.rainbow.simulation.PolicyComparator.ComparisonMode;
import org.rainbow.simulation.PolicyComparator.ComparisonResult;
import org.rainbow.simulation.Simulation;
import org.rainbow.simulation.SimulationListener;
import org.rainbow.simulation.Statistics;

/**
 * Benchmarks the active simulation configuration side-by-side across CPU scheduling policies,
 * resource assignment policies, lock synchronization protocols, or SMP core counts — with
 * one-click Apply Selected and an interactive Visual Gantt Diff (Variant A vs. Variant B).
 */
public class ComparePoliciesDialog extends Dialog<Configuration> {

	private final TableView<ComparisonResult> table = new TableView<ComparisonResult>();
	private final CategoryAxis xAxis = new CategoryAxis();
	private final NumberAxis yAxis = new NumberAxis();
	private final BarChart<String, Number> barChart = new BarChart<String, Number>(xAxis, yAxis);
	private final ComboBox<ComparisonMode> modeCombo = new ComboBox<ComparisonMode>();
	private final Configuration baseConfig;
	private final boolean darkMode;
	private List<ComparisonResult> currentResults = List.of();

	private final ComboBox<String> variantACombo = new ComboBox<String>();
	private final ComboBox<String> variantBCombo = new ComboBox<String>();
	private final RunningGraphPane ganttA = new RunningGraphPane();
	private final RunningGraphPane ganttB = new RunningGraphPane();
	private final Label diffSummaryLabel = new Label();
	private final Slider syncTickSlider = new Slider(0, 1, 0);
	private final Label syncTickLabel = new Label("Tick 0");
	private boolean updatingDiffCombos = false;
	private final ButtonType applyBtnType;

	/**
	 * Opens the Policy Comparison dialog and returns an updated {@link Configuration} if the user
	 * clicks Apply Selected (or double-clicks a benchmark row).
	 *
	 * @param owner      owner window for modality
	 * @param baseConfig active configuration to benchmark
	 * @param darkMode   whether dark theme is active for embedded Gantt diff charts
	 * @return applied variant configuration, or empty if closed without applying
	 */
	public static Optional<Configuration> compareAndApply(
			Window owner, Configuration baseConfig, boolean darkMode) {
		return new ComparePoliciesDialog(owner, baseConfig, darkMode).showAndWait();
	}

	/**
	 * Builds and populates the interactive policy comparison dialog for {@code baseConfig}.
	 *
	 * @param owner      owner window for modality
	 * @param baseConfig active configuration to benchmark
	 */
	public ComparePoliciesDialog(Window owner, Configuration baseConfig) {
		this(owner, baseConfig, false);
	}

	/**
	 * Builds and populates the interactive policy comparison dialog for {@code baseConfig}.
	 *
	 * @param owner      owner window for modality
	 * @param baseConfig active configuration to benchmark
	 * @param darkMode   whether dark theme is active
	 */
	@SuppressWarnings("unchecked")
	public ComparePoliciesDialog(Window owner, Configuration baseConfig, boolean darkMode) {
		this.baseConfig = baseConfig;
		this.darkMode = darkMode;
		initOwner(owner);
		setTitle(Language.getComparePolicies());
		setResizable(true);
		getDialogPane().setPrefSize(1020, 720);

		applyBtnType = new ButtonType(Language.getApplySelected(), ButtonBar.ButtonData.OK_DONE);
		getDialogPane().getButtonTypes().setAll(applyBtnType, ButtonType.CLOSE);

		modeCombo.getItems().setAll(ComparisonMode.values());
		modeCombo.setValue(ComparisonMode.CPU_POLICIES);
		modeCombo.valueProperty().addListener((obs, o, mode) -> refreshTable(baseConfig, mode));

		Button exportCsvBtn = new Button(Language.getExportCsvShort());
		exportCsvBtn.setOnAction(e -> exportReport(true));
		Button exportMdBtn = new Button(Language.getExportMarkdownShort());
		exportMdBtn.setOnAction(e -> exportReport(false));

		TableColumn<ComparisonResult, String> cVariant = new TableColumn<ComparisonResult, String>(Language.getVariantLabel());
		cVariant.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().variant()));
		TableColumn<ComparisonResult, String> cDur = new TableColumn<ComparisonResult, String>(Language.getTicksUnit());
		cDur.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().ticks())));
		TableColumn<ComparisonResult, String> cStat = new TableColumn<ComparisonResult, String>(Language.getState());
		cStat.setCellValueFactory(c -> new SimpleStringProperty(
				c.getValue().deadlock() ? Language.getDeadlock() : Language.getStatusOk()));
		TableColumn<ComparisonResult, String> cThru = new TableColumn<ComparisonResult, String>(Language.getThroughput());
		cThru.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().formattedThroughput()));
		TableColumn<ComparisonResult, String> cWait = new TableColumn<ComparisonResult, String>(Language.getAverageWaitingTime());
		cWait.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().formattedAvgWait()));
		TableColumn<ComparisonResult, String> cResp = new TableColumn<ComparisonResult, String>(Language.getAverageResponseTime());
		cResp.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().formattedAvgResponse()));
		TableColumn<ComparisonResult, String> cTurn = new TableColumn<ComparisonResult, String>(Language.getAverageTurnAround());
		cTurn.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().formattedAvgTurnAround()));
		TableColumn<ComparisonResult, String> cDl = new TableColumn<ComparisonResult, String>(Language.getDeadline());
		cDl.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().formattedDeadlines()));
		table.getColumns().addAll(cVariant, cDur, cStat, cThru, cWait, cResp, cTurn, cDl);
		table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
		table.setRowFactory(tv -> {
			TableRow<ComparisonResult> row = new TableRow<ComparisonResult>();
			row.setOnMouseClicked(ev -> {
				if (ev.getClickCount() == 2 && !row.isEmpty()) {
					Configuration chosen = PolicyComparator.buildVariantConfiguration(
							baseConfig, modeCombo.getValue(), row.getItem().variant());
					if (chosen != null) {
						setResult(chosen);
						close();
					}
				}
			});
			return row;
		});

		barChart.setAnimated(false);
		barChart.setLegendVisible(true);
		xAxis.setLabel(Language.getVariantLabel());
		yAxis.setLabel(Language.getTicksUnit());

		SplitPane benchmarkSplit = new SplitPane(table, barChart);
		benchmarkSplit.setOrientation(Orientation.VERTICAL);
		benchmarkSplit.setDividerPositions(0.46);

		// Visual Gantt Diff tab (Variant A vs. Variant B)
		ganttA.setDarkMode(darkMode);
		ganttB.setDarkMode(darkMode);
		ganttA.setCompactMode(true);
		ganttB.setCompactMode(true);
		ganttA.setOnTickClicked(tick -> syncTickSlider.setValue(tick));
		ganttB.setOnTickClicked(tick -> syncTickSlider.setValue(tick));

		variantACombo.setPrefWidth(260);
		variantBCombo.setPrefWidth(260);
		variantACombo.valueProperty().addListener((obs, o, n) -> {
			if (!updatingDiffCombos) {
				refreshGanttDiff();
			}
		});
		variantBCombo.valueProperty().addListener((obs, o, n) -> {
			if (!updatingDiffCombos) {
				refreshGanttDiff();
			}
		});

		syncTickSlider.setPrefWidth(220);
		syncTickSlider.valueProperty().addListener((obs, o, n) -> {
			int t = (int) Math.round(n.doubleValue());
			ganttA.setCurrentTick(t);
			ganttB.setCurrentTick(t);
			syncTickLabel.setText(Language.getTickWord() + " " + t);
		});

		diffSummaryLabel.setStyle("-fx-font-weight: bold; -fx-font-size: 12px;");
		Region diffSpacer = new Region();
		HBox.setHgrow(diffSpacer, Priority.ALWAYS);
		HBox diffToolbar = new HBox(10,
				new Label("A:"), variantACombo,
				new Label("B:"), variantBCombo,
				diffSpacer, syncTickSlider, syncTickLabel);
		diffToolbar.setAlignment(Pos.CENTER_LEFT);

		Label lblA = new Label("Variant A");
		lblA.setStyle("-fx-font-weight: bold;");
		Label lblB = new Label("Variant B");
		lblB.setStyle("-fx-font-weight: bold;");
		variantACombo.valueProperty().addListener((obs, o, n) -> lblA.setText("A: " + (n != null ? n : "")));
		variantBCombo.valueProperty().addListener((obs, o, n) -> lblB.setText("B: " + (n != null ? n : "")));

		VBox paneA = new VBox(4, lblA, ganttA);
		VBox.setVgrow(ganttA, Priority.ALWAYS);
		VBox paneB = new VBox(4, lblB, ganttB);
		VBox.setVgrow(ganttB, Priority.ALWAYS);
		SplitPane diffSplit = new SplitPane(paneA, paneB);
		diffSplit.setOrientation(Orientation.VERTICAL);
		diffSplit.setDividerPositions(0.5);
		VBox.setVgrow(diffSplit, Priority.ALWAYS);

		VBox diffTabRoot = new VBox(8, diffToolbar, diffSummaryLabel, diffSplit);
		diffTabRoot.setPadding(new Insets(8));

		TabPane tabs = new TabPane(
				new Tab(Language.getStatistics(), benchmarkSplit),
				new Tab(Language.getVisualGanttDiff(), diffTabRoot));
		tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
		VBox.setVgrow(tabs, Priority.ALWAYS);

		Region spacer = new Region();
		HBox.setHgrow(spacer, Priority.ALWAYS);
		HBox controls = new HBox(10,
				new Label(Language.getBenchmarkDimension()), modeCombo, spacer, exportCsvBtn, exportMdBtn);
		controls.setAlignment(Pos.CENTER_LEFT);
		VBox root = new VBox(10, controls, tabs);
		root.setPadding(new Insets(12));
		getDialogPane().setContent(root);

		setResultConverter(btn -> {
			if (btn == applyBtnType) {
				ComparisonResult sel = table.getSelectionModel().getSelectedItem();
				if (sel != null) {
					return PolicyComparator.buildVariantConfiguration(
							baseConfig, modeCombo.getValue(), sel.variant());
				}
			}
			return null;
		});

		table.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> updateApplyButtonState());
		refreshTable(baseConfig, ComparisonMode.CPU_POLICIES);
		updateApplyButtonState();
	}

	private void updateApplyButtonState() {
		javafx.scene.Node btn = getDialogPane().lookupButton(applyBtnType);
		if (btn != null) {
			btn.setDisable(table.getSelectionModel().getSelectedItem() == null);
		}
	}

	@SuppressWarnings("unchecked")
	private void refreshTable(Configuration base, ComparisonMode mode) {
		currentResults = PolicyComparator.evaluateVariants(base, mode);
		table.setItems(FXCollections.observableArrayList(currentResults));
		if (!currentResults.isEmpty()) {
			table.getSelectionModel().selectFirst();
		}

		XYChart.Series<String, Number> waitSeries = new XYChart.Series<String, Number>();
		waitSeries.setName(Language.getAverageWaitingTime());
		XYChart.Series<String, Number> respSeries = new XYChart.Series<String, Number>();
		respSeries.setName(Language.getAverageResponseTime());
		XYChart.Series<String, Number> turnSeries = new XYChart.Series<String, Number>();
		turnSeries.setName(Language.getAverageTurnAround());

		List<String> names = new ArrayList<String>(currentResults.size());
		for (ComparisonResult r : currentResults) {
			names.add(r.variant());
			waitSeries.getData().add(new XYChart.Data<String, Number>(r.variant(), Math.max(0.0, r.averageWaitingTime())));
			respSeries.getData().add(new XYChart.Data<String, Number>(r.variant(), Math.max(0.0, r.averageResponseTime())));
			turnSeries.getData().add(new XYChart.Data<String, Number>(r.variant(), Math.max(0.0, r.averageTurnAround())));
		}
		barChart.getData().setAll(waitSeries, respSeries, turnSeries);

		updatingDiffCombos = true;
		try {
			variantACombo.getItems().setAll(names);
			variantBCombo.getItems().setAll(names);
			if (!names.isEmpty()) {
				String activeMatch = findActiveVariantName(base, mode, names);
				variantACombo.setValue(activeMatch != null ? activeMatch : names.get(0));
				String second = names.get(0);
				for (String n : names) {
					if (!n.equals(variantACombo.getValue())) {
						second = n;
						break;
					}
				}
				variantBCombo.setValue(second);
			}
		} finally {
			updatingDiffCombos = false;
		}
		refreshGanttDiff();
	}

	private static String findActiveVariantName(Configuration base, ComparisonMode mode, List<String> names) {
		String target = switch (mode) {
		case CPU_POLICIES -> base.getSchedulingPolicy();
		case ASSIGNMENT_POLICIES -> base.getAssignmentPolicy();
		case LOCK_PROTOCOLS -> base.getConcurrencyProtocol().getDisplayName();
		case SMP_SCALING -> base.getCpuCores() + (base.getCpuCores() == 1 ? " Core" : " Cores");
		};
		for (String n : names) {
			if (n.equals(target)) {
				return n;
			}
		}
		return null;
	}

	private void refreshGanttDiff() {
		ComparisonMode mode = modeCombo.getValue();
		String nameA = variantACombo.getValue();
		String nameB = variantBCombo.getValue();
		if (mode == null || nameA == null || nameB == null) {
			return;
		}
		Configuration cfgA = PolicyComparator.buildVariantConfiguration(baseConfig, mode, nameA);
		Configuration cfgB = PolicyComparator.buildVariantConfiguration(baseConfig, mode, nameB);
		if (cfgA == null || cfgB == null) {
			return;
		}
		int durA = populateGantt(ganttA, cfgA);
		int durB = populateGantt(ganttB, cfgB);
		int maxDur = Math.max(1, Math.max(durA, durB));
		syncTickSlider.setMax(maxDur);
		syncTickSlider.setValue(maxDur);

		ComparisonResult resA = findResult(nameA);
		ComparisonResult resB = findResult(nameB);
		if (resA != null && resB != null) {
			double dWait = resB.averageWaitingTime() - resA.averageWaitingTime();
			int dTicks = resB.ticks() - resA.ticks();
			diffSummaryLabel.setText(String.format(
					"A (%s): %d ticks, Wait %s, DL %s   |   B (%s): %d ticks, Wait %s, DL %s   |   Delta (B - A): %+d ticks, %+.2f wait",
					resA.variant(), resA.ticks(), resA.formattedAvgWait(), resA.formattedDeadlines(),
					resB.variant(), resB.ticks(), resB.formattedAvgWait(), resB.formattedDeadlines(),
					dTicks, dWait));
		}
	}

	private ComparisonResult findResult(String variant) {
		for (ComparisonResult r : currentResults) {
			if (r.variant().equals(variant)) {
				return r;
			}
		}
		return null;
	}

	private static int populateGantt(RunningGraphPane pane, Configuration cfg) {
		final List<SimulatedProcess> singleTrace = new ArrayList<SimulatedProcess>();
		final List<List<SimulatedProcess>> multiTrace = new ArrayList<List<SimulatedProcess>>();
		final List<State> states = new ArrayList<State>();
		SimulationListener collector = new SimulationListener() {
			@Override
			public void onSimulationReset() {
			}

			@Override
			public void onStateChanged(State state) {
			}

			@Override
			public void onRunningTimelineUpdated(List<SimulatedProcess> executed) {
				singleTrace.clear();
				singleTrace.addAll(executed);
			}

			@Override
			public void onMultiCoreTimelineUpdated(List<List<SimulatedProcess>> perTickRunning) {
				multiTrace.clear();
				multiTrace.addAll(perTickRunning);
			}

			@Override
			public void onStateTimelineUpdated(List<State> timeline) {
				states.clear();
				states.addAll(timeline);
			}

			@Override
			public void onStatisticsUpdated(Statistics statistics) {
			}

			@Override
			public void onSimulationTerminated() {
			}
		};
		Simulation sim = new Simulation(cfg, collector);
		sim.end();
		pane.initialize(sim.getEffectiveConfiguration().getProcesses());
		pane.setTotalDuration(sim.getDuration());
		pane.updateStateTimeline(states);
		if (cfg.getCpuCores() > 1) {
			pane.updateMultiCoreTimeline(multiTrace);
		} else {
			pane.updateTimeline(singleTrace);
		}
		pane.setCurrentTick(sim.getDuration());
		return sim.getDuration();
	}

	private void exportReport(boolean csv) {
		FileChooser chooser = new FileChooser();
		String ext = csv ? ".csv" : ".md";
		chooser.setTitle(csv ? Language.getExportCsvShort() : Language.getExportMarkdownShort());
		chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(
				csv ? "CSV (*.csv)" : "Markdown (*.md)", "*" + ext));
		File chosen = chooser.showSaveDialog(getDialogPane().getScene().getWindow());
		if (chosen == null) {
			return;
		}
		if (!chosen.getName().toLowerCase().endsWith(ext)) {
			chosen = new File(chosen.getAbsolutePath() + ext);
		}
		String content = csv
				? PolicyComparator.toCsv(modeCombo.getValue(), currentResults)
				: PolicyComparator.toMarkdown(modeCombo.getValue(), currentResults);
		try {
			Files.writeString(chosen.toPath(), content, StandardCharsets.UTF_8);
		} catch (IOException ex) {
			new Alert(Alert.AlertType.ERROR, ex.getMessage(), ButtonType.OK).showAndWait();
		}
	}
}
