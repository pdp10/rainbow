/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 */
package org.rainbow.fx.dialogs;

import java.io.File;
import java.util.Locale;
import java.util.Optional;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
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
import javafx.scene.control.TextField;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.Window;
import org.rainbow.config.RagViewMode;
import org.rainbow.config.RainbowConfig;
import org.rainbow.config.RowDensity;
import org.rainbow.config.StatsColumnPreset;
import org.rainbow.config.StatsDefaultTab;
import org.rainbow.config.SystemBounds;
import org.rainbow.config.UiSettings;
import org.rainbow.language.Language;
import org.rainbow.language.LanguageItem;

/**
 * Interactive 3-tab Preferences dialog exposing every unified configuration setting stored in
 * {@link RainbowConfig#getUserConfigPath()} ({@code ~/.local/rainbow/config.yaml} on Linux):
 * General &amp; Appearance, Simulation Bounds, and Views &amp; Visualization defaults.
 */
public class PreferencesDialog extends Dialog<Boolean> {

	// Tab 1: General & Appearance
	private final ComboBox<String> languageCombo = new ComboBox<>();
	private final ComboBox<String> themeCombo = new ComboBox<>();
	private final CheckBox colorblindCheck = new CheckBox("Use colorblind-safe Okabe-Ito process palette");
	private final CheckBox policyBarCheck = new CheckBox("Show Quick Policy Bar under toolbar");
	private final TextField userDirField = new TextField();

	// Tab 2: Simulation Bounds
	private final Spinner<Integer> spMaxProcs;
	private final Spinner<Integer> spMaxRes;
	private final Spinner<Integer> spMaxAcc;
	private final Spinner<Integer> spMaxAct;
	private final Spinner<Integer> spMaxExec;
	private final Spinner<Integer> spMinPrio;
	private final Spinner<Integer> spMaxPrio;
	private final Spinner<Integer> spMinCeil;
	private final Spinner<Integer> spMaxCeil;
	private final Spinner<Integer> spMaxMult;
	private final Spinner<Integer> spMaxQuantum;
	private final Spinner<Integer> spMfLevels;

	// Tab 3: Views & Visualization
	private final CheckBox cbReadyOverlay = new CheckBox("Ready Wait Overlay");
	private final CheckBox cbBlockedOverlay = new CheckBox("Blocked Wait Overlay");
	private final CheckBox cbDeadlines = new CheckBox("Deadline Markers");
	private final CheckBox cbHandoffs = new CheckBox("Lock-Handoff Arrows");
	private final CheckBox cbPreemptions = new CheckBox("Preemption Markers");
	private final CheckBox cbTickCursor = new CheckBox("Active Tick Cursor");
	private final CheckBox cbGridLines = new CheckBox("Grid Lines");
	private final CheckBox cbBlockLabels = new CheckBox("Block Labels");
	private final ComboBox<RowDensity> densityCombo = new ComboBox<>();
	private final Slider zoomSlider = new Slider(0.6, 2.5, 1.0);
	private final Label zoomValLabel = new Label("100%");
	private final Spinner<Integer> spAutoHeatmapProcs;
	private final Spinner<Integer> spAutoHeatmapTicks;

	private final ComboBox<RagViewMode> ragModeCombo = new ComboBox<>();
	private final CheckBox cbRagHideIdle = new CheckBox("Hide Uninvolved Processes");
	private final CheckBox cbRagPrioBadges = new CheckBox("Show Priority Badges");
	private final CheckBox cbRagAccessModes = new CheckBox("Show READ/WRITE Access Modes");
	private final CheckBox cbRagResMeta = new CheckBox("Show Resource Multiplicity & Ceiling");
	private final Spinner<Integer> spAutoProfilerRes;

