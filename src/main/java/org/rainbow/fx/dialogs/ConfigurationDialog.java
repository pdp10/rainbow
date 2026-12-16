package org.rainbow.fx.dialogs;

import java.util.ArrayList;
import java.util.Optional;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import org.rainbow.data.Access;
import org.rainbow.data.Configuration;
import org.rainbow.data.Id;
import org.rainbow.data.NoPreemptiveResource;
import org.rainbow.data.PreemptiveResource;
import org.rainbow.data.Resource;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.config.InputControl;
import org.rainbow.config.RainbowConfig;
import org.rainbow.language.Language;

/**
 * Modular JavaFX configuration editor replacing the legacy Matisse DataInput dialog.
 */
public class ConfigurationDialog extends Dialog<Configuration> {

	/**
	 * Mutable row model pairing a {@link SimulatedProcess} with one {@link Resource}
	 * access request inside {@link ConfigurationDialog}.
	 */
	public static final class AccessEntry {
		SimulatedProcess process;
		Resource resource;
		int requestTime;
		int duration;

		AccessEntry(SimulatedProcess process, Resource resource, int requestTime, int duration) {
			this.process = process;
			this.resource = resource;
			this.requestTime = requestTime;
			this.duration = duration;
		}
	}

	private final ObservableList<SimulatedProcess> processList = FXCollections.observableArrayList();
	private final ObservableList<Resource> resourceList = FXCollections.observableArrayList();
	private final ObservableList<AccessEntry> accessList = FXCollections.observableArrayList();

	private final ComboBox<String> schedCombo = new ComboBox<String>();
	private final ComboBox<String> assignCombo = new ComboBox<String>();
	private final Spinner<Integer> quantumSpinner = new Spinner<Integer>(1, RainbowConfig.getMaxQuantum(), 2);
	private final CheckBox icppCheck = new CheckBox(Language.getICPP());
	private final Label errorLabel = new Label();

	private int processCounter = 0;
	private int resourceCounter = 0;

	/**
	 * Creates a configuration editor dialog pre-populated with {@code existing}, if non-null.
	 *
	 * @param owner    owner window for modality, or {@code null}
	 * @param existing configuration to edit, or {@code null} to create a new one
	 */
	public ConfigurationDialog(Window owner, Configuration existing) {
		initOwner(owner);
		setTitle(Language.getDataInput());
		setResizable(true);
		getDialogPane().setPrefSize(780, 560);

		Id.resetCounter();
		if (existing != null) {
			loadExisting(existing);
		} else {
			schedCombo.getItems().setAll(RainbowConfig.getSchedulingPolicies());
			schedCombo.getSelectionModel().selectFirst();
			assignCombo.getItems().setAll(RainbowConfig.getAssignmentPolicies());
			assignCombo.getSelectionModel().selectFirst();
		}

		TabPane tabs = new TabPane();
		tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
		tabs.getTabs().addAll(
				new Tab(Language.getPolicies(), buildPoliciesTab()),
				new Tab(Language.getProcesses(), buildProcessesTab()),
				new Tab(Language.getResources(), buildResourcesTab()),
				new Tab(Language.getAccessesToResources(), buildAccessesTab()));

		errorLabel.getStyleClass().add("error-label");
		VBox content = new VBox(8, tabs, errorLabel);
		VBox.setVgrow(tabs, Priority.ALWAYS);
		content.setPadding(new Insets(10));
		getDialogPane().setContent(content);

		ButtonType submitType = new ButtonType(Language.getSubmit(), ButtonBar.ButtonData.OK_DONE);
		ButtonType cancelType = new ButtonType(Language.getAbort(), ButtonBar.ButtonData.CANCEL_CLOSE);
		getDialogPane().getButtonTypes().addAll(submitType, cancelType);

		Node submitBtn = getDialogPane().lookupButton(submitType);
		submitBtn.getStyleClass().add("primary-button");

		setResultConverter(btn -> {
			if (btn != submitType) {
				return null;
			}
			return buildConfiguration();
		});
	}

