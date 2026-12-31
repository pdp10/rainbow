/*
 * Rainbow - A simulator for process scheduling algorithms
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */
package org.rainbow.fx;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.rainbow.fx.dialogs.ComparePoliciesDialog;
import org.rainbow.fx.dialogs.ExampleBrowserDialog;
import org.rainbow.fx.dialogs.KeyboardShortcutsDialog;
import org.rainbow.fx.dialogs.PythonPolicyDialog;
import org.rainbow.fx.util.FxIcons;
import org.rainbow.fx.util.FxSnapshot;
import org.rainbow.fx.util.I18n;
import org.rainbow.fx.util.ProcessColorPalette;
import org.rainbow.io.SimulationYamlExporter;
import org.rainbow.io.SimulationYamlImporter;
import org.rainbow.scheduler.SchedulingPolicyType;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.util.Duration;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.Separator;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Slider;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.ToolBar;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.input.Dragboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import org.rainbow.config.RagViewMode;
import org.rainbow.data.Configuration;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.SimulationTrace;
import org.rainbow.fx.dialogs.AboutDialog;
import org.rainbow.fx.dialogs.ConfigurationDialog;
import org.rainbow.fx.dialogs.GuidedLabsDialog;
import org.rainbow.fx.dialogs.ManualDocTab;
import org.rainbow.fx.dialogs.PreferencesDialog;
import org.rainbow.fx.dialogs.UserManualDialog;
import org.rainbow.fx.dialogs.WorkloadGeneratorDialog;
import org.rainbow.fx.dock.DockWorkspace;
import org.rainbow.fx.dock.DockZoneSlot;
import org.rainbow.fx.views.EventLogPane;
import org.rainbow.fx.views.ResourcesGraphPane;
import org.rainbow.fx.views.RunningGraphPane;
import org.rainbow.fx.views.SimulationTables;
import org.rainbow.fx.views.StatisticsPane;
import org.rainbow.fx.views.TimelineViewMode;
import org.rainbow.config.RainbowConfig;
import org.rainbow.config.UiSettings;
import org.rainbow.language.Language;
import org.rainbow.io.ConfigurationFileService;
import org.rainbow.io.SimulationCsvExporter;
import org.rainbow.simulation.DiagnosticsAnalyzer;
import org.rainbow.simulation.Simulation;
import org.rainbow.simulation.SimulationEngine;
import org.rainbow.simulation.SimulationListener;
import org.rainbow.simulation.WorkloadGenerator;
import org.rainbow.simulation.WorkloadPreset;
import org.rainbow.data.State;
import org.rainbow.simulation.Statistics;

/**
 * Primary JavaFX application window for Rainbow.
 */
public class RainbowFXApp extends Application implements SimulationListener {

	private static final System.Logger LOG = System.getLogger(RainbowFXApp.class.getName());
	private static final String VIEW_RUNNING = "running";
	private static final String VIEW_RAG = "rag";
	private static final String VIEW_PROCESSES = "processes";
	private static final String VIEW_READY = "ready";
	private static final String VIEW_RESOURCES = "resources";
	private static final String VIEW_TERMINATED = "terminated";
	private static final String VIEW_EVENT_LOG = "eventlog";
	private static final String VIEW_STATISTICS = "statistics";

	private final ConfigurationFileService fileService = new ConfigurationFileService();
	private final Map<String, CheckMenuItem> viewCheckItems = new LinkedHashMap<>();
	private final Map<String, Button> activityViewButtons = new LinkedHashMap<>();
	private final Map<String, RadioMenuItem> languageMenuItems = new LinkedHashMap<>();

	private UiSettings uiSettings = new UiSettings();
	private Stage primaryStage;
	private Scene scene;
	private BorderPane rootPane;
	private ToolBar policyToolBar;
	private CheckMenuItem mniTogglePolicyBar;
	private Button btnActivityPolicyBar;
	private Button btnActivityCompare;

	private DockWorkspace dockWorkspace;
	private RunningGraphPane runningGraphPane;
	private ResourcesGraphPane resourcesGraphPane;
	private SimulationTables simulationTables;
	private EventLogPane eventLogPane;
	private StatisticsPane statisticsPane;
	private String highlightedProcessName = null;

	private Label statusPill;
	private Label statusLabel;
	private Label tickLabel;
	private String lastDecisionReason = "";
	private Slider tickScrubber;
	private boolean updatingScrubber = false;
	private Spinner<Integer> stepSpinner;
	private Spinner<Double> speedSpinner;
	private ComboBox<SimulationEventFilter> nextEventCombo;
	private Button btnNextEvent;
	private Button btnDescribeConfig;

	private Button btnSave;
	private Button btnModify;
	private Button btnStart;
	private Button btnBack;
	private Button btnPlayStop;
	private Button btnForward;
	private Button btnEnd;

	private Menu recentMenu;
	private Menu exportMenu;
	private MenuItem mniSave;
	private MenuItem mniSaveAs;
	private MenuItem mniExportYaml;
	private MenuItem mniExportCsv;
	private MenuItem mniExportProcessMetricsCsv;
	private MenuItem mniExportPng;
	private MenuItem mniModify;
	private MenuItem mniCompare;
	private MenuItem mniStart;
	private MenuItem mniBack;
	private MenuItem mniPlayStop;
	private MenuItem mniForward;
	private MenuItem mniEnd;

	private Timeline playTimeline;
	private boolean autoPlaying = false;

	private QuickPolicyBar quickPolicyBar;

	private Configuration configuration;
	private File loadedConfigFile;
	private boolean loadedFromSimulationData = false;
	private Simulation simulation;
	private List<State> latestStateSlice = Collections.emptyList();
	private boolean configurationSaved = false;

	/**
	 * Creates the JavaFX {@link Application} instance.
	 */
	public RainbowFXApp() {
	}

	/**
	 * Launches the Rainbow JavaFX window.
	 *
	 * @param args command-line arguments forwarded to {@link Application#launch(String...)}
	 */
	public static void launchApp(String[] args) {
		launch(args);
	}

	@Override
	public void start(Stage stage) {
		this.primaryStage = stage;
		RainbowConfig.setRainbowConfig();
		uiSettings = UiSettings.loadDefault();
		Language.setLanguage(RainbowConfig.getLanguage());
		ProcessColorPalette.setColorblindMode(RainbowConfig.isColorblindPalette());

		stage.setTitle(RainbowConfig.getApplicationName());
		Image appIcon = FxIcons.loadImage("general", "logo2");
		if (appIcon != null) {
			stage.getIcons().add(appIcon);
		}

		rootPane = new BorderPane();
		scene = new Scene(rootPane, uiSettings.getWindowWidth(), uiSettings.getWindowHeight());
		applyTheme(RainbowConfig.getTheme());
		buildUI();
		installDragAndDrop();
		installKeyboardShortcuts();
		Platform.getPreferences().colorSchemeProperty().addListener((obs, oldScheme, newScheme) -> {
			if ("System".equalsIgnoreCase(RainbowConfig.getTheme())) {
				applyResolvedTheme("System");
			}
		});

		stage.setScene(scene);
		stage.setMinWidth(960);
		stage.setMinHeight(640);
		stage.setOnCloseRequest(event -> {
			if (!confirmSaveIfDirty()) {
				event.consume();
			} else {
				stopAutoPlay();
				saveUiSettingsQuietly();
				saveLayoutQuietly();
				if (dockWorkspace != null) {
					dockWorkspace.closeFloatingWindows();
				}
			}
		});
		stage.show();
	}

