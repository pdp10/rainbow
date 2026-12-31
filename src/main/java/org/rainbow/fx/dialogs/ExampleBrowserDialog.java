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

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import org.rainbow.config.RainbowConfig;
import org.rainbow.language.Language;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/**
 * Searchable, category-filtered browser over Rainbow's bundled {@code examples/*.yaml} scenarios,
 * displaying human-readable titles, descriptions, scheduling policies, and lock protocols.
 */
public class ExampleBrowserDialog extends Dialog<File> {

	private final List<ConfigurationCatalogEntry> allEntries = new ArrayList<>();
	private final TextField searchField = new TextField();
	private final ComboBox<String> suiteCombo = new ComboBox<>();
	private final TableView<ConfigurationCatalogEntry> table = new TableView<>();
	private final Label countLabel = new Label();
	private final Label previewTitle = new Label();
	private final Label previewMeta = new Label();
	private final TextArea previewDesc = new TextArea();
	private final ButtonType openBtnType;

	/**
	 * Opens the Example Browser dialog and returns the selected scenario file, if confirmed.
	 *
	 * @param owner owner window for modality
	 * @return chosen example YAML file, or empty if cancelled
	 */
	public static Optional<File> browse(Window owner) {
		return new ExampleBrowserDialog(owner).showAndWait();
	}

