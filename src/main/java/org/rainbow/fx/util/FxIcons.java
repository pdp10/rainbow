package org.rainbow.fx.util;

import java.net.URL;
import java.util.Map;
import javafx.scene.Node;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.SVGPath;

/**
 * Loads application, vector, navigation, panel, and flag icons as JavaFX nodes.
 * <p>
 * Toolbar, menu, and dock tab icons use resolution-independent, CSS-themed SVG vector shapes
 * ({@link #vector(String, int)} / {@link #accentVector(String, int)}) so they stay razor-sharp
 * on HiDPI displays and automatically adapt to Light and Dark themes.
 */
public final class FxIcons {

	private static final Map<String, String> SVG_PATHS = Map.ofEntries(
			// File & configuration actions (24x24 viewBox)
			Map.entry("new", "M14 2H6c-1.1 0-2 .9-2 2v16c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V8l-6-6zm2 14h-3v3h-2v-3H8v-2h3v-3h2v3h3v2zm-3-7V3.5L18.5 9H13z"),
			Map.entry("open", "M20 6h-8l-2-2H4c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V8c0-1.1-.9-2-2-2zm0 12H4V8h16v10z"),
			Map.entry("save", "M17 3H5c-1.11 0-2 .9-2 2v14c0 1.1.89 2 2 2h14c1.1 0 2-.9 2-2V7l-4-4zm-5 16c-1.66 0-3-1.34-3-3s1.34-3 3-3 3 1.34 3 3-1.34 3-3 3zm3-10H5V5h10v4z"),
			Map.entry("edit", "M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04c.39-.39.39-1.02 0-1.41l-2.34-2.34a.9959.9959 0 0 0-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z"),
			Map.entry("random", "M10.59 9.17L5.41 4 4 5.41l5.17 5.17 1.42-1.41zM14.5 4l2.04 2.04L4 18.59 5.41 20 17.96 7.46 20 9.5V4h-5.5zm.33 9.41l-1.41 1.41 3.13 3.13L14.5 20H20v-5.5l-2.04 2.04-3.13-3.13z"),
			Map.entry("summary", "M14 2H6c-1.1 0-2 .9-2 2v16c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V8l-6-6zm2 16H8v-2h8v2zm0-4H8v-2h8v2zm-3-5V3.5L18.5 9H13z"),
			Map.entry("export", "M19 9h-4V3H9v6H5l7 7 7-7zM5 18v2h14v-2H5z"),
			Map.entry("exit", "M17 7l-1.41 1.41L18.17 11H8v2h10.17l-2.58 2.58L17 17l5-5-5-5zM4 5h8V3H4c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h8v-2H4V5z"),
			// Simulation transport controls (Jump Start | Step Back | Play / Pause | Step Forward | Jump End)
			Map.entry("start", "M6 6h2v12H6V6zm3.5 6l8.5 6V6l-8.5 6z"),
			Map.entry("backward", "M15.41 7.41L14 6l-6 6 6 6 1.41-1.41L10.83 12z"),
			Map.entry("play", "M8 5v14l11-7z"),
			Map.entry("pause", "M6 19h4V5H6v14zm8-14v14h4V5h-4z"),
			Map.entry("forward", "M10 6L8.59 7.41 13.17 12l-4.58 4.59L10 18l6-6z"),
			Map.entry("end", "M6 18l8.5-6L6 6v12zM16 6v12h2V6h-2z"),
			// Dockable views & charts
			Map.entry("gantt", "M3 5h9v3H3V5zm4 5h11v3H7v-3zm-2 5h8v3H5v-3zm10-10h6v3h-6V5zm0 10h6v3h-6v-3z"),
			Map.entry("graph", "M18 16.08c-.76 0-1.44.3-1.96.77L8.91 12.7c.05-.23.09-.46.09-.7s-.04-.47-.09-.7l7.05-4.11c.54.5 1.25.81 2.04.81 1.66 0 3-1.34 3-3s-1.34-3-3-3-3 1.34-3 3c0 .24.04.47.09.7L8.04 9.81C7.5 9.31 6.79 9 6 9c-1.66 0-3 1.34-3 3s1.34 3 3 3c.79 0 1.5-.31 2.04-.81l7.12 4.16c-.05.21-.08.43-.08.65 0 1.61 1.31 2.92 2.92 2.92s2.92-1.31 2.92-2.92-1.31-2.92-2.92-2.92z"),
			Map.entry("table", "M3 5v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2H5c-1.1 0-2 .9-2 2zm8 14H5v-4h6v4zm0-6H5V9h6v4zm8 6h-6v-4h6v4zm0-6h-6V9h6v4zm0-6H5V5h14v2z"),
			Map.entry("stats", "M5 9.2h3V19H5V9.2zM10.6 5h2.8v14h-2.8V5zm5.6 8H19v6h-2.8v-6z"),
			Map.entry("image", "M21 19V5c0-1.1-.9-2-2-2H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2zM8.5 13.5l2.5 3.01L14.5 12l4.5 6H5l3.5-4.5z"),
			// Help, scripting & about
			Map.entry("code", "M9.4 16.6L4.8 12l4.6-4.6L8 6l-6 6 6 6 1.4-1.4zm5.2 0l4.6-4.6-4.6-4.6L16 6l6 6-6 6-1.4-1.4z"),
			Map.entry("log", "M3 13h2v-2H3v2zm0 4h2v-2H3v2zm0-8h2V7H3v2zm4 4h14v-2H7v2zm0 4h14v-2H7v2zM7 7v2h14V7H7z"),
			Map.entry("search", "M15.5 14h-.79l-.28-.27A6.471 6.471 0 0 0 16 9.5 6.5 6.5 0 1 0 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z"),
			Map.entry("keyboard", "M20 5H4c-1.1 0-1.99.9-1.99 2L2 17c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V7c0-1.1-.9-2-2-2zm-9 3h2v2h-2V8zm0 3h2v2h-2v-2zM8 8h2v2H8V8zm0 3h2v2H8v-2zm-1 2H5v-2h2v2zm0-3H5V8h2v2zm9 7H8v-2h8v2zm0-4h-2v-2h2v2zm0-3h-2V8h2v2zm3 3h-2v-2h2v2zm0-3h-2V8h2v2z"),
			Map.entry("gear", "M19.43 12.98c.04-.32.07-.64.07-.98s-.03-.66-.07-.98l2.11-1.65c.19-.15.24-.42.12-.64l-2-3.46c-.12-.22-.39-.3-.61-.22l-2.49 1c-.52-.4-1.08-.73-1.69-.98l-.38-2.65C14.46 2.18 14.25 2 14 2h-4c-.25 0-.46.18-.49.42l-.38 2.65c-.61.25-1.17.59-1.69.98l-2.49-1c-.23-.09-.49 0-.61.22l-2 3.46c-.13.22-.07.49.12.64l2.11 1.65c-.04.32-.07.65-.07.98s.03.66.07.98l-2.11 1.65c-.19.15-.24.42-.12.64l2 3.46c.12.22.39.3.61.22l2.49-1c.52.4 1.08.73 1.69.98l.38 2.65c.03.24.24.42.49.42h4c.25 0 .46-.18.49-.42l.38-2.65c.61-.25 1.17-.59 1.69-.98l2.49 1c.23.09.49 0 .61-.22l2-3.46c.12-.22.07-.49-.12-.64l-2.11-1.65zM12 15.5c-1.93 0-3.5-1.57-3.5-3.5s1.57-3.5 3.5-3.5 3.5 1.57 3.5 3.5-1.57 3.5-3.5 3.5z"),
			Map.entry("sliders", "M3 17v2h6v-2H3zM3 5v2h10V5H3zm10 16v-2h8v-2h-8v-2h-2v6h2zM7 9v2H3v2h4v2h2V9H7zm14 4v-2H11v2h10zm-6-4h2V7h4V5h-4V3h-2v6z"),
			Map.entry("fit", "M15 3l2.3 2.3-2.89 2.87 1.42 1.42L18.7 6.7 21 9V3h-6zM3 9l2.3-2.3 2.87 2.89 1.42-1.42L6.7 5.3 9 3H3v6zm6 12l-2.3-2.3 2.89-2.87-1.42-1.42L5.3 17.3 3 15v6h6zm12-6l-2.3 2.3-2.87-2.89-1.42 1.42 2.89 2.87L15 21h6v-6z"),
			Map.entry("resources", "M20 13H4c-.55 0-1 .45-1 1v6c0 .55.45 1 1 1h16c.55 0 1-.45 1-1v-6c0-.55-.45-1-1-1zM7 19c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2zM20 3H4c-.55 0-1 .45-1 1v6c0 .55.45 1 1 1h16c.55 0 1-.45 1-1V4c0-.55-.45-1-1-1zM7 9c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2z"),
			Map.entry("ready", "M12 2C6.5 2 2 6.5 2 12s4.5 10 10 10 10-4.5 10-10S17.5 2 12 2zm4.2 14.2L11 13V7h1.5v5.2l4.5 2.7-.8 1.3z"),
			Map.entry("done", "M9 16.2L4.8 12l-1.4 1.4L9 19 21 7l-1.4-1.4L9 16.2z"),
			Map.entry("compare", "M10 3H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h5v2h2V1h-2v2zm0 15H5l5-6v6zm9-15h-5v2h5v13l-5-6v9h5c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2z"),
			Map.entry("help", "M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm1 17h-2v-2h2v2zm2.07-7.75l-.9.92C13.45 12.9 13 13.5 13 15h-2v-.5c0-1.1.45-2.1 1.17-2.83l1.24-1.26c.37-.36.59-.86.59-1.41 0-1.1-.9-2-2-2s-2 .9-2 2H8c0-2.21 1.79-4 4-4s4 1.79 4 4c0 .88-.36 1.68-.93 2.25z"),
			Map.entry("info", "M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm1 15h-2v-6h2v6zm0-8h-2V7h2v2z")
	);

