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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.stage.Stage;
import org.rainbow.config.RainbowConfig;
import org.rainbow.fx.dialogs.LanguagePickerDialog;
import org.rainbow.fx.util.FxIcons;
import org.rainbow.fx.util.I18n;
import org.rainbow.language.Language;
import org.rainbow.language.LanguageItem;

/**
 * Factory helper constructing reactive localized menus for {@link RainbowFXApp},
 * separating categorized example-suite and language-picker menu construction from
 * the primary application controller.
 */
final class WorkspaceMenuHelper {

	private WorkspaceMenuHelper() {
	}

	/**
	 * Builds the Language menu containing the searchable language picker and
	 * alphabetical A–G / H–P / R–Z submenus for all 27 supported locales.
	 *
	 * @param owner             parent stage for the language picker dialog
	 * @param languageMenuItems map populated with language name to radio item entries
	 * @param onSelectLanguage  callback invoked when the user chooses a locale
	 * @return configured Language {@link Menu}
	 */
	static Menu buildLanguageMenu(
			Stage owner,
			Map<String, RadioMenuItem> languageMenuItems,
			Consumer<String> onSelectLanguage) {
		Menu langMenu = boundMenu(Language::getLanguage);
		MenuItem mniPicker = new MenuItem();
		I18n.bind(mniPicker.textProperty(), Language::getChooseLanguage);
		mniPicker.setOnAction(e ->
				LanguagePickerDialog.pick(owner, RainbowConfig.getLanguage())
						.ifPresent(onSelectLanguage));

		Menu groupAG = new Menu("A \u2013 G");
		Menu groupHP = new Menu("H \u2013 P");
		Menu groupRZ = new Menu("R \u2013 Z");

		List<LanguageItem> sorted = new ArrayList<>(Arrays.asList(Language.getLanguages()));
		sorted.sort(Comparator.comparing(LanguageItem::getName, String.CASE_INSENSITIVE_ORDER));

		ToggleGroup langGroup = new ToggleGroup();
		for (LanguageItem item : sorted) {
			RadioMenuItem rmi = new RadioMenuItem(item.getDisplayName());
			rmi.setToggleGroup(langGroup);
			rmi.setSelected(item.getName().equals(RainbowConfig.getLanguage()));
			rmi.setOnAction(e -> onSelectLanguage.accept(item.getName()));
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

	/**
	 * Builds the categorized Examples submenu containing the searchable Example Browser
	 * action at the top followed by categorized submenus scanning {@code examples/*.yaml}.
	 *
	 * @param onBrowseExamples callback invoked when the user chooses Browse Examples
	 * @param onLoadExample    callback invoked when an example file is selected
	 * @return configured Examples {@link Menu}
	 */
	static Menu buildExamplesMenu(Runnable onBrowseExamples, Consumer<File> onLoadExample) {
		Menu examplesMenu = boundMenu(Language::getOpenExample);
		examplesMenu.setGraphic(FxIcons.vector("search", 15));
		MenuItem mniBrowse = new MenuItem("", FxIcons.vector("search", 15));
		I18n.bind(mniBrowse.textProperty(), Language::getBrowseExamples);
		mniBrowse.setAccelerator(new KeyCodeCombination(
				KeyCode.O, KeyCombination.SHORTCUT_DOWN, KeyCombination.SHIFT_DOWN));
		mniBrowse.setOnAction(e -> {
			if (onBrowseExamples != null) {
				onBrowseExamples.run();
			}
		});
		Menu linuxMenu = boundMenu(Language::getLinuxExamples);
		Menu windowsMenu = boundMenu(Language::getWindowsExamples);
		Menu macosMenu = boundMenu(Language::getMacosExamples);
		Menu freebsdMenu = boundMenu(Language::getFreebsdExamples);
		Menu minixMenu = boundMenu(Language::getMinixExamples);
		Menu realtimeMenu = boundMenu(Language::getRealtimeExamples);
		Menu aiMenu = boundMenu(Language::getAiExamples);
		Menu stochasticMenu = boundMenu(Language::getStochasticExamples);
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
				item.setOnAction(e -> onLoadExample.accept(f));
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
				} else if (name.startsWith("stochastic-")) {
					stochasticMenu.getItems().add(item);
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
				mniBrowse, new SeparatorMenuItem(),
				linuxMenu, windowsMenu, macosMenu, freebsdMenu, minixMenu,
				realtimeMenu, aiMenu, stochasticMenu, diagnosticsMenu, perfMenu,
				new SeparatorMenuItem(),
				classicMenu, resourceMenu, icppMenu);
		return examplesMenu;
	}

	private static Menu boundMenu(Supplier<String> textSupplier) {
		Menu menu = new Menu();
		I18n.bind(menu.textProperty(), textSupplier);
		return menu;
	}
}
