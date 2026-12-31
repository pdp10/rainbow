/*
 * Rainbow - A simulator for process scheduling algorithms
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */

package org.rainbow.fx.dock;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.function.Supplier;

import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.SplitPane;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.stage.Window;
import org.rainbow.fx.util.I18n;

/**
 * Pure-JavaFX 4-quadrant docking workspace supporting drag-and-drop between
 * zones, maximize/restore, minimize to bar, undock to floating windows, and
 * Default/Maximum layout presets.
 */
public final class DockWorkspace extends BorderPane {

	private static final String LAYOUT_SCHEMA_VERSION = "6";
	private static final double DEFAULT_TOP_DIVIDER = 0.60;
	private static final double DEFAULT_MAIN_DIVIDER = 0.54;
	private static final double LARGE_SCALE_TOP_DIVIDER = 0.50;
	private static final double LARGE_SCALE_MAIN_DIVIDER = 0.64;

	private final DockZone topLeft;
	private final DockZone topRight;
	private final DockZone bottomLeft;
	private final DockZone bottomRight;

	private final SplitPane topSplit;
	private final SplitPane bottomSplit;
	private final SplitPane mainSplit;

	private final HBox minimizedBar;
	private final Map<String, DockableView> views = new LinkedHashMap<>();

	private DockableView maximizedView;
	private boolean dragging;
	private Runnable onStateChanged;

	/**
	 * Creates a new 4-quadrant dockable workspace with auto-collapsing split panes
	 * and a bottom restore bar for minimized views.
	 */
	public DockWorkspace() {
		topLeft = new DockZone("topLeft", this);
		topRight = new DockZone("topRight", this);
		bottomLeft = new DockZone("bottomLeft", this);
		bottomRight = new DockZone("bottomRight", this);

		topSplit = new SplitPane(topLeft, topRight);
		topSplit.setDividerPositions(DEFAULT_TOP_DIVIDER);

		bottomSplit = new SplitPane(bottomLeft, bottomRight);
		bottomSplit.setDividerPositions(0.5);

		mainSplit = new SplitPane(topSplit, bottomSplit);
		mainSplit.setOrientation(Orientation.VERTICAL);
		mainSplit.setDividerPositions(DEFAULT_MAIN_DIVIDER);

		minimizedBar = new HBox(6);
		minimizedBar.setAlignment(Pos.CENTER_LEFT);
		minimizedBar.setPadding(new Insets(3, 6, 3, 6));
		minimizedBar.getStyleClass().add("dock-minimized-bar");
		minimizedBar.setVisible(false);
		minimizedBar.setManaged(false);

		setCenter(mainSplit);
		setBottom(minimizedBar);
	}

	/**
	 * Registers a view in the workspace with a static title and places it in its default quadrant.
	 *
	 * @param id          unique stable view identifier
	 * @param title       display title shown on the tab, bar, and floating stage
	 * @param icon        optional icon graphic (replicated per container)
	 * @param content     JavaFX content node for the view
	 * @param defaultSlot default quadrant for initial and reset layouts
	 * @return the registered {@link DockableView}
	 */
	public DockableView registerView(String id, String title, ImageView icon,
			Node content, DockZoneSlot defaultSlot) {
		return registerView(id, () -> title, icon, content, defaultSlot);
	}

	/**
	 * Registers a view with a reactive localized title supplier and places it in its default quadrant.
	 *
	 * @param id            unique stable view identifier
	 * @param titleSupplier reactive supplier for tab, bar, and floating stage titles
	 * @param icon          optional icon graphic (replicated per container)
	 * @param content       JavaFX content node for the view
	 * @param defaultSlot   default quadrant for initial and reset layouts
	 * @return the registered {@link DockableView}
	 */
	public DockableView registerView(String id, Supplier<String> titleSupplier, ImageView icon,
			Node content, DockZoneSlot defaultSlot) {
		DockZone zone = zoneFor(defaultSlot);
		DockableView view = new DockableView(id, titleSupplier, icon, content, this, zone);
		views.put(id, view);
		zone.addView(view);
		refreshLayout();
		return view;
	}