	private FxIcons() {
	}

	/**
	 * Creates a crisp, theme-aware vector icon node from a built-in SVG path.
	 *
	 * @param name built-in vector icon key (for example {@code "play"}, {@code "pause"}, {@code "gantt"})
	 * @param size target square bounding-box size in pixels
	 * @return styled JavaFX {@link Node} suitable for buttons, menu items, and dock tabs
	 */
	public static Node vector(String name, int size) {
		return createVector(name, size, "fx-vector-icon");
	}

	/**
	 * Creates an accent-colored vector icon node (used for primary transport controls such as Play/Pause).
	 *
	 * @param name built-in vector icon key
	 * @param size target square bounding-box size in pixels
	 * @return accent-styled JavaFX {@link Node}
	 */
	public static Node accentVector(String name, int size) {
		return createVector(name, size, "fx-vector-icon-accent");
	}

	private static Node createVector(String name, int size, String styleClass) {
		String pathData = SVG_PATHS.get(name);
		if (pathData == null) {
			return null;
		}
		SVGPath shape = new SVGPath();
		shape.setContent(pathData);

		Region icon = new Region();
		icon.setShape(shape);
		icon.setScaleShape(true);
		icon.setCenterShape(true);
		icon.getStyleClass().add(styleClass);

		double glyphDim = Math.max(10.0, size * 0.85);
		icon.setMinSize(glyphDim, glyphDim);
		icon.setPrefSize(glyphDim, glyphDim);
		icon.setMaxSize(glyphDim, glyphDim);

		StackPane box = new StackPane(icon);
		box.setMinSize(size, size);
		box.setPrefSize(size, size);
		box.setMaxSize(size, size);
		return box;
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
	 * @param name     base icon filename without {@code .png} extension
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
