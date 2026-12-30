package org.rainbow.fx;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.rainbow.data.ConcurrencyProtocol;
import org.rainbow.fx.dialogs.ComparePoliciesDialog;
import org.rainbow.fx.dialogs.ExampleBrowserDialog;
import org.rainbow.fx.dialogs.KeyboardShortcutsDialog;
import org.rainbow.fx.dialogs.LanguagePickerDialog;
import org.rainbow.fx.dialogs.PythonPolicyDialog;
import org.rainbow.fx.util.FxIcons;
import org.rainbow.fx.util.FxSnapshot;
import org.rainbow.fx.util.I18n;
import org.rainbow.fx.util.ProcessColorPalette;
import org.rainbow.io.SimulationYamlExporter;
import org.rainbow.scheduler.SchedulingPolicyType;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.geometry.Insets;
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
import javafx.scene.control.ListCell;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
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
import org.rainbow.data.Configuration;
import org.rainbow.data.Id;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.fx.dialogs.AboutDialog;
import org.rainbow.fx.dialogs.ConfigurationDialog;
import org.rainbow.fx.dialogs.GuidedLabsDialog;
import org.rainbow.fx.dialogs.SummaryDialog;
import org.rainbow.fx.dialogs.UserManualDialog;
import org.rainbow.fx.dialogs.WorkloadGeneratorDialog;
import org.rainbow.fx.dock.DockWorkspace;
import org.rainbow.fx.dock.DockWorkspace.ZoneSlot;
import org.rainbow.fx.views.EventLogPane;
import org.rainbow.fx.views.ResourcesGraphPane;
import org.rainbow.fx.views.RunningGraphPane;
import org.rainbow.fx.views.SimulationTables;
import org.rainbow.fx.views.StatisticsPane;
import org.rainbow.config.RainbowConfig;
import org.rainbow.config.UiSettings;
import org.rainbow.language.Language;
import org.rainbow.io.ConfigurationFileService;
import org.rainbow.simulation.DiagnosticsAnalyzer;
import org.rainbow.simulation.Simulation;
import org.rainbow.simulation.SimulationListener;
import org.rainbow.simulation.WorkloadGenerator;
import org.rainbow.data.State;
import org.rainbow.simulation.Statistics;

/**
 * Primary JavaFX application window for Rainbow.
 */
public class RainbowFXApp extends Application implements SimulationListener {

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
	private Tooltip quickSchedTooltip;
	private Slider tickScrubber;
	private boolean updatingScrubber = false;
	private Spinner<Integer> stepSpinner;
	private Spinner<Double> speedSpinner;
	private ComboBox<EventFilter> nextEventCombo;
	private Button btnNextEvent;

	private Button btnSave;
	private Button btnModify;
	private Button btnSummary;
	private Button btnStart;
	private Button btnBack;
	private Button btnPlayStop;
	private Button btnForward;
	private Button btnEnd;

	private Menu recentMenu;
	private MenuItem mniSave;
	private MenuItem mniExportYaml;
	private MenuItem mniExportPng;
	private MenuItem mniModify;
	private MenuItem mniSummary;
	private MenuItem mniCompare;
	private MenuItem mniStart;
	private MenuItem mniBack;
	private MenuItem mniPlayStop;
	private MenuItem mniForward;
	private MenuItem mniEnd;

	private Timeline playTimeline;
	private boolean autoPlaying = false;

	private ComboBox<String> quickSchedCombo;
	private ComboBox<String> quickAssignCombo;
	private ComboBox<ConcurrencyProtocol> quickProtocolCombo;
	private Spinner<Integer> quickCoresSpinner;
	private Spinner<Integer> quickQuantumSpinner;
	private Spinner<Integer> quickCtxSwitchSpinner;
	private Spinner<Integer> quickMigrationSpinner;
	private boolean syncingQuickControls = false;