	private void buildUI() {
		if (dockWorkspace != null) {
			dockWorkspace.closeFloatingWindows();
		}
		viewCheckItems.clear();
		activityViewButtons.clear();
		languageMenuItems.clear();

		Runnable saveSettings = this::saveUiSettingsQuietly;
		runningGraphPane = new RunningGraphPane();
		runningGraphPane.setOnTickClicked(this::seekToTick);
		runningGraphPane.setOnProcessSelected(this::toggleHighlightedProcess);
		runningGraphPane.setOnStatusMessage(msg -> setStatus(msg, "status-pill-ok", Language.getStatusSaved()));
		runningGraphPane.bindSettings(uiSettings, saveSettings);
		resourcesGraphPane = new ResourcesGraphPane();
		resourcesGraphPane.setOnProcessSelected(this::toggleHighlightedProcess);
		resourcesGraphPane.setOnTickSelected(this::seekToTick);
		resourcesGraphPane.setOnStatusMessage(msg -> setStatus(msg, "status-pill-ok", Language.getStatusSaved()));
		resourcesGraphPane.bindSettings(uiSettings, saveSettings);
		simulationTables = new SimulationTables();
		simulationTables.setOnProcessSelected(this::toggleHighlightedProcess);
		eventLogPane = new EventLogPane();
		eventLogPane.setOnTickSelected(this::seekToTick);
		eventLogPane.bindSettings(uiSettings, saveSettings);
		statisticsPane = new StatisticsPane();
		statisticsPane.setOnTickSelected(this::seekToTick);
		statisticsPane.setOnProcessSelected(this::toggleHighlightedProcess);
		statisticsPane.setOnStatusMessage(msg -> setStatus(msg, "status-pill-ok", Language.getStatusSaved()));
		statisticsPane.bindSettings(uiSettings, saveSettings);

		boolean dark = resolveDarkMode(RainbowConfig.getTheme());
		runningGraphPane.setDarkMode(dark);
		resourcesGraphPane.setDarkMode(dark);

		dockWorkspace = new DockWorkspace();
		// Clean 3-view default workspace:
		//   Top-Left (66%): Running processes graph (expands to 100% on pure CPU scenarios)
		//   Top-Right (34%): Resource assignment (Cards default; auto-hidden on pure CPU scenarios)
		//   Bottom (100%): Statistics
		// Optional views (Processes, Event Log, Resources, Ready Queue, Terminated) are 1-click
		// toggleable from the Left Activity Rail or Views menu.
		dockWorkspace.registerView(VIEW_RUNNING, Language::getGraphOfRunningProcesses,
				() -> FxIcons.vector("gantt", 15), runningGraphPane, DockZoneSlot.TOP_LEFT, true);
		dockWorkspace.registerView(VIEW_RAG, Language::getGraphOfResourcesAssignment,
				() -> FxIcons.vector("graph", 15), resourcesGraphPane, DockZoneSlot.TOP_RIGHT, true);
		dockWorkspace.registerView(VIEW_STATISTICS, Language::getStatistics,
				() -> FxIcons.vector("stats", 15), statisticsPane, DockZoneSlot.BOTTOM_LEFT, true);
		dockWorkspace.registerView(VIEW_PROCESSES, Language::getProcesses,
				() -> FxIcons.vector("table", 15), simulationTables.getProcessesTable(), DockZoneSlot.BOTTOM_LEFT, false);
		dockWorkspace.registerView(VIEW_EVENT_LOG, Language::getEventLog,
				() -> FxIcons.vector("log", 15), eventLogPane, DockZoneSlot.BOTTOM_LEFT, false);
		dockWorkspace.registerView(VIEW_RESOURCES, Language::getResources,
				() -> FxIcons.vector("table", 15), simulationTables.getResourcesTable(), DockZoneSlot.BOTTOM_LEFT, false);
		dockWorkspace.registerView(VIEW_READY, Language::getReadyQueue,
				() -> FxIcons.vector("table", 15), simulationTables.getReadyTable(), DockZoneSlot.BOTTOM_LEFT, false);
		dockWorkspace.registerView(VIEW_TERMINATED, Language::getTerminated,
				() -> FxIcons.vector("table", 15), simulationTables.getTerminatedTable(), DockZoneSlot.BOTTOM_LEFT, false);

		quickPolicyBar = new QuickPolicyBar(() -> configuration, updated -> loadSimulation(updated, false));
		policyToolBar = quickPolicyBar.getToolBar();
		applyPolicyBarVisibility(uiSettings.isPolicyBarVisible(), false);
		VBox topChrome = new VBox(buildMenuBar(), buildToolBar(), policyToolBar);
		ActivityRailNodes railNodes = ActivityRailBuilder.build(
				activityViewButtons,
				viewId -> {
					if (dockWorkspace != null) {
						dockWorkspace.setViewOpen(viewId, !dockWorkspace.isViewOpen(viewId));
					}
				},
				() -> applyPolicyBarVisibility(!uiSettings.isPolicyBarVisible(), true),
				this::openExampleBrowser,
				this::showCompareDialog,
				this::showPythonPolicyDialog,
				this::showKeyboardShortcuts);
		btnActivityPolicyBar = railNodes.policyBarButton();
		btnActivityCompare = railNodes.compareButton();
		updatePolicyBarButtonStyle();
		VBox activityRail = railNodes.rail();
		dockWorkspace.setOnStateChanged(this::syncViewsMenu);
		dockWorkspace.loadLayout(layoutFilePath());
		syncViewsMenu();

		rootPane.setTop(topChrome);
		rootPane.setLeft(activityRail);
		rootPane.setCenter(dockWorkspace);
		rootPane.setBottom(buildStatusBar());

		if (configuration != null) {
			initViewsForConfiguration(configuration);
			updateControlsState();
		} else {
			updateControlsState();
			setStatus(Language.getSimulationAtInitialState(), "status-pill-neutral", Language.getReadyState());
		}
	}