	/**
	 * Registers a view with a reactive localized title supplier and a vector icon factory.
	 *
	 * @param id            unique stable view identifier
	 * @param titleSupplier reactive supplier for tab, bar, and floating stage titles
	 * @param iconFactory   factory creating fresh icon {@link Node} instances per container
	 * @param content       JavaFX content node for the view
	 * @param defaultSlot   default quadrant for initial and reset layouts
	 * @return the registered {@link DockableView}
	 */
	public DockableView registerView(String id, Supplier<String> titleSupplier, Supplier<Node> iconFactory,
			Node content, DockZoneSlot defaultSlot) {
		return registerView(id, titleSupplier, iconFactory, content, defaultSlot, true);
	}

	/**
	 * Registers a view with a reactive localized title supplier, vector icon factory, and
	 * default visibility flag (allowing optional views to stay closed until opened from {@code Views}).
	 *
	 * @param id            unique stable view identifier
	 * @param titleSupplier reactive supplier for tab, bar, and floating stage titles
	 * @param iconFactory   factory creating fresh icon {@link Node} instances per container
	 * @param content       JavaFX content node for the view
	 * @param defaultSlot   default quadrant for initial and reset layouts
	 * @param defaultOpen   {@code true} if visible in the default layout, {@code false} if optional
	 * @return the registered {@link DockableView}
	 */
	public DockableView registerView(String id, Supplier<String> titleSupplier, Supplier<Node> iconFactory,
			Node content, DockZoneSlot defaultSlot, boolean defaultOpen) {
		DockZone zone = zoneFor(defaultSlot);
		DockableView view = new DockableView(id, titleSupplier, iconFactory, content, this, zone, defaultOpen);
		views.put(id, view);
		if (defaultOpen) {
			zone.addView(view);
		} else {
			view.detachTabContent();
		}
		refreshLayout();
		return view;
	}

	private DockZoneSlot slotFor(DockZone zone) {
		if (zone == topLeft) {
			return DockZoneSlot.TOP_LEFT;
		}
		if (zone == topRight) {
			return DockZoneSlot.TOP_RIGHT;
		}
		if (zone == bottomLeft) {
			return DockZoneSlot.BOTTOM_LEFT;
		}
		return DockZoneSlot.BOTTOM_RIGHT;
	}

	private DockZone zoneFor(DockZoneSlot slot) {
		return switch (slot) {
		case TOP_LEFT -> topLeft;
		case TOP_RIGHT -> topRight;
		case BOTTOM_LEFT -> bottomLeft;
		case BOTTOM_RIGHT -> bottomRight;
		};
	}

	/**
	 * Registers a callback invoked whenever view visibility or dock state changes.
	 *
	 * @param onStateChanged listener callback, or {@code null} to clear
	 */
	public void setOnStateChanged(Runnable onStateChanged) {
		this.onStateChanged = onStateChanged;
	}

	private void fireStateChanged() {
		if (onStateChanged != null) {
			onStateChanged.run();
		}
	}

	/**
	 * Looks up a registered view by identifier.
	 *
	 * @param id view identifier
	 * @return matching {@link DockableView}, or {@code null} if not registered
	 */
	public DockableView getView(String id) {
		return views.get(id);
	}

	/**
	 * Checks whether the identified view is currently open.
	 *
	 * @param id view identifier
	 * @return {@code true} if the view exists and is open
	 */
	public boolean isViewOpen(String id) {
		DockableView view = views.get(id);
		return view != null && view.isOpen();
	}

	/**
	 * Opens (focusing) or closes the identified view.
	 *
	 * @param id   view identifier
	 * @param open {@code true} to open/focus the view, {@code false} to close it
	 */
	public void setViewOpen(String id, boolean open) {
		if (open) {
			openOrFocusView(id);
		} else {
			DockableView view = views.get(id);
			if (view != null) {
				closeView(view);
			}
		}
	}

