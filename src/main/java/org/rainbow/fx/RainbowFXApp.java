package org.rainbow.fx;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.util.LinkedList;
import java.util.Optional;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.Separator;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Spinner;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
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
import org.rainbow.fx.views.ResourcesGraphPane;
import org.rainbow.fx.views.RunningGraphPane;
import org.rainbow.fx.views.SimulationTablesPane;
import org.rainbow.fx.views.StatisticsPane;
import org.rainbow.gui.input.RainbowConfig;
import org.rainbow.gui.language.Language;
import org.rainbow.io.ConfigurationFileService;
import org.rainbow.simulation.Simulation;
import org.rainbow.simulation.SimulationListener;
import org.rainbow.simulation.State;
import org.rainbow.simulation.Statistics;

/**
 * Primary JavaFX application window for Rainbow.
 */
public class RainbowFXApp extends Application implements SimulationListener {

	private final ConfigurationFileService fileService = new ConfigurationFileService();

	private Stage primaryStage;
	private Scene scene;
	private BorderPane rootPane;

	private SplitPane mainSplit;
	private SplitPane bottomSplit;
	private TabPane graphTabs;
	private RunningGraphPane runningGraphPane;
	private ResourcesGraphPane resourcesGraphPane;
	private SimulationTablesPane tablesPane;
	private StatisticsPane statisticsPane;

	private Label statusPill;
	private Label statusLabel;
	private Label tickLabel;
	private Spinner<Integer> stepSpinner;

	private Button btnSave;
	private Button btnModify;
	private Button btnSummary;
	private Button btnStart;
	private Button btnBack;
	private Button btnForward;
	private Button btnEnd;

	private MenuItem mniSave;
	private MenuItem mniExportHtml;
	private MenuItem mniModify;
	private MenuItem mniSummary;
	private MenuItem mniStart;
	private MenuItem mniBack;
	private MenuItem mniForward;
	private MenuItem mniEnd;

