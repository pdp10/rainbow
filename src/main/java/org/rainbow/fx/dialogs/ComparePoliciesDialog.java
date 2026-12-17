package org.rainbow.fx.dialogs;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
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
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import org.rainbow.data.Configuration;
import org.rainbow.language.Language;
import org.rainbow.simulation.PolicyComparator;
import org.rainbow.simulation.PolicyComparator.ComparisonMode;
import org.rainbow.simulation.PolicyComparator.ComparisonResult;

/**
 * Benchmarks the active simulation configuration side-by-side across CPU scheduling policies,
 * resource assignment policies, lock synchronization protocols, or SMP core counts.
 */
public class ComparePoliciesDialog extends Dialog<Void> {

	private final TableView<ComparisonResult> table = new TableView<ComparisonResult>();
	private final CategoryAxis xAxis = new CategoryAxis();
	private final NumberAxis yAxis = new NumberAxis();
	private final BarChart<String, Number> barChart = new BarChart<String, Number>(xAxis, yAxis);
	private final ComboBox<ComparisonMode> modeCombo = new ComboBox<ComparisonMode>();
	private final Configuration baseConfig;
	private List<ComparisonResult> currentResults = List.of();

	/**
	 * Builds and populates the interactive policy comparison dialog for {@code baseConfig}.
	 *
	 * @param owner      owner window for modality
	 * @param baseConfig active configuration to benchmark
	 */
	@SuppressWarnings("unchecked")
	public ComparePoliciesDialog(Window owner, Configuration baseConfig) {
		this.baseConfig = baseConfig;
		initOwner(owner);
		setTitle(Language.getComparePolicies());
		setResizable(true);
		getDialogPane().setPrefSize(940, 680);
		getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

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

		barChart.setAnimated(false);
		barChart.setLegendVisible(true);
		xAxis.setLabel(Language.getVariantLabel());
		yAxis.setLabel(Language.getTicksUnit());

		SplitPane split = new SplitPane(table, barChart);
		split.setOrientation(Orientation.VERTICAL);
		split.setDividerPositions(0.46);

		Region spacer = new Region();
		HBox.setHgrow(spacer, Priority.ALWAYS);
		HBox controls = new HBox(10,
				new Label(Language.getBenchmarkDimension()), modeCombo, spacer, exportCsvBtn, exportMdBtn);
		controls.setAlignment(Pos.CENTER_LEFT);
		VBox root = new VBox(12, controls, split);
		VBox.setVgrow(split, Priority.ALWAYS);
		root.setPadding(new Insets(12));
		getDialogPane().setContent(root);

		refreshTable(baseConfig, ComparisonMode.CPU_POLICIES);
	}

	@SuppressWarnings("unchecked")
	private void refreshTable(Configuration base, ComparisonMode mode) {
		currentResults = PolicyComparator.evaluateVariants(base, mode);
		table.setItems(FXCollections.observableArrayList(currentResults));

		XYChart.Series<String, Number> waitSeries = new XYChart.Series<String, Number>();
		waitSeries.setName(Language.getAverageWaitingTime());
		XYChart.Series<String, Number> respSeries = new XYChart.Series<String, Number>();
		respSeries.setName(Language.getAverageResponseTime());
		XYChart.Series<String, Number> turnSeries = new XYChart.Series<String, Number>();
		turnSeries.setName(Language.getAverageTurnAround());

		for (ComparisonResult r : currentResults) {
			waitSeries.getData().add(new XYChart.Data<String, Number>(r.variant(), Math.max(0.0, r.averageWaitingTime())));
			respSeries.getData().add(new XYChart.Data<String, Number>(r.variant(), Math.max(0.0, r.averageResponseTime())));
			turnSeries.getData().add(new XYChart.Data<String, Number>(r.variant(), Math.max(0.0, r.averageTurnAround())));
		}
		barChart.getData().setAll(waitSeries, respSeries, turnSeries);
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
