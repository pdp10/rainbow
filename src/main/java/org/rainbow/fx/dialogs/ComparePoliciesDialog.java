package org.rainbow.fx.dialogs;

import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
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

	/**
	 * Builds and populates the interactive policy comparison dialog for {@code baseConfig}.
	 *
	 * @param owner      owner window for modality
	 * @param baseConfig active configuration to benchmark
	 */
	@SuppressWarnings("unchecked")
	public ComparePoliciesDialog(Window owner, Configuration baseConfig) {
		initOwner(owner);
		setTitle(Language.getComparePolicies());
		setResizable(true);
		getDialogPane().setPrefSize(900, 520);
		getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

		ComboBox<ComparisonMode> modeCombo = new ComboBox<ComparisonMode>();
		modeCombo.getItems().setAll(ComparisonMode.values());
		modeCombo.setValue(ComparisonMode.CPU_POLICIES);
		modeCombo.valueProperty().addListener((obs, o, mode) -> refreshTable(baseConfig, mode));

		TableColumn<ComparisonResult, String> cVariant = new TableColumn<ComparisonResult, String>(Language.getVariantLabel());
		cVariant.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().variant()));
		TableColumn<ComparisonResult, String> cDur = new TableColumn<ComparisonResult, String>(Language.getTicksUnit());
		cDur.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().ticks())));
		TableColumn<ComparisonResult, String> cStat = new TableColumn<ComparisonResult, String>(Language.getState());
		cStat.setCellValueFactory(c -> new SimpleStringProperty(
				c.getValue().deadlock() ? Language.getDeadlock() : "OK"));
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

		HBox controls = new HBox(10, new Label(Language.getBenchmarkDimension()), modeCombo);
		VBox root = new VBox(12, controls, table);
		VBox.setVgrow(table, Priority.ALWAYS);
		root.setPadding(new Insets(12));
		getDialogPane().setContent(root);

		refreshTable(baseConfig, ComparisonMode.CPU_POLICIES);
	}

	private void refreshTable(Configuration base, ComparisonMode mode) {
		table.setItems(FXCollections.observableArrayList(PolicyComparator.evaluateVariants(base, mode)));
	}
}