	private final ComboBox<StatsColumnPreset> statsPresetCombo = new ComboBox<>();
	private final ComboBox<StatsDefaultTab> statsDefaultTabCombo = new ComboBox<>();
	private final CheckBox cbStatsWait = new CheckBox("Show Wait Series");
	private final CheckBox cbStatsResp = new CheckBox("Show Response Series");
	private final CheckBox cbStatsTurn = new CheckBox("Show Turnaround Series");

	private final CheckBox cbLogHideIdle = new CheckBox("Hide Idle Ticks in Event Log");
	private final CheckBox cbLogAutoFollow = new CheckBox("Auto-Follow Playhead in Event Log");

	private final UiSettings workingUiSettings;

	/**
	 * Opens the Preferences dialog and returns {@code true} if the user applied changes.
	 *
	 * @param owner parent window for modality
	 * @return {@code Optional.of(Boolean.TRUE)} if saved, empty if cancelled
	 */
	public static Optional<Boolean> open(Window owner) {
		return new PreferencesDialog(owner).showAndWait();
	}

	/**
	 * Constructs the Preferences dialog pre-populated from the active {@link RainbowConfig}.
	 *
	 * @param owner parent window for modality
	 */
	public PreferencesDialog(Window owner) {
		initOwner(owner);
		if (owner != null && owner.getScene() != null) {
			getDialogPane().getStylesheets().addAll(owner.getScene().getStylesheets());
		}
		setTitle("Preferences");
		setHeaderText(null);
		setResizable(true);
		getDialogPane().setPrefSize(780, 600);

		SystemBounds bounds = RainbowConfig.getBounds();
		workingUiSettings = RainbowConfig.getUiSettings();

		spMaxProcs = intSpinner(1, SystemBounds.MAX_PROCESSES_LIMIT, bounds.maxProcessesNumber(), 100);
		spMaxRes = intSpinner(1, SystemBounds.MAX_RESOURCES_LIMIT, bounds.maxResourcesNumber(), 100);
		spMaxAcc = intSpinner(1, SystemBounds.MAX_ACCESSES_LIMIT, bounds.maxAccessesNumber(), 500);
		spMaxAct = intSpinner(1, SystemBounds.MAX_ACTIVATION_TIME_LIMIT, bounds.maxActivationTime(), 1000);
		spMaxExec = intSpinner(1, SystemBounds.MAX_EXECUTION_TIME_LIMIT, bounds.maxExecutionTime(), 1000);
		spMinPrio = intSpinner(-199, 0, bounds.minPriority(), 1);
		spMaxPrio = intSpinner(1, 200, bounds.maxPriority(), 1);
		spMinCeil = intSpinner(-199, 0, bounds.minCeilingPriority(), 1);
		spMaxCeil = intSpinner(1, 200, bounds.maxCeilingPriority(), 1);
		spMaxMult = intSpinner(1, SystemBounds.MAX_MULTIPLICITY_LIMIT, bounds.maxMultiplicity(), 1);
		spMaxQuantum = intSpinner(1, SystemBounds.MAX_QUANTUM_LIMIT, bounds.maxQuantum(), 10);
		spMfLevels = intSpinner(1, 100, bounds.maxLevelInMFpolicies(), 1);
		spAutoHeatmapProcs = intSpinner(0, SystemBounds.MAX_PROCESSES_LIMIT, workingUiSettings.getGanttAutoHeatmapProcesses(), 25);
		spAutoHeatmapTicks = intSpinner(0, SystemBounds.DEFAULT_MAX_LENGTH_SIMULATION, workingUiSettings.getGanttAutoHeatmapTicks(), 1000);
		spAutoProfilerRes = intSpinner(0, SystemBounds.MAX_RESOURCES_LIMIT, workingUiSettings.getRagAutoProfilerResources(), 10);

		TabPane tabs = new TabPane();
		tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
		tabs.getTabs().addAll(
				new Tab("General & Appearance", buildGeneralTab()),
				new Tab("Simulation Bounds", buildBoundsTab()),
				new Tab("Views & Visualization", buildViewsTab()));

		Button restoreBtn = new Button("Restore Factory Defaults");
		restoreBtn.setOnAction(e -> populateFromDefaults());
		HBox footerBar = new HBox(10, restoreBtn);
		footerBar.setAlignment(Pos.CENTER_LEFT);

		VBox root = new VBox(10, tabs, footerBar);
		VBox.setVgrow(tabs, Priority.ALWAYS);
		root.setPadding(new Insets(12));
		getDialogPane().setContent(root);

		ButtonType saveBtnType = new ButtonType("Save & Apply", ButtonBar.ButtonData.OK_DONE);
		getDialogPane().getButtonTypes().setAll(saveBtnType, ButtonType.CANCEL);

		Button okButton = (Button) getDialogPane().lookupButton(saveBtnType);
		okButton.addEventFilter(ActionEvent.ACTION, ev -> {
			String error = applyAndPersist();
			if (error != null) {
				ev.consume();
				Alert alert = new Alert(Alert.AlertType.ERROR,
						"Invalid configuration value in field: " + error, ButtonType.OK);
				alert.initOwner(getDialogPane().getScene() != null ? getDialogPane().getScene().getWindow() : owner);
				alert.showAndWait();
			}
		});

		populateFromActiveState();
		setResultConverter(btn -> btn == saveBtnType ? Boolean.TRUE : null);
	}

