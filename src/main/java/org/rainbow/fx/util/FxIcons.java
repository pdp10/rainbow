package org.rainbow.fx.util;

import java.net.URL;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;

/**
 * Loads application, navigation, panel, and flag icons as JavaFX nodes.
 */
public final class FxIcons {

	private FxIcons() {
	}

	/**
	 * Loads an icon {@link Image} from {@code /icons/<category>/<name>.png}.
	 *
	 * @param category icon folder category (for example {@code "general"} or {@code "panel"})
	 * @param name     base icon filename without {@code .png} extension
	 * @return the loaded {@link Image}, or {@code null} if not found
	 */
	public static Image loadImage(String category, String name) {
		URL url = FxIcons.class.getResource("/icons/" + category + "/" + name + ".png");
		return (url == null) ? null : new Image(url.toExternalForm());
	}

	/**
	 * Creates a scaled {@link ImageView} for the requested icon resource.
	 *
	 * @param category icon folder category
	 * @param name     base icon filename without {@code .png}
	 * @param size     target width and height in pixels
	 * @return configured {@link ImageView}, or {@code null} if the resource was not found
	 */
	public static ImageView icon(String category, String name, int size) {
		Image img = loadImage(category, name);
		if (img == null) {
			return null;
		}
		ImageView view = new ImageView(img);
		view.setFitWidth(size);
		view.setFitHeight(size);
		view.setPreserveRatio(true);
		view.setSmooth(true);
		return view;
	}

	/**
	 * Loads a general UI icon at the specified pixel size.
	 *
	 * @param name base icon filename
	 * @param size target width/height in pixels
	 * @return icon node, or {@code null} if missing
	 */
	public static ImageView general(String name, int size) {
		return icon("general", name, size);
	}

	/**
	 * Loads a simulation navigation icon at the specified pixel size.
	 *
	 * @param name base icon filename
	 * @param size target width/height in pixels
	 * @return icon node, or {@code null} if missing
	 */
	public static ImageView navigation(String name, int size) {
		return icon("navigation", name, size);
	}

	/**
	 * Loads a view/panel header icon at the specified pixel size.
	 *
	 * @param name base icon filename
	 * @param size target width/height in pixels
	 * @return icon node, or {@code null} if missing
	 */
	public static ImageView panel(String name, int size) {
		return icon("panel", name, size);
	}

	/**
	 * Loads a help/about icon at the specified pixel size.
	 *
	 * @param name base icon filename
	 * @param size target width/height in pixels
	 * @return icon node, or {@code null} if missing
	 */
	public static ImageView help(String name, int size) {
		return icon("help", name, size);
	}

	/**
	 * Loads a country/language flag icon at the specified pixel size.
	 *
	 * @param name ISO/region flag code
	 * @param size target width/height in pixels
	 * @return icon node, or {@code null} if missing
	 */
	public static ImageView flag(String name, int size) {
		return icon("flags", name, size);
	}
}
