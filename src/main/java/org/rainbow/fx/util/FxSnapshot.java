/*
 * Rainbow - A simulator for process scheduling algorithms
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */
package org.rainbow.fx.util;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.Locale;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.transform.Transform;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import org.rainbow.config.RainbowConfig;
import javax.imageio.ImageIO;

/**
 * Utility for exporting JavaFX visualization nodes (such as Execution timelines,
 * Resource Allocation Graphs, and Statistics charts) as high-DPI PNG images or
 * directly to the system clipboard without requiring {@code javafx.swing}.
 */
public final class FxSnapshot {

	private static final double EXPORT_SCALE = 2.0;

	private FxSnapshot() {
	}

	/**
	 * Captures a crisp 2x HiDPI snapshot of {@code node}.
	 *
	 * @param node JavaFX node to capture
	 * @return rendered {@link WritableImage}
	 * @throws IllegalArgumentException if {@code node} is {@code null}
	 */
	public static WritableImage captureHighDpi(Node node) {
		if (node == null) {
			throw new IllegalArgumentException("node must not be null");
		}
		SnapshotParameters params = new SnapshotParameters();
		params.setTransform(Transform.scale(EXPORT_SCALE, EXPORT_SCALE));
		return node.snapshot(params, null);
	}

	/**
	 * Captures a 2x HiDPI snapshot of {@code node} and writes it as a PNG file.
	 *
	 * @param node JavaFX node to capture
	 * @param file destination PNG file
	 * @throws IOException              if writing fails or the node cannot be rendered
	 * @throws IllegalArgumentException if {@code node} or {@code file} is {@code null}
	 */
	public static void savePng(Node node, File file) throws IOException {
		if (node == null || file == null) {
			throw new IllegalArgumentException("node and file must not be null");
		}
		WritableImage snapshot = captureHighDpi(node);
		int width = Math.max(1, (int) snapshot.getWidth());
		int height = Math.max(1, (int) snapshot.getHeight());
		BufferedImage buffered = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		PixelReader reader = snapshot.getPixelReader();
		if (reader == null) {
			throw new IOException("Unable to capture pixel buffer from JavaFX node.");
		}
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				buffered.setRGB(x, y, reader.getArgb(x, y));
			}
		}
		if (!ImageIO.write(buffered, "png", file)) {
			throw new IOException("No PNG writer available for " + file.getName());
		}
	}

	/**
	 * Captures a 2x HiDPI snapshot of {@code node} and copies it to the system clipboard
	 * so it can be pasted directly into slides, documents, or lab reports.
	 *
	 * @param node JavaFX node to copy
	 * @return {@code true} if the image was copied successfully
	 */
	public static boolean copyToClipboard(Node node) {
		if (node == null) {
			return false;
		}
		WritableImage snapshot = captureHighDpi(node);
		ClipboardContent content = new ClipboardContent();
		content.putImage(snapshot);
		return Clipboard.getSystemClipboard().setContent(content);
	}

	/**
	 * Opens a native save dialog and writes a 2x HiDPI PNG snapshot of {@code node}.
	 *
	 * @param node            JavaFX node to capture
	 * @param owner           parent window for modality (may be {@code null})
	 * @param title           file chooser title
	 * @param defaultBaseName suggested filename without extension
	 * @return chosen destination file if saved, or {@code null} if cancelled
	 * @throws IOException if writing the PNG fails
	 */
	public static File exportPngWithDialog(Node node, Window owner, String title, String defaultBaseName)
			throws IOException {
		FileChooser chooser = new FileChooser();
		chooser.setTitle(title != null ? title : "Export PNG");
		File initialDir = RainbowConfig.resolveUserDirectory();
		if (initialDir.isDirectory()) {
			chooser.setInitialDirectory(initialDir);
		}
		if (defaultBaseName != null && !defaultBaseName.isBlank()) {
			chooser.setInitialFileName(defaultBaseName.endsWith(".png") ? defaultBaseName : defaultBaseName + ".png");
		}
		chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PNG Image (*.png)", "*.png"));
		File chosen = chooser.showSaveDialog(owner);
		if (chosen == null) {
			return null;
		}
		if (!chosen.getName().toLowerCase(Locale.ROOT).endsWith(".png")) {
			chosen = new File(chosen.getAbsolutePath() + ".png");
		}
		savePng(node, chosen);
		RainbowConfig.rememberUserDirectory(chosen);
		return chosen;
	}
}