	private Configuration configuration;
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
				() -> FxIcons.vector("gantt", 15), runningGraphPane, ZoneSlot.TOP_LEFT, true);
		dockWorkspace.registerView(VIEW_RAG, Language::getGraphOfResourcesAssignment,
				() -> FxIcons.vector("graph", 15), resourcesGraphPane, ZoneSlot.TOP_RIGHT, true);
		dockWorkspace.registerView(VIEW_STATISTICS, Language::getStatistics,
				() -> FxIcons.vector("stats", 15), statisticsPane, ZoneSlot.BOTTOM_LEFT, true);
		dockWorkspace.registerView(VIEW_PROCESSES, Language::getProcesses,
				() -> FxIcons.vector("table", 15), simulationTables.getProcessesTable(), ZoneSlot.BOTTOM_LEFT, false);
		dockWorkspace.registerView(VIEW_EVENT_LOG, Language::getEventLog,
				() -> FxIcons.vector("log", 15), eventLogPane, ZoneSlot.BOTTOM_LEFT, false);
		dockWorkspace.registerView(VIEW_RESOURCES, Language::getResources,
				() -> FxIcons.vector("table", 15), simulationTables.getResourcesTable(), ZoneSlot.BOTTOM_LEFT, false);
		dockWorkspace.registerView(VIEW_READY, Language::getReadyQueue,
				() -> FxIcons.vector("table", 15), simulationTables.getReadyTable(), ZoneSlot.BOTTOM_LEFT, false);
		dockWorkspace.registerView(VIEW_TERMINATED, Language::getTerminated,
				() -> FxIcons.vector("table", 15), simulationTables.getTerminatedTable(), ZoneSlot.BOTTOM_LEFT, false);

		policyToolBar = buildPolicyToolBar();
		applyPolicyBarVisibility(uiSettings.isPolicyBarVisible(), false);
		VBox topChrome = new VBox(buildMenuBar(), buildToolBar(), policyToolBar);
		VBox activityRail = buildActivityRail();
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
		MenuItem mniOpen = boundMenuItem(Language::getOpenConfiguration, FxIcons.vector("open", 15), e -> openConfigurationFile());
		mniOpen.setAccelerator(new KeyCodeCombination(KeyCode.O, KeyCombination.SHORTCUT_DOWN));
		MenuItem mniBrowseExamples = boundMenuItem(Language::getBrowseExamples, FxIcons.vector("search", 15), e -> openExampleBrowser());
		mniBrowseExamples.setAccelerator(new KeyCodeCombination(KeyCode.O, KeyCombination.SHORTCUT_DOWN, KeyCombination.SHIFT_DOWN));
		Menu mniExamples = buildExamplesMenu();
		recentMenu = boundMenu(Language::getOpenRecent);
		rebuildRecentMenu();
		mniSave = boundMenuItem(Language::getSave, FxIcons.vector("save", 15), e -> saveConfiguration());
		mniSave.setAccelerator(new KeyCodeCombination(KeyCode.S, KeyCombination.SHORTCUT_DOWN));

		mniExportYaml = boundMenuItem(Language::getExportYamlOutput, FxIcons.vector("export", 15), e -> exportYamlOutput());
		mniExportYaml.setAccelerator(new KeyCodeCombination(KeyCode.E, KeyCombination.SHORTCUT_DOWN, KeyCombination.SHIFT_DOWN));
		mniExportPng = boundMenuItem(Language::getExportGanttPng, FxIcons.vector("image", 15), e -> exportGanttPng());

		mniSummary = boundMenuItem(Language::getConfigurationSummary, FxIcons.vector("summary", 15), e -> showSummary());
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
		MenuItem mniGenerateWorkload = new MenuItem("Generate Workload...", FxIcons.vector("random", 15));
		mniGenerateWorkload.setAccelerator(new KeyCodeCombination(KeyCode.G, KeyCombination.SHORTCUT_DOWN));
		mniGenerateWorkload.setOnAction(e -> openWorkloadGenerator());
		fileMenu.getItems().addAll(mniNew, mniGenerateWorkload, mniOpen, mniBrowseExamples, mniExamples, recentMenu, mniSave,
				new SeparatorMenuItem(), mniExportYaml, mniExportPng, mniSummary,
				new SeparatorMenuItem(), mniExit);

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
		MenuItem vDefaultLayout = boundMenuItem(Language::getDefaultLayout, null, e -> dockWorkspace.applyDefaultLayout());
		MenuItem vQuadLayout = boundMenuItem(Language::getFourQuadrantLayout, null,
				e -> dockWorkspace.applyFourQuadrantLayout(VIEW_STATISTICS));
		MenuItem vMaximumLayout = boundMenuItem(Language::getMaximumLayout, null, e -> dockWorkspace.applyMaximumLayout());
		viewsMenu.getItems().addAll(vRunning, vRag, new SeparatorMenuItem(),
				vProcs, vStats, vEventLog, vRes, vReady, vTerm, new SeparatorMenuItem(),
				mniTogglePolicyBar, new SeparatorMenuItem(),
				vDefaultLayout, vQuadLayout, vMaximumLayout);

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
				e -> openHelp(UserManualDialog.DocTab.USER_MANUAL));
		MenuItem mniDevGuide = new MenuItem("Developer Guide & Architecture", FxIcons.vector("code", 15));
		mniDevGuide.setOnAction(e -> openHelp(UserManualDialog.DocTab.DEVELOPER_MANUAL));
		MenuItem mniReleaseNotes = new MenuItem("Release Notes", FxIcons.vector("summary", 15));
		mniReleaseNotes.setOnAction(e -> openHelp(UserManualDialog.DocTab.RELEASE_NOTES));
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
		Button btnOpen = vectorButton("open", false, Language::getLoadSavedConfigurationTT, e -> openConfigurationFile());
		btnSave = vectorButton("save", false, Language::getSaveConfigurationTT, e -> saveConfiguration());
		btnModify = vectorButton("edit", false, Language::getModifyConfigurationTT, e -> modifyConfiguration());
		Button btnGenerate = vectorButton("random", false, () -> "Generate Workload... (Ctrl+G)", e -> openWorkloadGenerator());
		btnSummary = vectorButton("summary", false, Language::getConfigurationSummary, e -> showSummary());

		btnStart = vectorButton("start", false, Language::getMoveToInitialStateTT, e -> simStart());
		btnBack = vectorButton("backward", false, Language::getMoveBackwardStepTT, e -> simBackward());
		btnPlayStop = vectorButton("play", true, Language::getPlayAutomaticAdvancementTT, e -> toggleAutoPlay());
		btnForward = vectorButton("forward", false, Language::getMoveForwardStepTT, e -> simForward());
		btnEnd = vectorButton("end", false, Language::getMoveToFinalStateTT, e -> simEnd());

		stepSpinner = new Spinner<Integer>(1, 50, 1);
		stepSpinner.setPrefWidth(68);
		stepSpinner.setEditable(true);
		stepSpinner.setTooltip(I18n.tooltip(Language::getSetDelaySimulationTT));

		speedSpinner = new Spinner<Double>(0.1, 5.0, 0.5, 0.1);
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

		nextEventCombo = new ComboBox<EventFilter>();
		nextEventCombo.getItems().setAll(EventFilter.values());
		nextEventCombo.setValue(EventFilter.ANY);
		nextEventCombo.setPrefWidth(135);
		btnNextEvent = new Button();
		I18n.bind(btnNextEvent.textProperty(), Language::getNextEvent);
		btnNextEvent.setOnAction(e -> advanceToNextEvent());

		return new ToolBar(
				btnNew, btnOpen, btnSave, btnModify, btnGenerate, btnSummary,
				new Separator(),
				btnStart, btnBack, btnPlayStop, btnForward, btnEnd,
				stepLbl, stepSpinner, speedLbl, speedSpinner,
				new Separator(),
				nextEventCombo, btnNextEvent);
	}

	private ToolBar buildPolicyToolBar() {
		quickSchedCombo = new ComboBox<String>();
		quickSchedCombo.getItems().setAll(RainbowConfig.getSchedulingPolicies());
		quickSchedCombo.setPrefWidth(220);
		quickSchedTooltip = I18n.tooltip(Language.getSchedulingPolicy());
		quickSchedCombo.setTooltip(quickSchedTooltip);
		quickSchedCombo.setCellFactory(listView -> new ListCell<String>() {
			@Override
			protected void updateItem(String item, boolean empty) {
				super.updateItem(item, empty);
				if (empty || item == null) {
					setText(null);
					setTooltip(null);
				} else {
					setText(item);
					SchedulingPolicyType type = SchedulingPolicyType.fromName(item);
					setTooltip(I18n.tooltip(item + "\n" + type.getDescription()));
				}
			}
		});
		quickSchedCombo.setOnAction(e -> applyQuickToolbarOverride());

		quickAssignCombo = new ComboBox<String>();
		quickAssignCombo.getItems().setAll(RainbowConfig.getAssignmentPolicies());
		quickAssignCombo.setPrefWidth(185);
		quickAssignCombo.setTooltip(I18n.tooltip(Language::getAssignmentPolicy));
		quickAssignCombo.setOnAction(e -> applyQuickToolbarOverride());

		quickProtocolCombo = new ComboBox<ConcurrencyProtocol>();
		quickProtocolCombo.getItems().setAll(ConcurrencyProtocol.values());
		quickProtocolCombo.setPrefWidth(165);
		quickProtocolCombo.setTooltip(I18n.tooltip(Language::getLockProtocol));
		quickProtocolCombo.setOnAction(e -> applyQuickToolbarOverride());

		quickCoresSpinner = new Spinner<Integer>(1, 16, 1);
		quickCoresSpinner.setPrefWidth(64);
		quickCoresSpinner.setTooltip(I18n.tooltip(Language::getCpuCores));
		quickCoresSpinner.valueProperty().addListener((obs, o, n) -> applyQuickToolbarOverride());

		Label coresLbl = new Label();
		I18n.bind(coresLbl.textProperty(), () -> Language.getCpuCores() + ":");

		quickQuantumSpinner = new Spinner<Integer>(1, Math.max(20, RainbowConfig.getMaxQuantum()), 2);
		quickQuantumSpinner.setPrefWidth(64);
		quickQuantumSpinner.setTooltip(I18n.tooltip(Language::getQuantum));
		quickQuantumSpinner.valueProperty().addListener((obs, o, n) -> applyQuickToolbarOverride());

		Label quantumLbl = new Label();
		I18n.bind(quantumLbl.textProperty(), () -> Language.getQuantum() + ":");

		quickCtxSwitchSpinner = new Spinner<Integer>(0, 20, 0);
		quickCtxSwitchSpinner.setPrefWidth(64);
		quickCtxSwitchSpinner.setTooltip(I18n.tooltip(Language::getContextSwitchCost));
		quickCtxSwitchSpinner.valueProperty().addListener((obs, o, n) -> applyQuickToolbarOverride());

		Label ctxLbl = new Label();
		I18n.bind(ctxLbl.textProperty(), () -> Language.getContextSwitchCost() + ":");

		quickMigrationSpinner = new Spinner<Integer>(0, 20, 0);
		quickMigrationSpinner.setPrefWidth(64);
		quickMigrationSpinner.setTooltip(I18n.tooltip(
				"SMP cross-core migration penalty in ticks (applies when CPU Cores > 1)"));
		quickMigrationSpinner.valueProperty().addListener((obs, o, n) -> applyQuickToolbarOverride());

		Label migLbl = new Label();
		I18n.bind(migLbl.textProperty(), () -> Language.getMigrationCost() + ":");

		return new ToolBar(
				quickSchedCombo, quickAssignCombo, quickProtocolCombo,
				coresLbl, quickCoresSpinner,
				quantumLbl, quickQuantumSpinner,
				ctxLbl, quickCtxSwitchSpinner,
				migLbl, quickMigrationSpinner);
	}

	private Menu buildLanguageMenu() {
		Menu langMenu = boundMenu(Language::getLanguage);
		MenuItem mniPicker = boundMenuItem(Language::getChooseLanguage, null, e ->
				LanguagePickerDialog.pick(primaryStage, RainbowConfig.getLanguage())
						.ifPresent(this::switchLanguage));

		Menu groupAG = new Menu("A – G");
		Menu groupHP = new Menu("H – P");
		Menu groupRZ = new Menu("R – Z");

		List<Language.LanguageItem> sorted = new ArrayList<>(Arrays.asList(Language.getLanguages()));
		sorted.sort(Comparator.comparing(Language.LanguageItem::getName, String.CASE_INSENSITIVE_ORDER));

		ToggleGroup langGroup = new ToggleGroup();
		for (Language.LanguageItem item : sorted) {
			RadioMenuItem rmi = new RadioMenuItem(item.getDisplayName());
			rmi.setToggleGroup(langGroup);
			rmi.setSelected(item.getName().equals(RainbowConfig.getLanguage()));
			rmi.setOnAction(e -> switchLanguage(item.getName()));
			languageMenuItems.put(item.getName(), rmi);

			char first = Character.toUpperCase(item.getName().charAt(0));
			if (first <= 'G') {
				groupAG.getItems().add(rmi);
			} else if (first <= 'P') {
				groupHP.getItems().add(rmi);
			} else {
				groupRZ.getItems().add(rmi);
			}
		}

		langMenu.getItems().addAll(mniPicker, new SeparatorMenuItem(), groupAG, groupHP, groupRZ);
		return langMenu;
	}

	private Menu buildExamplesMenu() {
		Menu examplesMenu = boundMenu(Language::getOpenExample);
		Menu linuxMenu = boundMenu(Language::getLinuxExamples);
		Menu windowsMenu = boundMenu(Language::getWindowsExamples);
		Menu macosMenu = boundMenu(Language::getMacosExamples);
		Menu freebsdMenu = boundMenu(Language::getFreebsdExamples);
		Menu minixMenu = boundMenu(Language::getMinixExamples);
		Menu realtimeMenu = boundMenu(Language::getRealtimeExamples);
		Menu aiMenu = boundMenu(Language::getAiExamples);
		Menu diagnosticsMenu = boundMenu(Language::getDiagnosticsExamples);
		Menu perfMenu = boundMenu(Language::getPerfExamples);
		Menu classicMenu = boundMenu(Language::getClassicExamples);
		Menu resourceMenu = boundMenu(Language::getResourceExamples);
		Menu icppMenu = boundMenu(Language::getIcppExamples);
		File dir = new File("examples");
		File[] yamlFiles = dir.listFiles((d, n) -> n.endsWith(".yaml") || n.endsWith(".yml"));
		if (yamlFiles != null) {
			Arrays.sort(yamlFiles, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
			for (File f : yamlFiles) {
				MenuItem item = new MenuItem(f.getName());
				item.setOnAction(e -> loadExampleFile(f));
				String name = f.getName();
				if (name.startsWith("linux-")) {
					linuxMenu.getItems().add(item);
				} else if (name.startsWith("windows-")) {
					windowsMenu.getItems().add(item);
				} else if (name.startsWith("macos-")) {
					macosMenu.getItems().add(item);
				} else if (name.startsWith("freebsd-")) {
					freebsdMenu.getItems().add(item);
				} else if (name.startsWith("minix-")) {
					minixMenu.getItems().add(item);
				} else if (name.startsWith("realtime-")) {
					realtimeMenu.getItems().add(item);
				} else if (name.startsWith("ai-")) {
					aiMenu.getItems().add(item);
				} else if (name.startsWith("diagnostics-")) {
					diagnosticsMenu.getItems().add(item);
				} else if (name.startsWith("perf-")) {
					perfMenu.getItems().add(item);
				} else if (name.startsWith("scheduler_icpp-")) {
					icppMenu.getItems().add(item);
				} else if (name.startsWith("scheduler_assign_")) {
					resourceMenu.getItems().add(item);
				} else {
					classicMenu.getItems().add(item);
				}
			}
		}
		examplesMenu.getItems().addAll(
				linuxMenu, windowsMenu, macosMenu, freebsdMenu, minixMenu,
				realtimeMenu, aiMenu, diagnosticsMenu, perfMenu,
				new SeparatorMenuItem(),
				classicMenu, resourceMenu, icppMenu);
		return examplesMenu;
	}

	private void loadExampleFile(File file) {
		if (!confirmSaveIfDirty()) {
			return;
		}
		try {
			Configuration cfg = fileService.loadYaml(file);
			recordRecentFile(file);
			loadSimulation(cfg, true);
			setStatus(Language.getOpenConfiguration() + ": " + file.getName(), "status-pill-neutral", Language.getStatusLoaded());
		} catch (IOException ex) {
			showError(Language.getER001(), ex.getMessage());
		}
	}

	private void openExampleBrowser() {
		ExampleBrowserDialog.browse(primaryStage).ifPresent(this::loadExampleFile);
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
					WorkloadGenerator.Preset.MIXED_INTERACTIVE_BATCH, 42L, 6, 1, 0.8);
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

	private void applyQuickToolbarOverride() {
		if (syncingQuickControls || configuration == null) {
			return;
		}
		String sched = quickSchedCombo.getValue();
		String assign = quickAssignCombo.getValue();
		ConcurrencyProtocol proto = quickProtocolCombo.getValue();
		int cores = quickCoresSpinner.getValue() != null ? quickCoresSpinner.getValue() : 1;
		if (sched == null || assign == null || proto == null) {
			return;
		}
		if (proto == ConcurrencyProtocol.ICPP && !SchedulingPolicyType.fromName(sched).isIcppSupported()) {
			proto = ConcurrencyProtocol.NONE;
			syncingQuickControls = true;
			try {
				quickProtocolCombo.setValue(proto);
			} finally {
				syncingQuickControls = false;
			}
		}
		Configuration updated = configuration.copyWith(sched, assign, proto, cores);
		if (quickQuantumSpinner != null && quickQuantumSpinner.getValue() != null) {
			updated.setTimeSlice(quickQuantumSpinner.getValue().intValue());
		}
		if (quickCtxSwitchSpinner != null && quickCtxSwitchSpinner.getValue() != null) {
			updated.setContextSwitchCost(quickCtxSwitchSpinner.getValue().intValue());
		}
		if (quickMigrationSpinner != null && quickMigrationSpinner.getValue() != null) {
			updated.setMigrationCost(quickMigrationSpinner.getValue().intValue());
		}
		loadSimulation(updated, false);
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

	private void updatePolicyTooltip() {
		if (quickSchedTooltip == null) {
			return;
		}
		String policyName = (configuration != null && configuration.getSchedulingPolicy() != null)
				? configuration.getSchedulingPolicy()
				: (quickSchedCombo != null ? quickSchedCombo.getValue() : null);
		if (policyName == null || policyName.isBlank()) {
			quickSchedTooltip.setText(Language.getSchedulingPolicy());
			return;
		}
		SchedulingPolicyType type = SchedulingPolicyType.fromName(policyName);
		StringBuilder sb = new StringBuilder();
		sb.append(policyName).append('\n').append(type.getDescription());
		if (configuration != null) {
			boolean hasTitle = !configuration.getTitle().isBlank();
			boolean hasDesc = !configuration.getDescription().isBlank();
			boolean hasCat = !configuration.getCategory().isBlank();
			if (hasTitle || hasDesc) {
				sb.append("\n\n");
				if (hasCat) {
					sb.append('[').append(configuration.getCategory()).append("] ");
				}
				if (hasTitle) {
					sb.append(configuration.getTitle());
				}
				if (hasDesc) {
					if (hasTitle || hasCat) {
						sb.append('\n');
					}
					sb.append(configuration.getDescription());
				}
			}
		}
		if (lastDecisionReason != null && !lastDecisionReason.isBlank()) {
			sb.append("\n\nCurrent tick: ").append(lastDecisionReason);
		}
		quickSchedTooltip.setText(sb.toString());
	}

	private HBox buildStatusBar() {
		statusPill = new Label(Language.getReadyState());
		statusPill.getStyleClass().addAll("status-pill", "status-pill-neutral");
		statusLabel = new Label();
		statusLabel.setMinWidth(140);
		statusLabel.setMaxWidth(Double.MAX_VALUE);
		HBox.setHgrow(statusLabel, Priority.ALWAYS);

		tickScrubber = new Slider(0, 1, 0);
		tickScrubber.setPrefWidth(220);
		tickScrubber.setDisable(true);
		tickScrubber.setFocusTraversable(false);
		tickScrubber.valueProperty().addListener((obs, oldV, newV) -> {
			if (!updatingScrubber && simulation != null) {
				int target = (int) Math.round(newV.doubleValue());
				if (target != simulation.getCurrentTick()) {
					seekToTick(target);
				}
			}
		});

		tickLabel = new Label(Language.getTickWord() + " 0 / 0");
		tickLabel.setStyle("-fx-font-weight: bold;");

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
		result.ifPresent(cfg -> loadSimulation(cfg, false));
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
			loadSimulation(cfg, false);
			setStatus("Generated: " + cfg.getTitle(), "status-pill-neutral", Language.getStatusLoaded());
		});
	}

	private void openGuidedLabs() {
		GuidedLabsDialog labs = new GuidedLabsDialog(primaryStage, cfg -> {
			loadSimulation(cfg, true);
			simEnd();
			setStatus("Lab loaded: " + cfg.getTitle(), "status-pill-ok", Language.getStatusCompleted());
		});
		labs.show();
	}

	private void openConfigurationFile() {
		if (!confirmSaveIfDirty()) {
			return;
		}
		FileChooser chooser = new FileChooser();
		chooser.setTitle(Language.getOpenConfiguration());
		File examplesDir = new File("examples");
		if (examplesDir.isDirectory()) {
			chooser.setInitialDirectory(examplesDir);
		}
		chooser.getExtensionFilters().add(
				new FileChooser.ExtensionFilter(Language.getConfigurationFile(), "*.yaml", "*.yml"));
		File chosen = chooser.showOpenDialog(primaryStage);
		if (chosen == null) {
			return;
		}
		try {
			Configuration loaded = fileService.loadYaml(chosen);
			recordRecentFile(chosen);
			loadSimulation(loaded, true);
			setStatus(Language.getOpenConfiguration() + ": " + chosen.getName(), "status-pill-neutral", Language.getStatusLoaded());
		} catch (IOException ex) {
			showError(Language.getER001(), ex.getMessage());
		}
	}

	private boolean saveConfiguration() {
		if (configuration == null) {
			return false;
		}
		FileChooser chooser = new FileChooser();
		chooser.setTitle(Language.getSave());
		chooser.getExtensionFilters().add(
				new FileChooser.ExtensionFilter(Language.getExportYAML(), "*.yaml", "*.yml"));
		File chosen = chooser.showSaveDialog(primaryStage);
		if (chosen == null) {
			return false;
		}
		String lower = chosen.getName().toLowerCase();
		if (!lower.endsWith(".yaml") && !lower.endsWith(".yml")) {
			chosen = new File(chosen.getAbsolutePath() + ".yaml");
		}
		try {
			fileService.saveYaml(configuration, chosen);
			recordRecentFile(chosen);
			configurationSaved = true;
			setStatus(Language.getSave() + ": " + chosen.getName(), "status-pill-ok", Language.getStatusSaved());
			return true;
		} catch (IOException ex) {
			showError(Language.getER002(), ex.getMessage());
			return false;
		}
	}

	private void exportYamlOutput() {
		if (configuration == null) {
			return;
		}
		FileChooser chooser = new FileChooser();
		chooser.setTitle(Language.getExportYamlOutput());
		chooser.getExtensionFilters().add(
				new FileChooser.ExtensionFilter(Language.getExportYamlOutput(), "*.yaml", "*.yml"));
		File chosen = chooser.showSaveDialog(primaryStage);
		if (chosen == null) {
			return;
		}
		String lower = chosen.getName().toLowerCase();
		if (!lower.endsWith(".yaml") && !lower.endsWith(".yml")) {
			chosen = new File(chosen.getAbsolutePath() + ".yaml");
		}
		try {
			SimulationYamlExporter.exportYaml(configuration, chosen);
			setStatus(Language.getExportYamlOutput() + ": " + chosen.getName(), "status-pill-ok", Language.getStatusExported());
		} catch (IOException ex) {
			showError(Language.getER002(), ex.getMessage());
		}
	}

	private void exportGanttPng() {
		if (runningGraphPane == null || configuration == null) {
			return;
		}
		FileChooser chooser = new FileChooser();
		chooser.setTitle(Language.getExportGanttPng());
		chooser.getExtensionFilters().add(
				new FileChooser.ExtensionFilter(Language.getExportGanttPng(), "*.png"));
		File chosen = chooser.showSaveDialog(primaryStage);
		if (chosen == null) {
			return;
		}
		if (!chosen.getName().toLowerCase().endsWith(".png")) {
			chosen = new File(chosen.getAbsolutePath() + ".png");
		}
		try {
			FxSnapshot.savePng(runningGraphPane, chosen);
			setStatus(Language.getExportGanttPng() + ": " + chosen.getName(), "status-pill-ok", Language.getStatusSaved());
		} catch (IOException ex) {
			showError(Language.getER002(), ex.getMessage());
		}
	}

	private void showSummary() {
		if (configuration != null) {
			new SummaryDialog(primaryStage, configuration).showAndWait();
		}
	}

	private void loadSimulation(Configuration cfg, boolean saved) {
		stopAutoPlay();
		Simulation sim = new Simulation(cfg, this);
		if (sim.getEffectiveConfiguration().getProcesses().size() == 0 && cfg.getProcesses().size() > 0) {
			showError(Language.getError(), Language.getER003());
			return;
		}
		if (sim.getDuration() >= RainbowConfig.getMaxLengthSimulation()) {
			showError(Language.getError(), Language.getER003());
			return;
		}
		this.configuration = cfg;
		this.simulation = sim;
		this.configurationSaved = saved;
		clearHighlightedProcess();
		initViewsForConfiguration(sim.getEffectiveConfiguration());
		// Auto-hide Resource assignment view on pure CPU scenarios so Gantt gets full width;
		// automatically reopen it when a scenario configures shared resources.
		if (dockWorkspace != null) {
			boolean hasResources = !sim.getEffectiveConfiguration().getResources().isEmpty();
			dockWorkspace.setViewOpen(VIEW_RAG, hasResources);
		}
		populateEventLog(sim);
		runningGraphPane.setTotalDuration(sim.getDuration());
		onSimulationReset();
		updateControlsState();
		updatePolicyTooltip();
	}

	private void populateEventLog(Simulation sim) {
		if (eventLogPane == null || sim == null) {
			return;
		}
		eventLogPane.setFullTrace(sim.getFullStateTrace());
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
		EventFilter filter = (nextEventCombo != null && nextEventCombo.getValue() != null)
				? nextEventCombo.getValue()
				: EventFilter.ANY;
		int savedStep = simulation.getStepSize();
		try {
			simulation.setStepSize(1);
			while (simulation.getCurrentTick() < simulation.getDuration()) {
				State prev = simulation.getCurrentState();
				simulation.forward();
				State curr = simulation.getCurrentState();
				if (matchesEventFilter(filter, prev, curr)) {
					break;
				}
			}
			simulation.statistics();
		} finally {
			simulation.setStepSize(savedStep);
		}
		updateControlsState();
	}

	private static boolean matchesEventFilter(EventFilter filter, State prev, State curr) {
		if (curr == null) {
			return false;
		}
		return switch (filter) {
			case DEADLOCK -> curr.isDeadlock();
			case ICPP_VIOLATION -> curr.isCeilingPriorityViolation();
			case PRIORITY_BOOST -> curr.isPriorityInversion() && (prev == null || !prev.isPriorityInversion());
			case DEADLINE_MISS -> curr.isDeadlineMissed() && (prev == null || !prev.isDeadlineMissed());
			case ANY -> curr.isDeadlock()
					|| curr.isCeilingPriorityViolation()
					|| (curr.isPriorityInversion() && (prev == null || !prev.isPriorityInversion()))
					|| (curr.isDeadlineMissed() && (prev == null || !prev.isDeadlineMissed()))
					|| (prev != null && !runningSignature(prev).equals(runningSignature(curr)));
		};
	}

	private static String runningSignature(State s) {
		List<SimulatedProcess> multi = s.getRunningProcesses();
		if (multi != null && !multi.isEmpty()) {
			StringBuilder sb = new StringBuilder();
			for (SimulatedProcess p : multi) {
				sb.append(p != null ? p.getName() : "-").append(',');
			}
			return sb.toString();
		}
		SimulatedProcess single = s.getRunning();
		return single != null ? single.getName() : "-";
	}

	private enum EventFilter {
		ANY(Language::getEventAny),
		PRIORITY_BOOST(Language::getEventPriorityBoost),
		ICPP_VIOLATION(Language::getEventIcppViolation),
		DEADLINE_MISS(Language::getEventDeadlineMiss),
		DEADLOCK(Language::getEventDeadlock);

		private final Supplier<String> labelSupplier;

		EventFilter(Supplier<String> labelSupplier) {
			this.labelSupplier = labelSupplier;
		}

		@Override
		public String toString() {
			return labelSupplier.get();
		}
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
		Double val = (speedSpinner != null) ? speedSpinner.getValue() : null;
		if (val == null || val.doubleValue() < 0.05) {
			return 0.5;
		}
		return Math.min(10.0, Math.max(0.05, val.doubleValue()));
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
			runningGraphPane.initialize(viewCfg.getProcesses());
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
		this.latestStateSlice = (states != null) ? new ArrayList<State>(states) : Collections.emptyList();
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
		btnSummary.setDisable(!hasConf);
		mniSave.setDisable(!hasConf);
		if (mniExportYaml != null) {
			mniExportYaml.setDisable(!hasConf);
		}
		if (mniExportPng != null) {
			mniExportPng.setDisable(!hasConf);
		}
		mniModify.setDisable(!hasConf);
		mniSummary.setDisable(!hasConf);
		if (mniCompare != null) {
			mniCompare.setDisable(!hasConf);
		}
		if (btnActivityCompare != null) {
			btnActivityCompare.setDisable(!hasConf);
		}
		if (quickSchedCombo != null) {
			syncingQuickControls = true;
			try {
				quickSchedCombo.setDisable(!hasConf);
				quickAssignCombo.setDisable(!hasConf);
				quickProtocolCombo.setDisable(!hasConf);
				quickCoresSpinner.setDisable(!hasConf);
				boolean timeSharing = hasConf && (SchedulingPolicyType.fromName(configuration.getSchedulingPolicy()).isTimeSharing()
						|| configuration.hasPythonPolicy());
				if (quickQuantumSpinner != null) {
					quickQuantumSpinner.setDisable(!timeSharing);
				}
				if (quickCtxSwitchSpinner != null) {
					quickCtxSwitchSpinner.setDisable(!hasConf);
				}
				if (quickMigrationSpinner != null) {
					quickMigrationSpinner.setDisable(!hasConf || configuration.getCpuCores() <= 1);
				}
				if (hasConf) {
					quickSchedCombo.setValue(configuration.getSchedulingPolicy());
					quickAssignCombo.setValue(configuration.getAssignmentPolicy());
					quickProtocolCombo.setValue(configuration.getConcurrencyProtocol());
					quickCoresSpinner.getValueFactory().setValue(configuration.getCpuCores());
					if (quickQuantumSpinner != null) {
						quickQuantumSpinner.getValueFactory().setValue(Math.max(1, configuration.getTimeSlice()));
					}
					if (quickCtxSwitchSpinner != null) {
						quickCtxSwitchSpinner.getValueFactory().setValue(Math.max(0, configuration.getContextSwitchCost()));
					}
					if (quickMigrationSpinner != null) {
						quickMigrationSpinner.getValueFactory().setValue(Math.max(0, configuration.getMigrationCost()));
					}
				}
			} finally {
				syncingQuickControls = false;
			}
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
			EventFilter prevFilter = nextEventCombo.getValue();
			nextEventCombo.getItems().setAll(EventFilter.values());
			nextEventCombo.setValue(prevFilter != null ? prevFilter : EventFilter.ANY);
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
		} catch (IOException ignored) {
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
			if (db.hasFiles() && findFirstYamlFile(db.getFiles()) != null) {
				event.acceptTransferModes(TransferMode.COPY);
			}
			event.consume();
		});
		rootPane.setOnDragDropped(event -> {
			Dragboard db = event.getDragboard();
			File dropped = db.hasFiles() ? findFirstYamlFile(db.getFiles()) : null;
			boolean success = false;
			if (dropped != null && confirmSaveIfDirty()) {
				try {
					Configuration loaded = fileService.loadYaml(dropped);
					recordRecentFile(dropped);
					loadSimulation(loaded, true);
					setStatus(Language.getOpenConfiguration() + ": " + dropped.getName(), "status-pill-neutral", Language.getStatusLoaded());
					success = true;
				} catch (IOException ex) {
					showError(Language.getER001(), ex.getMessage());
				}
			}
			event.setDropCompleted(success);
			event.consume();
		});
	}

	private static File findFirstYamlFile(List<File> files) {
		for (File f : files) {
			String name = f.getName().toLowerCase();
			if (f.isFile() && (name.endsWith(".yaml") || name.endsWith(".yml"))) {
				return f;
			}
		}
		return null;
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
			MenuItem item = new MenuItem(p.getFileName().toString());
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

	private VBox buildActivityRail() {
		VBox rail = new VBox(4);
		rail.getStyleClass().add("activity-bar");
		rail.setAlignment(Pos.TOP_CENTER);
		rail.setPrefWidth(46);
		rail.setMinWidth(46);
		rail.setMaxWidth(46);
		rail.setPadding(new Insets(6, 3, 6, 3));

		Button bGantt = activityViewButton(VIEW_RUNNING, "gantt", Language::getGraphOfRunningProcesses);
		Button bRag = activityViewButton(VIEW_RAG, "graph", Language::getGraphOfResourcesAssignment);
		Button bStats = activityViewButton(VIEW_STATISTICS, "stats", Language::getStatistics);

		Separator sepMid = new Separator();
		sepMid.setMaxWidth(28);

		Button bProcs = activityViewButton(VIEW_PROCESSES, "table", Language::getProcesses);
		Button bLog = activityViewButton(VIEW_EVENT_LOG, "log", Language::getEventLog);
		Button bRes = activityViewButton(VIEW_RESOURCES, "resources", Language::getResources);
		Button bReady = activityViewButton(VIEW_READY, "ready", Language::getReadyQueue);
		Button bTerm = activityViewButton(VIEW_TERMINATED, "done", Language::getTerminated);

		Region spacer = new Region();
		VBox.setVgrow(spacer, Priority.ALWAYS);

		Separator sepBot = new Separator();
		sepBot.setMaxWidth(28);

		btnActivityPolicyBar = activityToolButton("sliders", () -> "Toggle Quick Policy Bar",
				e -> applyPolicyBarVisibility(!uiSettings.isPolicyBarVisible(), true));
		updatePolicyBarButtonStyle();

		Button bBrowse = activityToolButton("search", Language::getBrowseExamples, e -> openExampleBrowser());
		btnActivityCompare = activityToolButton("compare", Language::getComparePolicies, e -> showCompareDialog());
		Button bPython = activityToolButton("code", Language::getPythonPolicy, e -> showPythonPolicyDialog());
		Button bKeys = activityToolButton("keyboard", Language::getKeyboardShortcuts, e -> showKeyboardShortcuts());

		rail.getChildren().addAll(
				bGantt, bRag, bStats,
				sepMid,
				bProcs, bLog, bRes, bReady, bTerm,
				spacer,
				sepBot,
				btnActivityPolicyBar, bBrowse, btnActivityCompare, bPython, bKeys);
		return rail;
	}

	private Button activityViewButton(String viewId, String iconKey, Supplier<String> tipSupplier) {
		Button btn = new Button();
		btn.setGraphic(FxIcons.vector(iconKey, 18));
		btn.setTooltip(I18n.tooltip(tipSupplier));
		btn.setFocusTraversable(false);
		btn.getStyleClass().add("activity-btn");
		btn.setPrefSize(38, 34);
		btn.setOnAction(e -> {
			if (dockWorkspace != null) {
				boolean currentlyOpen = dockWorkspace.isViewOpen(viewId);
				dockWorkspace.setViewOpen(viewId, !currentlyOpen);
			}
		});
		activityViewButtons.put(viewId, btn);
		return btn;
	}

	private Button activityToolButton(String iconKey, Supplier<String> tipSupplier,
			javafx.event.EventHandler<javafx.event.ActionEvent> action) {
		Button btn = new Button();
		btn.setGraphic(FxIcons.vector(iconKey, 17));
		btn.setTooltip(I18n.tooltip(tipSupplier));
		btn.setFocusTraversable(false);
		btn.getStyleClass().add("activity-btn");
		btn.setPrefSize(38, 32);
		btn.setOnAction(action);
		return btn;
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
		String text = (message == null) ? "" : message;
		statusLabel.setText(text);
		statusLabel.setTooltip(text.isBlank() ? null : I18n.tooltip(text));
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

	private void openHelp(UserManualDialog.DocTab tab) {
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