	private void loadExisting(Configuration existing) {
		icppCheck.setSelected(existing.isICPP());
		String[] policies = existing.isICPP()
				? RainbowConfig.getSchedulingPoliciesICPP()
				: RainbowConfig.getSchedulingPolicies();
		schedCombo.getItems().setAll(policies);
		schedCombo.setValue(existing.getSchedulingPolicy());
		if (schedCombo.getValue() == null) {
			schedCombo.getSelectionModel().selectFirst();
		}
		assignCombo.getItems().setAll(RainbowConfig.getAssignmentPolicies());
		assignCombo.setValue(existing.getAssignmentPolicy());
		if (assignCombo.getValue() == null) {
			assignCombo.getSelectionModel().selectFirst();
		}
		int ts = Math.max(1, existing.getTimeSlice());
		quantumSpinner.getValueFactory().setValue(Math.min(ts, RainbowConfig.getMaxQuantum()));

		ArrayList<SimulatedProcess> copiedProcs = new ArrayList<SimulatedProcess>();
		for (SimulatedProcess p : existing.getProcesses()) {
			SimulatedProcess copy = new SimulatedProcess(
					p.getName(), p.getActivationTime(), p.getExecutionTime(), p.getInitialPriority());
			copiedProcs.add(copy);
			processCounter++;
		}
		ArrayList<Resource> copiedRes = new ArrayList<Resource>();
		for (Resource r : existing.getResources()) {
			Resource copy = (r instanceof PreemptiveResource)
					? new PreemptiveResource(r.getName(), r.getMultiplicity())
					: new NoPreemptiveResource(
							r.getName(), r.getMultiplicity(), ((NoPreemptiveResource) r).getCeilingPriority());
			copiedRes.add(copy);
			resourceCounter++;
		}

		for (int i = 0; i < existing.getProcesses().size(); i++) {
			SimulatedProcess orig = existing.getProcesses().get(i);
			SimulatedProcess copyProc = copiedProcs.get(i);
			for (Access a : orig.getAccessesList()) {
				Resource copyRes = findResourceByName(copiedRes, a.getResource().getName());
				if (copyRes != null) {
					accessList.add(new AccessEntry(copyProc, copyRes, a.getRequestTime(), a.getDuration()));
				}
			}
		}

		processList.setAll(copiedProcs);
		resourceList.setAll(copiedRes);
	}

	private static Resource findResourceByName(ArrayList<Resource> list, String name) {
		for (Resource r : list) {
			if (r.getName().equals(name)) {
				return r;
			}
		}
		return null;
	}

	private Node buildPoliciesTab() {
		GridPane grid = new GridPane();
		grid.setHgap(14);
		grid.setVgap(14);
		grid.setPadding(new Insets(18));

		schedCombo.setMaxWidth(Double.MAX_VALUE);
		assignCombo.setMaxWidth(Double.MAX_VALUE);
		quantumSpinner.setEditable(true);
		quantumSpinner.setTooltip(new Tooltip(Language.getOnlyForTimeSharingPoliciesTT()));
		icppCheck.setTooltip(new Tooltip(Language.getICPPTT()));

		grid.addRow(0, new Label(Language.getSchedulingPolicy()), schedCombo);
		grid.addRow(1, new Label(Language.getAssignmentPolicy()), assignCombo);
		grid.addRow(2, new Label(Language.getQuantum()), quantumSpinner);
		grid.addRow(3, new Label(Language.getICPPTT()), icppCheck);

		icppCheck.selectedProperty().addListener((obs, o, isIcpp) -> {
			String prev = schedCombo.getValue();
			String[] items = isIcpp
					? RainbowConfig.getSchedulingPoliciesICPP()
					: RainbowConfig.getSchedulingPolicies();
			schedCombo.getItems().setAll(items);
			if (prev != null && schedCombo.getItems().contains(prev)) {
				schedCombo.setValue(prev);
			} else {
				schedCombo.getSelectionModel().selectFirst();
			}
		});

		schedCombo.valueProperty().addListener((obs, o, pol) -> updateQuantumEnabled(pol));
		updateQuantumEnabled(schedCombo.getValue());
		return grid;
	}

	private void updateQuantumEnabled(String pol) {
		boolean usesQuantum = pol != null && (pol.contains("Round Robin")
				|| pol.contains("Multilevel Feedback"));
		quantumSpinner.setDisable(!usesQuantum);
	}

