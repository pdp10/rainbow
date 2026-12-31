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

import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextArea;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import org.rainbow.data.Configuration;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.fx.util.I18n;
import org.rainbow.simulation.WorkloadGenerator;
import org.rainbow.simulation.WorkloadPreset;

/**
 * Interactive wizard for generating reproducible, seed-based synthetic workloads
 * (Mixed Batch/Interactive, Real-Time Target Utilization, Priority Inversion,
 * Circular Deadlock, Lock Contention, AI Prefill+Decode bursts, and General Random).
 */
public class WorkloadGeneratorDialog extends Dialog<Configuration> {

	private final ComboBox<WorkloadPreset> presetCombo = new ComboBox<>();
	private final Label presetDescLabel = new Label();
	private final Spinner<Integer> seedSpinner = new Spinner<>(1, 999999, 42, 1);
	private final Spinner<Integer> procsSpinner = new Spinner<>(3, 24, 6, 1);
	private final Spinner<Integer> coresSpinner = new Spinner<>(1, 16, 1, 1);
	private final Slider utilSlider = new Slider(0.40, 1.25, 0.85);
	private final Label utilValueLabel = new Label("0.85");
	private final Label utilRowLabel = formLabel("Target Utilization (U):");
	private final VBox utilBox;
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
		setHeaderText("Choose a workload archetype, tune parameters, and preview before loading");
		setResizable(true);
		getDialogPane().setPrefSize(740, 560);

		ButtonType generateBtn = new ButtonType("Generate & Load", ButtonBar.ButtonData.OK_DONE);
		getDialogPane().getButtonTypes().setAll(generateBtn, ButtonType.CANCEL);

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
		Label seedHint = hintLabel("Same seed always generates the exact same scenario");
		HBox seedBox = new HBox(10, seedSpinner, randSeedBtn, seedHint);
		seedBox.setAlignment(Pos.CENTER_LEFT);

		procsSpinner.setEditable(true);
		procsSpinner.setPrefWidth(95);
		HBox procsBox = new HBox(10, procsSpinner, hintLabel("Number of tasks to create (3–24; Deadlock caps at 8)"));
		procsBox.setAlignment(Pos.CENTER_LEFT);

		coresSpinner.setEditable(true);
		coresSpinner.setPrefWidth(95);
		HBox coresBox = new HBox(10, coresSpinner, hintLabel("Symmetric SMP CPU cores (1–16)"));
		coresBox.setAlignment(Pos.CENTER_LEFT);

		utilSlider.setShowTickMarks(true);
		utilSlider.setMajorTickUnit(0.20);
		utilSlider.setPrefWidth(240);
		utilValueLabel.setStyle("-fx-font-weight: bold; -fx-min-width: 38;");
		HBox utilSliderRow = new HBox(10, utilSlider, utilValueLabel);
		utilSliderRow.setAlignment(Pos.CENTER_LEFT);
		Label utilHint = hintLabel("Total RT load U = \u03A3(C/T):  \u22640.78 RMS safe  \u00B7  0.80\u20130.99 EDF zone  \u00B7  >1.00 overload");
		utilBox = new VBox(3, utilSliderRow, utilHint);

		GridPane form = new GridPane();
		form.setHgap(14);
		form.setVgap(10);

		ColumnConstraints colLabels = new ColumnConstraints();
		colLabels.setMinWidth(170);
		colLabels.setPrefWidth(175);
		colLabels.setHgrow(Priority.NEVER);

		ColumnConstraints colFields = new ColumnConstraints();
		colFields.setMinWidth(380);
		colFields.setHgrow(Priority.ALWAYS);
		form.getColumnConstraints().addAll(colLabels, colFields);

		form.add(formLabel("Workload Preset:"), 0, 0);
		form.add(presetCombo, 1, 0);
		form.add(presetDescLabel, 1, 1);

		form.add(formLabel("Random Seed:"), 0, 2);
		form.add(seedBox, 1, 2);
		form.add(formLabel("Processes:"), 0, 3);
		form.add(procsBox, 1, 3);
		form.add(formLabel("CPU Cores:"), 0, 4);
		form.add(coresBox, 1, 4);
		form.add(utilRowLabel, 0, 5);
		form.add(utilBox, 1, 5);

		previewArea.setEditable(false);
		previewArea.setWrapText(false);
		previewArea.setStyle("-fx-font-family: monospace; -fx-font-size: 11.5px;");
		previewArea.setPrefRowCount(9);
		VBox.setVgrow(previewArea, Priority.ALWAYS);

		Label previewTitle = new Label("Live Scenario Preview:");
		previewTitle.setStyle("-fx-font-weight: bold;");

		VBox root = new VBox(10, form, previewTitle, previewArea);
		root.setPadding(new Insets(14));
		getDialogPane().setContent(root);

		Runnable refresh = this::refreshPreview;
		presetCombo.valueProperty().addListener((obs, o, n) -> {
			if (n == WorkloadPreset.AI_PREFILL_DECODE && coresSpinner.getValue() < 2) {
				coresSpinner.getValueFactory().setValue(2);
			}
			refresh.run();
		});
		seedSpinner.valueProperty().addListener((obs, o, n) -> refresh.run());
		procsSpinner.valueProperty().addListener((obs, o, n) -> refresh.run());
		coresSpinner.valueProperty().addListener((obs, o, n) -> refresh.run());
		utilSlider.valueProperty().addListener((obs, o, n) -> {
			utilValueLabel.setText(String.format("%.2f", n.doubleValue()));
			refresh.run();
		});

		setResultConverter(btn -> btn == generateBtn ? previewConfig : null);
		refreshPreview();
	}

	private static Label formLabel(String text) {
		Label lbl = new Label(text);
		lbl.setStyle("-fx-font-weight: bold;");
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

		int seed = seedSpinner.getValue() != null ? seedSpinner.getValue() : 42;
		int procs = procsSpinner.getValue() != null ? procsSpinner.getValue() : 6;
		int cores = coresSpinner.getValue() != null ? coresSpinner.getValue() : 1;
		previewConfig = WorkloadGenerator.generate(preset, seed, procs, cores, utilSlider.getValue());

		StringBuilder sb = new StringBuilder();
		sb.append("Title:      ").append(previewConfig.getTitle()).append('\n');
		sb.append("CPU Policy: ").append(previewConfig.getSchedulingPolicy())
				.append("  |  Lock Protocol: ").append(previewConfig.getConcurrencyProtocol().getDisplayName())
				.append("  |  Cores: ").append(previewConfig.getCpuCores()).append('\n');
		sb.append("Resources:  ").append(previewConfig.getResources().size())
				.append("  |  Processes: ").append(previewConfig.getProcesses().size()).append("\n\n");
		for (SimulatedProcess p : previewConfig.getProcesses()) {
			sb.append(String.format("  %-12s act=%-3d exec=%-3d prio=%-3d class=%-14s",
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
		previewArea.setText(sb.toString());
	}
}
