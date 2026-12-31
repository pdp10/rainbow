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
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import org.rainbow.language.Language;
import org.rainbow.language.Language.LanguageItem;

/**
 * Searchable, endonym-first language selection dialog following modern
 * desktop conventions (filtering by either native script or English name).
 */
public class LanguagePickerDialog extends Dialog<String> {

	private final ObservableList<LanguageItem> visibleItems = FXCollections.observableArrayList();

	/**
	 * Creates the language selection dialog with {@code activeLanguage} pre-selected.
	 *
	 * @param owner          parent window for modality, or {@code null}
	 * @param activeLanguage canonical English identifier of the currently active language
	 */
	public LanguagePickerDialog(Window owner, String activeLanguage) {
		initOwner(owner);
		setTitle(Language.getLanguage());
		setResizable(true);
		getDialogPane().setPrefSize(440, 460);

		List<LanguageItem> allLanguages = new ArrayList<>(Arrays.asList(Language.getLanguages()));
		allLanguages.sort(Comparator.comparing(LanguageItem::getName, String.CASE_INSENSITIVE_ORDER));
		visibleItems.setAll(allLanguages);

		TextField filterField = new TextField();
		filterField.setPromptText(Language.getChooseLanguage());

		ListView<LanguageItem> listView = new ListView<>(visibleItems);
		listView.setCellFactory(lv -> new ListCell<LanguageItem>() {
			@Override
			protected void updateItem(LanguageItem item, boolean empty) {
				super.updateItem(item, empty);
				if (empty || item == null) {
					setGraphic(null);
					setText(null);
					return;
				}
				Label nativeLbl = new Label(item.getDisplayName());
				nativeLbl.setStyle("-fx-font-weight: bold;");

				Region spacer = new Region();
				HBox.setHgrow(spacer, Priority.ALWAYS);

				String engText = item.getDisplayName().equals(item.getName()) ? "" : item.getName();
				Label englishLbl = new Label(engText);
				englishLbl.setStyle("-fx-opacity: 0.65; -fx-font-size: 12px;");

				HBox row = new HBox(10, nativeLbl, spacer, englishLbl);
				row.setAlignment(Pos.CENTER_LEFT);
				row.setPadding(new Insets(2, 4, 2, 4));
				setGraphic(row);
				setText(null);
			}
		});

		for (LanguageItem item : visibleItems) {
			if (item.getName().equals(activeLanguage)) {
				listView.getSelectionModel().select(item);
				listView.scrollTo(item);
				break;
			}
		}

		filterField.textProperty().addListener((obs, oldQ, rawQuery) -> {
			String query = (rawQuery == null) ? "" : rawQuery.trim().toLowerCase(Locale.ROOT);
			List<LanguageItem> filtered = new ArrayList<>();
			for (LanguageItem item : allLanguages) {
				if (query.isEmpty()
						|| item.getName().toLowerCase(Locale.ROOT).contains(query)
						|| item.getDisplayName().toLowerCase(Locale.ROOT).contains(query)) {
					filtered.add(item);
				}
			}
			visibleItems.setAll(filtered);
			if (!filtered.isEmpty()) {
				listView.getSelectionModel().selectFirst();
			}
		});

		listView.setOnMouseClicked(e -> {
			if (e.getClickCount() == 2) {
				LanguageItem chosen = listView.getSelectionModel().getSelectedItem();
				if (chosen != null) {
					setResult(chosen.getName());
					close();
				}
			}
		});

		VBox root = new VBox(10, filterField, listView);
		VBox.setVgrow(listView, Priority.ALWAYS);
		root.setPadding(new Insets(12));
		getDialogPane().setContent(root);

		ButtonType applyType = new ButtonType(Language.getAccept(), ButtonBar.ButtonData.OK_DONE);
		ButtonType cancelType = new ButtonType(Language.getAbort(), ButtonBar.ButtonData.CANCEL_CLOSE);
		getDialogPane().getButtonTypes().addAll(applyType, cancelType);

		Node applyBtn = getDialogPane().lookupButton(applyType);
		applyBtn.getStyleClass().add("primary-button");
		applyBtn.disableProperty().bind(listView.getSelectionModel().selectedItemProperty().isNull());

		setResultConverter(btn -> {
			if (btn == applyType) {
				LanguageItem chosen = listView.getSelectionModel().getSelectedItem();
				return chosen != null ? chosen.getName() : null;
			}
			return null;
		});
	}

	/**
	 * Displays the modal language picker and returns the chosen canonical language identifier.
	 *
	 * @param owner          parent window for modality
	 * @param activeLanguage currently active language identifier
	 * @return selected canonical language name, or empty if cancelled
	 */
	public static Optional<String> pick(Window owner, String activeLanguage) {
		return new LanguagePickerDialog(owner, activeLanguage).showAndWait();
	}
}
