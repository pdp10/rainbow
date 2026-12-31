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

import java.util.List;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import org.rainbow.language.Language;

/**
 * Displays a concise reference table of Rainbow keyboard shortcuts and mouse interactions.
 */
public class KeyboardShortcutsDialog extends Dialog<Void> {

	/**
	 * Creates the Keyboard Shortcuts reference dialog.
	 *
	 * @param owner owner window for modality
	 */
	@SuppressWarnings("unchecked")
	public KeyboardShortcutsDialog(Window owner) {
		initOwner(owner);
		setTitle(Language.getKeyboardShortcuts());
		setResizable(true);
		getDialogPane().setPrefSize(540, 420);
		getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

		TableView<KeyboardShortcutRow> table = new TableView<>(FXCollections.observableArrayList(List.of(
				new KeyboardShortcutRow("Space", Language.getPlayAutomaticAdvancementTT() + " / " + Language.getStopAutomaticAdvancementTT()),
				new KeyboardShortcutRow("Right Arrow", Language.getMoveForwardStepTT()),
				new KeyboardShortcutRow("Left Arrow", Language.getMoveBackwardStepTT()),
				new KeyboardShortcutRow("Home", Language.getMoveToInitialStateTT()),
				new KeyboardShortcutRow("End", Language.getMoveToFinalStateTT()),
				new KeyboardShortcutRow("Esc", "Clear process highlight across Gantt, RAG, and tables"),
				new KeyboardShortcutRow("Ctrl/Cmd + N", Language.getNewConfiguration()),
				new KeyboardShortcutRow("Ctrl/Cmd + G", "Generate Workload..."),
				new KeyboardShortcutRow("Ctrl/Cmd + O", Language.getOpenConfiguration() + "... (" + Language.getRainbowYamlFiles() + ")"),
				new KeyboardShortcutRow("Ctrl/Cmd + Shift + O", Language.getBrowseExamples()),
				new KeyboardShortcutRow("Ctrl/Cmd + S", Language.getSaveConfiguration()),
				new KeyboardShortcutRow("Ctrl/Cmd + Shift + S", Language.getSaveConfigurationAs()),
				new KeyboardShortcutRow("Ctrl/Cmd + Shift + E", Language.getExportMenu() + " \u2014 " + Language.getExportYamlOutput()),
				new KeyboardShortcutRow("Ctrl/Cmd + E", Language.getComparePolicies()),
				new KeyboardShortcutRow("Ctrl/Cmd + ,", "Preferences..."),
				new KeyboardShortcutRow("F1", Language.getKeyboardShortcuts()),
				new KeyboardShortcutRow("Click Gantt Timeline", "Seek simulation directly to clicked tick"),
				new KeyboardShortcutRow("Click Process Label / RAG / Row", "Toggle cross-view process highlight"),
				new KeyboardShortcutRow("Drag & Drop .yaml", "Load configuration or exported simulation data directly"))));

		TableColumn<KeyboardShortcutRow, String> cKeys = new TableColumn<KeyboardShortcutRow, String>("Shortcut");
		cKeys.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().keys()));
		cKeys.setPrefWidth(190);

		TableColumn<KeyboardShortcutRow, String> cAct = new TableColumn<KeyboardShortcutRow, String>("Action");
		cAct.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().action()));

		table.getColumns().addAll(cKeys, cAct);
		table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

		VBox root = new VBox(table);
		VBox.setVgrow(table, Priority.ALWAYS);
		root.setPadding(new Insets(12));
		getDialogPane().setContent(root);
	}
}
