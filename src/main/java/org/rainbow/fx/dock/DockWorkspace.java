/*
 * Rainbow - A simulator for process scheduling algorithms
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
 * (at your option) any later version.
 */

package org.rainbow.fx.dock;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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

/**
 * Pure-JavaFX 4-quadrant docking workspace supporting drag-and-drop between
 * zones, maximize/restore, minimize to bar, undock to floating windows, and
 * Default/Maximum layout presets.
 */
public final class DockWorkspace extends BorderPane {

	/** Default quadrant slot where a {@link DockableView} is initially docked. */
	public enum ZoneSlot {
		/** Top-left dock quadrant. */
		TOP_LEFT,
		/** Top-right dock quadrant. */
		TOP_RIGHT,
		/** Bottom-left dock quadrant. */
		BOTTOM_LEFT,
		/** Bottom-right dock quadrant. */
		BOTTOM_RIGHT
	}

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
		topSplit.setDividerPositions(0.5);

		bottomSplit = new SplitPane(bottomLeft, bottomRight);
		bottomSplit.setDividerPositions(0.5);

		mainSplit = new SplitPane(topSplit, bottomSplit);
		mainSplit.setOrientation(Orientation.VERTICAL);
		mainSplit.setDividerPositions(0.48);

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
	 * Registers a view in the workspace and places it in its default quadrant.
	 *
	 * @param id          unique stable view identifier
	 * @param title       localized title shown on the tab, bar, and floating stage
	 * @param icon        optional icon graphic (replicated per container)
	 * @param content     JavaFX content node for the view
	 * @param defaultSlot default quadrant for initial and reset layouts
	 * @return the registered {@link DockableView}
	 */
	public DockableView registerView(String id, String title, ImageView icon,
			Node content, ZoneSlot defaultSlot) {
		DockZone zone = zoneFor(defaultSlot);
		DockableView view = new DockableView(id, title, icon, content, this, zone);
		views.put(id, view);
		zone.addView(view);
		refreshLayout();
		return view;
	}

	private DockZone zoneFor(ZoneSlot slot) {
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
	 * Restores every view into its default quadrant, un-minimizes, and re-docks floating views.
	 */
	public void applyDefaultLayout() {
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
			view.getDefaultZone().addView(view);
		}
		topSplit.setDividerPositions(0.5);
		bottomSplit.setDividerPositions(0.5);
		mainSplit.setDividerPositions(0.48);
		refreshLayout();
		fireStateChanged();
	}

	/**
	 * Moves all open views into a single maximized tabbed dock space (equivalent to
	 * Rainbow's classic "Maximum layout").
	 */
	public void applyMaximumLayout() {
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
			mainSplit.setDividerPositions(savedMain.length == 1 ? savedMain[0] : 0.48);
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
				split.setDividerPositions(saved.length == 1 ? saved[0] : 0.5);
			}
		}
	}

	private void rebuildMinimizedBar() {
		minimizedBar.getChildren().clear();
		for (DockableView view : views.values()) {
			if (view.isOpen() && view.isMinimized()) {
				Button restoreBtn = new Button(view.getTitle(), view.createIconView());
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