	/**
	 * Opens, un-minimizes, or brings to front the identified view.
	 *
	 * @param id view identifier
	 */
	public void openOrFocusView(String id) {
		DockableView view = views.get(id);
		if (view == null) {
			return;
		}
		if (maximizedView != null && maximizedView != view) {
			restoreFromMaximize();
		}
		if (view.isFloating()) {
			view.showFloatingWindow(getOwnerWindow(), getSceneStylesheets());
			return;
		}
		view.setOpen(true);
		view.setMinimized(false);
		DockZone target = view.getHomeZone() != null ? view.getHomeZone() : view.getDefaultZone();
		if (maximizedView != view) {
			target.addView(view);
		}
		refreshLayout();
		fireStateChanged();
	}

	void minimizeView(DockableView view) {
		if (view == null || !view.isOpen()) {
			return;
		}
		if (maximizedView == view) {
			restoreFromMaximize();
		}
		if (view.isFloating()) {
			view.closeFloatingWindowOnly();
		}
		if (view.getHomeZone() != null) {
			view.getHomeZone().removeView(view);
		}
		view.detachTabContent();
		view.setMinimized(true);
		refreshLayout();
		fireStateChanged();
	}

	void restoreMinimizedView(DockableView view) {
		if (view == null) {
			return;
		}
		if (maximizedView != null) {
			restoreFromMaximize();
		}
		view.setOpen(true);
		view.setMinimized(false);
		DockZone target = view.getHomeZone() != null ? view.getHomeZone() : view.getDefaultZone();
		target.addView(view);
		refreshLayout();
		fireStateChanged();
	}

	void toggleMaximize(DockableView view) {
		if (view == null) {
			return;
		}
		if (maximizedView == view) {
			restoreFromMaximize();
			refreshLayout();
			fireStateChanged();
			return;
		}
		if (maximizedView != null) {
			restoreFromMaximize();
		}
		if (view.isFloating()) {
			view.closeFloatingWindowOnly();
		}
		view.setOpen(true);
		view.setMinimized(false);
		view.setMaximized(true);
		view.detachTabContent();

		BorderPane maxPane = new BorderPane();
		maxPane.setTop(view.buildBarHeader(false));
		maxPane.setCenter(view.getContent());
		maximizedView = view;

		setCenter(maxPane);
		rebuildMinimizedBar();
		fireStateChanged();
	}

	private void restoreFromMaximize() {
		DockableView prev = maximizedView;
		maximizedView = null;
		if (prev != null) {
			prev.setMaximized(false);
			if (getCenter() instanceof BorderPane bp) {
				bp.setCenter(null);
			}
			if (prev.isOpen() && !prev.isMinimized() && !prev.isFloating()) {
				DockZone target = prev.getHomeZone() != null ? prev.getHomeZone() : prev.getDefaultZone();
				target.addView(prev);
			}
		}
		setCenter(mainSplit);
	}

	void floatView(DockableView view) {
		if (view == null) {
			return;
		}
		if (maximizedView == view) {
			restoreFromMaximize();
		}
		if (view.getHomeZone() != null) {
			view.getHomeZone().removeView(view);
		}
		view.setOpen(true);
		view.setMinimized(false);
		view.showFloatingWindow(getOwnerWindow(), getSceneStylesheets());
		refreshLayout();
		fireStateChanged();
	}

	void redockView(DockableView view) {
		if (view == null) {
			return;
		}
		view.closeFloatingWindowOnly();
		view.setOpen(true);
		view.setMinimized(false);
		DockZone target = view.getHomeZone() != null ? view.getHomeZone() : view.getDefaultZone();
		target.addView(view);
		refreshLayout();
		fireStateChanged();
	}

	void closeView(DockableView view) {
		if (view == null) {
			return;
		}
		if (maximizedView == view) {
			restoreFromMaximize();
		}
		if (view.isFloating()) {
			view.closeFloatingWindowOnly();
		}
		if (view.getHomeZone() != null) {
			view.getHomeZone().removeView(view);
		}
		view.detachTabContent();
		view.setMinimized(false);
		view.setOpen(false);
		refreshLayout();
		fireStateChanged();
	}