	private MenuBar buildMenuBar() {
		Menu fileMenu = boundMenu(Language::getFile);
		MenuItem mniNew = boundMenuItem(Language::getNewConfiguration, FxIcons.vector("new", 15), e -> createConfiguration());
		mniNew.setAccelerator(new KeyCodeCombination(KeyCode.N, KeyCombination.SHORTCUT_DOWN));
		MenuItem mniGenerateWorkload = new MenuItem("Generate Workload...", FxIcons.vector("random", 15));
		mniGenerateWorkload.setAccelerator(new KeyCodeCombination(KeyCode.G, KeyCombination.SHORTCUT_DOWN));
		mniGenerateWorkload.setOnAction(e -> openWorkloadGenerator());

		MenuItem mniOpen = boundMenuItem(() -> Language.getOpenConfiguration() + "...",
				FxIcons.vector("open", 15), e -> openFile());
		mniOpen.setAccelerator(new KeyCodeCombination(KeyCode.O, KeyCombination.SHORTCUT_DOWN));
		Menu mniExamples = buildExamplesMenu();
		recentMenu = boundMenu(Language::getOpenRecent);
		rebuildRecentMenu();

		mniSave = boundMenuItem(Language::getSaveConfiguration, FxIcons.vector("save", 15), e -> saveConfiguration());
		mniSave.setAccelerator(new KeyCodeCombination(KeyCode.S, KeyCombination.SHORTCUT_DOWN));
		mniSaveAs = boundMenuItem(Language::getSaveConfigurationAs, FxIcons.vector("save", 15), e -> saveConfigurationAs());
		mniSaveAs.setAccelerator(new KeyCodeCombination(KeyCode.S, KeyCombination.SHORTCUT_DOWN, KeyCombination.SHIFT_DOWN));

		exportMenu = boundMenu(Language::getExportMenu);
		exportMenu.setGraphic(FxIcons.vector("export", 15));
		mniExportYaml = boundMenuItem(Language::getExportYamlOutput, FxIcons.vector("export", 15), e -> exportYamlOutput());
		mniExportYaml.setAccelerator(new KeyCodeCombination(KeyCode.E, KeyCombination.SHORTCUT_DOWN, KeyCombination.SHIFT_DOWN));
		mniExportCsv = boundMenuItem(Language::getExportCsvOutput, FxIcons.vector("export", 15), e -> exportCsvOutput());
		mniExportProcessMetricsCsv = boundMenuItem(Language::getExportProcessMetricsCsv, FxIcons.vector("export", 15),
				e -> exportProcessMetricsCsvOutput());
		mniExportPng = boundMenuItem(Language::getExportGanttPng, FxIcons.vector("image", 15), e -> exportWorkspaceScreenshot());
		exportMenu.getItems().addAll(mniExportYaml, mniExportCsv, mniExportProcessMetricsCsv, mniExportPng);

		MenuItem mniPreferences = new MenuItem("Preferences...", FxIcons.vector("gear", 15));
		mniPreferences.setAccelerator(new KeyCodeCombination(KeyCode.COMMA, KeyCombination.SHORTCUT_DOWN));
		mniPreferences.setOnAction(e -> openPreferencesDialog());
		MenuItem mniExit = boundMenuItem(Language::getExit, FxIcons.vector("exit", 15), e -> {
			if (confirmSaveIfDirty()) {
				stopAutoPlay();
				saveUiSettingsQuietly();
				saveLayoutQuietly();
				if (dockWorkspace != null) {
					dockWorkspace.closeFloatingWindows();
				}
				Platform.exit();
			}
		});
		fileMenu.getItems().addAll(
				mniNew, mniGenerateWorkload,
				new SeparatorMenuItem(),
				mniOpen, mniExamples, recentMenu,
				new SeparatorMenuItem(),
				mniSave, mniSaveAs, exportMenu,
				new SeparatorMenuItem(),
				mniPreferences,
				new SeparatorMenuItem(),
				mniExit);

		Menu simMenu = boundMenu(Language::getSimulation);
		mniModify = boundMenuItem(Language::getModifyConfiguration, FxIcons.vector("edit", 15), e -> modifyConfiguration());
		mniCompare = boundMenuItem(Language::getComparePolicies, FxIcons.vector("stats", 15), e -> showCompareDialog());
		mniCompare.setAccelerator(new KeyCodeCombination(KeyCode.E, KeyCombination.SHORTCUT_DOWN));
		MenuItem mniPythonPolicy = boundMenuItem(Language::getPythonPolicy, FxIcons.vector("code", 15), e -> showPythonPolicyDialog());
		mniStart = boundMenuItem(Language::getMoveToInitialStateTT, FxIcons.vector("start", 15), e -> simStart());
		mniBack = boundMenuItem(Language::getMoveBackwardStepTT, FxIcons.vector("backward", 15), e -> simBackward());
		mniPlayStop = boundMenuItem(Language::getPlayAutomaticAdvancementTT, FxIcons.accentVector("play", 15), e -> toggleAutoPlay());
		mniForward = boundMenuItem(Language::getMoveForwardStepTT, FxIcons.vector("forward", 15), e -> simForward());
		mniEnd = boundMenuItem(Language::getMoveToFinalStateTT, FxIcons.vector("end", 15), e -> simEnd());
		simMenu.getItems().addAll(mniModify, mniCompare, mniPythonPolicy, new SeparatorMenuItem(),
				mniStart, mniBack, mniPlayStop, mniForward, mniEnd);

		Menu viewsMenu = boundMenu(Language::getViews);
		CheckMenuItem vRunning = createViewCheckItem(VIEW_RUNNING, Language::getGraphOfRunningProcesses);
		CheckMenuItem vRag = createViewCheckItem(VIEW_RAG, Language::getGraphOfResourcesAssignment);
		CheckMenuItem vProcs = createViewCheckItem(VIEW_PROCESSES, Language::getProcesses);
		CheckMenuItem vReady = createViewCheckItem(VIEW_READY, Language::getReadyQueue);
		CheckMenuItem vRes = createViewCheckItem(VIEW_RESOURCES, Language::getResources);
		CheckMenuItem vTerm = createViewCheckItem(VIEW_TERMINATED, Language::getTerminated);
		CheckMenuItem vEventLog = createViewCheckItem(VIEW_EVENT_LOG, Language::getEventLog);
		CheckMenuItem vStats = createViewCheckItem(VIEW_STATISTICS, Language::getStatistics);
		mniTogglePolicyBar = new CheckMenuItem("Quick Policy Bar");
		mniTogglePolicyBar.setSelected(uiSettings.isPolicyBarVisible());
		mniTogglePolicyBar.setOnAction(e -> applyPolicyBarVisibility(mniTogglePolicyBar.isSelected(), true));
		MenuItem vStandardLayout = boundMenuItem(
				Language::getStandardLayout, null, e -> applyStandardWorkspaceLayout());
		MenuItem vLargeScaleLayout = boundMenuItem(
				Language::getLargeScaleLayout, null, e -> applyLargeScaleWorkspaceLayout());
		MenuItem vTabbedLayout = boundMenuItem(
				Language::getTabbedLayout, null, e -> dockWorkspace.applyTabbedLayout());
		viewsMenu.getItems().addAll(vRunning, vRag, new SeparatorMenuItem(),
				vProcs, vStats, vEventLog, vRes, vReady, vTerm, new SeparatorMenuItem(),
				mniTogglePolicyBar, new SeparatorMenuItem(),
				vStandardLayout, vLargeScaleLayout, vTabbedLayout);

		Menu langMenu = buildLanguageMenu();

		Menu themeMenu = boundMenu(Language::getThemes);
		ToggleGroup themeGroup = new ToggleGroup();
		RadioMenuItem tLight = new RadioMenuItem();
		I18n.bind(tLight.textProperty(), Language::getLightTheme);
		tLight.setToggleGroup(themeGroup);
		tLight.setSelected("Light".equalsIgnoreCase(RainbowConfig.getTheme()));
		tLight.setOnAction(e -> switchTheme("Light"));

		RadioMenuItem tDark = new RadioMenuItem();
		I18n.bind(tDark.textProperty(), Language::getDarkTheme);
		tDark.setToggleGroup(themeGroup);
		tDark.setSelected("Dark".equalsIgnoreCase(RainbowConfig.getTheme()));
		tDark.setOnAction(e -> switchTheme("Dark"));

		RadioMenuItem tSystem = new RadioMenuItem();
		I18n.bind(tSystem.textProperty(), Language::getSystemTheme);
		tSystem.setToggleGroup(themeGroup);
		tSystem.setSelected("System".equalsIgnoreCase(RainbowConfig.getTheme()));
		tSystem.setOnAction(e -> switchTheme("System"));

		CheckMenuItem mniColorblind = new CheckMenuItem();
		I18n.bind(mniColorblind.textProperty(), Language::getColorblindPalette);
		mniColorblind.setSelected(RainbowConfig.isColorblindPalette());
		mniColorblind.setOnAction(e -> toggleColorblindPalette(mniColorblind.isSelected()));

		themeMenu.getItems().addAll(tLight, tDark, tSystem, new SeparatorMenuItem(), mniColorblind);

		Menu helpMenu = boundMenu(Language::getHelp);
		MenuItem mniDocs = boundMenuItem(Language::getUserManual, FxIcons.vector("help", 15),
				e -> openHelp(ManualDocTab.USER_MANUAL));
		MenuItem mniDevGuide = new MenuItem("Developer Guide & Architecture", FxIcons.vector("code", 15));
		mniDevGuide.setOnAction(e -> openHelp(ManualDocTab.DEVELOPER_MANUAL));
		MenuItem mniReleaseNotes = new MenuItem("Release Notes", FxIcons.vector("summary", 15));
		mniReleaseNotes.setOnAction(e -> openHelp(ManualDocTab.RELEASE_NOTES));
		MenuItem mniGuidedLabs = new MenuItem("Guided OS Labs...", FxIcons.vector("play", 15));
		mniGuidedLabs.setOnAction(e -> openGuidedLabs());
		MenuItem mniShortcuts = boundMenuItem(Language::getKeyboardShortcuts, FxIcons.vector("keyboard", 15), e -> showKeyboardShortcuts());
		mniShortcuts.setAccelerator(new KeyCodeCombination(KeyCode.F1));
		MenuItem mniAbout = boundMenuItem(() -> Language.getAbout() + RainbowConfig.getApplicationName(),
				FxIcons.vector("info", 15), e -> new AboutDialog(primaryStage).showAndWait());
		helpMenu.getItems().addAll(mniDocs, mniGuidedLabs, mniDevGuide, mniReleaseNotes, mniShortcuts, new SeparatorMenuItem(), mniAbout);

		return new MenuBar(fileMenu, simMenu, viewsMenu, langMenu, themeMenu, helpMenu);
	}

	private ToolBar buildToolBar() {
		Button btnNew = vectorButton("new", false, Language::getOpenConfigurationTT, e -> createConfiguration());
		Button btnOpen = vectorButton("open", false, Language::getLoadSavedConfigurationTT, e -> openFile());
		btnSave = vectorButton("save", false, Language::getSaveConfigurationTT, e -> saveConfiguration());
		btnModify = vectorButton("edit", false, Language::getModifyConfigurationTT, e -> modifyConfiguration());
		Button btnGenerate = vectorButton("random", false, () -> "Generate Workload... (Ctrl+G)", e -> openWorkloadGenerator());

		btnStart = vectorButton("start", false, Language::getMoveToInitialStateTT, e -> simStart());
		btnBack = vectorButton("backward", false, Language::getMoveBackwardStepTT, e -> simBackward());
		btnPlayStop = vectorButton("play", true, Language::getPlayAutomaticAdvancementTT, e -> toggleAutoPlay());
		btnForward = vectorButton("forward", false, Language::getMoveForwardStepTT, e -> simForward());
		btnEnd = vectorButton("end", false, Language::getMoveToFinalStateTT, e -> simEnd());

		stepSpinner = new Spinner<>(1, 50, 1);
		stepSpinner.setPrefWidth(68);
		stepSpinner.setEditable(true);
		stepSpinner.setTooltip(I18n.tooltip(Language::getSetDelaySimulationTT));

		speedSpinner = new Spinner<>(0.1, 5.0, 0.5, 0.1);
		speedSpinner.setPrefWidth(76);
		speedSpinner.setEditable(true);
		speedSpinner.focusedProperty().addListener((obs, was, now) -> {
			if (!now) {
				speedSpinner.increment(0);
			}
		});
		speedSpinner.setTooltip(I18n.tooltip(() -> Language.getPlaySpeed() + " (default 0.5s)"));
		speedSpinner.valueProperty().addListener((obs, o, n) -> {
			if (autoPlaying) {
				restartAutoPlayTimer();
			}
		});
		Label stepLbl = new Label();
		I18n.bind(stepLbl.textProperty(), Language::getStepLabel);
		Label speedLbl = new Label();
		I18n.bind(speedLbl.textProperty(), () -> Language.getPlaySpeed() + ":");

		nextEventCombo = new ComboBox<>();
		nextEventCombo.getItems().setAll(SimulationEventFilter.values());
		nextEventCombo.setValue(SimulationEventFilter.ANY);
		nextEventCombo.setPrefWidth(135);
		btnNextEvent = new Button();
		I18n.bind(btnNextEvent.textProperty(), Language::getNextEvent);
		btnNextEvent.setOnAction(e -> advanceToNextEvent());

		btnDescribeConfig = new Button("?");
		btnDescribeConfig.setFocusTraversable(false);
		btnDescribeConfig.setStyle("-fx-font-weight: bold; -fx-min-width: 28; -fx-background-radius: 14; -fx-border-radius: 14;");
		btnDescribeConfig.setTooltip(I18n.tooltip("Describe current configuration"));
		btnDescribeConfig.setOnAction(e -> showConfigurationDescriptionDialog());

		return new ToolBar(
				btnNew, btnOpen, btnSave, btnModify, btnGenerate,
				new Separator(),
				btnStart, btnBack, btnPlayStop, btnForward, btnEnd,
				stepLbl, stepSpinner, speedLbl, speedSpinner,
				new Separator(),
				nextEventCombo, btnNextEvent, btnDescribeConfig);
	}