	/**
	 * Validates and persists the current dialog field values to {@link RainbowConfig}.
	 *
	 * @return {@code null} on success, or the invalid field name on validation failure
	 */
	public String applyAndPersist() {
		SystemBounds def = SystemBounds.defaults();
		SystemBounds candidate = new SystemBounds(
				spinnerVal(spMaxProcs, def.maxProcessesNumber()),
				spinnerVal(spMaxRes, def.maxResourcesNumber()),
				spinnerVal(spMaxAcc, def.maxAccessesNumber()),
				spinnerVal(spMaxAct, def.maxActivationTime()),
				spinnerVal(spMaxExec, def.maxExecutionTime()),
				spinnerVal(spMinPrio, def.minPriority()),
				spinnerVal(spMaxPrio, def.maxPriority()),
				spinnerVal(spMinCeil, def.minCeilingPriority()),
				spinnerVal(spMaxCeil, def.maxCeilingPriority()),
				spinnerVal(spMaxMult, def.maxMultiplicity()),
				spinnerVal(spMaxQuantum, def.maxQuantum()),
				spinnerVal(spMfLevels, def.maxLevelInMFpolicies()),
				SystemBounds.DEFAULT_MAX_LENGTH_SIMULATION);

		UiSettings nextUi = workingUiSettings.copy();
		nextUi.setLastDirectory(userDirField.getText());
		nextUi.setPolicyBarVisible(policyBarCheck.isSelected());
		nextUi.setGanttShowReadyOverlay(cbReadyOverlay.isSelected());
		nextUi.setGanttShowBlockedOverlay(cbBlockedOverlay.isSelected());
		nextUi.setGanttShowDeadlines(cbDeadlines.isSelected());
		nextUi.setGanttShowHandoffs(cbHandoffs.isSelected());
		nextUi.setGanttShowPreemptions(cbPreemptions.isSelected());
		nextUi.setGanttShowTickCursor(cbTickCursor.isSelected());
		nextUi.setGanttShowGridLines(cbGridLines.isSelected());
		nextUi.setGanttShowBlockLabels(cbBlockLabels.isSelected());
		nextUi.setGanttRowDensity(densityCombo.getValue());
		nextUi.setGanttZoom(zoomSlider.getValue());
		nextUi.setGanttAutoHeatmapProcesses(spinnerVal(spAutoHeatmapProcs, 100));
		nextUi.setGanttAutoHeatmapTicks(spinnerVal(spAutoHeatmapTicks, 10_000));

		nextUi.setRagViewMode(ragModeCombo.getValue());
		nextUi.setRagHideUninvolvedProcesses(cbRagHideIdle.isSelected());
		nextUi.setRagShowPriorityBadges(cbRagPrioBadges.isSelected());
		nextUi.setRagShowAccessModes(cbRagAccessModes.isSelected());
		nextUi.setRagShowResourceMeta(cbRagResMeta.isSelected());
		nextUi.setRagAutoProfilerResources(spinnerVal(spAutoProfilerRes, 50));

		nextUi.setStatsColumnPreset(statsPresetCombo.getValue());
		nextUi.setStatsDefaultTab(statsDefaultTabCombo.getValue());
		nextUi.setStatsShowWaitSeries(cbStatsWait.isSelected());
		nextUi.setStatsShowResponseSeries(cbStatsResp.isSelected());
		nextUi.setStatsShowTurnaroundSeries(cbStatsTurn.isSelected());

		nextUi.setEventLogHideIdleTicks(cbLogHideIdle.isSelected());
		nextUi.setEventLogAutoFollow(cbLogAutoFollow.isSelected());

		return RainbowConfig.saveAllPreferences(
				candidate,
				languageCombo.getValue(),
				themeCombo.getValue(),
				colorblindCheck.isSelected(),
				nextUi);
	}

