/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */
package org.rainbow.fx.dialogs;

import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Slider;
import javafx.scene.control.Spinner;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextArea;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import org.rainbow.config.RainbowConfig;
import org.rainbow.data.ConcurrencyProtocol;
import org.rainbow.data.Configuration;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.fx.util.I18n;
import org.rainbow.scheduler.SchedulingPolicyType;
import org.rainbow.scheduler.assignment.AssignmentPolicyType;
import org.rainbow.simulation.ArrivalDistribution;
import org.rainbow.simulation.DistributionWorkloadGenerator;
import org.rainbow.simulation.DistributionWorkloadSpec;
import org.rainbow.simulation.ServiceDistribution;
import org.rainbow.simulation.WorkloadGenerator;
import org.rainbow.simulation.WorkloadPreset;

/**
 * Interactive wizard for generating reproducible, seed-based synthetic workloads either from
 * 7 curated OS archetypes ({@link WorkloadGenerator}) or from statistical queueing-theory
 * arrival, service-time, and Zipfian lock-contention distributions
 * ({@link DistributionWorkloadGenerator}).
 */
public class WorkloadGeneratorDialog extends Dialog<Configuration> {

	private static final int MAX_PREVIEW_PROCESSES = 100;

	private final TabPane modeTabs = new TabPane();
	private final Tab presetsTab = new Tab("Curated Presets");
	private final Tab distributionsTab = new Tab("Statistical Distributions");

	// Tab 1: Curated Presets controls
	private final ComboBox<WorkloadPreset> presetCombo = new ComboBox<>();
	private final Label presetDescLabel = new Label();
	private final Spinner<Integer> seedSpinner = new Spinner<>(1, 999999, 42, 1);
	private final Spinner<Integer> procsSpinner = new Spinner<>(
			3, Math.max(3, RainbowConfig.getMaxProcessesNumber()), 6, 1);
	private final Spinner<Integer> resourcesSpinner = new Spinner<>(
			0, Math.max(1, RainbowConfig.getMaxResourcesNumber()), 0, 1);
	private final Label resourcesRowLabel = formLabel("Resources (0=Auto):");
	private final HBox resourcesBox;
	private final Spinner<Integer> coresSpinner = new Spinner<>(1, 16, 1, 1);
	private final Slider utilSlider = new Slider(0.40, 1.25, 0.85);
	private final Label utilValueLabel = new Label("0.85");
	private final Label utilRowLabel = formLabel("Target Utilization (U):");
	private final VBox utilBox;

	// Tab 2: Statistical Distributions controls
	private final Spinner<Integer> distSeedSpinner = new Spinner<>(1, 999999, 42, 1);
	private final Spinner<Integer> distProcsSpinner = new Spinner<>(
			1, Math.max(1, RainbowConfig.getMaxProcessesNumber()), 24, 1);
	private final Spinner<Integer> distResourcesSpinner = new Spinner<>(
			0, Math.max(0, RainbowConfig.getMaxResourcesNumber()), 4, 1);
	private final Spinner<Integer> distCoresSpinner = new Spinner<>(1, 16, 2, 1);
	private final ComboBox<String> distPolicyCombo = new ComboBox<>();
	private final ComboBox<String> distAssignCombo = new ComboBox<>();
	private final ComboBox<ConcurrencyProtocol> distProtocolCombo = new ComboBox<>();
	private final Spinner<Integer> distQuantumSpinner = new Spinner<>(
			1, Math.max(1, RainbowConfig.getMaxQuantum()), 4, 1);
	private final ComboBox<ArrivalDistribution> arrivalDistCombo = new ComboBox<>();
	private final Label arrivalDescLabel = hintLabel("");
	private final Spinner<Double> arrivalRateSpinner = new Spinner<>(0.01, 20.0, 0.20, 0.05);
	private final ComboBox<ServiceDistribution> serviceDistCombo = new ComboBox<>();
	private final Label serviceDescLabel = hintLabel("");
	private final Spinner<Double> meanServiceSpinner = new Spinner<>(1.0, 500.0, 10.0, 1.0);
	private final Slider zipfAlphaSlider = new Slider(0.0, 2.5, 1.10);
	private final Label zipfAlphaLabel = new Label("1.10");
	private final Slider lockProbSlider = new Slider(0.0, 1.0, 0.60);
	private final Label lockProbLabel = new Label("60%");
	private final Spinner<Integer> maxLocksSpinner = new Spinner<>(1, 4, 2, 1);
	private final Slider readRatioSlider = new Slider(0.0, 1.0, 0.35);
	private final Label readRatioLabel = new Label("35%");
	private final CheckBox deadlockFreeCheck = new CheckBox("Deadlock-free ascending lock order");