	private void applyStandardWorkspaceLayout() {
		dockWorkspace.applyStandardLayout();
		if (runningGraphPane != null) {
			runningGraphPane.setViewMode(TimelineViewMode.PROCESS_LANES);
		}
		if (resourcesGraphPane != null) {
			resourcesGraphPane.setActiveViewMode(RagViewMode.CARDS);
		}
		syncRagVisibilityForCurrentConfig();
	}

	private void applyLargeScaleWorkspaceLayout() {
		dockWorkspace.applyLargeScaleLayout();
		if (runningGraphPane != null) {
			runningGraphPane.setViewMode(TimelineViewMode.HEATMAP);
		}
		if (resourcesGraphPane != null) {
			resourcesGraphPane.setActiveViewMode(RagViewMode.PROFILER);
		}
		syncRagVisibilityForCurrentConfig();
	}

	private void syncRagVisibilityForCurrentConfig() {
		if (dockWorkspace == null) {
			return;
		}
		Configuration viewCfg = (simulation != null) ? simulation.getEffectiveConfiguration() : configuration;
		if (viewCfg != null) {
			dockWorkspace.setViewOpen(VIEW_RAG, !viewCfg.getResources().isEmpty());
		}
	}

	private Menu buildLanguageMenu() {
		return WorkspaceMenuHelper.buildLanguageMenu(primaryStage, languageMenuItems, this::switchLanguage);
	}

	private Menu buildExamplesMenu() {
		return WorkspaceMenuHelper.buildExamplesMenu(this::openExampleBrowser, this::loadExampleFile);
	}

	private void loadExampleFile(File file) {
		if (!confirmSaveIfDirty()) {
			return;
		}
		openYamlFile(file);
	}

	private static FileChooser createUserFileChooser(String title) {
		FileChooser chooser = new FileChooser();
		chooser.setTitle(title);
		File initialDir = RainbowConfig.resolveUserDirectory();
		if (initialDir.isDirectory()) {
			chooser.setInitialDirectory(initialDir);
		}
		return chooser;
	}

	private void openPreferencesDialog() {
		PreferencesDialog.open(primaryStage).ifPresent(saved -> {
			if (Boolean.TRUE.equals(saved)) {
				uiSettings = RainbowConfig.getUiSettings();
				ProcessColorPalette.setColorblindMode(RainbowConfig.isColorblindPalette());
				applyResolvedTheme(RainbowConfig.getTheme());
				applyPolicyBarVisibility(uiSettings.isPolicyBarVisible(), false);
				runningGraphPane.bindSettings(uiSettings, this::saveUiSettingsQuietly);
				resourcesGraphPane.bindSettings(uiSettings, this::saveUiSettingsQuietly);
				statisticsPane.bindSettings(uiSettings, this::saveUiSettingsQuietly);
				eventLogPane.bindSettings(uiSettings, this::saveUiSettingsQuietly);
				switchLanguage(RainbowConfig.getLanguage());
				String savedPath = RainbowConfig.getUserConfigPath().toString();
				setStatus("Preferences saved to " + savedPath,
						"status-pill-ok", Language.getStatusSaved());
				Alert savedAlert = new Alert(Alert.AlertType.INFORMATION);
				savedAlert.initOwner(primaryStage);
				savedAlert.setTitle("Preferences");
				savedAlert.setHeaderText("Preferences Saved");
				savedAlert.setContentText("Configuration saved to:\n" + savedPath);
				savedAlert.showAndWait();
			}
		});
	}

	private boolean openYamlFile(File file) {
		if (file == null) {
			return false;
		}
		if (SimulationYamlImporter.isSimulationOutputYaml(file)) {
			try {
				SimulationTrace trace = SimulationYamlImporter.loadYaml(file);
				loadedConfigFile = file;
				loadedFromSimulationData = true;
				recordRecentFile(file);
				loadSimulationTrace(trace, true);
				setStatus(Language.getLoadYamlOutput() + ": " + file.getName(),
						"status-pill-neutral", Language.getStatusLoaded());
				return true;
			} catch (IOException ex) {
				showError(Language.getER001(), ex.getMessage());
				return false;
			}
		}
		try {
			Configuration cfg = fileService.loadYaml(file);
			loadedConfigFile = file;
			loadedFromSimulationData = false;
			recordRecentFile(file);
			loadSimulation(cfg, true);
			setStatus(Language.getOpenConfiguration() + ": " + file.getName(),
					"status-pill-neutral", Language.getStatusLoaded());
			return true;
		} catch (IOException ex) {
			showError(Language.getER001(), ex.getMessage());
			return false;
		}
	}

	private void openExampleBrowser() {
		ExampleBrowserDialog.browse(primaryStage).ifPresent(this::loadExampleFile);
	}

	private void showConfigurationDescriptionDialog() {
		if (configuration == null) {
			return;
		}
		Alert dialog = new Alert(Alert.AlertType.INFORMATION);
		dialog.initOwner(primaryStage);
		dialog.setTitle("Configuration Description");
		dialog.setHeaderText(!configuration.getTitle().isBlank()
				? configuration.getTitle()
				: "Current Configuration");
		javafx.scene.control.TextArea area = new javafx.scene.control.TextArea(
				SimulationEventMatcher.buildConfigurationDescription(configuration, loadedConfigFile));
		area.setEditable(false);
		area.setWrapText(true);
		area.setPrefSize(520, 240);
		dialog.getDialogPane().setContent(area);
		dialog.setResizable(true);
		dialog.showAndWait();
	}

	private void showKeyboardShortcuts() {
		new KeyboardShortcutsDialog(primaryStage).showAndWait();
	}

	private void showCompareDialog() {
		if (configuration != null) {
			boolean dark = resolveDarkMode(RainbowConfig.getTheme());
			ComparePoliciesDialog.compareAndApply(primaryStage, configuration, dark)
					.ifPresent(applied -> loadSimulation(applied, false));
		}
	}

	private void showPythonPolicyDialog() {
		if (configuration == null) {
			Configuration generated = WorkloadGenerator.generate(
					WorkloadPreset.MIXED_INTERACTIVE_BATCH, 42L, 6, 1, 0.8);
			loadSimulation(generated, false);
		}
		if (configuration == null) {
			return;
		}
		PythonPolicyDialog dlg = new PythonPolicyDialog(
				primaryStage,
				configuration.getPythonPolicyLabel(),
				configuration.getPythonPolicySource());
		dlg.showAndWait().ifPresent(spec -> {
			Configuration updated = configuration.copyWith(
					SchedulingPolicyType.CUSTOM_PYTHON.getDisplayName(),
					configuration.getAssignmentPolicy(),
					configuration.getConcurrencyProtocol(),
					configuration.getCpuCores());
			updated.setPythonPolicy(spec.label(), spec.source());
			try {
				loadSimulation(updated, false);
			} catch (RuntimeException ex) {
				showError(Language.getPythonPolicy(), ex.getMessage());
			}
		});
	}

	private static Menu boundMenu(Supplier<String> textSupplier) {
		Menu menu = new Menu();
		I18n.bind(menu.textProperty(), textSupplier);
		return menu;
	}

	private static MenuItem boundMenuItem(Supplier<String> textSupplier, javafx.scene.Node graphic,
			javafx.event.EventHandler<javafx.event.ActionEvent> action) {
		MenuItem item = new MenuItem("", graphic);
		I18n.bind(item.textProperty(), textSupplier);
		item.setOnAction(action);
		return item;
	}

	private static Button vectorButton(String vectorName, boolean accent, Supplier<String> tipSupplier,
			javafx.event.EventHandler<javafx.event.ActionEvent> action) {
		Button btn = new Button();
		btn.setGraphic(accent ? FxIcons.accentVector(vectorName, 18) : FxIcons.vector(vectorName, 18));
		btn.setTooltip(I18n.tooltip(tipSupplier));
		btn.setOnAction(action);
		return btn;
	}

	private void updateWindowTitle() {
		if (primaryStage == null) {
			return;
		}
		primaryStage.setTitle(SimulationEventMatcher.formatWindowTitle(
				RainbowConfig.getApplicationName(),
				loadedConfigFile,
				configuration != null ? configuration.getTitle() : null,
				System.getProperty("user.home")));
	}

	private void updatePolicyTooltip() {
		if (quickPolicyBar != null) {
			quickPolicyBar.updateTooltip(configuration, lastDecisionReason);
		}
	}