	boolean moveViewToZone(String viewId, DockZone targetZone) {
		DockableView view = views.get(viewId);
		if (view == null || targetZone == null) {
			return false;
		}
		DockZone source = view.getHomeZone();
		if (source == targetZone && source.getTabs().contains(view.getTab())) {
			targetZone.getSelectionModel().select(view.getTab());
			return false;
		}
		if (source != null) {
			source.removeView(view);
		}
		view.setOpen(true);
		view.setMinimized(false);
		targetZone.addView(view);
		refreshLayout();
		fireStateChanged();
		return true;
	}

	void onDragStarted(DockableView view) {
		dragging = true;
		for (DockZone zone : List.of(topLeft, topRight, bottomLeft, bottomRight)) {
			zone.setDragHintActive(true);
		}
		refreshLayout();
	}

	void onDragFinished() {
		dragging = false;
		for (DockZone zone : List.of(topLeft, topRight, bottomLeft, bottomRight)) {
			zone.setDragHintActive(false);
		}
		refreshLayout();
	}

	/**
	 * Restores the standard 3-view layout (60:40 Execution Timeline / Resource Assignment top split,
	 * Statistics full-width bottom), un-minimizes, and re-docks floating views.
	 */
	public void applyStandardLayout() {
		applyThreeViewLayout(DEFAULT_TOP_DIVIDER, DEFAULT_MAIN_DIVIDER);
	}

	/**
	 * Arranges the workspace for large-scale traces and lock profiling: 3 core views
	 * (Execution Timeline and Resource Assignment at an even 50:50 horizontal split with extra
	 * vertical room at 58:42, Statistics bottom) while keeping secondary raw tables closed.
	 */
	public void applyLargeScaleLayout() {
		applyThreeViewLayout(LARGE_SCALE_TOP_DIVIDER, LARGE_SCALE_MAIN_DIVIDER);
	}

	private void applyThreeViewLayout(double topDivider, double mainDivider) {
		if (maximizedView != null) {
			restoreFromMaximize();
		}
		for (DockZone zone : List.of(topLeft, topRight, bottomLeft, bottomRight)) {
			zone.getTabs().clear();
		}
		for (DockableView view : views.values()) {
			if (view.isFloating()) {
				view.closeFloatingWindowOnly();
			}
			boolean open = view.isDefaultOpen();
			view.setHomeZone(view.getDefaultZone());
			view.setOpen(open);
			view.setMinimized(false);
			view.setMaximized(false);
			if (open) {
				view.getDefaultZone().addView(view);
			} else {
				view.detachTabContent();
			}
		}
		topSplit.setDividerPositions(topDivider);
		bottomSplit.setDividerPositions(0.5);
		mainSplit.setDividerPositions(mainDivider);
		refreshLayout();
		fireStateChanged();
	}

	/**
	 * Moves all views into a single full-width tabbed dock space for compact screens or presentations.
	 */
	public void applyTabbedLayout() {
		if (maximizedView != null) {
			restoreFromMaximize();
		}
		for (DockZone zone : List.of(topLeft, topRight, bottomLeft, bottomRight)) {
			zone.getTabs().clear();
		}
		for (DockableView view : views.values()) {
			if (view.isFloating()) {
				view.closeFloatingWindowOnly();
			}
			view.setOpen(true);
			view.setMinimized(false);
			view.setMaximized(false);
			topLeft.addView(view);
		}
		if (!topLeft.getTabs().isEmpty()) {
			topLeft.getSelectionModel().select(0);
		}
		refreshLayout();
		fireStateChanged();
	}

	/**
	 * Closes all detached floating view windows without altering open flags in tabs.
	 */
	public void closeFloatingWindows() {
		for (DockableView view : views.values()) {
			if (view.isFloating()) {
				view.closeFloatingWindowOnly();
			}
		}
	}

	/**
	 * Propagates the main scene's active theme stylesheets to any open floating view windows.
	 */
	public void syncThemeStylesheets() {
		List<String> sheets = getSceneStylesheets();
		for (DockableView view : views.values()) {
			view.syncFloatingStylesheets(sheets);
		}
	}