	@SuppressWarnings("unchecked")
	private Node buildProcessesTab() {
		TableView<SimulatedProcess> table = new TableView<SimulatedProcess>(processList);
		TableColumn<SimulatedProcess, String> cName = new TableColumn<SimulatedProcess, String>(Language.getName());
		cName.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getName()));
		TableColumn<SimulatedProcess, String> cAct = new TableColumn<SimulatedProcess, String>(Language.getActivationTime());
		cAct.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getActivationTime())));
		TableColumn<SimulatedProcess, String> cExec = new TableColumn<SimulatedProcess, String>(Language.getExecutionTime());
		cExec.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getExecutionTime())));
		TableColumn<SimulatedProcess, String> cPrio = new TableColumn<SimulatedProcess, String>(Language.getBasePriority());
		cPrio.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getInitialPriority())));
		table.getColumns().addAll(cName, cAct, cExec, cPrio);
		table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

		TextField nameField = new TextField("P" + processCounter);
		TextField actField = new TextField("0");
		TextField execField = new TextField("5");
		TextField prioField = new TextField("0");

		Button addBtn = new Button(Language.getAdd());
		Button updateBtn = new Button(Language.getModify());
		Button removeBtn = new Button(Language.getRemove());

		table.getSelectionModel().selectedItemProperty().addListener((obs, o, sel) -> {
			if (sel != null) {
				nameField.setText(sel.getName());
				actField.setText(String.valueOf(sel.getActivationTime()));
				execField.setText(String.valueOf(sel.getExecutionTime()));
				prioField.setText(String.valueOf(sel.getInitialPriority()));
			}
		});

		addBtn.setOnAction(e -> {
			if (processList.size() >= RainbowConfig.getMaxProcessesNumber()) {
				errorLabel.setText("Max processes limit reached.");
				return;
			}
			String name = nameField.getText().trim();
			if (name.isEmpty() || processList.stream().anyMatch(p -> p.getName().equals(name))) {
				errorLabel.setText("Process name must be unique and non-empty.");
				return;
			}
			if (InputControl.isProcessWrong(actField.getText().trim(), execField.getText().trim(), prioField.getText().trim())) {
				errorLabel.setText(Language.getER004() + " / " + Language.getER005());
				return;
			}
			processList.add(new SimulatedProcess(
					name,
					Integer.parseInt(actField.getText().trim()),
					Integer.parseInt(execField.getText().trim()),
					Integer.parseInt(prioField.getText().trim())));
			processCounter++;
			nameField.setText("P" + processCounter);
			errorLabel.setText("");
		});

		updateBtn.setOnAction(e -> {
			SimulatedProcess sel = table.getSelectionModel().getSelectedItem();
			if (sel == null) {
				return;
			}
			String name = nameField.getText().trim();
			if (name.isEmpty() || processList.stream().anyMatch(p -> p != sel && p.getName().equals(name))) {
				errorLabel.setText("Process name must be unique and non-empty.");
				return;
			}
			if (InputControl.isProcessWrong(actField.getText().trim(), execField.getText().trim(), prioField.getText().trim())) {
				errorLabel.setText(Language.getER004() + " / " + Language.getER005());
				return;
			}
			sel.setName(name);
			sel.setActivationTime(Integer.parseInt(actField.getText().trim()));
			sel.setExecutionTime(Integer.parseInt(execField.getText().trim()));
			sel.setInitialPriority(Integer.parseInt(prioField.getText().trim()));
			table.refresh();
			errorLabel.setText("");
		});

		removeBtn.setOnAction(e -> {
			SimulatedProcess sel = table.getSelectionModel().getSelectedItem();
			if (sel != null) {
				processList.remove(sel);
				accessList.removeIf(a -> a.process == sel);
				errorLabel.setText("");
			}
		});

		GridPane form = new GridPane();
		form.setHgap(10);
		form.setVgap(8);
		form.addRow(0, new Label(Language.getName()), nameField, new Label(Language.getActivationTime()), actField);
		form.addRow(1, new Label(Language.getExecutionTime()), execField, new Label(Language.getBasePriority()), prioField);
		HBox actions = new HBox(8, addBtn, updateBtn, removeBtn);
		VBox box = new VBox(10, table, form, actions);
		VBox.setVgrow(table, Priority.ALWAYS);
		box.setPadding(new Insets(10));
		return box;
	}

	@SuppressWarnings("unchecked")
	private Node buildResourcesTab() {
		TableView<Resource> table = new TableView<Resource>(resourceList);
		TableColumn<Resource, String> cName = new TableColumn<Resource, String>(Language.getName());
		cName.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getName()));
		TableColumn<Resource, String> cPre = new TableColumn<Resource, String>(Language.getPreemptive());
		cPre.setCellValueFactory(c -> new SimpleStringProperty(
				(c.getValue() instanceof PreemptiveResource) ? Language.getYes() : Language.getNo()));
		TableColumn<Resource, String> cMult = new TableColumn<Resource, String>(Language.getMultiplicity());
		cMult.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getMultiplicity())));
		TableColumn<Resource, String> cCeil = new TableColumn<Resource, String>(Language.getCeilingPriority());
		cCeil.setCellValueFactory(c -> new SimpleStringProperty(
				(c.getValue() instanceof NoPreemptiveResource)
						? String.valueOf(((NoPreemptiveResource) c.getValue()).getCeilingPriority())
						: "--"));
		table.getColumns().addAll(cName, cPre, cMult, cCeil);
		table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

		TextField nameField = new TextField("R" + resourceCounter);
		CheckBox preemptiveBox = new CheckBox(Language.getPreemptive());
		TextField multField = new TextField("1");
		TextField ceilField = new TextField("0");
		preemptiveBox.selectedProperty().addListener((obs, o, isPre) -> ceilField.setDisable(isPre));

		Button addBtn = new Button(Language.getAdd());
		Button removeBtn = new Button(Language.getRemove());

		addBtn.setOnAction(e -> {
			if (resourceList.size() >= RainbowConfig.getMaxResourcesNumber()) {
				errorLabel.setText("Max resources limit reached.");
				return;
			}
			String name = nameField.getText().trim();
			if (name.isEmpty() || resourceList.stream().anyMatch(r -> r.getName().equals(name))) {
				errorLabel.setText("Resource name must be unique and non-empty.");
				return;
			}
			boolean pre = preemptiveBox.isSelected();
			if (pre) {
				if (InputControl.isPreemptiveResourceWrong(multField.getText().trim())) {
					errorLabel.setText(Language.getER007());
					return;
				}
				resourceList.add(new PreemptiveResource(name, Integer.parseInt(multField.getText().trim())));
			} else {
				if (InputControl.isNoPreemptiveResourceWrong(multField.getText().trim(), ceilField.getText().trim())) {
					errorLabel.setText(Language.getER007() + " / " + Language.getER008());
					return;
				}
				resourceList.add(new NoPreemptiveResource(
						name,
						Integer.parseInt(multField.getText().trim()),
						Integer.parseInt(ceilField.getText().trim())));
			}
			resourceCounter++;
			nameField.setText("R" + resourceCounter);
			errorLabel.setText("");
		});

		removeBtn.setOnAction(e -> {
			Resource sel = table.getSelectionModel().getSelectedItem();
			if (sel != null) {
				resourceList.remove(sel);
				accessList.removeIf(a -> a.resource == sel);
				errorLabel.setText("");
			}
		});

		GridPane form = new GridPane();
		form.setHgap(10);
		form.setVgap(8);
		form.addRow(0, new Label(Language.getName()), nameField, preemptiveBox);
		form.addRow(1, new Label(Language.getMultiplicity()), multField,
				new Label(Language.getCeilingPriority()), ceilField);
		HBox actions = new HBox(8, addBtn, removeBtn);
		VBox box = new VBox(10, table, form, actions);
		VBox.setVgrow(table, Priority.ALWAYS);
		box.setPadding(new Insets(10));
		return box;
	}

	@SuppressWarnings("unchecked")
	private Node buildAccessesTab() {
		TableView<AccessEntry> table = new TableView<AccessEntry>(accessList);
		TableColumn<AccessEntry, String> cProc = new TableColumn<AccessEntry, String>(Language.getProcess());
		cProc.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().process.getName()));
		TableColumn<AccessEntry, String> cRes = new TableColumn<AccessEntry, String>(Language.getResource());
		cRes.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().resource.getName()));
		TableColumn<AccessEntry, String> cReq = new TableColumn<AccessEntry, String>(Language.getRequestTime());
		cReq.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().requestTime)));
		TableColumn<AccessEntry, String> cDur = new TableColumn<AccessEntry, String>(Language.getRequestDuration());
		cDur.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().duration)));
		table.getColumns().addAll(cProc, cRes, cReq, cDur);
		table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

		ComboBox<SimulatedProcess> procCombo = new ComboBox<SimulatedProcess>(processList);
		ComboBox<Resource> resCombo = new ComboBox<Resource>(resourceList);
		TextField reqField = new TextField("0");
		TextField durField = new TextField("1");

		Button addBtn = new Button(Language.getAdd());
		Button removeBtn = new Button(Language.getRemove());

		addBtn.setOnAction(e -> {
			SimulatedProcess proc = procCombo.getValue();
			Resource res = resCombo.getValue();
			if (proc == null || res == null) {
				errorLabel.setText("Select both a process and a resource.");
				return;
			}
			if (InputControl.isAccessWrong(
					String.valueOf(proc.getActivationTime()),
					String.valueOf(proc.getExecutionTime()),
					reqField.getText().trim(),
					durField.getText().trim())) {
				errorLabel.setText(Language.getER006() + " / " + Language.getER009());
				return;
			}
			int rt = Integer.parseInt(reqField.getText().trim());
			int dur = Integer.parseInt(durField.getText().trim());

			// Validate against existing accesses for this process using SimulatedProcess rules
			SimulatedProcess probe = new SimulatedProcess(
					proc.getName(), proc.getActivationTime(), proc.getExecutionTime(), proc.getInitialPriority());
			for (AccessEntry entry : accessList) {
				if (entry.process == proc) {
					probe.addNewAccessRequest(entry.resource, entry.requestTime, entry.duration);
				}
			}
			if (!probe.addNewAccessRequest(res, rt, dur)) {
				errorLabel.setText(Language.getER010());
				return;
			}
			accessList.add(new AccessEntry(proc, res, rt, dur));
			errorLabel.setText("");
		});

		removeBtn.setOnAction(e -> {
			AccessEntry sel = table.getSelectionModel().getSelectedItem();
			if (sel != null) {
				accessList.remove(sel);
				errorLabel.setText("");
			}
		});

		GridPane form = new GridPane();
		form.setHgap(10);
		form.setVgap(8);
		form.addRow(0, new Label(Language.getProcess()), procCombo, new Label(Language.getResource()), resCombo);
		form.addRow(1, new Label(Language.getRequestTime()), reqField, new Label(Language.getRequestDuration()), durField);
		HBox actions = new HBox(8, addBtn, removeBtn);
		VBox box = new VBox(10, table, form, actions);
		VBox.setVgrow(table, Priority.ALWAYS);
		box.setPadding(new Insets(10));
		return box;
	}

	private Configuration buildConfiguration() {
		ArrayList<SimulatedProcess> finalProcs = new ArrayList<SimulatedProcess>(processList);
		for (SimulatedProcess p : finalProcs) {
			p.getAccessesList().clear();
		}
		for (AccessEntry entry : accessList) {
			entry.process.addNewAccessRequest(entry.resource, entry.requestTime, entry.duration);
		}
		ArrayList<Resource> finalRes = new ArrayList<Resource>(resourceList);
		int quantum = quantumSpinner.getValue() != null ? quantumSpinner.getValue() : 1;
		Configuration cfg = new Configuration(
				assignCombo.getValue(),
				schedCombo.getValue(),
				finalProcs,
				finalRes,
				quantum);
		cfg.setICPP(icppCheck.isSelected());
		return cfg;
	}

	/**
	 * Shows the modal configuration dialog and returns the resulting configuration if accepted.
	 *
	 * @param owner    owner window for modality
	 * @param existing existing configuration to edit, or {@code null} for a new configuration
	 * @return an {@link Optional} containing the accepted {@link Configuration}, or empty if canceled
	 */
	public static Optional<Configuration> edit(Window owner, Configuration existing) {
		ConfigurationDialog dialog = new ConfigurationDialog(owner, existing);
		return dialog.showAndWait();
	}
}