	private HBox buildStatusBar() {
		statusPill = new Label(Language.getReadyState());
		statusPill.getStyleClass().addAll("status-pill", "status-pill-neutral");
		statusPill.setMinWidth(Region.USE_PREF_SIZE);
		statusLabel = new Label();
		statusLabel.setMinWidth(0);
		statusLabel.setMaxWidth(Double.MAX_VALUE);
		statusLabel.setTextOverrun(OverrunStyle.ELLIPSIS);
		HBox.setHgrow(statusLabel, Priority.ALWAYS);

		tickScrubber = new Slider(0, 1, 0);
		tickScrubber.setMinWidth(180);
		tickScrubber.setPrefWidth(220);
		tickScrubber.setDisable(true);
		tickScrubber.setFocusTraversable(false);
		tickScrubber.valueProperty().addListener((obs, oldV, newV) -> {
			if (!updatingScrubber && simulation != null) {
				int target = (int) Math.round(newV.doubleValue());
				if (tickScrubber.isValueChanging() && simulation.getDuration() > 5_000) {
					tickLabel.setText(Language.getTickWord() + " " + target + " / " + simulation.getDuration());
					return;
				}
				if (target != simulation.getCurrentTick()) {
					seekToTick(target);
				}
			}
		});
		tickScrubber.valueChangingProperty().addListener((obs, wasChanging, isChanging) -> {
			if (wasChanging && !isChanging && !updatingScrubber && simulation != null) {
				int target = (int) Math.round(tickScrubber.getValue());
				if (target != simulation.getCurrentTick()) {
					seekToTick(target);
				}
			}
		});

		tickLabel = new Label(Language.getTickWord() + " 0 / 0");
		tickLabel.setStyle("-fx-font-weight: bold;");
		tickLabel.setMinWidth(Region.USE_PREF_SIZE);

		HBox bar = new HBox(10, statusPill, statusLabel, tickScrubber, tickLabel);
		bar.getStyleClass().add("status-bar");
		bar.setAlignment(Pos.CENTER_LEFT);
		return bar;
	}

	private void createConfiguration() {
		if (!confirmSaveIfDirty()) {
			return;
		}
		Optional<Configuration> result = ConfigurationDialog.edit(primaryStage, null);
		result.ifPresent(cfg -> {
			loadedConfigFile = null;
			loadedFromSimulationData = false;
			loadSimulation(cfg, false);
		});
	}

	private void modifyConfiguration() {
		if (configuration == null || !confirmSaveIfDirty()) {
			return;
		}
		Optional<Configuration> result = ConfigurationDialog.edit(primaryStage, configuration);
		result.ifPresent(cfg -> loadSimulation(cfg, false));
	}

	private void openWorkloadGenerator() {
		if (!confirmSaveIfDirty()) {
			return;
		}
		WorkloadGeneratorDialog.open(primaryStage).ifPresent(cfg -> {
			loadedConfigFile = null;
			loadedFromSimulationData = false;
			loadSimulation(cfg, false);
			setStatus("Generated: " + cfg.getTitle(), "status-pill-neutral", Language.getStatusLoaded());
		});
	}

	private void openGuidedLabs() {
		GuidedLabsDialog labs = new GuidedLabsDialog(primaryStage, cfg -> {
			loadedConfigFile = null;
			loadedFromSimulationData = false;
			loadSimulation(cfg, true);
			simEnd();
			setStatus("Lab loaded: " + cfg.getTitle(), "status-pill-ok", Language.getStatusCompleted());
		});
		labs.show();
	}

	private void openFile() {
		if (!confirmSaveIfDirty()) {
			return;
		}
		FileChooser chooser = createUserFileChooser(Language.getOpenConfiguration());
		chooser.getExtensionFilters().add(
				new FileChooser.ExtensionFilter(Language.getRainbowYamlFiles(), "*.yaml", "*.yml"));
		File chosen = chooser.showOpenDialog(primaryStage);
		if (chosen == null) {
			return;
		}
		RainbowConfig.rememberUserDirectory(chosen);
		openYamlFile(chosen);
	}

	private boolean saveConfiguration() {
		if (configuration == null) {
			return false;
		}
		if (SimulationEventMatcher.canOverwriteConfigurationFile(
				loadedConfigFile, loadedFromSimulationData, new File("examples"))
				&& !SimulationYamlImporter.isSimulationOutputYaml(loadedConfigFile)) {
			return writeConfigurationToFile(loadedConfigFile);
		}
		return saveConfigurationAs();
	}

	private boolean saveConfigurationAs() {
		if (configuration == null) {
			return false;
		}
		FileChooser chooser = createUserFileChooser(
				SimulationEventMatcher.stripTrailingEllipsis(Language.getSaveConfigurationAs()));
		chooser.getExtensionFilters().add(
				new FileChooser.ExtensionFilter(Language.getConfigurationFile(), "*.yaml", "*.yml"));
		String suffix = (loadedConfigFile == null || loadedFromSimulationData) ? "-config" : "";
		chooser.setInitialFileName(SimulationEventMatcher.suggestExportFileName(
				loadedConfigFile, suffix, ".yaml", "rainbow"));
		File chosen = chooser.showSaveDialog(primaryStage);
		if (chosen == null) {
			return false;
		}
		String lower = chosen.getName().toLowerCase(Locale.ROOT);
		if (!lower.endsWith(".yaml") && !lower.endsWith(".yml")) {
			chosen = new File(chosen.getAbsolutePath() + ".yaml");
		}
		return writeConfigurationToFile(chosen);
	}

	private boolean writeConfigurationToFile(File destination) {
		try {
			fileService.saveYaml(configuration, destination);
			loadedConfigFile = destination;
			loadedFromSimulationData = false;
			RainbowConfig.rememberUserDirectory(destination);
			recordRecentFile(destination);
			configurationSaved = true;
			updateWindowTitle();
			setStatus(Language.getSaveConfiguration() + ": " + destination.getName(),
					"status-pill-ok", Language.getStatusSaved());
			return true;
		} catch (IOException ex) {
			showError(Language.getER002(), ex.getMessage());
			return false;
		}
	}

	private void exportYamlOutput() {
		if (configuration == null || simulation == null) {
			return;
		}
		String title = SimulationEventMatcher.stripTrailingEllipsis(Language.getExportYamlOutput());
		FileChooser chooser = createUserFileChooser(title);
		chooser.getExtensionFilters().add(
				new FileChooser.ExtensionFilter(title, "*.yaml", "*.yml"));
		chooser.setInitialFileName(SimulationEventMatcher.suggestExportFileName(
				loadedConfigFile, "-simulation", ".yaml", "rainbow"));
		File chosen = chooser.showSaveDialog(primaryStage);
		if (chosen == null) {
			return;
		}
		String lower = chosen.getName().toLowerCase(Locale.ROOT);
		if (!lower.endsWith(".yaml") && !lower.endsWith(".yml")) {
			chosen = new File(chosen.getAbsolutePath() + ".yaml");
		}
		try {
			SimulationYamlExporter.exportYaml(simulation.getTrace(), chosen);
			RainbowConfig.rememberUserDirectory(chosen);
			setStatus(title + ": " + chosen.getName(), "status-pill-ok", Language.getStatusExported());
		} catch (IOException ex) {
			showError(Language.getER002(), ex.getMessage());
		}
	}

	private void exportCsvOutput() {
		if (configuration == null || simulation == null) {
			return;
		}
		String title = SimulationEventMatcher.stripTrailingEllipsis(Language.getExportCsvOutput());
		FileChooser chooser = createUserFileChooser(title);
		chooser.getExtensionFilters().add(
				new FileChooser.ExtensionFilter(title, "*.csv"));
		chooser.setInitialFileName(SimulationEventMatcher.suggestExportFileName(
				loadedConfigFile, "-timeline", ".csv", "rainbow"));
		File chosen = chooser.showSaveDialog(primaryStage);
		if (chosen == null) {
			return;
		}
		String lower = chosen.getName().toLowerCase(Locale.ROOT);
		if (!lower.endsWith(".csv")) {
			chosen = new File(chosen.getAbsolutePath() + ".csv");
		}
		try {
			SimulationCsvExporter.exportTimelineCsv(simulation.getTrace(), chosen);
			RainbowConfig.rememberUserDirectory(chosen);
			setStatus(title + ": " + chosen.getName(),
					"status-pill-ok", Language.getStatusExported());
		} catch (IOException ex) {
			showError(Language.getER002(), ex.getMessage());
		}
	}

	private void exportProcessMetricsCsvOutput() {
		if (configuration == null || simulation == null) {
			return;
		}
		String title = SimulationEventMatcher.stripTrailingEllipsis(Language.getExportProcessMetricsCsv());
		FileChooser chooser = createUserFileChooser(title);
		chooser.getExtensionFilters().add(
				new FileChooser.ExtensionFilter(title, "*.csv"));
		chooser.setInitialFileName(SimulationEventMatcher.suggestExportFileName(
				loadedConfigFile, "-metrics", ".csv", "rainbow"));
		File chosen = chooser.showSaveDialog(primaryStage);
		if (chosen == null) {
			return;
		}
		String lower = chosen.getName().toLowerCase(Locale.ROOT);
		if (!lower.endsWith(".csv")) {
			chosen = new File(chosen.getAbsolutePath() + ".csv");
		}
		try {
			SimulationCsvExporter.exportProcessMetricsCsv(simulation.getTrace(), chosen);
			RainbowConfig.rememberUserDirectory(chosen);
			setStatus(title + ": " + chosen.getName(),
					"status-pill-ok", Language.getStatusExported());
		} catch (IOException ex) {
			showError(Language.getER002(), ex.getMessage());
		}
	}

