/*
 * Rainbow - A simulator for process scheduling algorithms
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */
package org.rainbow.fx.dialogs;

import java.util.ArrayList;
import java.util.Optional;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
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
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import org.rainbow.data.Access;
import org.rainbow.data.AccessMode;
import org.rainbow.data.ConcurrencyProtocol;
import org.rainbow.data.Configuration;
import org.rainbow.data.Id;
import org.rainbow.data.NoPreemptiveResource;
import org.rainbow.data.PeriodicWorkloadExpander;
import org.rainbow.data.PreemptiveResource;
import org.rainbow.data.Resource;
import org.rainbow.data.SchedulingClass;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.config.InputControl;
import org.rainbow.config.RainbowConfig;
import org.rainbow.io.ConfigurationFileService;
import org.rainbow.language.Language;
import org.rainbow.scheduler.PolicyFactory;
import org.rainbow.scheduler.SchedulingPolicyType;
import org.rainbow.scheduler.assignment.AssignmentPolicyType;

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
		AccessMode mode;

		AccessEntry(SimulatedProcess process, Resource resource, int requestTime, int duration, AccessMode mode) {
			this.process = process;
			this.resource = resource;
			this.requestTime = requestTime;
			this.duration = duration;
			this.mode = (mode != null) ? mode : AccessMode.EXCLUSIVE;
		}
	}

	private final ObservableList<SimulatedProcess> processList = FXCollections.observableArrayList();
	private final ObservableList<Resource> resourceList = FXCollections.observableArrayList();
	private final ObservableList<AccessEntry> accessList = FXCollections.observableArrayList();

	private final ComboBox<String> schedCombo = new ComboBox<>();
	private final ComboBox<String> assignCombo = new ComboBox<>();
	private final Spinner<Integer> quantumSpinner = new Spinner<>(1, RainbowConfig.getMaxQuantum(), 2);
	private final Spinner<Integer> coresSpinner = new Spinner<>(1, 16, 1);
	private final TextField horizonField = new TextField("0");
	private final Spinner<Integer> contextSwitchSpinner = new Spinner<>(0, 100, 0);
	private final Spinner<Integer> migrationSpinner = new Spinner<>(0, 100, 0);
	private final ComboBox<ConcurrencyProtocol> protocolCombo = new ComboBox<>();
	private final TextField titleField = new TextField();
	private final TextField descriptionField = new TextField();
	private final TextArea yamlEditorArea = new TextArea();
	private final Label errorLabel = new Label();
	private final ConfigurationFileService yamlService = new ConfigurationFileService();

	private int processCounter = 0;
	private int resourceCounter = 0;
	private String existingCategory = "";

	/**
	 * Creates a configuration editor dialog pre-populated with {@code existing}, if non-null.
	 *
	 * @param owner    owner window for modality, or {@code null}
	 * @param existing configuration to edit, or {@code null} to create a new one
	 */
	public ConfigurationDialog(Window owner, Configuration existing) {
		initOwner(owner);
		if (owner != null && owner.getScene() != null) {
			getDialogPane().getStylesheets().addAll(owner.getScene().getStylesheets());
		}
		setTitle(Language.getDataInput());
		setResizable(true);
		getDialogPane().setPrefSize(780, 560);

		Id.resetCounter();
		protocolCombo.getItems().setAll(ConcurrencyProtocol.values());
		if (existing != null) {
			loadExisting(existing);
		} else {
			protocolCombo.setValue(ConcurrencyProtocol.NONE);
			schedCombo.getItems().setAll(SchedulingPolicyType.selectableDisplayNames());
			schedCombo.getSelectionModel().selectFirst();
			assignCombo.getItems().setAll(AssignmentPolicyType.displayNames());
			assignCombo.getSelectionModel().selectFirst();
		}

		TabPane tabs = new TabPane();
		tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
		Tab yamlTab = new Tab(Language.getYamlEditor(), buildYamlTab());
		tabs.getTabs().addAll(
				new Tab(Language.getPolicies(), buildPoliciesTab()),
				new Tab(Language.getProcesses(), buildProcessesTab()),
				new Tab(Language.getResources(), buildResourcesTab()),
				new Tab(Language.getAccessesToResources(), buildAccessesTab()),
				yamlTab);
		tabs.getSelectionModel().selectedItemProperty().addListener((obs, oldTab, newTab) -> {
			if (newTab == yamlTab) {
				refreshYamlPreview();
			}
		});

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
		accessList.clear();
		processCounter = 0;
		resourceCounter = 0;
		ConcurrencyProtocol proto = existing.getConcurrencyProtocol();
		protocolCombo.setValue(proto);
		titleField.setText(existing.getTitle());
		descriptionField.setText(existing.getDescription());
		existingCategory = existing.getCategory();
		String[] policies = (proto == ConcurrencyProtocol.ICPP)
				? SchedulingPolicyType.icppDisplayNames()
				: SchedulingPolicyType.selectableDisplayNames();
		schedCombo.getItems().setAll(policies);
		schedCombo.setValue(existing.getSchedulingPolicy());
		if (schedCombo.getValue() == null) {
			schedCombo.getSelectionModel().selectFirst();
		}
		assignCombo.getItems().setAll(AssignmentPolicyType.displayNames());
		assignCombo.setValue(existing.getAssignmentPolicy());
		if (assignCombo.getValue() == null) {
			assignCombo.getSelectionModel().selectFirst();
		}
		int ts = Math.max(1, existing.getTimeSlice());
		quantumSpinner.getValueFactory().setValue(Math.min(ts, RainbowConfig.getMaxQuantum()));
		coresSpinner.getValueFactory().setValue(Math.max(1, Math.min(16, existing.getCpuCores())));
		horizonField.setText(String.valueOf(existing.getPeriodicHorizon()));
		contextSwitchSpinner.getValueFactory().setValue(existing.getContextSwitchCost());
		migrationSpinner.getValueFactory().setValue(existing.getMigrationCost());

		ArrayList<SimulatedProcess> copiedProcs = new ArrayList<>();
		for (SimulatedProcess p : existing.getProcesses()) {
			SimulatedProcess copy = new SimulatedProcess(
					p.getName(), p.getActivationTime(), p.getExecutionTime(), p.getInitialPriority());
			copy.setSchedulingClass(p.getSchedulingClass());
			copy.setRelativeDeadline(p.getRelativeDeadline());
			copy.setPeriod(p.getPeriod());
			copy.setRuntimeBudget(p.getRuntimeBudget());
			copy.setCpuAffinity(p.getCpuAffinity());
			copiedProcs.add(copy);
			processCounter++;
		}
		ArrayList<Resource> copiedRes = new ArrayList<>();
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
					accessList.add(new AccessEntry(copyProc, copyRes, a.getRequestTime(), a.getDuration(), a.getMode()));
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
		protocolCombo.setMaxWidth(Double.MAX_VALUE);
		titleField.setPromptText("Optional scenario title");
		descriptionField.setPromptText("Optional workload description");
		quantumSpinner.setEditable(true);
		coresSpinner.setEditable(true);
		contextSwitchSpinner.setEditable(true);
		migrationSpinner.setEditable(true);
		quantumSpinner.setTooltip(org.rainbow.fx.util.I18n.tooltip(Language.getOnlyForTimeSharingPoliciesTT()));
		protocolCombo.setTooltip(org.rainbow.fx.util.I18n.tooltip(Language.getICPPTT()));

		Button autoLcmBtn = new Button("Auto LCM");
		autoLcmBtn.setFocusTraversable(false);
		autoLcmBtn.setTooltip(org.rainbow.fx.util.I18n.tooltip(
				"Compute the least common multiple (LCM) hyperperiod across all periodic tasks (period > 0)"));
		autoLcmBtn.setOnAction(e -> {
			int lcm = PeriodicWorkloadExpander.computeHyperperiod(processList, PeriodicWorkloadExpander.DEFAULT_MAX_HYPERPERIOD);
			if (lcm > 0) {
				horizonField.setText(String.valueOf(lcm));
				errorLabel.setText("");
			} else {
				errorLabel.setText("Define at least one process with Period > 0 in the Processes tab to compute LCM.");
			}
		});
		HBox horizonBox = new HBox(8, horizonField, autoLcmBtn);
		HBox.setHgrow(horizonField, Priority.ALWAYS);

		grid.addRow(0, new Label(Language.getSchedulingPolicy()), schedCombo);
		grid.addRow(1, new Label(Language.getAssignmentPolicy()), assignCombo);
		grid.addRow(2, new Label(Language.getQuantum()), quantumSpinner);
		grid.addRow(3, new Label(Language.getLockProtocol()), protocolCombo);
		grid.addRow(4, new Label(Language.getCpuCores()), coresSpinner);
		grid.addRow(5, new Label(Language.getPeriodicHorizon()), horizonBox);
		grid.addRow(6, new Label(Language.getContextSwitchCost()), contextSwitchSpinner);
		grid.addRow(7, new Label(Language.getMigrationCost()), migrationSpinner);
		grid.addRow(8, new Label(Language.getScenarioTitle()), titleField);
		grid.addRow(9, new Label(Language.getScenarioDescription()), descriptionField);

		protocolCombo.valueProperty().addListener((obs, o, proto) -> {
			String prev = schedCombo.getValue();
			String[] items = (proto == ConcurrencyProtocol.ICPP)
					? SchedulingPolicyType.icppDisplayNames()
					: SchedulingPolicyType.selectableDisplayNames();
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
		quantumSpinner.setDisable(!PolicyFactory.isTimeSharing(pol));
	}

	@SuppressWarnings("unchecked")
	private Node buildProcessesTab() {
		TableView<SimulatedProcess> table = new TableView<>(processList);
		TableColumn<SimulatedProcess, String> cName = new TableColumn<SimulatedProcess, String>(Language.getName());
		cName.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getName()));
		TableColumn<SimulatedProcess, String> cAct = new TableColumn<SimulatedProcess, String>(Language.getActivationTime());
		cAct.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getActivationTime())));
		TableColumn<SimulatedProcess, String> cExec = new TableColumn<SimulatedProcess, String>(Language.getExecutionTime());
		cExec.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getExecutionTime())));
		TableColumn<SimulatedProcess, String> cPrio = new TableColumn<SimulatedProcess, String>(Language.getBasePriority());
		cPrio.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getInitialPriority())));
		TableColumn<SimulatedProcess, String> cClass = new TableColumn<SimulatedProcess, String>(Language.getSchedulingClass());
		cClass.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getSchedulingClass().getDisplayName()));
		TableColumn<SimulatedProcess, String> cDeadline = new TableColumn<SimulatedProcess, String>(Language.getDeadline());
		cDeadline.setCellValueFactory(c -> new SimpleStringProperty(
				c.getValue().hasExplicitDeadline() ? String.valueOf(c.getValue().getRelativeDeadline()) : "--"));
		TableColumn<SimulatedProcess, String> cPeriod = new TableColumn<SimulatedProcess, String>(Language.getPeriod());
		cPeriod.setCellValueFactory(c -> new SimpleStringProperty(
				c.getValue().getPeriod() > 0 ? String.valueOf(c.getValue().getPeriod()) : "--"));
		TableColumn<SimulatedProcess, String> cRuntime = new TableColumn<SimulatedProcess, String>(Language.getRuntimeBudget());
		cRuntime.setCellValueFactory(c -> new SimpleStringProperty(
				c.getValue().getRuntimeBudget() > 0 ? String.valueOf(c.getValue().getRuntimeBudget()) : "--"));
		TableColumn<SimulatedProcess, String> cAffinity = new TableColumn<SimulatedProcess, String>(Language.getCpuAffinity());
		cAffinity.setCellValueFactory(c -> new SimpleStringProperty(formatAffinity(c.getValue().getCpuAffinity())));
		table.getColumns().addAll(cName, cAct, cExec, cPrio, cClass, cDeadline, cPeriod, cRuntime, cAffinity);
		table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

		TextField nameField = new TextField("P" + processCounter);
		TextField actField = new TextField("0");
		TextField execField = new TextField("5");
		TextField prioField = new TextField("0");
		ComboBox<SchedulingClass> classCombo = new ComboBox<>();
		classCombo.getItems().setAll(SchedulingClass.values());
		classCombo.setValue(SchedulingClass.AUTO);
		TextField deadlineField = new TextField("0");
		TextField periodField = new TextField("0");
		TextField runtimeField = new TextField("0");
		TextField affinityField = new TextField("");
		affinityField.setPromptText("0,1 (empty = any)");

		Button addBtn = new Button(Language.getAdd());
		Button updateBtn = new Button(Language.getModify());
		Button removeBtn = new Button(Language.getRemove());

		table.getSelectionModel().selectedItemProperty().addListener((obs, o, sel) -> {
			if (sel != null) {
				nameField.setText(sel.getName());
				actField.setText(String.valueOf(sel.getActivationTime()));
				execField.setText(String.valueOf(sel.getExecutionTime()));
				prioField.setText(String.valueOf(sel.getInitialPriority()));
				classCombo.setValue(sel.getSchedulingClass());
				deadlineField.setText(String.valueOf(sel.getRelativeDeadline()));
				periodField.setText(String.valueOf(sel.getPeriod()));
				runtimeField.setText(String.valueOf(sel.getRuntimeBudget()));
				affinityField.setText(sel.getCpuAffinity().isEmpty() ? "" : formatAffinity(sel.getCpuAffinity()));
			}
		});

		addBtn.setOnAction(e -> {
			if (processList.size() >= RainbowConfig.getMaxProcessesNumber()) {
				errorLabel.setText("Max processes limit reached.");
				return;
			}
			SimulatedProcess added = buildValidatedProcess(null, nameField, actField, execField,
					prioField, classCombo, deadlineField, periodField, runtimeField, affinityField);
			if (added == null) {
				return;
			}
			processList.add(added);
			processCounter++;
			nameField.setText("P" + processCounter);
			errorLabel.setText("");
		});

		updateBtn.setOnAction(e -> {
			SimulatedProcess sel = table.getSelectionModel().getSelectedItem();
			if (sel == null) {
				return;
			}
			SimulatedProcess probe = buildValidatedProcess(sel, nameField, actField, execField,
					prioField, classCombo, deadlineField, periodField, runtimeField, affinityField);
			if (probe == null) {
				return;
			}
			sel.setName(probe.getName());
			sel.setActivationTime(probe.getActivationTime());
			sel.setExecutionTime(probe.getExecutionTime());
			sel.setInitialPriority(probe.getInitialPriority());
			sel.setSchedulingClass(probe.getSchedulingClass());
			sel.setRelativeDeadline(probe.getRelativeDeadline());
			sel.setPeriod(probe.getPeriod());
			sel.setRuntimeBudget(probe.getRuntimeBudget());
			sel.setCpuAffinity(probe.getCpuAffinity());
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
		form.addRow(2, new Label(Language.getSchedulingClass()), classCombo, new Label(Language.getDeadline() + " (0=none)"), deadlineField);
		form.addRow(3, new Label(Language.getPeriod() + " (0=none)"), periodField, new Label(Language.getRuntimeBudget() + " (0=auto)"), runtimeField);
		form.addRow(4, new Label(Language.getCpuAffinity()), affinityField);
		HBox actions = new HBox(8, addBtn, updateBtn, removeBtn);
		VBox box = new VBox(10, table, form, actions);
		VBox.setVgrow(table, Priority.ALWAYS);
		box.setPadding(new Insets(10));
		return box;
	}

	@SuppressWarnings("unchecked")
	private Node buildResourcesTab() {
		TableView<Resource> table = new TableView<>(resourceList);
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
		Button updateBtn = new Button(Language.getModify());
		Button removeBtn = new Button(Language.getRemove());

		table.getSelectionModel().selectedItemProperty().addListener((obs, o, sel) -> {
			if (sel != null) {
				nameField.setText(sel.getName());
				preemptiveBox.setSelected(sel instanceof PreemptiveResource);
				multField.setText(String.valueOf(sel.getMultiplicity()));
				ceilField.setText(sel instanceof NoPreemptiveResource npr
						? String.valueOf(npr.getCeilingPriority())
						: "0");
			}
		});

		addBtn.setOnAction(e -> {
			if (resourceList.size() >= RainbowConfig.getMaxResourcesNumber()) {
				errorLabel.setText("Max resources limit reached.");
				return;
			}
			Resource created = buildValidatedResource(null, nameField, preemptiveBox, multField, ceilField);
			if (created == null) {
				return;
			}
			resourceList.add(created);
			resourceCounter++;
			nameField.setText("R" + resourceCounter);
			errorLabel.setText("");
		});

		updateBtn.setOnAction(e -> {
			int idx = table.getSelectionModel().getSelectedIndex();
			if (idx < 0) {
				return;
			}
			Resource sel = resourceList.get(idx);
			Resource replacement = buildValidatedResource(sel, nameField, preemptiveBox, multField, ceilField);
			if (replacement == null) {
				return;
			}
			resourceList.set(idx, replacement);
			for (AccessEntry entry : accessList) {
				if (entry.resource == sel) {
					entry.resource = replacement;
				}
			}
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
		HBox actions = new HBox(8, addBtn, updateBtn, removeBtn);
		VBox box = new VBox(10, table, form, actions);
		VBox.setVgrow(table, Priority.ALWAYS);
		box.setPadding(new Insets(10));
		return box;
	}

	@SuppressWarnings("unchecked")
	private Node buildAccessesTab() {
		TableView<AccessEntry> table = new TableView<>(accessList);
		TableColumn<AccessEntry, String> cProc = new TableColumn<AccessEntry, String>(Language.getProcess());
		cProc.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().process.getName()));
		TableColumn<AccessEntry, String> cRes = new TableColumn<AccessEntry, String>(Language.getResource());
		cRes.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().resource.getName()));
		TableColumn<AccessEntry, String> cReq = new TableColumn<AccessEntry, String>(Language.getRequestTime());
		cReq.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().requestTime)));
		TableColumn<AccessEntry, String> cDur = new TableColumn<AccessEntry, String>(Language.getRequestDuration());
		cDur.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().duration)));
		TableColumn<AccessEntry, String> cMode = new TableColumn<AccessEntry, String>(Language.getAccessMode());
		cMode.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().mode.getToken()));
		table.getColumns().addAll(cProc, cRes, cReq, cDur, cMode);
		table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

		ComboBox<SimulatedProcess> procCombo = new ComboBox<>(processList);
		ComboBox<Resource> resCombo = new ComboBox<>(resourceList);
		TextField reqField = new TextField("0");
		TextField durField = new TextField("1");
		ComboBox<AccessMode> modeCombo = new ComboBox<>();
		modeCombo.getItems().setAll(AccessMode.values());
		modeCombo.setValue(AccessMode.EXCLUSIVE);

		Button addBtn = new Button(Language.getAdd());
		Button updateBtn = new Button(Language.getModify());
		Button removeBtn = new Button(Language.getRemove());

		table.getSelectionModel().selectedItemProperty().addListener((obs, o, sel) -> {
			if (sel != null) {
				procCombo.setValue(sel.process);
				resCombo.setValue(sel.resource);
				reqField.setText(String.valueOf(sel.requestTime));
				durField.setText(String.valueOf(sel.duration));
				modeCombo.setValue(sel.mode);
			}
		});

		addBtn.setOnAction(e -> {
			AccessEntry entry = validateAccessEntry(null, procCombo.getValue(), resCombo.getValue(),
					reqField.getText().trim(), durField.getText().trim(), modeCombo.getValue());
			if (entry == null) {
				return;
			}
			accessList.add(entry);
			errorLabel.setText("");
		});

		updateBtn.setOnAction(e -> {
			int idx = table.getSelectionModel().getSelectedIndex();
			if (idx < 0) {
				return;
			}
			AccessEntry sel = accessList.get(idx);
			AccessEntry updated = validateAccessEntry(sel, procCombo.getValue(), resCombo.getValue(),
					reqField.getText().trim(), durField.getText().trim(), modeCombo.getValue());
			if (updated == null) {
				return;
			}
			accessList.set(idx, updated);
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
		form.addRow(2, new Label(Language.getAccessMode()), modeCombo);
		HBox actions = new HBox(8, addBtn, updateBtn, removeBtn);
		VBox box = new VBox(10, table, form, actions);
		VBox.setVgrow(table, Priority.ALWAYS);
		box.setPadding(new Insets(10));
		return box;
	}

	private Node buildYamlTab() {
		yamlEditorArea.setStyle("-fx-font-family: monospace; -fx-font-size: 12px;");
		Button applyYamlBtn = new Button(Language.getApplyYaml());
		applyYamlBtn.setOnAction(e -> applyYamlFromEditor());
		Label copiedHint = new Label();
		copiedHint.setStyle("-fx-text-fill: #16a34a; -fx-font-size: 11px;");
		Button copyYamlBtn = new Button(Language.getCopyYaml());
		copyYamlBtn.setOnAction(e -> {
			ClipboardContent content = new ClipboardContent();
			content.putString(yamlEditorArea.getText());
			Clipboard.getSystemClipboard().setContent(content);
			copiedHint.setText("Copied!");
		});
		Region spacer = new Region();
		HBox.setHgrow(spacer, Priority.ALWAYS);
		HBox actions = new HBox(8, applyYamlBtn, copyYamlBtn, copiedHint, spacer);
		actions.setAlignment(Pos.CENTER_LEFT);
		VBox box = new VBox(10, yamlEditorArea, actions);
		VBox.setVgrow(yamlEditorArea, Priority.ALWAYS);
		box.setPadding(new Insets(10));
		return box;
	}

	private void refreshYamlPreview() {
		try {
			Configuration preview = buildConfiguration();
			yamlEditorArea.setText(yamlService.toYamlString(preview));
			errorLabel.setText("");
		} catch (Exception ex) {
			errorLabel.setText(ex.getMessage());
		}
	}

	private void applyYamlFromEditor() {
		try {
			Configuration parsed = yamlService.fromYamlString(yamlEditorArea.getText());
			loadExisting(parsed);
			errorLabel.setText("");
		} catch (Exception ex) {
			errorLabel.setText(ex.getMessage());
		}
	}

	private Configuration buildConfiguration() {
		ArrayList<SimulatedProcess> finalProcs = new ArrayList<>(processList);
		for (SimulatedProcess p : finalProcs) {
			p.getAccessesList().clear();
		}
		for (AccessEntry entry : accessList) {
			entry.process.addNewAccessRequest(entry.resource, entry.requestTime, entry.duration, entry.mode);
		}
		ArrayList<Resource> finalRes = new ArrayList<>(resourceList);
		int quantum = quantumSpinner.getValue() != null ? quantumSpinner.getValue() : 1;
		Configuration cfg = new Configuration(
				assignCombo.getValue(),
				schedCombo.getValue(),
				finalProcs,
				finalRes,
				quantum);
		cfg.setConcurrencyProtocol(protocolCombo.getValue());
		cfg.setCpuCores(coresSpinner.getValue() != null ? coresSpinner.getValue() : 1);
		Integer horizon = parseNonNegative(horizonField.getText().trim());
		cfg.setPeriodicHorizon(horizon != null ? horizon : 0);
		cfg.setContextSwitchCost(contextSwitchSpinner.getValue() != null ? contextSwitchSpinner.getValue() : 0);
		cfg.setMigrationCost(migrationSpinner.getValue() != null ? migrationSpinner.getValue() : 0);
		cfg.setTitle(titleField.getText());
		cfg.setCategory(existingCategory);
		cfg.setDescription(descriptionField.getText());
		return cfg;
	}

	private SimulatedProcess buildValidatedProcess(SimulatedProcess ignoreSelf, TextField nameField,
			TextField actField, TextField execField, TextField prioField,
			ComboBox<SchedulingClass> classCombo, TextField deadlineField,
			TextField periodField, TextField runtimeField, TextField affinityField) {
		String name = nameField.getText().trim();
		if (name.isEmpty() || processList.stream().anyMatch(p -> p != ignoreSelf && p.getName().equals(name))) {
			errorLabel.setText("Process name must be unique and non-empty.");
			return null;
		}
		if (InputControl.isProcessWrong(actField.getText().trim(), execField.getText().trim(), prioField.getText().trim())) {
			errorLabel.setText(Language.getER004() + " / " + Language.getER005());
			return null;
		}
		Integer dl = parseNonNegative(deadlineField.getText().trim());
		Integer period = parseNonNegative(periodField.getText().trim());
		Integer runtime = parseNonNegative(runtimeField.getText().trim());
		if (dl == null || period == null || runtime == null) {
			errorLabel.setText("Deadline, period, and runtime must be non-negative integers.");
			return null;
		}
		java.util.List<Integer> affinity = parseAffinity(affinityField.getText().trim());
		if (affinity == null) {
			errorLabel.setText("CPU affinity must be comma-separated core indices (0..15).");
			return null;
		}
		SimulatedProcess proc = new SimulatedProcess(
				name,
				Integer.parseInt(actField.getText().trim()),
				Integer.parseInt(execField.getText().trim()),
				Integer.parseInt(prioField.getText().trim()));
		proc.setSchedulingClass(classCombo.getValue());
		proc.setRelativeDeadline(dl);
		proc.setPeriod(period);
		proc.setRuntimeBudget(runtime);
		proc.setCpuAffinity(affinity);
		return proc;
	}

	private static java.util.List<Integer> parseAffinity(String text) {
		java.util.List<Integer> cores = new ArrayList<>();
		if (text == null || text.isBlank()) {
			return cores;
		}
		for (String token : text.split("[,\\s]+")) {
			if (token.isBlank()) {
				continue;
			}
			try {
				int idx = Integer.parseInt(token.trim());
				if (idx < 0 || idx > 15) {
					return null;
				}
				if (!cores.contains(idx)) {
					cores.add(idx);
				}
			} catch (NumberFormatException e) {
				return null;
			}
		}
		return cores;
	}

	private static String formatAffinity(java.util.List<Integer> affinity) {
		if (affinity == null || affinity.isEmpty()) {
			return "--";
		}
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < affinity.size(); i++) {
			if (i > 0) {
				sb.append(',');
			}
			sb.append(affinity.get(i));
		}
		return sb.toString();
	}

	private Resource buildValidatedResource(Resource ignoreSelf, TextField nameField,
			CheckBox preemptiveBox, TextField multField, TextField ceilField) {
		String name = nameField.getText().trim();
		if (name.isEmpty() || resourceList.stream().anyMatch(r -> r != ignoreSelf && r.getName().equals(name))) {
			errorLabel.setText("Resource name must be unique and non-empty.");
			return null;
		}
		if (preemptiveBox.isSelected()) {
			if (InputControl.isPreemptiveResourceWrong(multField.getText().trim())) {
				errorLabel.setText(Language.getER007());
				return null;
			}
			return new PreemptiveResource(name, Integer.parseInt(multField.getText().trim()));
		}
		if (InputControl.isNoPreemptiveResourceWrong(multField.getText().trim(), ceilField.getText().trim())) {
			errorLabel.setText(Language.getER007() + " / " + Language.getER008());
			return null;
		}
		return new NoPreemptiveResource(
				name,
				Integer.parseInt(multField.getText().trim()),
				Integer.parseInt(ceilField.getText().trim()));
	}

	private AccessEntry validateAccessEntry(AccessEntry ignoreSelf, SimulatedProcess proc, Resource res,
			String reqText, String durText, AccessMode mode) {
		if (proc == null || res == null) {
			errorLabel.setText("Select both a process and a resource.");
			return null;
		}
		if (InputControl.isAccessWrong(
				String.valueOf(proc.getActivationTime()),
				String.valueOf(proc.getExecutionTime()),
				reqText, durText)) {
			errorLabel.setText(Language.getER006() + " / " + Language.getER009());
			return null;
		}
		int rt = Integer.parseInt(reqText);
		int dur = Integer.parseInt(durText);
		SimulatedProcess probe = new SimulatedProcess(
				proc.getName(), proc.getActivationTime(), proc.getExecutionTime(), proc.getInitialPriority());
		for (AccessEntry entry : accessList) {
			if (entry != ignoreSelf && entry.process == proc) {
				probe.addNewAccessRequest(entry.resource, entry.requestTime, entry.duration, entry.mode);
			}
		}
		if (!probe.addNewAccessRequest(res, rt, dur, mode)) {
			errorLabel.setText(Language.getER010());
			return null;
		}
		return new AccessEntry(proc, res, rt, dur, mode);
	}

	private static Integer parseNonNegative(String text) {
		if (text == null || text.isEmpty()) {
			return Integer.valueOf(0);
		}
		try {
			int parsed = Integer.parseInt(text);
			return parsed >= 0 ? Integer.valueOf(parsed) : null;
		} catch (NumberFormatException e) {
			return null;
		}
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