	private final TextArea previewArea = new TextArea();
	private Configuration previewConfig;

	/**
	 * Opens the Synthetic Workload Generator wizard and returns the generated {@link Configuration}
	 * if the user clicks Generate &amp; Load.
	 *
	 * @param owner parent window for modality
	 * @return generated configuration, or empty if cancelled
	 */
	public static Optional<Configuration> open(Window owner) {
		return new WorkloadGeneratorDialog(owner).showAndWait();
	}

	/**
	 * Constructs the Synthetic Workload Generator dialog.
	 *
	 * @param owner parent window for modality
	 */
	public WorkloadGeneratorDialog(Window owner) {
		initOwner(owner);
		if (owner != null && owner.getScene() != null) {
			getDialogPane().getStylesheets().addAll(owner.getScene().getStylesheets());
		}
		setTitle("Synthetic Workload Generator");
		setHeaderText("Generate reproducible scenarios from curated OS archetypes or statistical distributions");
		setResizable(true);
		getDialogPane().setPrefSize(860, 710);

		ButtonType generateBtn = new ButtonType("Generate & Load", ButtonBar.ButtonData.OK_DONE);
		getDialogPane().getButtonTypes().setAll(generateBtn, ButtonType.CANCEL);

		// --- Build Tab 1: Curated Presets ---
		presetCombo.getItems().setAll(WorkloadPreset.values());
		presetCombo.setValue(WorkloadPreset.MIXED_INTERACTIVE_BATCH);
		presetCombo.setMaxWidth(Double.MAX_VALUE);

		presetDescLabel.setWrapText(true);
		presetDescLabel.setStyle("-fx-opacity: 0.84; -fx-font-size: 12px;");

		seedSpinner.setEditable(true);
		seedSpinner.setPrefWidth(115);
		Button randSeedBtn = new Button("Randomize");
		randSeedBtn.setFocusTraversable(false);
		randSeedBtn.setTooltip(I18n.tooltip("Pick a new random seed"));
		randSeedBtn.setOnAction(e -> seedSpinner.getValueFactory().setValue(
				ThreadLocalRandom.current().nextInt(1, 999999)));
		HBox seedBox = new HBox(10, seedSpinner, randSeedBtn,
				hintLabel("Same seed always generates the exact same scenario"));
		seedBox.setAlignment(Pos.CENTER_LEFT);

		int maxProcs = Math.max(3, RainbowConfig.getMaxProcessesNumber());
		int maxRes = Math.max(1, RainbowConfig.getMaxResourcesNumber());

		procsSpinner.setEditable(true);
		procsSpinner.setPrefWidth(115);
		HBox procsBox = new HBox(10, procsSpinner,
				hintLabel("Number of tasks to create (3\u2013" + maxProcs + "; Deadlock cycle caps at 500 locks)"));
		procsBox.setAlignment(Pos.CENTER_LEFT);

		resourcesSpinner.setEditable(true);
		resourcesSpinner.setPrefWidth(115);
		resourcesBox = new HBox(10, resourcesSpinner,
				hintLabel("Shared resources (0 = auto-scale; 1\u2013" + maxRes + ")"));
		resourcesBox.setAlignment(Pos.CENTER_LEFT);

		coresSpinner.setEditable(true);
		coresSpinner.setPrefWidth(115);
		HBox coresBox = new HBox(10, coresSpinner, hintLabel("Symmetric SMP CPU cores (1\u201316)"));
		coresBox.setAlignment(Pos.CENTER_LEFT);

		utilSlider.setShowTickMarks(true);
		utilSlider.setMajorTickUnit(0.20);
		utilSlider.setPrefWidth(240);
		utilValueLabel.setStyle("-fx-font-weight: bold; -fx-min-width: 38;");
		HBox utilSliderRow = new HBox(10, utilSlider, utilValueLabel);
		utilSliderRow.setAlignment(Pos.CENTER_LEFT);
		utilBox = new VBox(3, utilSliderRow,
				hintLabel("Total RT load U = \u03A3(C/T):  \u22640.78 RMS safe  \u00B7  0.80\u20130.99 EDF zone  \u00B7  >1.00 overload"));

		GridPane presetForm = createFormGrid();
		presetForm.add(formLabel("Workload Preset:"), 0, 0);
		presetForm.add(presetCombo, 1, 0);
		presetForm.add(presetDescLabel, 1, 1);
		presetForm.add(formLabel("Random Seed:"), 0, 2);
		presetForm.add(seedBox, 1, 2);
		presetForm.add(formLabel("Processes:"), 0, 3);
		presetForm.add(procsBox, 1, 3);
		presetForm.add(resourcesRowLabel, 0, 4);
		presetForm.add(resourcesBox, 1, 4);
		presetForm.add(formLabel("CPU Cores:"), 0, 5);
		presetForm.add(coresBox, 1, 5);
		presetForm.add(utilRowLabel, 0, 6);
		presetForm.add(utilBox, 1, 6);
		presetForm.setPadding(new Insets(12));

		presetsTab.setClosable(false);
		presetsTab.setContent(presetForm);

		// --- Build Tab 2: Statistical Distributions ---
		distributionsTab.setClosable(false);
		distributionsTab.setContent(buildDistributionsTabContent());

		modeTabs.getTabs().setAll(presetsTab, distributionsTab);
		modeTabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

		previewArea.setEditable(false);
		previewArea.setWrapText(false);
		previewArea.setStyle("-fx-font-family: monospace; -fx-font-size: 11.5px;");
		previewArea.setPrefRowCount(8);
		VBox.setVgrow(previewArea, Priority.ALWAYS);

		Label previewTitle = new Label("Live Scenario Preview:");
		previewTitle.setStyle("-fx-font-weight: bold;");

		VBox root = new VBox(10, modeTabs, previewTitle, previewArea);
		root.setPadding(new Insets(12));
		getDialogPane().setContent(root);

		wireListeners();
		setResultConverter(btn -> btn == generateBtn ? previewConfig : null);
		refreshPreview();
	}

