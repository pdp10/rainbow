package org.rainbow.fx;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.rainbow.data.ConcurrencyProtocol;
import org.rainbow.fx.dialogs.ComparePoliciesDialog;
import org.rainbow.fx.util.FxIcons;
import org.rainbow.fx.util.I18n;
import org.rainbow.scheduler.SchedulingPolicyType;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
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
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.Separator;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Spinner;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.ToolBar;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import org.rainbow.data.Configuration;
import org.rainbow.data.Id;
import org.rainbow.data.RandomConfigurationGenerator;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.fx.dialogs.AboutDialog;
import org.rainbow.fx.dialogs.ConfigurationDialog;
import org.rainbow.fx.dialogs.SummaryDialog;
import org.rainbow.fx.dock.DockWorkspace;
import org.rainbow.fx.dock.DockWorkspace.ZoneSlot;
import org.rainbow.fx.views.ResourcesGraphPane;
import org.rainbow.fx.views.RunningGraphPane;
import org.rainbow.fx.views.SimulationTables;
import org.rainbow.fx.views.StatisticsPane;
import org.rainbow.config.RainbowConfig;
import org.rainbow.language.Language;
import org.rainbow.io.ConfigurationFileService;
import org.rainbow.simulation.Simulation;
import org.rainbow.simulation.SimulationListener;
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
	private static final String VIEW_STATISTICS = "statistics";

	private final ConfigurationFileService fileService = new ConfigurationFileService();
	private final Map<String, CheckMenuItem> viewCheckItems = new LinkedHashMap<>();

	private Stage primaryStage;
	private Scene scene;
	private BorderPane rootPane;

	private DockWorkspace dockWorkspace;
	private RunningGraphPane runningGraphPane;
	private ResourcesGraphPane resourcesGraphPane;
	private SimulationTables simulationTables;
	private StatisticsPane statisticsPane;

	private Label statusPill;
	private Label statusLabel;
	private Label tickLabel;
	private Spinner<Integer> stepSpinner;
	private Spinner<Double> speedSpinner;

	private Button btnSave;
	private Button btnModify;
	private Button btnSummary;
	private Button btnStart;
	private Button btnBack;
	private Button btnPlayStop;
	private Button btnForward;
	private Button btnEnd;

	private MenuItem mniSave;
	private MenuItem mniExportHtml;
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
	private boolean syncingQuickControls = false;

	private Configuration configuration;
	private Simulation simulation;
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
		Language.setLanguage(RainbowConfig.getLanguage());

		stage.setTitle(RainbowConfig.getApplicationName());
		Image appIcon = FxIcons.loadImage("general", "logo2");
		if (appIcon != null) {
			stage.getIcons().add(appIcon);
		}

		rootPane = new BorderPane();
		scene = new Scene(rootPane, 1180, 800);
		applyTheme(RainbowConfig.getTheme());
		buildUI();

		stage.setScene(scene);
		stage.setMinWidth(960);
		stage.setMinHeight(640);
		stage.setOnCloseRequest(event -> {
			if (!confirmSaveIfDirty()) {
				event.consume();
			} else {
				stopAutoPlay();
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

		runningGraphPane = new RunningGraphPane();
		resourcesGraphPane = new ResourcesGraphPane();
		simulationTables = new SimulationTables();
		statisticsPane = new StatisticsPane();

		boolean dark = "Dark".equalsIgnoreCase(RainbowConfig.getTheme());
		runningGraphPane.setDarkMode(dark);
		resourcesGraphPane.setDarkMode(dark);

		dockWorkspace = new DockWorkspace();
		dockWorkspace.registerView(VIEW_RUNNING, Language::getGraphOfRunningProcesses,
				FxIcons.panel("function", 16), runningGraphPane, ZoneSlot.TOP_LEFT);
		dockWorkspace.registerView(VIEW_RAG, Language::getGraphOfResourcesAssignment,
				FxIcons.panel("shapegraph", 16), resourcesGraphPane, ZoneSlot.TOP_RIGHT);
		dockWorkspace.registerView(VIEW_PROCESSES, Language::getProcesses,
				FxIcons.panel("table", 16), simulationTables.getProcessesTable(), ZoneSlot.BOTTOM_LEFT);
		dockWorkspace.registerView(VIEW_READY, Language::getReadyQueue,
				FxIcons.panel("table", 16), simulationTables.getReadyTable(), ZoneSlot.BOTTOM_LEFT);
		dockWorkspace.registerView(VIEW_RESOURCES, Language::getResources,
				FxIcons.panel("table", 16), simulationTables.getResourcesTable(), ZoneSlot.BOTTOM_LEFT);
		dockWorkspace.registerView(VIEW_TERMINATED, Language::getTerminated,
				FxIcons.panel("table", 16), simulationTables.getTerminatedTable(), ZoneSlot.BOTTOM_LEFT);
		dockWorkspace.registerView(VIEW_STATISTICS, Language::getStatistics,
				FxIcons.panel("statistics", 16), statisticsPane, ZoneSlot.BOTTOM_RIGHT);

		VBox topChrome = new VBox(buildMenuBar(), buildToolBar());
		dockWorkspace.setOnStateChanged(this::syncViewsMenu);
		dockWorkspace.loadLayout(layoutFilePath());
		syncViewsMenu();

		rootPane.setTop(topChrome);
		rootPane.setCenter(dockWorkspace);
		rootPane.setBottom(buildStatusBar());

		if (configuration != null) {
			initViewsForConfiguration(configuration);
			updateControlsState();
		} else {
			updateControlsState();
			setStatus(Language.getSimulationAtInitialState(), "status-pill-neutral", "Ready");
		}
	}

	private MenuBar buildMenuBar() {
		Menu fileMenu = boundMenu(Language::getFile);
		MenuItem mniNew = boundMenuItem(Language::getNewConfiguration, FxIcons.general("new_16", 16), e -> createConfiguration());
		MenuItem mniOpen = boundMenuItem(Language::getOpenConfiguration, FxIcons.general("open_16", 16), e -> openConfigurationFile());
		Menu mniExamples = buildExamplesMenu();
		mniSave = boundMenuItem(Language::getSave, FxIcons.general("save_16", 16), e -> saveConfiguration());
		mniExportHtml = boundMenuItem(Language::getExportHTML, FxIcons.general("html_16", 16), e -> exportHtml());
		MenuItem mniImportFcs = new MenuItem("Import (*.fcs)");
		mniImportFcs.setOnAction(e -> importFcs());
		mniSummary = boundMenuItem(Language::getConfigurationSummary, FxIcons.general("summary_16", 16), e -> showSummary());
		MenuItem mniExit = boundMenuItem(Language::getExit, FxIcons.general("exit_16", 16), e -> {
			if (confirmSaveIfDirty()) {
				stopAutoPlay();
				saveLayoutQuietly();
				if (dockWorkspace != null) {
					dockWorkspace.closeFloatingWindows();
				}
				Platform.exit();
			}
		});
		fileMenu.getItems().addAll(mniNew, mniOpen, mniExamples, mniSave,
				new SeparatorMenuItem(), mniExportHtml, mniImportFcs, mniSummary,
				new SeparatorMenuItem(), mniExit);

		Menu simMenu = boundMenu(Language::getSimulation);
		MenuItem mniRandom = new MenuItem("Random", FxIcons.general("reload", 16));
		mniRandom.setOnAction(e -> createRandomConfiguration());
		mniModify = boundMenuItem(Language::getModifyConfiguration, FxIcons.general("edit_16", 16), e -> modifyConfiguration());
		mniCompare = boundMenuItem(Language::getComparePolicies, FxIcons.panel("statistics", 16), e -> showCompareDialog());
		mniStart = boundMenuItem(Language::getMoveToInitialStateTT, FxIcons.navigation("begin_16", 16), e -> simStart());
		mniBack = boundMenuItem(Language::getMoveBackwardStepTT, FxIcons.navigation("backward_16", 16), e -> simBackward());
		mniPlayStop = boundMenuItem(Language::getPlayAutomaticAdvancementTT, FxIcons.navigation("playb_16", 16), e -> toggleAutoPlay());
		mniForward = boundMenuItem(Language::getMoveForwardStepTT, FxIcons.navigation("forward_16", 16), e -> simForward());
		mniEnd = boundMenuItem(Language::getMoveToFinalStateTT, FxIcons.navigation("end_16", 16), e -> simEnd());
		simMenu.getItems().addAll(mniRandom, mniModify, mniCompare, new SeparatorMenuItem(),
				mniStart, mniBack, mniPlayStop, mniForward, mniEnd);

		Menu viewsMenu = boundMenu(Language::getViews);
		CheckMenuItem vRunning = createViewCheckItem(VIEW_RUNNING, Language::getGraphOfRunningProcesses);
		CheckMenuItem vRag = createViewCheckItem(VIEW_RAG, Language::getGraphOfResourcesAssignment);
		CheckMenuItem vProcs = createViewCheckItem(VIEW_PROCESSES, Language::getProcesses);
		CheckMenuItem vReady = createViewCheckItem(VIEW_READY, Language::getReadyQueue);
		CheckMenuItem vRes = createViewCheckItem(VIEW_RESOURCES, Language::getResources);
		CheckMenuItem vTerm = createViewCheckItem(VIEW_TERMINATED, Language::getTerminated);
		CheckMenuItem vStats = createViewCheckItem(VIEW_STATISTICS, Language::getStatistics);
		MenuItem vDefaultLayout = boundMenuItem(Language::getDefaultLayout, null, e -> dockWorkspace.applyDefaultLayout());
		MenuItem vMaximumLayout = boundMenuItem(Language::getMaximumLayout, null, e -> dockWorkspace.applyMaximumLayout());
		viewsMenu.getItems().addAll(vRunning, vRag, new SeparatorMenuItem(),
				vProcs, vReady, vRes, vTerm, vStats, new SeparatorMenuItem(),
				vDefaultLayout, vMaximumLayout);

		Menu langMenu = boundMenu(Language::getLanguage);
		ToggleGroup langGroup = new ToggleGroup();
		for (Language.LanguageItem item : Language.getLanguages()) {
			String label = item.getDisplayName().equals(item.getName())
					? item.getName()
					: item.getDisplayName() + " (" + item.getName() + ")";
			RadioMenuItem rmi = new RadioMenuItem(label);
			rmi.setGraphic(FxIcons.flag(item.getIconID(), 16));
			rmi.setToggleGroup(langGroup);
			rmi.setSelected(item.getName().equals(RainbowConfig.getLanguage()));
			rmi.setOnAction(e -> switchLanguage(item.getName()));
			langMenu.getItems().add(rmi);
		}

		Menu themeMenu = boundMenu(Language::getThemes);
		ToggleGroup themeGroup = new ToggleGroup();
		for (String themeName : new String[] { "Light", "Dark" }) {
			RadioMenuItem tmi = new RadioMenuItem(themeName);
			tmi.setToggleGroup(themeGroup);
			tmi.setSelected(themeName.equalsIgnoreCase(RainbowConfig.getTheme()));
			tmi.setOnAction(e -> switchTheme(themeName));
			themeMenu.getItems().add(tmi);
		}

		Menu helpMenu = boundMenu(Language::getHelp);
		MenuItem mniDocs = boundMenuItem(Language::getHelp, FxIcons.help("help_16", 16), e -> openHelp());
		MenuItem mniAbout = boundMenuItem(() -> Language.getAbout() + RainbowConfig.getApplicationName(),
				FxIcons.help("info_16", 16), e -> new AboutDialog(primaryStage).showAndWait());
		helpMenu.getItems().addAll(mniDocs, mniAbout);

		return new MenuBar(fileMenu, simMenu, viewsMenu, langMenu, themeMenu, helpMenu);
	}

	private ToolBar buildToolBar() {
		Button btnNew = iconButton("general", "new", Language::getOpenConfigurationTT, e -> createConfiguration());
		Button btnOpen = iconButton("general", "open", Language::getLoadSavedConfigurationTT, e -> openConfigurationFile());
		btnSave = iconButton("general", "save", Language::getSaveConfigurationTT, e -> saveConfiguration());
		btnModify = iconButton("general", "edit", Language::getModifyConfigurationTT, e -> modifyConfiguration());
		Button btnRandom = iconButton("general", "reload", () -> "Generate random configuration", e -> createRandomConfiguration());
		btnSummary = iconButton("general", "summary", Language::getConfigurationSummary, e -> showSummary());

		btnStart = iconButton("navigation", "begin", Language::getMoveToInitialStateTT, e -> simStart());
		btnBack = iconButton("navigation", "backward", Language::getMoveBackwardStepTT, e -> simBackward());
		btnPlayStop = iconButton("navigation", "playb", Language::getPlayAutomaticAdvancementTT, e -> toggleAutoPlay());
		btnForward = iconButton("navigation", "forward", Language::getMoveForwardStepTT, e -> simForward());
		btnEnd = iconButton("navigation", "end", Language::getMoveToFinalStateTT, e -> simEnd());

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
		Label speedLbl = new Label();
		I18n.bind(speedLbl.textProperty(), () -> Language.getPlaySpeed() + ":");

		quickSchedCombo = new ComboBox<String>();
		quickSchedCombo.getItems().setAll(RainbowConfig.getSchedulingPolicies());
		quickSchedCombo.setPrefWidth(210);
		quickSchedCombo.setTooltip(I18n.tooltip(Language::getSchedulingPolicy));
		quickSchedCombo.setOnAction(e -> applyQuickToolbarOverride());

		quickAssignCombo = new ComboBox<String>();
		quickAssignCombo.getItems().setAll(RainbowConfig.getAssignmentPolicies());
		quickAssignCombo.setPrefWidth(175);
		quickAssignCombo.setTooltip(I18n.tooltip(Language::getAssignmentPolicy));
		quickAssignCombo.setOnAction(e -> applyQuickToolbarOverride());

		quickProtocolCombo = new ComboBox<ConcurrencyProtocol>();
		quickProtocolCombo.getItems().setAll(ConcurrencyProtocol.values());
		quickProtocolCombo.setPrefWidth(155);
		quickProtocolCombo.setTooltip(I18n.tooltip(Language::getLockProtocol));
		quickProtocolCombo.setOnAction(e -> applyQuickToolbarOverride());

		quickCoresSpinner = new Spinner<Integer>(1, 16, 1);
		quickCoresSpinner.setPrefWidth(62);
		quickCoresSpinner.setTooltip(I18n.tooltip(Language::getCpuCores));
		quickCoresSpinner.valueProperty().addListener((obs, o, n) -> applyQuickToolbarOverride());

		Label coresLbl = new Label();
		I18n.bind(coresLbl.textProperty(), () -> Language.getCpuCores() + ":");

		Button btnHelp = iconButton("help", "help", Language::getOpenHelpWindowTT, e -> openHelp());
		Button btnAbout = iconButton("general", "logo2",
				() -> Language.getAbout() + RainbowConfig.getApplicationName(),
				e -> new AboutDialog(primaryStage).showAndWait());

		Region spacer = new Region();
		HBox.setHgrow(spacer, Priority.ALWAYS);

		Button btnTheme = new Button("Dark".equalsIgnoreCase(RainbowConfig.getTheme()) ? "☀ Light" : "🌙 Dark");
		btnTheme.setOnAction(e -> {
			String next = "Dark".equalsIgnoreCase(RainbowConfig.getTheme()) ? "Light" : "Dark";
			switchTheme(next);
			btnTheme.setText("Dark".equalsIgnoreCase(next) ? "☀ Light" : "🌙 Dark");
		});

		return new ToolBar(
				btnNew, btnOpen, btnSave, btnModify, btnRandom, btnSummary,
				new Separator(),
				btnStart, btnBack, btnPlayStop, btnForward, btnEnd,
				new Label("Step:"), stepSpinner, speedLbl, speedSpinner,
				new Separator(),
				quickSchedCombo, quickAssignCombo, quickProtocolCombo, coresLbl, quickCoresSpinner,
				spacer,
				btnTheme, btnHelp, btnAbout);
	}

	private Menu buildExamplesMenu() {
		Menu examplesMenu = boundMenu(Language::getOpenExample);
		Menu linuxMenu = new Menu("Linux Real-World");
		Menu classicMenu = new Menu("Classic & ICPP");
		File dir = new File("examples");
		File[] yamlFiles = dir.listFiles((d, n) -> n.endsWith(".yaml") || n.endsWith(".yml"));
		if (yamlFiles != null) {
			Arrays.sort(yamlFiles, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
			for (File f : yamlFiles) {
				MenuItem item = new MenuItem(f.getName());
				item.setOnAction(e -> loadExampleFile(f));
				if (f.getName().startsWith("linux-")) {
					linuxMenu.getItems().add(item);
				} else {
					classicMenu.getItems().add(item);
				}
			}
		}
		examplesMenu.getItems().addAll(linuxMenu, classicMenu);
		return examplesMenu;
	}

	private void loadExampleFile(File file) {
		if (!confirmSaveIfDirty()) {
			return;
		}
		try {
			Configuration cfg = fileService.loadYaml(file);
			loadSimulation(cfg, true);
		} catch (IOException ex) {
			showError(Language.getER001(), ex.getMessage());
		}
	}

	private void showCompareDialog() {
		if (configuration != null) {
			new ComparePoliciesDialog(primaryStage, configuration).showAndWait();
		}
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

	private static Button iconButton(String cat, String icon, Supplier<String> tipSupplier,
			javafx.event.EventHandler<javafx.event.ActionEvent> action) {
		Button btn = new Button();
		btn.setGraphic(FxIcons.icon(cat, icon, 20));
		btn.setTooltip(I18n.tooltip(tipSupplier));
		btn.setOnAction(action);
		return btn;
	}

	private HBox buildStatusBar() {
		statusPill = new Label("Ready");
		statusPill.getStyleClass().addAll("status-pill", "status-pill-neutral");
		statusLabel = new Label();
		tickLabel = new Label("Tick 0 / 0");
		tickLabel.setStyle("-fx-font-weight: bold;");

		Region spacer = new Region();
		HBox.setHgrow(spacer, Priority.ALWAYS);

		HBox bar = new HBox(10, statusPill, statusLabel, spacer, tickLabel);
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

	private void createRandomConfiguration() {
		if (!confirmSaveIfDirty()) {
			return;
		}
		Configuration cfg = RandomConfigurationGenerator.generate();
		loadSimulation(cfg, false);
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
			loadSimulation(loaded, true);
			setStatus("Loaded: " + chosen.getName(), "status-pill-neutral", "Loaded");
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
			configurationSaved = true;
			setStatus("Saved: " + chosen.getName(), "status-pill-ok", "Saved");
			return true;
		} catch (IOException ex) {
			showError(Language.getER002(), ex.getMessage());
			return false;
		}
	}

	private void exportHtml() {
		if (configuration == null) {
			return;
		}
		FileChooser chooser = new FileChooser();
		chooser.setTitle(Language.getExportHTML());
		chooser.getExtensionFilters().add(
				new FileChooser.ExtensionFilter(Language.getExportHTML(), "*.html"));
		File chosen = chooser.showSaveDialog(primaryStage);
		if (chosen == null) {
			return;
		}
		if (!chosen.getName().toLowerCase().endsWith(".html")) {
			chosen = new File(chosen.getAbsolutePath() + ".html");
		}
		try {
			fileService.exportHtml(configuration, chosen);
			setStatus("Exported HTML: " + chosen.getName(), "status-pill-ok", "Exported");
		} catch (IOException ex) {
			showError(Language.getER002(), ex.getMessage());
		}
	}

	private void importFcs() {
		if (!confirmSaveIfDirty()) {
			return;
		}
		FileChooser chooser = new FileChooser();
		chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("FCS (*.fcs)", "*.fcs"));
		File chosen = chooser.showOpenDialog(primaryStage);
		if (chosen == null) {
			return;
		}
		try {
			Configuration loaded = fileService.importFcs(chosen);
			loadSimulation(loaded, true);
		} catch (IOException ex) {
			showError(Language.getER001(), ex.getMessage());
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
		initViewsForConfiguration(sim.getEffectiveConfiguration());
		onSimulationReset();
		updateControlsState();
	}

	private void initViewsForConfiguration(Configuration cfg) {
		runningGraphPane.initialize(cfg.getProcesses());
		resourcesGraphPane.initialize(cfg.getResources(), cfg.getProcesses());
		simulationTables.initialize(cfg.getProcesses(), cfg.getResources());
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
			btnPlayStop.setGraphic(FxIcons.navigation(autoPlaying ? "stop" : "playb", 20));
			btnPlayStop.setTooltip(I18n.tooltip(autoPlaying
					? Language::getStopAutomaticAdvancementTT
					: Language::getPlayAutomaticAdvancementTT));
		}
		if (mniPlayStop != null) {
			mniPlayStop.setGraphic(FxIcons.navigation(autoPlaying ? "stop_16" : "playb_16", 16));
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
		statisticsPane.clear();
		runningGraphPane.setStatusText(Language.getSimulationAtInitialState(), null);
		setStatus(Language.getSimulationAtInitialState(), "status-pill-neutral", "Initial");
		updateTickLabel();
		updateControlsState();
	}

	@Override
	public void onStateChanged(State state) {
		resourcesGraphPane.updateState(state);
		simulationTables.updateState(state);
		if (state != null && state.isDeadlock()) {
			runningGraphPane.setStatusText(
					Language.getDeadlockSimulationTerminated(),
					"-fx-text-fill: #dc2626; -fx-font-weight: bold;");
			setStatus(Language.getDeadlockSimulationTerminated(), "status-pill-danger", Language.getDeadlock());
		} else if (state != null && state.isCeilingPriorityViolation()) {
			runningGraphPane.setStatusText(
					Language.getIcppViolation(),
					"-fx-text-fill: #dc2626; -fx-font-weight: bold;");
			setStatus(configuration != null ? configuration.getSchedulingPolicy() : "",
					"status-pill-danger", Language.getIcppViolation());
		} else if (state != null && state.isPriorityInversion()) {
			runningGraphPane.setStatusText("", null);
			setStatus(configuration != null ? configuration.getSchedulingPolicy() : "",
					"status-pill-warn", Language.getPriorityBoosted());
		} else {
			runningGraphPane.setStatusText("", null);
			setStatus(configuration != null ? configuration.getSchedulingPolicy() : "",
					"status-pill-neutral", "Running");
		}
		updateTickLabel();
	}

	@Override
	public void onRunningTimelineUpdated(List<SimulatedProcess> executed) {
		runningGraphPane.updateTimeline(executed);
		updateTickLabel();
	}

	@Override
	public void onMultiCoreTimelineUpdated(List<List<SimulatedProcess>> perTickRunning) {
		runningGraphPane.updateMultiCoreTimeline(perTickRunning);
		updateTickLabel();
	}

	@Override
	public void onStatisticsUpdated(Statistics statistics) {
		statisticsPane.updateStatistics(statistics);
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
			setStatus(Language.getSimulationCompleted(), "status-pill-ok", "Completed");
		}
		updateTickLabel();
		updateControlsState();
	}

	private void updateTickLabel() {
		if (simulation == null) {
			tickLabel.setText("Tick 0 / 0");
		} else {
			tickLabel.setText("Tick " + simulation.getCurrentTick() + " / " + simulation.getDuration());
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
		mniExportHtml.setDisable(!hasConf);
		mniModify.setDisable(!hasConf);
		mniSummary.setDisable(!hasConf);
		if (mniCompare != null) {
			mniCompare.setDisable(!hasConf);
		}
		if (quickSchedCombo != null) {
			syncingQuickControls = true;
			try {
				quickSchedCombo.setDisable(!hasConf);
				quickAssignCombo.setDisable(!hasConf);
				quickProtocolCombo.setDisable(!hasConf);
				quickCoresSpinner.setDisable(!hasConf);
				if (hasConf) {
					quickSchedCombo.setValue(configuration.getSchedulingPolicy());
					quickAssignCombo.setValue(configuration.getAssignmentPolicy());
					quickProtocolCombo.setValue(configuration.getConcurrencyProtocol());
					quickCoresSpinner.getValueFactory().setValue(configuration.getCpuCores());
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
	}

	private void switchLanguage(String languageName) {
		Language.setLanguage(languageName);
		RainbowConfig.saveLanguage(languageName);
		I18n.refresh();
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
			setStatus(Language.getSimulationAtInitialState(), "status-pill-neutral", "Ready");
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
		applyTheme(themeName);
		boolean dark = "Dark".equalsIgnoreCase(themeName);
		runningGraphPane.setDarkMode(dark);
		resourcesGraphPane.setDarkMode(dark);
		if (dockWorkspace != null) {
			dockWorkspace.syncThemeStylesheets();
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
			entry.getValue().setSelected(dockWorkspace.isViewOpen(entry.getKey()));
		}
	}

	private void applyTheme(String themeName) {
		String cssPath = "Dark".equalsIgnoreCase(themeName)
				? "/styles/rainbow-dark.css"
				: "/styles/rainbow-light.css";
		URL url = getClass().getResource(cssPath);
		if (url != null) {
			scene.getStylesheets().setAll(url.toExternalForm());
		}
	}

	private void setStatus(String message, String pillClass, String pillText) {
		statusLabel.setText(message == null ? "" : message);
		statusPill.setText(pillText == null ? "" : pillText);
		statusPill.getStyleClass().removeAll("status-pill-neutral", "status-pill-ok", "status-pill-danger");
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

	private void openHelp() {
		File pdfManual = new File("doc/user_manual/rainbow_manual_4_0_0.pdf");
		if (pdfManual.isFile()) {
			getHostServices().showDocument(pdfManual.toURI().toString());
			return;
		}
		URL htmlHelp = getClass().getResource("/help/index.html");
		if (htmlHelp != null) {
			getHostServices().showDocument(htmlHelp.toExternalForm());
			return;
		}
		showError(Language.getHelp(), "User manual file not found.");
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
