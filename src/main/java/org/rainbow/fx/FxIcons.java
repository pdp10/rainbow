package org.rainbow.fx;

import java.net.URL;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;

/**
 * Loads application, navigation, panel, and flag icons as JavaFX nodes.
 */
public final class FxIcons {

	private FxIcons() {
	}

	public static Image loadImage(String category, String name) {
		URL url = FxIcons.class.getResource("/icons/" + category + "/" + name + ".png");
		return (url == null) ? null : new Image(url.toExternalForm());
	}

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

	public static ImageView general(String name, int size) {
		return icon("general", name, size);
	}

	public static ImageView navigation(String name, int size) {
		return icon("navigation", name, size);
	}

	public static ImageView panel(String name, int size) {
		return icon("panel", name, size);
	}

	public static ImageView help(String name, int size) {
		return icon("help", name, size);
	}

	public static ImageView flag(String name, int size) {
		return icon("flags", name, size);
	}
}