	private VBox buildGeneralTab() {
		for (LanguageItem item : Language.getLanguages()) {
			languageCombo.getItems().add(item.getName());
		}
		languageCombo.setPrefWidth(240);

		themeCombo.getItems().setAll("Light", "Dark", "System");
		themeCombo.setPrefWidth(180);

		userDirField.setPromptText(System.getProperty("user.home", ".") + " (default: Home directory)");
		HBox.setHgrow(userDirField, Priority.ALWAYS);
		Button browseDirBtn = new Button("Browse...");
		browseDirBtn.setMinWidth(Region.USE_PREF_SIZE);
		browseDirBtn.setOnAction(e -> {
			DirectoryChooser dc = new DirectoryChooser();
			dc.setTitle("Select Default User Directory");
			File initial = RainbowConfig.resolveUserDirectory();
			if (initial.isDirectory()) {
				dc.setInitialDirectory(initial);
			}
			File chosen = dc.showDialog(getDialogPane().getScene() != null
					? getDialogPane().getScene().getWindow() : null);
			if (chosen != null) {
				userDirField.setText(chosen.getAbsolutePath());
			}
		});
		Button resetHomeBtn = new Button("Home");
		resetHomeBtn.setMinWidth(Region.USE_PREF_SIZE);
		resetHomeBtn.setOnAction(e -> userDirField.setText(""));
		HBox dirBox = new HBox(8, userDirField, browseDirBtn, resetHomeBtn);
		dirBox.setAlignment(Pos.CENTER_LEFT);

		GridPane form = createTwoColumnGrid(185);
		form.add(boldLabel("Interface Language:"), 0, 0);
		form.add(languageCombo, 1, 0);
		form.add(boldLabel("Color Theme:"), 0, 1);
		form.add(themeCombo, 1, 1);
		form.add(boldLabel("Accessibility:"), 0, 2);
		form.add(colorblindCheck, 1, 2);
		form.add(boldLabel("Workspace Chrome:"), 0, 3);
		form.add(policyBarCheck, 1, 3);
		form.add(boldLabel("Default File Directory:"), 0, 4);
		form.add(dirBox, 1, 4);

		Label dirHint = hintLabel("Used for Open Configuration, Load Simulation Data, Save, and YAML/CSV/PNG exports "
				+ "(blank defaults to your Home directory; bundled examples remain separate).");
		form.add(dirHint, 1, 5);

		VBox box = new VBox(12, form);
		box.setPadding(new Insets(14));
		return box;
	}

