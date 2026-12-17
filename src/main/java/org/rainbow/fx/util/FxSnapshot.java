package org.rainbow.fx.util;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javax.imageio.ImageIO;

/**
 * Utility for exporting JavaFX visualization nodes (such as Gantt timelines or
 * Resource Allocation Graphs) directly to PNG images without requiring {@code javafx.swing}.
 */
public final class FxSnapshot {

	private FxSnapshot() {
	}

	/**
	 * Captures a snapshot of {@code node} and writes it as a PNG file.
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
		WritableImage snapshot = node.snapshot(new SnapshotParameters(), null);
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
}