	/**
	 * Switches the active generator tab to Statistical Distributions and refreshes the preview.
	 */
	public void selectStatisticalDistributionsTab() {
		modeTabs.getSelectionModel().select(distributionsTab);
		refreshPreview();
	}

	/**
	 * Returns the currently previewed {@link Configuration} without closing the dialog.
	 *
	 * @return current generated preview configuration
	 */
	public Configuration getPreviewConfiguration() {
		return previewConfig;
	}

	private ScrollPane buildDistributionsTabContent() {
		DistributionWorkloadSpec def = DistributionWorkloadSpec.defaults();

		distSeedSpinner.setEditable(true);
		distSeedSpinner.setPrefWidth(105);
		Button distRandBtn = new Button("Randomize");
		distRandBtn.setFocusTraversable(false);
		distRandBtn.setOnAction(e -> distSeedSpinner.getValueFactory().setValue(
				ThreadLocalRandom.current().nextInt(1, 999999)));

		distProcsSpinner.setEditable(true);
		distProcsSpinner.setPrefWidth(110);
		distResourcesSpinner.setEditable(true);
		distResourcesSpinner.setPrefWidth(110);
		distCoresSpinner.setEditable(true);
		distCoresSpinner.setPrefWidth(95);
		distQuantumSpinner.setEditable(true);
		distQuantumSpinner.setPrefWidth(95);

		HBox scaleRow = new HBox(12,
				inlineLabel("Processes:"), distProcsSpinner,
				inlineLabel("Shared Resources:"), distResourcesSpinner);
		scaleRow.setAlignment(Pos.CENTER_LEFT);

		HBox cpuScaleRow = new HBox(12,
				inlineLabel("CPU Cores:"), distCoresSpinner,
				inlineLabel("Time Slice (Quantum):"), distQuantumSpinner);
		cpuScaleRow.setAlignment(Pos.CENTER_LEFT);

		distPolicyCombo.getItems().setAll(SchedulingPolicyType.selectableDisplayNames());
		distPolicyCombo.setValue(def.schedulingPolicy());
		distPolicyCombo.setMaxWidth(Double.MAX_VALUE);

		distAssignCombo.getItems().setAll(AssignmentPolicyType.displayNames());
		distAssignCombo.setValue(def.assignmentPolicy());
		distAssignCombo.setPrefWidth(235);

		distProtocolCombo.getItems().setAll(ConcurrencyProtocol.values());
		distProtocolCombo.setValue(def.concurrencyProtocol());
		distProtocolCombo.setPrefWidth(245);

		HBox lockPolicyRow = new HBox(10, distAssignCombo, distProtocolCombo);
		lockPolicyRow.setAlignment(Pos.CENTER_LEFT);

		arrivalDistCombo.getItems().setAll(ArrivalDistribution.values());
		arrivalDistCombo.setValue(def.arrivalDistribution());
		arrivalDistCombo.setPrefWidth(320);
		arrivalRateSpinner.setEditable(true);
		arrivalRateSpinner.setPrefWidth(95);
		HBox arrivalRow = new HBox(10, arrivalDistCombo, inlineLabel("\u03BB (tasks/tick):"), arrivalRateSpinner);
		arrivalRow.setAlignment(Pos.CENTER_LEFT);

		serviceDistCombo.getItems().setAll(ServiceDistribution.values());
		serviceDistCombo.setValue(def.serviceDistribution());
		serviceDistCombo.setPrefWidth(320);
		meanServiceSpinner.setEditable(true);
		meanServiceSpinner.setPrefWidth(95);
		HBox serviceRow = new HBox(10, serviceDistCombo, inlineLabel("Mean ticks:"), meanServiceSpinner);
		serviceRow.setAlignment(Pos.CENTER_LEFT);

		zipfAlphaSlider.setPrefWidth(155);
		zipfAlphaLabel.setStyle("-fx-font-weight: bold; -fx-min-width: 38;");
		lockProbSlider.setPrefWidth(145);
		lockProbLabel.setStyle("-fx-font-weight: bold; -fx-min-width: 38;");
		HBox contentionRow = new HBox(10,
				inlineLabel("Zipf \u03B1:"), zipfAlphaSlider, zipfAlphaLabel,
				inlineLabel("Lock Prob:"), lockProbSlider, lockProbLabel);
		contentionRow.setAlignment(Pos.CENTER_LEFT);

		maxLocksSpinner.setEditable(true);
		maxLocksSpinner.setPrefWidth(72);
		readRatioSlider.setPrefWidth(140);
		readRatioLabel.setStyle("-fx-font-weight: bold; -fx-min-width: 38;");
		deadlockFreeCheck.setSelected(def.deadlockFreeLockOrder());
		deadlockFreeCheck.setMinWidth(Region.USE_PREF_SIZE);
		HBox rwRow = new HBox(10,
				inlineLabel("Max/Task:"), maxLocksSpinner,
				inlineLabel("Read %:"), readRatioSlider, readRatioLabel,
				deadlockFreeCheck);
		rwRow.setAlignment(Pos.CENTER_LEFT);

		HBox distSeedRow = new HBox(10, distSeedSpinner, distRandBtn,
				hintLabel("Deterministic PRNG seed for arrivals, bursts, and Zipfian lock draws"));
		distSeedRow.setAlignment(Pos.CENTER_LEFT);

		GridPane form = createFormGrid();
		form.add(formLabel("Workload Scale:"), 0, 0);
		form.add(scaleRow, 1, 0);
		form.add(formLabel("CPU & Quantum:"), 0, 1);
		form.add(cpuScaleRow, 1, 1);
		form.add(formLabel("CPU Policy:"), 0, 2);
		form.add(distPolicyCombo, 1, 2);
		form.add(formLabel("Lock Assignment:"), 0, 3);
		form.add(lockPolicyRow, 1, 3);
		form.add(formLabel("Arrival Process:"), 0, 4);
		form.add(new VBox(2, arrivalRow, arrivalDescLabel), 1, 4);
		form.add(formLabel("Service Time:"), 0, 5);
		form.add(new VBox(2, serviceRow, serviceDescLabel), 1, 5);
		form.add(formLabel("Lock Skew:"), 0, 6);
		form.add(contentionRow, 1, 6);
		form.add(formLabel("Read/Write & Order:"), 0, 7);
		form.add(rwRow, 1, 7);
		form.add(formLabel("Random Seed:"), 0, 8);
		form.add(distSeedRow, 1, 8);
		form.setPadding(new Insets(10));

		ScrollPane scroll = new ScrollPane(form);
		scroll.setFitToWidth(true);
		scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
		scroll.setPrefViewportHeight(360);
		return scroll;
	}