	private ScrollPane buildBoundsTab() {
		GridPane form = createTwoColumnGrid(230);
		int r = 0;
		form.add(boldLabel("Max Processes (1\u201350,000):"), 0, r);
		form.add(spMaxProcs, 1, r++);
		form.add(boldLabel("Max Resources (1\u201350,000):"), 0, r);
		form.add(spMaxRes, 1, r++);
		form.add(boldLabel("Max Resource Accesses (1\u2013100,000):"), 0, r);
		form.add(spMaxAcc, 1, r++);
		form.add(boldLabel("Max Activation Time (1\u2013999,997):"), 0, r);
		form.add(spMaxAct, 1, r++);
		form.add(boldLabel("Max Execution Time (1\u2013999,998):"), 0, r);
		form.add(spMaxExec, 1, r++);
		form.add(boldLabel("Min Base Priority (-199\u20130):"), 0, r);
		form.add(spMinPrio, 1, r++);
		form.add(boldLabel("Max Base Priority (1\u2013200):"), 0, r);
		form.add(spMaxPrio, 1, r++);
		form.add(boldLabel("Min Ceiling Priority (-199\u20130):"), 0, r);
		form.add(spMinCeil, 1, r++);
		form.add(boldLabel("Max Ceiling Priority (1\u2013200):"), 0, r);
		form.add(spMaxCeil, 1, r++);
		form.add(boldLabel("Max Resource Multiplicity (1\u20131,000):"), 0, r);
		form.add(spMaxMult, 1, r++);
		form.add(boldLabel("Max Quantum / Time Slice (1\u20131,000):"), 0, r);
		form.add(spMaxQuantum, 1, r++);
		form.add(boldLabel("Multilevel Feedback Levels (1\u2013100):"), 0, r);
		form.add(spMfLevels, 1, r);

		VBox box = new VBox(10,
				hintLabel("Controls validation limits for scenario editing, YAML import, and synthetic workload generation."),
				form);
		box.setPadding(new Insets(14));
		ScrollPane scroll = new ScrollPane(box);
		scroll.setFitToWidth(true);
		return scroll;
	}