	private void exportWorkspaceScreenshot() {
		if (primaryStage == null || configuration == null) {
			return;
		}
		javafx.scene.Node target = (primaryStage.getScene() != null && primaryStage.getScene().getRoot() != null)
				? primaryStage.getScene().getRoot()
				: dockWorkspace;
		if (target == null) {
			return;
		}
		String title = SimulationEventMatcher.stripTrailingEllipsis(Language.getExportGanttPng());
		try {
			File chosen = FxSnapshot.exportPngWithDialog(
					target, primaryStage, title, "rainbow-workspace");
			if (chosen != null) {
				setStatus(title + ": " + chosen.getName(),
						"status-pill-ok", Language.getStatusExported());
			}
		} catch (IOException ex) {
			showError(Language.getER002(), ex.getMessage());
		}
	}

	private void loadSimulation(Configuration cfg, boolean saved) {
		stopAutoPlay();
		if (!saved && loadedFromSimulationData) {
			loadedConfigFile = null;
			loadedFromSimulationData = false;
		}
		try {
			SimulationTrace trace = SimulationEngine.execute(cfg);
			loadSimulationTrace(trace, saved);
		} catch (OutOfMemoryError oom) {
			showError(Language.getError(),
					"Simulation exceeded available JVM heap memory ("
							+ (Runtime.getRuntime().maxMemory() / (1024 * 1024)) + " MB max).\n"
							+ "Try reducing the process count, increasing the time slice, or launching with JAVA_OPTS=\"-Xmx4g\".");
		}
	}

	private void loadSimulationTrace(SimulationTrace trace, boolean saved) {
		stopAutoPlay();
		Configuration cfg = trace.getConfiguration();
		Simulation sim = new Simulation(trace, this);
		if (sim.getEffectiveConfiguration().getProcesses().isEmpty() && !cfg.getProcesses().isEmpty()) {
			showError(Language.getError(), Language.getER003());
			return;
		}
		if (sim.getDuration() > RainbowConfig.getMaxLengthSimulation() + 1) {
			showError(Language.getError(), Language.getER003());
			return;
		}
		this.configuration = cfg;
		this.simulation = sim;
		this.configurationSaved = saved;
		updateWindowTitle();
		clearHighlightedProcess();
		initViewsForConfiguration(sim.getEffectiveConfiguration());
		// Auto-hide Resource assignment view on pure CPU scenarios so Gantt gets full width;
		// automatically reopen it when a scenario configures shared resources.
		if (dockWorkspace != null) {
			boolean hasResources = !sim.getEffectiveConfiguration().getResources().isEmpty();
			dockWorkspace.setViewOpen(VIEW_RAG, hasResources);
		}
		runningGraphPane.setTotalDuration(sim.getDuration());
		runningGraphPane.setConfiguredCores(sim.getEffectiveConfiguration().getCpuCores());
		populateEventLog(sim);
		onSimulationReset();
		updateControlsState();
		updatePolicyTooltip();
	}

	private void populateEventLog(Simulation sim) {
		if (sim == null) {
			return;
		}
		List<State> fullTrace = sim.getFullStateTrace();
		if (eventLogPane != null) {
			eventLogPane.setFullTrace(fullTrace);
		}
		if (runningGraphPane != null) {
			runningGraphPane.setFullStateTrace(fullTrace);
		}
		if (resourcesGraphPane != null) {
			resourcesGraphPane.updateStateTimeline(fullTrace);
		}
	}

	private void seekToTick(int targetTick) {
		stopAutoPlay();
		if (simulation == null) {
			return;
		}
		simulation.seekToTick(targetTick);
		if (simulation.getCurrentTick() > 0) {
			simulation.statistics();
		}
		updateTickLabel();
		updateControlsState();
	}

	private void initViewsForConfiguration(Configuration cfg) {
		runningGraphPane.initialize(cfg.getProcesses());
		resourcesGraphPane.initialize(cfg.getResources(), cfg.getProcesses());
		simulationTables.initialize(cfg.getProcesses(), cfg.getResources());
		latestStateSlice = Collections.emptyList();
		statisticsPane.clear();
	}

	private void simStart() {
		stopAutoPlay();
		if (simulation != null) {
			simulation.start();
		}
	}

	private void simBackward() {
		stopAutoPlay();
		if (simulation == null) {
			return;
		}
		simulation.setStepSize(stepSpinner.getValue() != null ? stepSpinner.getValue() : 1);
		if (simulation.backward()) {
			simulation.statistics();
		} else {
			onSimulationReset();
		}
		updateControlsState();
	}

	private void simForward() {
		stopAutoPlay();
		advanceForwardStep();
	}

	private void advanceForwardStep() {
		if (simulation == null) {
			return;
		}
		simulation.setStepSize(stepSpinner.getValue() != null ? stepSpinner.getValue() : 1);
		simulation.forward();
		simulation.statistics();
		updateControlsState();
	}

	private void advanceToNextEvent() {
		stopAutoPlay();
		if (simulation == null || simulation.getCurrentTick() >= simulation.getDuration()) {
			return;
		}
		SimulationEventFilter filter = (nextEventCombo != null && nextEventCombo.getValue() != null)
				? nextEventCombo.getValue()
				: SimulationEventFilter.ANY;
		int targetTick = SimulationEventMatcher.findNextEventTick(
				simulation.getTrace(), simulation.getCurrentTick(), filter);
		if (targetTick > simulation.getCurrentTick()) {
			simulation.seekToTick(targetTick);
			simulation.statistics();
		}
		updateTickLabel();
		updateControlsState();
	}

	private void updateExplainerBar(String reason) {
		lastDecisionReason = (reason == null) ? "" : reason.trim();
		updatePolicyTooltip();
	}

	private void simEnd() {
		stopAutoPlay();
		if (simulation == null) {
			return;
		}
		simulation.end();
		simulation.statistics();
		updateControlsState();
	}

	private void toggleAutoPlay() {
		if (autoPlaying) {
			stopAutoPlay();
		} else {
			startAutoPlay();
		}
	}

	private double getPlayIntervalSeconds() {
		return SimulationEventMatcher.clampPlayIntervalSeconds(
				(speedSpinner != null) ? speedSpinner.getValue() : null);
	}

	private void startAutoPlay() {
		if (simulation == null || simulation.getCurrentTick() >= simulation.getDuration()) {
			return;
		}
		autoPlaying = true;
		refreshPlayButtonAppearance();
		restartAutoPlayTimer();
		updateControlsState();
	}

	private void restartAutoPlayTimer() {
		if (playTimeline != null) {
			playTimeline.stop();
		}
		double intervalSec = getPlayIntervalSeconds();
		playTimeline = new Timeline(new KeyFrame(Duration.seconds(intervalSec), e -> {
			if (simulation == null || simulation.getCurrentTick() >= simulation.getDuration()) {
				stopAutoPlay();
				return;
			}
			advanceForwardStep();
			if (simulation == null || simulation.getCurrentTick() >= simulation.getDuration()) {
				stopAutoPlay();
			}
		}));
		playTimeline.setCycleCount(Animation.INDEFINITE);
		playTimeline.play();
	}

	private void stopAutoPlay() {
		if (playTimeline != null) {
			playTimeline.stop();
			playTimeline = null;
		}
		if (autoPlaying) {
			autoPlaying = false;
			refreshPlayButtonAppearance();
			updateControlsState();
		}
	}

	private void refreshPlayButtonAppearance() {
		if (btnPlayStop != null) {
			btnPlayStop.setGraphic(FxIcons.accentVector(autoPlaying ? "pause" : "play", 18));
			btnPlayStop.setTooltip(I18n.tooltip(autoPlaying
					? Language::getStopAutomaticAdvancementTT
					: Language::getPlayAutomaticAdvancementTT));
		}
		if (mniPlayStop != null) {
			mniPlayStop.setGraphic(FxIcons.accentVector(autoPlaying ? "pause" : "play", 15));
			I18n.bind(mniPlayStop.textProperty(), autoPlaying
					? Language::getStopAutomaticAdvancementTT
					: Language::getPlayAutomaticAdvancementTT);
		}
	}

	@Override
	public void onSimulationReset() {
		Configuration viewCfg = (simulation != null) ? simulation.getEffectiveConfiguration() : configuration;
		if (viewCfg != null) {
			runningGraphPane.resetPlayback();
			resourcesGraphPane.updateState(null);
			simulationTables.updateState(null);
		}
		latestStateSlice = Collections.emptyList();
		statisticsPane.clear();
		runningGraphPane.updateStatistics(null);
		runningGraphPane.setStatusText(Language.getSimulationAtInitialState(), null);
		setStatus(Language.getSimulationAtInitialState(), "status-pill-neutral", Language.getStatusInitial());
		updateExplainerBar(null);
		updateTickLabel();
		updateControlsState();
	}