	private void wireListeners() {
		Runnable refresh = this::refreshPreview;
		modeTabs.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> refresh.run());

		presetCombo.valueProperty().addListener((obs, o, n) -> {
			if (n == WorkloadPreset.AI_PREFILL_DECODE && coresSpinner.getValue() < 2) {
				coresSpinner.getValueFactory().setValue(2);
			}
			refresh.run();
		});
		seedSpinner.valueProperty().addListener((obs, o, n) -> refresh.run());
		procsSpinner.valueProperty().addListener((obs, o, n) -> refresh.run());
		resourcesSpinner.valueProperty().addListener((obs, o, n) -> refresh.run());
		coresSpinner.valueProperty().addListener((obs, o, n) -> refresh.run());
		utilSlider.valueProperty().addListener((obs, o, n) -> {
			utilValueLabel.setText(String.format(Locale.ROOT, "%.2f", n.doubleValue()));
			refresh.run();
		});

		distSeedSpinner.valueProperty().addListener((obs, o, n) -> refresh.run());
		distProcsSpinner.valueProperty().addListener((obs, o, n) -> refresh.run());
		distResourcesSpinner.valueProperty().addListener((obs, o, n) -> refresh.run());
		distCoresSpinner.valueProperty().addListener((obs, o, n) -> refresh.run());
		distPolicyCombo.valueProperty().addListener((obs, o, n) -> refresh.run());
		distAssignCombo.valueProperty().addListener((obs, o, n) -> refresh.run());
		distProtocolCombo.valueProperty().addListener((obs, o, n) -> refresh.run());
		distQuantumSpinner.valueProperty().addListener((obs, o, n) -> refresh.run());
		arrivalDistCombo.valueProperty().addListener((obs, o, n) -> refresh.run());
		arrivalRateSpinner.valueProperty().addListener((obs, o, n) -> refresh.run());
		serviceDistCombo.valueProperty().addListener((obs, o, n) -> refresh.run());
		meanServiceSpinner.valueProperty().addListener((obs, o, n) -> refresh.run());
		maxLocksSpinner.valueProperty().addListener((obs, o, n) -> refresh.run());
		deadlockFreeCheck.selectedProperty().addListener((obs, o, n) -> refresh.run());
		zipfAlphaSlider.valueProperty().addListener((obs, o, n) -> {
			zipfAlphaLabel.setText(String.format(Locale.ROOT, "%.2f", n.doubleValue()));
			refresh.run();
		});
		lockProbSlider.valueProperty().addListener((obs, o, n) -> {
			lockProbLabel.setText(Math.round(n.doubleValue() * 100.0) + "%");
			refresh.run();
		});
		readRatioSlider.valueProperty().addListener((obs, o, n) -> {
			readRatioLabel.setText(Math.round(n.doubleValue() * 100.0) + "%");
			refresh.run();
		});
	}

	private static GridPane createFormGrid() {
		GridPane form = new GridPane();
		form.setHgap(14);
		form.setVgap(9);

		ColumnConstraints colLabels = new ColumnConstraints();
		colLabels.setMinWidth(155);
		colLabels.setPrefWidth(160);
		colLabels.setHgrow(Priority.NEVER);

		ColumnConstraints colFields = new ColumnConstraints();
		colFields.setMinWidth(420);
		colFields.setHgrow(Priority.ALWAYS);
		form.getColumnConstraints().addAll(colLabels, colFields);
		return form;
	}

	private static Label formLabel(String text) {
		Label lbl = new Label(text);
		lbl.setStyle("-fx-font-weight: bold;");
		lbl.setMinWidth(Region.USE_PREF_SIZE);
		return lbl;
	}

	private static Label inlineLabel(String text) {
		Label lbl = new Label(text);
		lbl.setMinWidth(Region.USE_PREF_SIZE);
		return lbl;
	}

	private static Label hintLabel(String text) {
		Label lbl = new Label(text);
		lbl.setWrapText(true);
		lbl.setStyle("-fx-opacity: 0.72; -fx-font-size: 11.5px;");
		return lbl;
	}

	private void refreshPreview() {
		String extraSummary = "";
		if (modeTabs.getSelectionModel().getSelectedItem() == distributionsTab) {
			ArrivalDistribution arrDist = arrivalDistCombo.getValue() != null
					? arrivalDistCombo.getValue() : ArrivalDistribution.POISSON;
			ServiceDistribution srvDist = serviceDistCombo.getValue() != null
					? serviceDistCombo.getValue() : ServiceDistribution.EXPONENTIAL;
			arrivalDescLabel.setText(arrDist.getDescription());
			serviceDescLabel.setText(srvDist.getDescription());

			DistributionWorkloadSpec spec = new DistributionWorkloadSpec(
					distSeedSpinner.getValue() != null ? distSeedSpinner.getValue() : 42,
					distProcsSpinner.getValue() != null ? distProcsSpinner.getValue() : 24,
					distResourcesSpinner.getValue() != null ? distResourcesSpinner.getValue() : 4,
					distCoresSpinner.getValue() != null ? distCoresSpinner.getValue() : 2,
					distPolicyCombo.getValue() != null
							? distPolicyCombo.getValue() : SchedulingPolicyType.LINUX_EEVDF.getDisplayName(),
					distAssignCombo.getValue() != null
							? distAssignCombo.getValue() : AssignmentPolicyType.FIFO.getDisplayName(),
					distProtocolCombo.getValue() != null
							? distProtocolCombo.getValue() : ConcurrencyProtocol.PRIORITY_INHERITANCE,
					distQuantumSpinner.getValue() != null ? distQuantumSpinner.getValue() : 4,
					arrDist,
					arrivalRateSpinner.getValue() != null ? arrivalRateSpinner.getValue() : 0.20,
					srvDist,
					meanServiceSpinner.getValue() != null ? meanServiceSpinner.getValue() : 10.0,
					zipfAlphaSlider.getValue(),
					lockProbSlider.getValue(),
					maxLocksSpinner.getValue() != null ? maxLocksSpinner.getValue() : 2,
					readRatioSlider.getValue(),
					deadlockFreeCheck.isSelected());
			previewConfig = DistributionWorkloadGenerator.generate(spec);
			extraSummary = DistributionWorkloadGenerator.summarize(previewConfig, spec);
		} else {
			WorkloadPreset preset = presetCombo.getValue();
			if (preset == null) {
				return;
			}
			presetDescLabel.setText(preset.getDescription());
			boolean showUtil = (preset == WorkloadPreset.REALTIME_HARMONIC);
			utilRowLabel.setVisible(showUtil);
			utilRowLabel.setManaged(showUtil);
			utilBox.setVisible(showUtil);
			utilBox.setManaged(showUtil);

			boolean showRes = (preset == WorkloadPreset.GENERAL_RANDOM || preset == WorkloadPreset.LOCK_CONTENTION);
			resourcesRowLabel.setVisible(showRes);
			resourcesRowLabel.setManaged(showRes);
			resourcesBox.setVisible(showRes);
			resourcesBox.setManaged(showRes);

			int seed = seedSpinner.getValue() != null ? seedSpinner.getValue() : 42;
			int procs = procsSpinner.getValue() != null ? procsSpinner.getValue() : 6;
			int res = resourcesSpinner.getValue() != null ? resourcesSpinner.getValue() : 0;
			int cores = coresSpinner.getValue() != null ? coresSpinner.getValue() : 1;
			previewConfig = WorkloadGenerator.generate(preset, seed, procs, res, cores, utilSlider.getValue());
		}

		StringBuilder sb = new StringBuilder();
		sb.append("Title:      ").append(previewConfig.getTitle()).append('\n');
		sb.append("CPU Policy: ").append(previewConfig.getSchedulingPolicy())
				.append("  |  Lock Protocol: ").append(previewConfig.getConcurrencyProtocol().getDisplayName())
				.append("  |  Cores: ").append(previewConfig.getCpuCores()).append('\n');
		sb.append("Resources:  ").append(previewConfig.getResources().size())
				.append("  |  Processes: ").append(previewConfig.getProcesses().size()).append('\n');
		if (!extraSummary.isEmpty()) {
			sb.append(extraSummary);
		}
		sb.append('\n');
		int shown = Math.min(previewConfig.getProcesses().size(), MAX_PREVIEW_PROCESSES);
		for (int i = 0; i < shown; i++) {
			SimulatedProcess p = previewConfig.getProcesses().get(i);
			sb.append(String.format(Locale.ROOT, "  %-12s act=%-5d exec=%-4d prio=%-3d class=%-10s",
					p.getName(), p.getActivationTime(), p.getExecutionTime(),
					p.getInitialPriority(), p.getSchedulingClass().getDisplayName()));
			if (p.hasExplicitDeadline()) {
				sb.append(" deadline=t").append(p.getEffectiveAbsoluteDeadline());
			}
			if (!p.getAccessesList().isEmpty()) {
				sb.append(" locks=").append(p.getAccessesList().size());
			}
			sb.append('\n');
		}
		int omitted = previewConfig.getProcesses().size() - shown;
		if (omitted > 0) {
			sb.append("  ... and ").append(omitted)
					.append(" more processes (total: ").append(previewConfig.getProcesses().size()).append(")\n");
		}
		previewArea.setText(sb.toString());
	}
}