	/**
	 * Returns the current horizontal divider ratio between the top-left and top-right quadrants
	 * (for example Execution Timeline vs. Resource Assignment), or {@code 1.0} if collapsed.
	 *
	 * @return top split divider position in {@code (0.0, 1.0]}
	 */
	public double getTopDividerPosition() {
		double[] positions = topSplit.getDividerPositions();
		return positions.length > 0 ? positions[0] : 1.0;
	}

	/**
	 * Returns the current vertical divider ratio between the top and bottom dock bands,
	 * or {@code 1.0} if collapsed.
	 *
	 * @return main vertical split divider position in {@code (0.0, 1.0]}
	 */
	public double getMainDividerPosition() {
		double[] positions = mainSplit.getDividerPositions();
		return positions.length > 0 ? positions[0] : 1.0;
	}

	/**
	 * Persists view quadrant assignments, open/minimized flags, and split divider
	 * positions to a properties file.
	 *
	 * @param layoutFile target layout properties file
	 * @throws IOException if writing fails
	 */
	public void saveLayout(Path layoutFile) throws IOException {
		if (layoutFile == null) {
			return;
		}
		Properties props = new Properties();
		props.setProperty("layout.version", LAYOUT_SCHEMA_VERSION);
		for (DockableView view : views.values()) {
			String p = "view." + view.getId();
			DockZone z = view.getHomeZone() != null ? view.getHomeZone() : view.getDefaultZone();
			props.setProperty(p + ".slot", slotFor(z).name());
			props.setProperty(p + ".open", String.valueOf(view.isOpen()));
			props.setProperty(p + ".minimized", String.valueOf(view.isMinimized()));
		}
		double[] mainPos = mainSplit.getDividerPositions();
		double[] topPos = topSplit.getDividerPositions();
		double[] bottomPos = bottomSplit.getDividerPositions();
		if (mainPos.length == 1) {
			props.setProperty("split.main", String.valueOf(mainPos[0]));
		}
		if (topPos.length == 1) {
			props.setProperty("split.top", String.valueOf(topPos[0]));
		}
		if (bottomPos.length == 1) {
			props.setProperty("split.bottom", String.valueOf(bottomPos[0]));
		}
		Path parent = layoutFile.getParent();
		if (parent != null) {
			Files.createDirectories(parent);
		}
		try (OutputStream out = Files.newOutputStream(layoutFile)) {
			props.store(out, "Rainbow 5.0.3 Workspace Layout");
		}
	}

	/**
	 * Restores previously persisted view quadrants, open/minimized flags, and divider
	 * ratios if {@code layoutFile} exists and is readable.
	 *
	 * @param layoutFile saved layout properties file
	 * @return {@code true} if layout was loaded cleanly, {@code false} otherwise
	 */
	public boolean loadLayout(Path layoutFile) {
		if (layoutFile == null || !Files.isRegularFile(layoutFile)) {
			return false;
		}
		Properties props = new Properties();
		try (InputStream in = Files.newInputStream(layoutFile)) {
			props.load(in);
		} catch (IOException ex) {
			return false;
		}
		if (!LAYOUT_SCHEMA_VERSION.equals(props.getProperty("layout.version"))) {
			return false;
		}
		if (maximizedView != null) {
			restoreFromMaximize();
		}
		for (DockZone zone : List.of(topLeft, topRight, bottomLeft, bottomRight)) {
			zone.getTabs().clear();
		}
		for (DockableView view : views.values()) {
			if (view.isFloating()) {
				view.closeFloatingWindowOnly();
			}
			String p = "view." + view.getId();
			DockZone targetZone = view.getDefaultZone();
			String slotName = props.getProperty(p + ".slot");
			if (slotName != null) {
				try {
					targetZone = zoneFor(DockZoneSlot.valueOf(slotName));
				} catch (IllegalArgumentException ignored) {
				}
			}
			boolean open = Boolean.parseBoolean(props.getProperty(p + ".open", "true"));
			boolean min = Boolean.parseBoolean(props.getProperty(p + ".minimized", "false"));
			view.setHomeZone(targetZone);
			view.setOpen(open);
			view.setMinimized(open && min);
			view.setMaximized(false);
			if (open && !min) {
				targetZone.addView(view);
			} else {
				view.detachTabContent();
			}
		}
		applySavedDivider(topSplit, props.getProperty("split.top"), DEFAULT_TOP_DIVIDER);
		applySavedDivider(bottomSplit, props.getProperty("split.bottom"), 0.5);
		applySavedDivider(mainSplit, props.getProperty("split.main"), DEFAULT_MAIN_DIVIDER);
		refreshLayout();
		fireStateChanged();
		return true;
	}