	/**
	 * Builds the searchable Example Browser dialog scanning {@code examples/}.
	 *
	 * @param owner owner window for modality
	 */
	@SuppressWarnings("unchecked")
	public ExampleBrowserDialog(Window owner) {
		initOwner(owner);
		if (owner != null && owner.getScene() != null) {
			getDialogPane().getStylesheets().addAll(owner.getScene().getStylesheets());
		}
		setTitle(Language.getBrowseExamples());
		setResizable(true);
		getDialogPane().setPrefSize(920, 600);

		openBtnType = new ButtonType(Language.getOpenConfiguration(), ButtonBar.ButtonData.OK_DONE);
		getDialogPane().getButtonTypes().setAll(openBtnType, ButtonType.CANCEL);

		loadExampleCatalog();

		searchField.setPromptText("Search title, filename, policy, protocol, or topic...");
		HBox.setHgrow(searchField, Priority.ALWAYS);
		searchField.textProperty().addListener((obs, o, n) -> applyFilter());

		suiteCombo.getItems().setAll(
				"All Suites",
				"Linux",
				"Windows",
				"macOS",
				"FreeBSD",
				"MINIX 3",
				"Real-Time & Safety-Critical",
				"AI & GPU Clusters",
				"Diagnostics & Edge Cases",
				"Performance & Stress Testing",
				"Classic CPU Scheduling",
				"Resource Assignment & Deadlock",
				"ICPP (Priority Ceiling)");
		suiteCombo.setValue("All Suites");
		suiteCombo.setPrefWidth(220);
		suiteCombo.valueProperty().addListener((obs, o, n) -> applyFilter());

		countLabel.setStyle("-fx-font-size: 11px; -fx-opacity: 0.75;");

		Button openCustomBtn = new Button("Open Custom File...");
		openCustomBtn.setFocusTraversable(false);
		openCustomBtn.setOnAction(e -> {
			FileChooser chooser = new FileChooser();
			chooser.setTitle(Language.getOpenConfiguration());
			File initialDir = RainbowConfig.resolveUserDirectory();
			if (initialDir.isDirectory()) {
				chooser.setInitialDirectory(initialDir);
			}
			chooser.getExtensionFilters().add(
					new FileChooser.ExtensionFilter(Language.getConfigurationFile(), "*.yaml", "*.yml"));
			File chosen = chooser.showOpenDialog(getDialogPane().getScene() != null
					? getDialogPane().getScene().getWindow() : owner);
			if (chosen != null) {
				RainbowConfig.rememberUserDirectory(chosen);
				setResult(chosen);
				close();
			}
		});

		HBox filterBar = new HBox(10, searchField, suiteCombo, countLabel, openCustomBtn);
		filterBar.setAlignment(Pos.CENTER_LEFT);

		TableColumn<ConfigurationCatalogEntry, String> cSuite = new TableColumn<ConfigurationCatalogEntry, String>("Suite");
		cSuite.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().suite()));
		cSuite.setPrefWidth(135);

		TableColumn<ConfigurationCatalogEntry, String> cTitle = new TableColumn<ConfigurationCatalogEntry, String>(Language.getName());
		cTitle.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().title()));
		cTitle.setPrefWidth(245);

		TableColumn<ConfigurationCatalogEntry, String> cPolicy = new TableColumn<ConfigurationCatalogEntry, String>(Language.getSchedulingPolicy());
		cPolicy.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().schedulingPolicy()));
		cPolicy.setPrefWidth(200);

		TableColumn<ConfigurationCatalogEntry, String> cFile = new TableColumn<ConfigurationCatalogEntry, String>(Language.getFile());
		cFile.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().file().getName()));
		cFile.setPrefWidth(190);

		table.getColumns().addAll(cSuite, cTitle, cPolicy, cFile);
		table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
		table.getSelectionModel().selectedItemProperty().addListener((obs, o, entry) -> updatePreview(entry));
		table.setRowFactory(tv -> {
			TableRow<ConfigurationCatalogEntry> row = new TableRow<ConfigurationCatalogEntry>();
			row.setOnMouseClicked(ev -> {
				if (ev.getClickCount() == 2 && !row.isEmpty()) {
					setResult(row.getItem().file());
					close();
				}
			});
			return row;
		});

		previewTitle.setStyle("-fx-font-size: 15px; -fx-font-weight: bold;");
		previewTitle.setWrapText(true);
		previewMeta.setStyle("-fx-font-size: 12px; -fx-opacity: 0.85;");
		previewMeta.setWrapText(true);
		previewDesc.setEditable(false);
		previewDesc.setWrapText(true);
		previewDesc.setPrefRowCount(8);
		VBox.setVgrow(previewDesc, Priority.ALWAYS);

		VBox previewBox = new VBox(8, previewTitle, previewMeta, previewDesc);
		previewBox.setPadding(new Insets(10));
		previewBox.setMinWidth(240);

		SplitPane split = new SplitPane(table, previewBox);
		split.setDividerPositions(0.68);
		VBox.setVgrow(split, Priority.ALWAYS);

		VBox root = new VBox(10, filterBar, split);
		root.setPadding(new Insets(12));
		getDialogPane().setContent(root);

		setResultConverter(btn -> {
			if (btn == openBtnType) {
				ConfigurationCatalogEntry sel = table.getSelectionModel().getSelectedItem();
				return (sel != null) ? sel.file() : null;
			}
			return null;
		});

		applyFilter();
		if (!table.getItems().isEmpty()) {
			table.getSelectionModel().selectFirst();
		}
		updateOpenButtonState();
		table.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> updateOpenButtonState());
	}

	private void updateOpenButtonState() {
		javafx.scene.Node openBtn = getDialogPane().lookupButton(openBtnType);
		if (openBtn != null) {
			openBtn.setDisable(table.getSelectionModel().getSelectedItem() == null);
		}
	}

	private void applyFilter() {
		String query = (searchField.getText() != null) ? searchField.getText().trim().toLowerCase(Locale.ROOT) : "";
		String suite = (suiteCombo.getValue() != null) ? suiteCombo.getValue() : "All Suites";
		List<ConfigurationCatalogEntry> matched = new ArrayList<>();
		for (ConfigurationCatalogEntry e : allEntries) {
			if (!"All Suites".equals(suite) && !e.suite().equals(suite)) {
				continue;
			}
			if (!query.isEmpty()) {
				String hay = (e.title() + " " + e.file().getName() + " " + e.suite() + " "
						+ e.category() + " " + e.schedulingPolicy() + " " + e.assignmentPolicy()
						+ " " + e.protocol() + " " + e.description()).toLowerCase(Locale.ROOT);
				if (!hay.contains(query)) {
					continue;
				}
			}
			matched.add(e);
		}
		table.setItems(FXCollections.observableArrayList(matched));
		countLabel.setText(matched.size() + " / " + allEntries.size());
		if (!matched.isEmpty() && table.getSelectionModel().getSelectedItem() == null) {
			table.getSelectionModel().selectFirst();
		} else if (matched.isEmpty()) {
			updatePreview(null);
		}
	}

	private void updatePreview(ConfigurationCatalogEntry entry) {
		if (entry == null) {
			previewTitle.setText("");
			previewMeta.setText("");
			previewDesc.setText("");
			return;
		}
		previewTitle.setText(entry.title());
		previewMeta.setText(
				Language.getSchedulingPolicy() + ": " + entry.schedulingPolicy()
						+ "\n" + Language.getAssignmentPolicy() + ": " + entry.assignmentPolicy()
						+ "\n" + Language.getLockProtocol() + ": " + entry.protocol()
						+ "  |  " + Language.getCpuCores() + ": " + entry.cores()
						+ "\n" + Language.getFile() + ": examples/" + entry.file().getName());
		previewDesc.setText(entry.description().isBlank()
				? "Bundled " + entry.suite() + " simulation scenario (" + entry.file().getName() + ")."
				: entry.description());
	}

	@SuppressWarnings("unchecked")
	private void loadExampleCatalog() {
		File dir = new File("examples");
		File[] files = dir.listFiles((d, n) -> n.endsWith(".yaml") || n.endsWith(".yml"));
		if (files == null) {
			return;
		}
		Arrays.sort(files, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
		LoaderOptions opts = new LoaderOptions();
		opts.setAllowDuplicateKeys(false);
		Yaml yaml = new Yaml(new SafeConstructor(opts));

		for (File f : files) {
			String suite = classifySuite(f.getName());
			String title = prettifyFileName(f.getName());
			String category = suite;
			String sched = "";
			String assign = "";
			String proto = "NONE";
			int cores = 1;
			String desc = "";
			try (Reader reader = Files.newBufferedReader(f.toPath(), StandardCharsets.UTF_8)) {
				Object parsed = yaml.load(reader);
				if (parsed instanceof Map<?, ?> raw) {
					Map<String, Object> root = (Map<String, Object>) raw;
					if (root.get("metadata") instanceof Map<?, ?> rawMeta) {
						Map<String, Object> meta = (Map<String, Object>) rawMeta;
						if (meta.get("title") instanceof String s && !s.isBlank()) {
							title = s.trim();
						}
						if (meta.get("category") instanceof String s && !s.isBlank()) {
							category = s.trim();
						}
						if (meta.get("description") instanceof String s && !s.isBlank()) {
							desc = s.trim();
						}
					}
					if (root.get("schedulingPolicy") instanceof String s) {
						sched = s;
					}
					if (root.get("assignmentPolicy") instanceof String s) {
						assign = s;
					}
					if (root.get("concurrencyProtocol") instanceof String s) {
						proto = s;
					} else if (Boolean.TRUE.equals(root.get("icpp"))) {
						proto = "ICPP";
					}
					if (root.get("cpuCores") instanceof Number n) {
						cores = Math.max(1, n.intValue());
					}
				}
			} catch (IOException | RuntimeException ex) {
				System.getLogger(ExampleBrowserDialog.class.getName())
						.log(System.Logger.Level.DEBUG, "Skipping example metadata for {0}: {1}", f.getName(), ex.getMessage());
			}
			allEntries.add(new ConfigurationCatalogEntry(f, suite, title, category, sched, assign, proto, cores, desc));
		}
	}

	private static String classifySuite(String name) {
		if (name.startsWith("linux-")) {
			return "Linux";
		}
		if (name.startsWith("windows-")) {
			return "Windows";
		}
		if (name.startsWith("macos-")) {
			return "macOS";
		}
		if (name.startsWith("freebsd-")) {
			return "FreeBSD";
		}
		if (name.startsWith("minix-")) {
			return "MINIX 3";
		}
		if (name.startsWith("realtime-")) {
			return "Real-Time & Safety-Critical";
		}
		if (name.startsWith("ai-")) {
			return "AI & GPU Clusters";
		}
		if (name.startsWith("diagnostics-")) {
			return "Diagnostics & Edge Cases";
		}
		if (name.startsWith("perf-")) {
			return "Performance & Stress Testing";
		}
		if (name.startsWith("scheduler_icpp-")) {
			return "ICPP (Priority Ceiling)";
		}
		if (name.startsWith("scheduler_assign_")) {
			return "Resource Assignment & Deadlock";
		}
		return "Classic CPU Scheduling";
	}

	private static String prettifyFileName(String name) {
		String base = name.replaceFirst("\\.ya?ml$", "");
		return base.replace('_', ' ').replace('-', ' ');
	}
}