	private ScrollPane buildViewsTab() {
		densityCombo.getItems().setAll(RowDensity.values());
		ragModeCombo.getItems().setAll(RagViewMode.values());
		statsPresetCombo.getItems().setAll(StatsColumnPreset.values());
		statsDefaultTabCombo.getItems().setAll(StatsDefaultTab.values());

		zoomSlider.setPrefWidth(190);
		zoomValLabel.setMinWidth(42);
		zoomSlider.valueProperty().addListener((obs, o, n) ->
				zoomValLabel.setText(Math.round(n.doubleValue() * 100.0) + "%"));

		GridPane ganttGrid = new GridPane();
		ganttGrid.setHgap(18);
		ganttGrid.setVgap(7);
		ganttGrid.add(cbReadyOverlay, 0, 0);
		ganttGrid.add(cbBlockedOverlay, 1, 0);
		ganttGrid.add(cbDeadlines, 0, 1);
		ganttGrid.add(cbHandoffs, 1, 1);
		ganttGrid.add(cbPreemptions, 0, 2);
		ganttGrid.add(cbTickCursor, 1, 2);
		ganttGrid.add(cbGridLines, 0, 3);
		ganttGrid.add(cbBlockLabels, 1, 3);

		HBox ganttScale = new HBox(12,
				boldLabel("Row Density:"), densityCombo,
				boldLabel("Default Zoom:"), zoomSlider, zoomValLabel);
		ganttScale.setAlignment(Pos.CENTER_LEFT);

		spAutoHeatmapProcs.setPrefWidth(105);
		spAutoHeatmapTicks.setPrefWidth(120);
		HBox ganttAutoRow = new HBox(10,
				boldLabel("Auto-Heatmap > Procs:"), spAutoHeatmapProcs,
				boldLabel("> Ticks:"), spAutoHeatmapTicks,
				hintLabel("(0 = off)"));
		ganttAutoRow.setAlignment(Pos.CENTER_LEFT);

		spAutoProfilerRes.setPrefWidth(105);
		GridPane ragGrid = new GridPane();
		ragGrid.setHgap(18);
		ragGrid.setVgap(7);
		ragGrid.add(boldLabel("RAG View Mode:"), 0, 0);
		ragGrid.add(ragModeCombo, 1, 0);
		ragGrid.add(cbRagHideIdle, 0, 1);
		ragGrid.add(cbRagPrioBadges, 1, 1);
		ragGrid.add(cbRagAccessModes, 0, 2);
		ragGrid.add(cbRagResMeta, 1, 2);
		ragGrid.add(boldLabel("Auto-Profiler > Resources:"), 0, 3);
		HBox ragAutoBox = new HBox(8, spAutoProfilerRes, hintLabel("(0 = off)"));
		ragAutoBox.setAlignment(Pos.CENTER_LEFT);
		ragGrid.add(ragAutoBox, 1, 3);

		HBox statsRow1 = new HBox(12,
				boldLabel("Statistics Columns:"), statsPresetCombo,
				boldLabel("Default Tab:"), statsDefaultTabCombo);
		statsRow1.setAlignment(Pos.CENTER_LEFT);
		HBox statsRow2 = new HBox(16, cbStatsWait, cbStatsResp, cbStatsTurn);
		statsRow2.setAlignment(Pos.CENTER_LEFT);

		HBox logRow = new HBox(16, cbLogHideIdle, cbLogAutoFollow);
		logRow.setAlignment(Pos.CENTER_LEFT);

		VBox box = new VBox(12,
				sectionHeader("Execution Timeline (Gantt)"), ganttGrid, ganttScale, ganttAutoRow,
				sectionHeader("Resource Assignment Graph (RAG)"), ragGrid,
				sectionHeader("Statistics Pane"), statsRow1, statsRow2,
				sectionHeader("Event Log"), logRow);
		box.setPadding(new Insets(14));
		ScrollPane scroll = new ScrollPane(box);
		scroll.setFitToWidth(true);
		return scroll;
	}

	private void populateFromActiveState() {
		populateFrom(
				RainbowConfig.getBounds(),
				RainbowConfig.getLanguage(),
				RainbowConfig.getTheme(),
				RainbowConfig.isColorblindPalette(),
				workingUiSettings);
	}

	private void populateFromDefaults() {
		populateFrom(
				SystemBounds.defaults(),
				Language.getLanguages()[0].getName(),
				"Light",
				false,
				new UiSettings());
	}