	private Configuration configuration;
	private Simulation simulation;
	private boolean configurationSaved = false;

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
			}
		});
		stage.show();
	}

	private void buildUI() {
		runningGraphPane = new RunningGraphPane();
		resourcesGraphPane = new ResourcesGraphPane();
		tablesPane = new SimulationTablesPane();
		statisticsPane = new StatisticsPane();

		boolean dark = "Dark".equalsIgnoreCase(RainbowConfig.getTheme());
		runningGraphPane.setDarkMode(dark);
		resourcesGraphPane.setDarkMode(dark);

		Tab runningTab = new Tab(Language.getGraphOfRunningProcesses(), runningGraphPane);
		runningTab.setGraphic(FxIcons.panel("function", 16));
		Tab ragTab = new Tab(Language.getGraphOfResourcesAssignment(), resourcesGraphPane);
		ragTab.setGraphic(FxIcons.panel("shapegraph", 16));
		graphTabs = new TabPane(runningTab, ragTab);
		graphTabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

		Tab statsTab = new Tab(Language.getStatistics(), statisticsPane);
		statsTab.setGraphic(FxIcons.panel("statistics", 16));
		TabPane statsTabs = new TabPane(statsTab);
		statsTabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

		bottomSplit = new SplitPane(tablesPane, statsTabs);
		bottomSplit.setDividerPositions(0.5);

		mainSplit = new SplitPane(graphTabs, bottomSplit);
		mainSplit.setOrientation(Orientation.VERTICAL);
		mainSplit.setDividerPositions(0.48);

		VBox topChrome = new VBox(buildMenuBar(), buildToolBar());
		rootPane.setTop(topChrome);
		rootPane.setCenter(mainSplit);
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
		Menu fileMenu = new Menu(Language.getFile());
		MenuItem mniNew = new MenuItem(Language.getNewConfiguration(), FxIcons.general("new_16", 16));
		mniNew.setOnAction(e -> createConfiguration());
		MenuItem mniOpen = new MenuItem(Language.getOpenConfiguration(), FxIcons.general("open_16", 16));
		mniOpen.setOnAction(e -> openConfigurationFile());
		mniSave = new MenuItem(Language.getSave(), FxIcons.general("save_16", 16));
		mniSave.setOnAction(e -> saveConfiguration());
		mniExportHtml = new MenuItem(Language.getExportHTML(), FxIcons.general("html_16", 16));
		mniExportHtml.setOnAction(e -> exportHtml());
		MenuItem mniImportFcs = new MenuItem("Import (*.fcs)");
		mniImportFcs.setOnAction(e -> importFcs());
		mniSummary = new MenuItem(Language.getConfigurationSummary(), FxIcons.general("summary_16", 16));
		mniSummary.setOnAction(e -> showSummary());
		MenuItem mniExit = new MenuItem(Language.getExit(), FxIcons.general("exit_16", 16));
		mniExit.setOnAction(e -> {
			if (confirmSaveIfDirty()) {
				Platform.exit();
			}
		});
		fileMenu.getItems().addAll(mniNew, mniOpen, mniSave,
				new SeparatorMenuItem(), mniExportHtml, mniImportFcs, mniSummary,
				new SeparatorMenuItem(), mniExit);

		Menu simMenu = new Menu(Language.getSimulation());
		MenuItem mniRandom = new MenuItem("Random", FxIcons.general("reload", 16));
		mniRandom.setOnAction(e -> createRandomConfiguration());
		mniModify = new MenuItem(Language.getModifyConfiguration(), FxIcons.general("edit_16", 16));
		mniModify.setOnAction(e -> modifyConfiguration());
		mniStart = new MenuItem(Language.getMoveToInitialStateTT(), FxIcons.navigation("begin_16", 16));
		mniStart.setOnAction(e -> simStart());
		mniBack = new MenuItem(Language.getMoveBackwardStepTT(), FxIcons.navigation("backward_16", 16));
		mniBack.setOnAction(e -> simBackward());
		mniForward = new MenuItem(Language.getMoveForwardStepTT(), FxIcons.navigation("forward_16", 16));
		mniForward.setOnAction(e -> simForward());
		mniEnd = new MenuItem(Language.getMoveToFinalStateTT(), FxIcons.navigation("end_16", 16));
		mniEnd.setOnAction(e -> simEnd());
		simMenu.getItems().addAll(mniRandom, mniModify, new SeparatorMenuItem(),
				mniStart, mniBack, mniForward, mniEnd);

		Menu viewsMenu = new Menu(Language.getViews());
		MenuItem vRunning = new MenuItem(Language.getGraphOfRunningProcesses());
		vRunning.setOnAction(e -> graphTabs.getSelectionModel().select(0));
		MenuItem vRag = new MenuItem(Language.getGraphOfResourcesAssignment());
		vRag.setOnAction(e -> graphTabs.getSelectionModel().select(1));
		MenuItem vProcs = new MenuItem(Language.getProcesses());
		vProcs.setOnAction(e -> tablesPane.selectTab(0));
		MenuItem vReady = new MenuItem(Language.getReadyQueue());
		vReady.setOnAction(e -> tablesPane.selectTab(1));
		MenuItem vRes = new MenuItem(Language.getResources());
		vRes.setOnAction(e -> tablesPane.selectTab(2));
		MenuItem vTerm = new MenuItem(Language.getTerminated());
		vTerm.setOnAction(e -> tablesPane.selectTab(3));
		MenuItem vResetLayout = new MenuItem(Language.getDefaultLayout());
		vResetLayout.setOnAction(e -> {
			mainSplit.setDividerPositions(0.48);
			bottomSplit.setDividerPositions(0.5);
		});
		viewsMenu.getItems().addAll(vRunning, vRag, new SeparatorMenuItem(),
				vProcs, vReady, vRes, vTerm, new SeparatorMenuItem(), vResetLayout);

		Menu langMenu = new Menu(Language.getLanguage());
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

		Menu themeMenu = new Menu(Language.getThemes());
		ToggleGroup themeGroup = new ToggleGroup();
		for (String themeName : new String[] { "Light", "Dark" }) {
			RadioMenuItem tmi = new RadioMenuItem(themeName);
			tmi.setToggleGroup(themeGroup);
			tmi.setSelected(themeName.equalsIgnoreCase(RainbowConfig.getTheme()));
			tmi.setOnAction(e -> switchTheme(themeName));
			themeMenu.getItems().add(tmi);
		}

		Menu helpMenu = new Menu(Language.getHelp());
		MenuItem mniDocs = new MenuItem(Language.getHelp(), FxIcons.help("help_16", 16));
		mniDocs.setOnAction(e -> openHelp());
		MenuItem mniAbout = new MenuItem(Language.getAbout(), FxIcons.help("info_16", 16));
		mniAbout.setOnAction(e -> new AboutDialog(primaryStage).showAndWait());
		helpMenu.getItems().addAll(mniDocs, mniAbout);

		return new MenuBar(fileMenu, simMenu, viewsMenu, langMenu, themeMenu, helpMenu);
	}

	private ToolBar buildToolBar() {
		Button btnNew = iconButton("general", "new", Language.getOpenConfigurationTT(), e -> createConfiguration());
		Button btnOpen = iconButton("general", "open", Language.getLoadSavedConfigurationTT(), e -> openConfigurationFile());
		btnSave = iconButton("general", "save", Language.getSaveConfigurationTT(), e -> saveConfiguration());
		btnModify = iconButton("general", "edit", Language.getModifyConfigurationTT(), e -> modifyConfiguration());
		Button btnRandom = iconButton("general", "reload", "Generate random configuration", e -> createRandomConfiguration());
		btnSummary = iconButton("general", "summary", Language.getConfigurationSummary(), e -> showSummary());

		btnStart = iconButton("navigation", "begin", Language.getMoveToInitialStateTT(), e -> simStart());
		btnBack = iconButton("navigation", "backward", Language.getMoveBackwardStepTT(), e -> simBackward());
		btnForward = iconButton("navigation", "forward", Language.getMoveForwardStepTT(), e -> simForward());
		btnEnd = iconButton("navigation", "end", Language.getMoveToFinalStateTT(), e -> simEnd());

		stepSpinner = new Spinner<Integer>(1, 50, 1);
		stepSpinner.setPrefWidth(68);
		stepSpinner.setEditable(true);
		stepSpinner.setTooltip(new Tooltip(Language.getSetDelaySimulationTT()));

		Button btnHelp = iconButton("help", "help", Language.getOpenHelpWindowTT(), e -> openHelp());
		Button btnAbout = iconButton("general", "logo2", Language.getAbout(),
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
				btnStart, btnBack, btnForward, btnEnd,
				new Label("Step:"), stepSpinner,
				spacer,
				btnTheme, btnHelp, btnAbout);
	}

	private static Button iconButton(String cat, String icon, String tip,
			javafx.event.EventHandler<javafx.event.ActionEvent> action) {
		Button btn = new Button();
		btn.setGraphic(FxIcons.icon(cat, icon, 20));
		btn.setTooltip(new Tooltip(tip));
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
				new FileChooser.ExtensionFilter(Language.getConfigurationFile(), "*.xml"));
		File chosen = chooser.showOpenDialog(primaryStage);
		if (chosen == null) {
			return;
		}
		try {
			Configuration loaded = fileService.loadXml(chosen);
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
				new FileChooser.ExtensionFilter(Language.getExportXML(), "*.xml"));
		File chosen = chooser.showSaveDialog(primaryStage);
		if (chosen == null) {
			return false;
		}
		if (!chosen.getName().toLowerCase().endsWith(".xml")) {
			chosen = new File(chosen.getAbsolutePath() + ".xml");
		}
		try {
			fileService.saveXml(configuration, chosen);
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
		int totalDur = 0;
		for (SimulatedProcess p : cfg.getProcesses()) {
			totalDur += p.getActivationTime() + p.getExecutionTime();
		}
		if (totalDur > RainbowConfig.getMaxLengthSimulation()) {
			showError(Language.getError(), Language.getER003());
			return;
		}
		Simulation sim = new Simulation(cfg, this);
		if (sim.getDuration() >= RainbowConfig.getMaxLengthSimulation()) {
			showError(Language.getError(), Language.getER003());
			return;
		}
		this.configuration = cfg;
		this.simulation = sim;
		this.configurationSaved = saved;
		initViewsForConfiguration(cfg);
		onSimulationReset();
		updateControlsState();
	}

	private void initViewsForConfiguration(Configuration cfg) {
		runningGraphPane.initialize(cfg.getProcesses());
		resourcesGraphPane.initialize(cfg.getResources(), cfg.getProcesses());
		tablesPane.initialize(cfg.getProcesses(), cfg.getResources());
		statisticsPane.clear();
	}

	private void simStart() {
		if (simulation != null) {
			simulation.start();
		}
	}

	private void simBackward() {
		if (simulation == null) {
			return;
		}
		simulation.setDelay(stepSpinner.getValue() != null ? stepSpinner.getValue() : 1);
		if (simulation.backward()) {
			simulation.statistics();
		} else {
			onSimulationReset();
		}
		updateControlsState();
	}

	private void simForward() {
		if (simulation == null) {
			return;
		}
		simulation.setDelay(stepSpinner.getValue() != null ? stepSpinner.getValue() : 1);
		simulation.forward();
		simulation.statistics();
		updateControlsState();
	}

	private void simEnd() {
		if (simulation == null) {
			return;
		}
		simulation.end();
		simulation.statistics();
		updateControlsState();
	}

	@Override
	public void onSimulationReset() {
		if (configuration != null) {
			runningGraphPane.initialize(configuration.getProcesses());
			resourcesGraphPane.updateState(null);
			tablesPane.updateState(null);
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
		tablesPane.updateState(state);
		if (state != null && state.getDeadlock()) {
			runningGraphPane.setStatusText(
					Language.getDeadlockSimulationTerminated(),
					"-fx-text-fill: #dc2626; -fx-font-weight: bold;");
			setStatus(Language.getDeadlockSimulationTerminated(), "status-pill-danger", Language.getDeadlock());
		} else {
			runningGraphPane.setStatusText("", null);
			setStatus(configuration != null ? configuration.getSchedulingPolicy() : "",
					"status-pill-neutral", "Running");
		}
		updateTickLabel();
	}

	@Override
	public void onRunningTimelineUpdated(LinkedList<SimulatedProcess> executed) {
		runningGraphPane.updateTimeline(executed);
		updateTickLabel();
	}

	@Override
	public void onStatisticsUpdated(Statistics statistics) {
		statisticsPane.updateStatistics(statistics);
	}

	@Override
	public void onSimulationTerminated() {
		State now = simulation != null ? simulation.getCurrentState() : null;
		if (now != null && now.getDeadlock()) {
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

		btnStart.setDisable(atStart);
		btnBack.setDisable(atStart);
		mniStart.setDisable(atStart);
		mniBack.setDisable(atStart);

		btnForward.setDisable(atEnd);
		btnEnd.setDisable(atEnd);
		mniForward.setDisable(atEnd);
		mniEnd.setDisable(atEnd);
	}

	private void switchLanguage(String languageName) {
		Language.setLanguage(languageName);
		RainbowConfig.saveLanguage(languageName);
		buildUI();
		if (simulation != null && simulation.getCurrentTick() > 0) {
			simulation.start();
		}
	}

	private void switchTheme(String themeName) {
		RainbowConfig.saveTheme(themeName);
		applyTheme(themeName);
		boolean dark = "Dark".equalsIgnoreCase(themeName);
		runningGraphPane.setDarkMode(dark);
		resourcesGraphPane.setDarkMode(dark);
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
		File pdfManual = new File("doc/user_manual/rainbow_manual_3_2_2.pdf");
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