	@Override
	public void onStateChanged(State state) {
		resourcesGraphPane.updateState(state);
		simulationTables.updateState(state);
		updateExplainerBar(state != null ? state.getDecisionReason() : null);
		int currentTick = (simulation != null) ? simulation.getCurrentTick() : 0;
		String eventSummary = (eventLogPane != null)
				? eventLogPane.getEventSummaryForTick(currentTick, state)
				: (state != null ? state.getDecisionReason() : "");
		if (state != null && state.isDeadlock()) {
			runningGraphPane.setStatusText(
					Language.getDeadlockSimulationTerminated(),
					"-fx-text-fill: #dc2626; -fx-font-weight: bold;");
			setStatus(Language.getDeadlockSimulationTerminated(), "status-pill-danger", Language.getDeadlock());
		} else if (state != null && state.isCeilingPriorityViolation()) {
			runningGraphPane.setStatusText(
					Language.getIcppViolation(),
					"-fx-text-fill: #dc2626; -fx-font-weight: bold;");
			setStatus(eventSummary, "status-pill-danger", Language.getIcppViolation());
		} else if (state != null && state.isPriorityInversion()) {
			runningGraphPane.setStatusText("", null);
			setStatus(eventSummary, "status-pill-warn", Language.getPriorityBoosted());
		} else {
			runningGraphPane.setStatusText("", null);
			setStatus(eventSummary, "status-pill-neutral", Language.getStatusRunning());
		}
		updateTickLabel();
	}

	@Override
	public void onRunningTimelineUpdated(List<SimulatedProcess> executed) {
		runningGraphPane.updateTimeline(executed);
		simulationTables.updateExecutedProgress(executed);
		updateTickLabel();
	}

	@Override
	public void onMultiCoreTimelineUpdated(List<List<SimulatedProcess>> perTickRunning) {
		runningGraphPane.updateMultiCoreTimeline(perTickRunning);
		simulationTables.updateMultiCoreProgress(perTickRunning);
		updateTickLabel();
	}

	@Override
	public void onStateTimelineUpdated(List<State> states) {
		this.latestStateSlice = (states != null) ? states : Collections.emptyList();
		runningGraphPane.updateStateTimeline(states);
		Configuration viewCfg = (simulation != null) ? simulation.getEffectiveConfiguration() : configuration;
		if (viewCfg != null && statisticsPane != null) {
			statisticsPane.updatePriorityHistory(viewCfg.getProcesses(), states);
		}
	}

	@Override
	public void onStatisticsUpdated(Statistics statistics) {
		statisticsPane.updateStatistics(statistics);
		Configuration viewCfg = (simulation != null) ? simulation.getEffectiveConfiguration() : configuration;
		statisticsPane.updateDiagnostics(DiagnosticsAnalyzer.analyze(viewCfg, latestStateSlice, statistics));
		runningGraphPane.updateStatistics(statistics);
	}

	@Override
	public void onSimulationTerminated() {
		stopAutoPlay();
		State now = simulation != null ? simulation.getCurrentState() : null;
		if (now != null && now.isDeadlock()) {
			runningGraphPane.setStatusText(
					Language.getDeadlockSimulationTerminated(),
					"-fx-text-fill: #dc2626; -fx-font-weight: bold;");
			setStatus(Language.getDeadlockSimulationTerminated(), "status-pill-danger", Language.getDeadlock());
		} else {
			runningGraphPane.setStatusText(
					Language.getSimulationCompleted(),
					"-fx-text-fill: #16a34a; -fx-font-weight: bold;");
			setStatus(Language.getSimulationCompleted(), "status-pill-ok", Language.getStatusCompleted());
		}
		if (now != null && !now.getDecisionReason().isBlank()) {
			updateExplainerBar(now.getDecisionReason());
		}
		updateTickLabel();
		updateControlsState();
	}

	private void updateTickLabel() {
		int tick = (simulation == null) ? 0 : simulation.getCurrentTick();
		int dur = (simulation == null) ? 0 : simulation.getDuration();
		tickLabel.setText(Language.getTickWord() + " " + tick + " / " + dur);
		if (runningGraphPane != null) {
			runningGraphPane.setCurrentTick(tick);
		}
		if (eventLogPane != null) {
			eventLogPane.highlightTick(tick);
		}
		if (tickScrubber != null) {
			updatingScrubber = true;
			try {
				tickScrubber.setMax(Math.max(1, dur));
				tickScrubber.setValue(tick);
				tickScrubber.setDisable(simulation == null || dur <= 0);
			} finally {
				updatingScrubber = false;
			}
		}
	}

	private void updateControlsState() {
		boolean hasConf = configuration != null && simulation != null;
		int tick = hasConf ? simulation.getCurrentTick() : 0;
		int dur = hasConf ? simulation.getDuration() : 0;
		boolean atStart = !hasConf || tick == 0;
		boolean atEnd = !hasConf || tick >= dur;

		btnSave.setDisable(!hasConf);
		btnModify.setDisable(!hasConf);
		mniSave.setDisable(!hasConf);
		if (mniSaveAs != null) {
			mniSaveAs.setDisable(!hasConf);
		}
		if (exportMenu != null) {
			exportMenu.setDisable(!hasConf);
		}
		if (mniExportYaml != null) {
			mniExportYaml.setDisable(!hasConf);
		}
		if (mniExportCsv != null) {
			mniExportCsv.setDisable(!hasConf);
		}
		if (mniExportProcessMetricsCsv != null) {
			mniExportProcessMetricsCsv.setDisable(!hasConf);
		}
		if (mniExportPng != null) {
			mniExportPng.setDisable(!hasConf);
		}
		mniModify.setDisable(!hasConf);
		if (mniCompare != null) {
			mniCompare.setDisable(!hasConf);
		}
		if (btnActivityCompare != null) {
			btnActivityCompare.setDisable(!hasConf);
		}
		if (quickPolicyBar != null) {
			quickPolicyBar.syncFromConfiguration(configuration);
		}

		btnStart.setDisable(atStart);
		btnBack.setDisable(atStart);
		mniStart.setDisable(atStart);
		mniBack.setDisable(atStart);

		btnForward.setDisable(atEnd);
		btnEnd.setDisable(atEnd);
		mniForward.setDisable(atEnd);
		mniEnd.setDisable(atEnd);
		if (btnPlayStop != null) {
			btnPlayStop.setDisable(!hasConf || (atEnd && !autoPlaying));
		}
		if (mniPlayStop != null) {
			mniPlayStop.setDisable(!hasConf || (atEnd && !autoPlaying));
		}
		if (btnNextEvent != null) {
			btnNextEvent.setDisable(atEnd);
		}
		if (btnDescribeConfig != null) {
			btnDescribeConfig.setDisable(!hasConf);
		}
		if (nextEventCombo != null) {
			nextEventCombo.setDisable(!hasConf);
		}
	}

	private void switchLanguage(String languageName) {
		Language.setLanguage(languageName);
		RainbowConfig.saveLanguage(languageName);
		RadioMenuItem matchedItem = languageMenuItems.get(RainbowConfig.getLanguage());
		if (matchedItem != null) {
			matchedItem.setSelected(true);
		}
		I18n.refresh();
		if (nextEventCombo != null) {
			SimulationEventFilter prevFilter = nextEventCombo.getValue();
			nextEventCombo.getItems().setAll(SimulationEventFilter.values());
			nextEventCombo.setValue(prevFilter != null ? prevFilter : SimulationEventFilter.ANY);
		}
		updateTickLabel();
		if (simulation != null) {
			State current = simulation.getCurrentState();
			if (current == null) {
				onSimulationReset();
			} else {
				onStateChanged(current);
				simulation.statistics();
				if (simulation.getCurrentTick() >= simulation.getDuration()) {
					onSimulationTerminated();
				}
			}
		} else {
			setStatus(Language.getSimulationAtInitialState(), "status-pill-neutral", Language.getReadyState());
		}
	}

	private static Path layoutFilePath() {
		return RainbowConfig.getUserConfigDirectory().resolve("layout.properties");
	}

	private void saveLayoutQuietly() {
		if (dockWorkspace == null) {
			return;
		}
		try {
			dockWorkspace.saveLayout(layoutFilePath());
		} catch (IOException ex) {
			LOG.log(System.Logger.Level.DEBUG, "Unable to save dock layout: {0}", ex.getMessage());
		}
	}

	private void switchTheme(String themeName) {
		RainbowConfig.saveTheme(themeName);
		applyResolvedTheme(themeName);
	}

	private void applyResolvedTheme(String themeName) {
		applyTheme(themeName);
		boolean dark = resolveDarkMode(themeName);
		runningGraphPane.setDarkMode(dark);
		resourcesGraphPane.setDarkMode(dark);
		if (dockWorkspace != null) {
			dockWorkspace.syncThemeStylesheets();
		}
	}