	private static void applySavedDivider(SplitPane split, String raw, double fallback) {
		if (split.getItems().size() != 2) {
			return;
		}
		try {
			double pos = raw != null ? Double.parseDouble(raw) : fallback;
			if (pos > 0.05 && pos < 0.95) {
				split.setDividerPositions(pos);
			}
		} catch (NumberFormatException ignored) {
			split.setDividerPositions(fallback);
		}
	}

	private void refreshLayout() {
		rebuildSplit(topSplit, topLeft, topRight);
		rebuildSplit(bottomSplit, bottomLeft, bottomRight);

		List<Node> mainItems = new ArrayList<>(2);
		if (!topSplit.getItems().isEmpty()) {
			mainItems.add(topSplit);
		}
		if (!bottomSplit.getItems().isEmpty()) {
			mainItems.add(bottomSplit);
		}

		double[] savedMain = mainSplit.getDividerPositions();
		mainSplit.getItems().setAll(mainItems);
		if (mainItems.size() == 2) {
			mainSplit.setDividerPositions(savedMain.length == 1 ? savedMain[0] : DEFAULT_MAIN_DIVIDER);
		}

		if (maximizedView == null) {
			if (mainItems.isEmpty()) {
				Label emptyHint = new Label("All views closed or minimized. Reopen views from the Views menu.");
				emptyHint.getStyleClass().add("status-label");
				BorderPane placeholder = new BorderPane(emptyHint);
				setCenter(placeholder);
			} else if (getCenter() != mainSplit) {
				setCenter(mainSplit);
			}
		}

		rebuildMinimizedBar();
	}

	private void rebuildSplit(SplitPane split, DockZone first, DockZone second) {
		boolean showFirst = dragging || !first.isEmpty();
		boolean showSecond = dragging || !second.isEmpty();

		List<Node> desired = new ArrayList<>(2);
		if (showFirst) {
			desired.add(first);
		}
		if (showSecond) {
			desired.add(second);
		}
		if (!split.getItems().equals(desired)) {
			double[] saved = split.getDividerPositions();
			split.getItems().setAll(desired);
			if (desired.size() == 2) {
				double fallback = (split == topSplit) ? DEFAULT_TOP_DIVIDER : 0.5;
				split.setDividerPositions(saved.length == 1 ? saved[0] : fallback);
			}
		}
	}

	private void rebuildMinimizedBar() {
		minimizedBar.getChildren().clear();
		for (DockableView view : views.values()) {
			if (view.isOpen() && view.isMinimized()) {
				Button restoreBtn = new Button("", view.createIconNode());
				I18n.bind(restoreBtn.textProperty(), view.getTitleSupplier());
				restoreBtn.getStyleClass().add("dock-min-restore-btn");
				restoreBtn.setOnAction(e -> restoreMinimizedView(view));
				minimizedBar.getChildren().add(restoreBtn);
			}
		}
		boolean any = !minimizedBar.getChildren().isEmpty();
		minimizedBar.setVisible(any);
		minimizedBar.setManaged(any);
	}

	private Window getOwnerWindow() {
		return getScene() != null ? getScene().getWindow() : null;
	}

	private List<String> getSceneStylesheets() {
		return getScene() != null ? List.copyOf(getScene().getStylesheets()) : List.of();
	}
}
