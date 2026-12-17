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

import javafx.scene.control.TabPane;
import javafx.scene.input.Dragboard;
import javafx.scene.input.TransferMode;

/**
 * A tab-hosting dock quadrant that acts as a drag-and-drop target for
 * {@link DockableView} tabs.
 */
final class DockZone extends TabPane {

	private static final String DROP_HIGHLIGHT_CLASS = "dock-drop-highlight";
	private static final String EMPTY_ZONE_CLASS = "dock-empty-zone";

	private final String zoneId;
	private final DockWorkspace workspace;

	DockZone(String zoneId, DockWorkspace workspace) {
		this.zoneId = zoneId;
		this.workspace = workspace;
		setTabClosingPolicy(TabClosingPolicy.UNAVAILABLE);
		getStyleClass().add("dock-zone");
		setupDragTarget();
	}

	private void setupDragTarget() {
		setOnDragOver(e -> {
			Dragboard db = e.getDragboard();
			if (hasViewPayload(db)) {
				e.acceptTransferModes(TransferMode.MOVE);
			}
			e.consume();
		});

		setOnDragEntered(e -> {
			if (hasViewPayload(e.getDragboard())) {
				if (!getStyleClass().contains(DROP_HIGHLIGHT_CLASS)) {
					getStyleClass().add(DROP_HIGHLIGHT_CLASS);
				}
			}
			e.consume();
		});

		setOnDragExited(e -> {
			getStyleClass().remove(DROP_HIGHLIGHT_CLASS);
			e.consume();
		});

		setOnDragDropped(e -> {
			getStyleClass().remove(DROP_HIGHLIGHT_CLASS);
			Dragboard db = e.getDragboard();
			String viewId = extractViewId(db);
			boolean moved = viewId != null && workspace.moveViewToZone(viewId, this);
			e.setDropCompleted(moved);
			e.consume();
		});
	}

	private static boolean hasViewPayload(Dragboard db) {
		return db.hasContent(DockableView.DOCK_VIEW_FORMAT) || db.hasString();
	}

	private static String extractViewId(Dragboard db) {
		Object val = db.getContent(DockableView.DOCK_VIEW_FORMAT);
		if (val instanceof String s) {
			return s;
		}
		return db.hasString() ? db.getString() : null;
	}

	void addView(DockableView view) {
		view.ensureTabContentAttached();
		if (!getTabs().contains(view.getTab())) {
			getTabs().add(view.getTab());
		}
		view.setHomeZone(this);
		getSelectionModel().select(view.getTab());
		updateEmptyStyle();
	}

	void removeView(DockableView view) {
		getTabs().remove(view.getTab());
		updateEmptyStyle();
	}

	boolean isEmpty() {
		return getTabs().isEmpty();
	}

	void setDragHintActive(boolean active) {
		updateEmptyStyle();
		if (!active) {
			getStyleClass().remove(DROP_HIGHLIGHT_CLASS);
		}
	}

	private void updateEmptyStyle() {
		if (isEmpty()) {
			if (!getStyleClass().contains(EMPTY_ZONE_CLASS)) {
				getStyleClass().add(EMPTY_ZONE_CLASS);
			}
		} else {
			getStyleClass().remove(EMPTY_ZONE_CLASS);
		}
	}

	String getZoneId() {
		return zoneId;
	}
}