	private void populateFrom(
			SystemBounds b, String lang, String themeName, boolean colorblind, UiSettings ui) {
		languageCombo.setValue(lang);
		themeCombo.setValue(themeName);
		colorblindCheck.setSelected(colorblind);
		policyBarCheck.setSelected(ui.isPolicyBarVisible());
		userDirField.setText(ui.getLastDirectory());

		spMaxProcs.getValueFactory().setValue(b.maxProcessesNumber());
		spMaxRes.getValueFactory().setValue(b.maxResourcesNumber());
		spMaxAcc.getValueFactory().setValue(b.maxAccessesNumber());
		spMaxAct.getValueFactory().setValue(b.maxActivationTime());
		spMaxExec.getValueFactory().setValue(b.maxExecutionTime());
		spMinPrio.getValueFactory().setValue(b.minPriority());
		spMaxPrio.getValueFactory().setValue(b.maxPriority());
		spMinCeil.getValueFactory().setValue(b.minCeilingPriority());
		spMaxCeil.getValueFactory().setValue(b.maxCeilingPriority());
		spMaxMult.getValueFactory().setValue(b.maxMultiplicity());
		spMaxQuantum.getValueFactory().setValue(b.maxQuantum());
		spMfLevels.getValueFactory().setValue(b.maxLevelInMFpolicies());

		cbReadyOverlay.setSelected(ui.isGanttShowReadyOverlay());
		cbBlockedOverlay.setSelected(ui.isGanttShowBlockedOverlay());
		cbDeadlines.setSelected(ui.isGanttShowDeadlines());
		cbHandoffs.setSelected(ui.isGanttShowHandoffs());
		cbPreemptions.setSelected(ui.isGanttShowPreemptions());
		cbTickCursor.setSelected(ui.isGanttShowTickCursor());
		cbGridLines.setSelected(ui.isGanttShowGridLines());
		cbBlockLabels.setSelected(ui.isGanttShowBlockLabels());
		densityCombo.setValue(ui.getGanttRowDensity());
		zoomSlider.setValue(ui.getGanttZoom());
		zoomValLabel.setText(String.format(Locale.ROOT, "%d%%", Math.round(ui.getGanttZoom() * 100.0)));
		spAutoHeatmapProcs.getValueFactory().setValue(ui.getGanttAutoHeatmapProcesses());
		spAutoHeatmapTicks.getValueFactory().setValue(ui.getGanttAutoHeatmapTicks());

		ragModeCombo.setValue(ui.getRagViewMode());
		cbRagHideIdle.setSelected(ui.isRagHideUninvolvedProcesses());
		cbRagPrioBadges.setSelected(ui.isRagShowPriorityBadges());
		cbRagAccessModes.setSelected(ui.isRagShowAccessModes());
		cbRagResMeta.setSelected(ui.isRagShowResourceMeta());
		spAutoProfilerRes.getValueFactory().setValue(ui.getRagAutoProfilerResources());

		statsPresetCombo.setValue(ui.getStatsColumnPreset());
		statsDefaultTabCombo.setValue(ui.getStatsDefaultTab());
		cbStatsWait.setSelected(ui.isStatsShowWaitSeries());
		cbStatsResp.setSelected(ui.isStatsShowResponseSeries());
		cbStatsTurn.setSelected(ui.isStatsShowTurnaroundSeries());

		cbLogHideIdle.setSelected(ui.isEventLogHideIdleTicks());
		cbLogAutoFollow.setSelected(ui.isEventLogAutoFollow());
	}

	private static Spinner<Integer> intSpinner(int min, int max, int initial, int step) {
		int clamped = Math.max(min, Math.min(max, initial));
		Spinner<Integer> sp = new Spinner<>(min, max, clamped, step);
		sp.setEditable(true);
		sp.setPrefWidth(145);
		return sp;
	}

	private static int spinnerVal(Spinner<Integer> sp, int fallback) {
		Integer v = sp.getValue();
		return (v != null) ? v.intValue() : fallback;
	}

	private static GridPane createTwoColumnGrid(double labelColWidth) {
		GridPane form = new GridPane();
		form.setHgap(14);
		form.setVgap(9);
		ColumnConstraints c0 = new ColumnConstraints();
		c0.setMinWidth(labelColWidth);
		c0.setPrefWidth(labelColWidth);
		c0.setHgrow(Priority.NEVER);
		ColumnConstraints c1 = new ColumnConstraints();
		c1.setHgrow(Priority.ALWAYS);
		form.getColumnConstraints().addAll(c0, c1);
		return form;
	}

	private static Label boldLabel(String text) {
		Label lbl = new Label(text);
		lbl.setStyle("-fx-font-weight: bold;");
		lbl.setMinWidth(Region.USE_PREF_SIZE);
		return lbl;
	}

	private static Label sectionHeader(String text) {
		Label lbl = new Label(text);
		lbl.setStyle("-fx-font-weight: bold; -fx-font-size: 13px;");
		return lbl;
	}

	private static Label hintLabel(String text) {
		Label lbl = new Label(text);
		lbl.setWrapText(true);
		lbl.setStyle("-fx-opacity: 0.75; -fx-font-size: 11.5px;");
		return lbl;
	}
}
