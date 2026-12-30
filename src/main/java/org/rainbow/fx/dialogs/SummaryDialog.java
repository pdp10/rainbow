package org.rainbow.fx.dialogs;

import java.util.ArrayList;
import java.util.List;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import org.rainbow.data.Access;
import org.rainbow.data.Configuration;
import org.rainbow.data.NoPreemptiveResource;
import org.rainbow.data.PreemptiveResource;
import org.rainbow.data.Resource;
import org.rainbow.data.SchedulingClass;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.io.ConfigurationFileService;
import org.rainbow.language.Language;

/**
 * Displays a read-only summary of the active {@link Configuration}.
 */
public class SummaryDialog extends Dialog<Void> {

	/**
	 * Creates a read-only summary dialog presenting policies, processes, resources, and accesses.
	 *
	 * @param owner owner window for modality
	 * @param conf  configuration to summarize
	 */
	@SuppressWarnings("unchecked")
	public SummaryDialog(Window owner, Configuration conf) {
		initOwner(owner);
		setTitle(Language.getConfigurationSummary());
		setResizable(true);
		getDialogPane().setPrefSize(720, 480);
		getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

		GridPane header = new GridPane();
		header.setHgap(16);
		header.setVgap(6);
		int row = 0;
		if (!conf.getTitle().isEmpty()) {
			header.addRow(row++, boldLabel("Scenario:"), new Label(conf.getTitle()));
		}
		if (!conf.getDescription().isEmpty()) {
			Label desc = new Label(conf.getDescription());
			desc.setWrapText(true);
			header.addRow(row++, boldLabel("Description:"), desc);
		}
		header.addRow(row++, boldLabel(Language.getSchedulingPolicy() + ":"), new Label(conf.getSchedulingPolicy()));
		header.addRow(row++, boldLabel(Language.getAssignmentPolicy() + ":"), new Label(conf.getAssignmentPolicy()));
		header.addRow(row++, boldLabel(Language.getQuantum() + ":"),
				new Label(conf.getTimeSlice() > 0 ? String.valueOf(conf.getTimeSlice()) : "--"));
		header.addRow(row++, boldLabel(Language.getLockProtocol() + ":"),
				new Label(conf.getConcurrencyProtocol().getDisplayName()));
		header.addRow(row++, boldLabel(Language.getCpuCores() + ":"),
				new Label(String.valueOf(conf.getCpuCores())));
		if (conf.getContextSwitchCost() > 0) {
			header.addRow(row++, boldLabel(Language.getContextSwitchCost() + ":"),
					new Label(conf.getContextSwitchCost() + " " + Language.getTicksUnit()));
		}
		if (conf.getMigrationCost() > 0) {
			header.addRow(row++, boldLabel(Language.getMigrationCost() + ":"),
					new Label(conf.getMigrationCost() + " " + Language.getTicksUnit()));
		}
		if (conf.getPeriodicHorizon() > 0) {
			header.addRow(row++, boldLabel(Language.getPeriodicHorizon() + ":"),
					new Label(conf.getPeriodicHorizon() + " " + Language.getTicksUnit()));
		}

		TableView<SimulatedProcess> procTable = new TableView<SimulatedProcess>(
				FXCollections.observableArrayList(conf.getProcesses()));
		TableColumn<SimulatedProcess, String> pName = new TableColumn<SimulatedProcess, String>(Language.getName());
		pName.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getName()));
		TableColumn<SimulatedProcess, String> pAct = new TableColumn<SimulatedProcess, String>(Language.getActivationTime());
		pAct.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getActivationTime())));
		TableColumn<SimulatedProcess, String> pExec = new TableColumn<SimulatedProcess, String>(Language.getExecutionTime());
		pExec.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getExecutionTime())));
		TableColumn<SimulatedProcess, String> pPrio = new TableColumn<SimulatedProcess, String>(Language.getBasePriority());
		pPrio.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getInitialPriority())));
		TableColumn<SimulatedProcess, String> pClass = new TableColumn<SimulatedProcess, String>(Language.getSchedulingClass());
		pClass.setCellValueFactory(c -> new SimpleStringProperty(
				c.getValue().getSchedulingClass() != SchedulingClass.AUTO
						? c.getValue().getSchedulingClass().getDisplayName()
						: "--"));
		TableColumn<SimulatedProcess, String> pDeadline = new TableColumn<SimulatedProcess, String>(Language.getDeadline());
		pDeadline.setCellValueFactory(c -> new SimpleStringProperty(
				c.getValue().hasExplicitDeadline()
						? String.valueOf(c.getValue().getRelativeDeadline())
						: "--"));
		TableColumn<SimulatedProcess, String> pPeriod = new TableColumn<SimulatedProcess, String>(Language.getPeriod());
		pPeriod.setCellValueFactory(c -> new SimpleStringProperty(
				c.getValue().getPeriod() > 0
						? String.valueOf(c.getValue().getPeriod())
						: "--"));
		TableColumn<SimulatedProcess, String> pAffinity = new TableColumn<SimulatedProcess, String>(Language.getCpuAffinity());
		pAffinity.setCellValueFactory(c -> new SimpleStringProperty(
				c.getValue().getCpuAffinity().isEmpty() ? "--" : c.getValue().getCpuAffinity().toString()));
		procTable.getColumns().addAll(pName, pAct, pExec, pPrio, pClass, pDeadline, pPeriod, pAffinity);
		procTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

		TableView<Resource> resTable = new TableView<Resource>(
				FXCollections.observableArrayList(conf.getResources()));
		TableColumn<Resource, String> rName = new TableColumn<Resource, String>(Language.getName());
		rName.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getName()));
		TableColumn<Resource, String> rPre = new TableColumn<Resource, String>(Language.getPreemptive());
		rPre.setCellValueFactory(c -> new SimpleStringProperty(
				(c.getValue() instanceof PreemptiveResource) ? Language.getYes() : Language.getNo()));
		TableColumn<Resource, String> rMult = new TableColumn<Resource, String>(Language.getMultiplicity());
		rMult.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getMultiplicity())));
		TableColumn<Resource, String> rCeil = new TableColumn<Resource, String>(Language.getCeilingPriority());
		rCeil.setCellValueFactory(c -> new SimpleStringProperty(
				(c.getValue() instanceof NoPreemptiveResource)
						? String.valueOf(((NoPreemptiveResource) c.getValue()).getCeilingPriority())
						: "--"));
		resTable.getColumns().addAll(rName, rPre, rMult, rCeil);
		resTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

		List<String[]> accesses = new ArrayList<String[]>();
		for (SimulatedProcess p : conf.getProcesses()) {
			for (Access a : p.getAccessesList()) {
				accesses.add(new String[] {
						p.getName(),
						a.getResource().getName(),
						String.valueOf(a.getRequestTime()),
						String.valueOf(a.getDuration()),
						a.getMode().getToken()
				});
			}
		}
		TableView<String[]> accTable = new TableView<String[]>(FXCollections.observableArrayList(accesses));
		TableColumn<String[], String> aProc = new TableColumn<String[], String>(Language.getProcess());
		aProc.setCellValueFactory(c -> new SimpleStringProperty(c.getValue()[0]));
		TableColumn<String[], String> aRes = new TableColumn<String[], String>(Language.getResource());
		aRes.setCellValueFactory(c -> new SimpleStringProperty(c.getValue()[1]));
		TableColumn<String[], String> aReq = new TableColumn<String[], String>(Language.getRequestTime());
		aReq.setCellValueFactory(c -> new SimpleStringProperty(c.getValue()[2]));
		TableColumn<String[], String> aDur = new TableColumn<String[], String>(Language.getRequestDuration());
		aDur.setCellValueFactory(c -> new SimpleStringProperty(c.getValue()[3]));
		TableColumn<String[], String> aMode = new TableColumn<String[], String>(Language.getAccessMode());
		aMode.setCellValueFactory(c -> new SimpleStringProperty(c.getValue()[4]));
		accTable.getColumns().addAll(aProc, aRes, aReq, aDur, aMode);
		accTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

		String yamlSource = new ConfigurationFileService().toYamlString(conf);
		TextArea yamlArea = new TextArea(yamlSource);
		yamlArea.setEditable(false);
		yamlArea.setStyle("-fx-font-family: 'Monospaced'; -fx-font-size: 12px;");
		VBox.setVgrow(yamlArea, Priority.ALWAYS);

		Label copiedHint = new Label();
		copiedHint.setStyle("-fx-text-fill: #16a34a; -fx-font-size: 11px;");
		Button copyYamlBtn = new Button(Language.getCopyYaml());
		copyYamlBtn.setOnAction(e -> {
			ClipboardContent content = new ClipboardContent();
			content.putString(yamlSource);
			Clipboard.getSystemClipboard().setContent(content);
			copiedHint.setText("Copied!");
		});
		Region yamlSpacer = new Region();
		HBox.setHgrow(yamlSpacer, Priority.ALWAYS);
		HBox yamlBar = new HBox(8, copiedHint, yamlSpacer, copyYamlBtn);
		yamlBar.setAlignment(Pos.CENTER_RIGHT);
		VBox yamlBox = new VBox(8, yamlBar, yamlArea);
		yamlBox.setPadding(new Insets(8));

		TabPane tabs = new TabPane(
				new Tab(Language.getProcesses(), procTable),
				new Tab(Language.getResources(), resTable),
				new Tab(Language.getAccessesToResources(), accTable),
				new Tab(Language.getYamlSource(), yamlBox));
		tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

		VBox root = new VBox(12, header, tabs);
		VBox.setVgrow(tabs, Priority.ALWAYS);
		root.setPadding(new Insets(12));
		getDialogPane().setContent(root);
	}

	private static Label boldLabel(String text) {
		Label label = new Label(text);
		label.setStyle("-fx-font-weight: bold;");
		return label;
	}
}
