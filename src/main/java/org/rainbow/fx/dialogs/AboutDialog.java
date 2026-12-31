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

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import org.rainbow.fx.util.FxIcons;
import org.rainbow.config.RainbowConfig;
import org.rainbow.language.Language;

/**
 * About dialog displaying application info, contributors, and GPLv3 license notice.
 */
public class AboutDialog extends Dialog<Void> {

	/**
	 * Creates the About dialog showing version, license, and contributor details.
	 *
	 * @param owner the parent window for modality, or {@code null} if standalone
	 */
	public AboutDialog(Window owner) {
		initOwner(owner);
		setTitle(Language.getAbout() + RainbowConfig.getApplicationName());
		setResizable(true);
		getDialogPane().setPrefSize(540, 400);
		getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

		ImageView logo = FxIcons.general("logo2", 64);
		Label title = new Label(RainbowConfig.getApplicationName());
		title.setStyle("-fx-font-size: 20px; -fx-font-weight: bold;");
		Label subtitle = new Label(
				"Version " + RainbowConfig.getApplicationVersion()
				+ " \u2022 Open-source OS scheduling & resource allocation simulator\n"
				+ "License: GNU General Public License v3 \u2022 JavaFX 27 UI");
		VBox titleBox = new VBox(4, title, subtitle);
		titleBox.setAlignment(Pos.CENTER_LEFT);

		HBox header = new HBox(14);
		if (logo != null) {
			header.getChildren().add(logo);
		}
		header.getChildren().add(titleBox);
		header.setAlignment(Pos.CENTER_LEFT);

		TextArea details = new TextArea(loadContributorsText());
		details.setEditable(false);
		details.setWrapText(true);
		details.setPrefRowCount(10);

		VBox root = new VBox(12, header, details);
		root.setPadding(new Insets(14));
		getDialogPane().setContent(root);
	}

	private static String loadContributorsText() {
		String base = "Rainbow - A simulator of processes and resources in a multitasking computer.\n"
				+ "Author: Piero Dalle Pezze (piero.dallepezze@gmail.com)\n"
				+ "Repository: https://github.com/pdp10/rainbow\n\n";
		try (InputStream in = AboutDialog.class.getResourceAsStream("/contributors.txt")) {
			if (in != null) {
				return base + "Contributors:\n" + new String(in.readAllBytes(), StandardCharsets.UTF_8);
			}
		} catch (Exception ex) {
			System.getLogger(AboutDialog.class.getName())
					.log(System.Logger.Level.DEBUG, "Unable to load classpath contributors: {0}", ex.getMessage());
		}
		Path contrib = Paths.get("contributors.txt");
		if (Files.isRegularFile(contrib)) {
			try {
				return base + "Contributors:\n" + Files.readString(contrib, StandardCharsets.UTF_8);
			} catch (Exception ex) {
				System.getLogger(AboutDialog.class.getName())
						.log(System.Logger.Level.DEBUG, "Unable to read contributors.txt: {0}", ex.getMessage());
			}
		}
		return base;
	}
}