	private boolean resolveDarkMode(String themeName) {
		if ("Dark".equalsIgnoreCase(themeName)) {
			return true;
		}
		if ("System".equalsIgnoreCase(themeName)) {
			return Platform.getPreferences().getColorScheme() == ColorScheme.DARK;
		}
		return false;
	}

	private void toggleColorblindPalette(boolean enabled) {
		ProcessColorPalette.setColorblindMode(enabled);
		RainbowConfig.saveColorblindPalette(enabled);
		runningGraphPane.refreshView();
		resourcesGraphPane.updateState(simulation != null ? simulation.getCurrentState() : null);
	}

	private void installDragAndDrop() {
		rootPane.setOnDragOver(event -> {
			Dragboard db = event.getDragboard();
			if (db.hasFiles() && SimulationEventMatcher.findFirstYamlFile(db.getFiles()) != null) {
				event.acceptTransferModes(TransferMode.COPY);
			}
			event.consume();
		});
		rootPane.setOnDragDropped(event -> {
			Dragboard db = event.getDragboard();
			File dropped = db.hasFiles() ? SimulationEventMatcher.findFirstYamlFile(db.getFiles()) : null;
			boolean success = false;
			if (dropped != null && confirmSaveIfDirty()) {
				success = openYamlFile(dropped);
			}
			event.setDropCompleted(success);
			event.consume();
		});
	}

	private void installKeyboardShortcuts() {
		scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
			Node focused = scene.getFocusOwner();
			if (focused instanceof TextInputControl || focused instanceof ComboBox<?> || focused instanceof Spinner<?>) {
				return;
			}
			if (event.getCode() == KeyCode.SPACE) {
				toggleAutoPlay();
				event.consume();
			} else if (event.getCode() == KeyCode.LEFT) {
				simBackward();
				event.consume();
			} else if (event.getCode() == KeyCode.RIGHT) {
				simForward();
				event.consume();
			} else if (event.getCode() == KeyCode.HOME) {
				simStart();
				event.consume();
			} else if (event.getCode() == KeyCode.END) {
				simEnd();
				event.consume();
			} else if (event.getCode() == KeyCode.ESCAPE) {
				if (runningGraphPane != null && runningGraphPane.hasSelection()) {
					runningGraphPane.clearSelection();
					event.consume();
				} else if (highlightedProcessName != null) {
					clearHighlightedProcess();
					event.consume();
				}
			}
		});
	}

	private void toggleHighlightedProcess(String processName) {
		if (processName == null || processName.isBlank() || processName.equals(highlightedProcessName)) {
			clearHighlightedProcess();
			return;
		}
		highlightedProcessName = processName;
		if (runningGraphPane != null) {
			runningGraphPane.setHighlightedProcess(processName);
		}
		if (resourcesGraphPane != null) {
			resourcesGraphPane.setHighlightedProcess(processName);
		}
		if (simulationTables != null) {
			simulationTables.setHighlightedProcess(processName);
		}
		if (statisticsPane != null) {
			statisticsPane.setHighlightedProcess(processName);
		}
	}

	private void clearHighlightedProcess() {
		highlightedProcessName = null;
		if (runningGraphPane != null) {
			runningGraphPane.setHighlightedProcess(null);
		}
		if (resourcesGraphPane != null) {
			resourcesGraphPane.setHighlightedProcess(null);
		}
		if (simulationTables != null) {
			simulationTables.setHighlightedProcess(null);
		}
		if (statisticsPane != null) {
			statisticsPane.setHighlightedProcess(null);
		}
	}

	private void recordRecentFile(File file) {
		if (file == null) {
			return;
		}
		RainbowConfig.addRecentFile(file.toPath());
		rebuildRecentMenu();
	}

	private void rebuildRecentMenu() {
		if (recentMenu == null) {
			return;
		}
		recentMenu.getItems().clear();
		List<Path> recent = RainbowConfig.getRecentFiles();
		if (recent.isEmpty()) {
			MenuItem empty = new MenuItem("(empty)");
			empty.setDisable(true);
			recentMenu.getItems().add(empty);
			return;
		}
		for (Path p : recent) {
			Path fileName = p.getFileName();
			MenuItem item = new MenuItem(fileName != null ? fileName.toString() : p.toString());
			item.setOnAction(e -> loadExampleFile(p.toFile()));
			recentMenu.getItems().add(item);
		}
	}

	private CheckMenuItem createViewCheckItem(String viewId, Supplier<String> titleSupplier) {
		CheckMenuItem item = new CheckMenuItem();
		I18n.bind(item.textProperty(), titleSupplier);
		item.setSelected(dockWorkspace != null && dockWorkspace.isViewOpen(viewId));
		item.setOnAction(e -> {
			if (dockWorkspace != null) {
				dockWorkspace.setViewOpen(viewId, item.isSelected());
			}
		});
		viewCheckItems.put(viewId, item);
		return item;
	}

	private void syncViewsMenu() {
		if (dockWorkspace == null) {
			return;
		}
		for (Map.Entry<String, CheckMenuItem> entry : viewCheckItems.entrySet()) {
			boolean open = dockWorkspace.isViewOpen(entry.getKey());
			entry.getValue().setSelected(open);
			Button railBtn = activityViewButtons.get(entry.getKey());
			if (railBtn != null) {
				railBtn.getStyleClass().remove("activity-btn-active");
				if (open) {
					railBtn.getStyleClass().add("activity-btn-active");
				}
			}
		}
	}

	private void applyPolicyBarVisibility(boolean visible, boolean persist) {
		uiSettings.setPolicyBarVisible(visible);
		if (policyToolBar != null) {
			policyToolBar.setVisible(visible);
			policyToolBar.setManaged(visible);
		}
		if (mniTogglePolicyBar != null) {
			mniTogglePolicyBar.setSelected(visible);
		}
		updatePolicyBarButtonStyle();
		if (persist) {
			saveUiSettingsQuietly();
		}
	}

	private void updatePolicyBarButtonStyle() {
		if (btnActivityPolicyBar != null) {
			btnActivityPolicyBar.getStyleClass().remove("activity-btn-active");
			if (uiSettings.isPolicyBarVisible()) {
				btnActivityPolicyBar.getStyleClass().add("activity-btn-active");
			}
		}
	}

	private void saveUiSettingsQuietly() {
		if (uiSettings == null) {
			return;
		}
		if (scene != null && scene.getWidth() >= 960 && scene.getHeight() >= 640) {
			uiSettings.setWindowWidth(scene.getWidth());
			uiSettings.setWindowHeight(scene.getHeight());
		}
		uiSettings.saveDefaultQuietly();
	}

	private void applyTheme(String themeName) {
		String cssPath = resolveDarkMode(themeName)
				? "/styles/rainbow-dark.css"
				: "/styles/rainbow-light.css";
		URL url = getClass().getResource(cssPath);
		if (url != null) {
			scene.getStylesheets().setAll(url.toExternalForm());
		}
	}

	private void setStatus(String message, String pillClass, String pillText) {
		String fullText = (message == null) ? "" : message;
		String display = SimulationEventMatcher.truncateStatusText(
				fullText, SimulationEventMatcher.DEFAULT_MAX_STATUS_CHARS);
		statusLabel.setText(display);
		if (fullText.isBlank()) {
			statusLabel.setTooltip(null);
		} else {
			Tooltip fullTip = I18n.tooltip(fullText);
			fullTip.setWrapText(true);
			fullTip.setMaxWidth(540);
			statusLabel.setTooltip(fullTip);
		}
		statusPill.setText(pillText == null ? "" : pillText);
		statusPill.getStyleClass().removeAll("status-pill-neutral", "status-pill-ok", "status-pill-warn", "status-pill-danger");
		statusPill.getStyleClass().add(pillClass);
	}

	private boolean confirmSaveIfDirty() {
		if (configuration == null || configurationSaved) {
			return true;
		}
		Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
		alert.initOwner(primaryStage);
		alert.setTitle(RainbowConfig.getApplicationName());
		alert.setHeaderText(Language.getSaveQ());
		ButtonType yes = new ButtonType(Language.getYes(), ButtonBar.ButtonData.YES);
		ButtonType no = new ButtonType(Language.getNo(), ButtonBar.ButtonData.NO);
		ButtonType abort = new ButtonType(Language.getAbort(), ButtonBar.ButtonData.CANCEL_CLOSE);
		alert.getButtonTypes().setAll(yes, no, abort);
		Optional<ButtonType> res = alert.showAndWait();
		if (res.isEmpty() || res.get() == abort) {
			return false;
		}
		if (res.get() == yes) {
			return saveConfiguration();
		}
		return true;
	}

	private void openHelp(ManualDocTab tab) {
		new UserManualDialog(primaryStage, uri -> getHostServices().showDocument(uri), tab).showAndWait();
	}

	private void showError(String title, String message) {
		Alert alert = new Alert(Alert.AlertType.ERROR);
		alert.initOwner(primaryStage);
		alert.setTitle(title);
		alert.setHeaderText(null);
		alert.setContentText(message);
		alert.showAndWait();
	}
}
