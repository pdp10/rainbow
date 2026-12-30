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

import java.util.function.Supplier;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.DataFormat;
import javafx.scene.input.Dragboard;
import javafx.scene.input.MouseButton;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.rainbow.fx.util.I18n;

/**
 * Represents a single dockable view that can be docked in any {@link DockZone},
 * dragged between zones, minimized to the workspace bar, maximized to fill the
 * workspace, undocked into a floating window, or closed and reopened.
 */
public final class DockableView {

	static final DataFormat DOCK_VIEW_FORMAT = new DataFormat("application/x-rainbow-dock-view");

	private final String id;
	private final Supplier<String> titleSupplier;
	private final Image iconImage;
	private final Supplier<Node> iconFactory;
	private final Node content;
	private final DockWorkspace workspace;
	private final Tab tab;

	private DockZone homeZone;
	private DockZone defaultZone;
	private Stage floatingStage;
	private final boolean defaultOpen;
	private boolean open;
	private boolean minimized;
	private boolean maximized;

	DockableView(String id, Supplier<String> titleSupplier, ImageView icon, Node content,
			DockWorkspace workspace, DockZone defaultZone) {
		this(id, titleSupplier, icon != null ? icon.getImage() : null, null, content, workspace, defaultZone, true);
	}

	DockableView(String id, Supplier<String> titleSupplier, Supplier<Node> iconFactory, Node content,
			DockWorkspace workspace, DockZone defaultZone, boolean defaultOpen) {
		this(id, titleSupplier, null, iconFactory, content, workspace, defaultZone, defaultOpen);
	}

	private DockableView(String id, Supplier<String> titleSupplier, Image iconImage,
			Supplier<Node> iconFactory, Node content,
			DockWorkspace workspace, DockZone defaultZone, boolean defaultOpen) {
		this.id = id;
		this.titleSupplier = titleSupplier;
		this.iconImage = iconImage;
		this.iconFactory = iconFactory;
		this.content = content;
		this.workspace = workspace;
		this.defaultZone = defaultZone;
		this.homeZone = defaultZone;
		this.defaultOpen = defaultOpen;
		this.open = defaultOpen;

		this.tab = new Tab();
		this.tab.setClosable(false);
		this.tab.setGraphic(buildTabHeader());
		this.tab.setContent(content);
	}

	private HBox buildTabHeader() {
		HBox header = new HBox(4);
		header.setAlignment(Pos.CENTER_LEFT);
		header.getStyleClass().add("dock-tab-header");

		Node icon = createIconNode();
		if (icon != null) {
			header.getChildren().add(icon);
		}

		Label titleLabel = new Label();
		I18n.bind(titleLabel.textProperty(), titleSupplier);
		header.getChildren().add(titleLabel);

		Button minBtn = createToolButton("\u2581", "Minimize", () -> workspace.minimizeView(this));
		Button maxBtn = createToolButton("\u25A1", "Maximize", () -> workspace.toggleMaximize(this));
		Button floatBtn = createToolButton("\u2197", "Undock to window", () -> workspace.floatView(this));
		Button closeBtn = createToolButton("\u00D7", "Close", () -> workspace.closeView(this));

		header.getChildren().addAll(minBtn, maxBtn, floatBtn, closeBtn);

		header.setOnMouseClicked(e -> {
			if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
				workspace.toggleMaximize(this);
				e.consume();
			}
		});

		header.setOnDragDetected(e -> {
			Dragboard db = header.startDragAndDrop(TransferMode.MOVE);
			ClipboardContent cc = new ClipboardContent();
			cc.put(DOCK_VIEW_FORMAT, id);
			cc.putString(id);
			db.setContent(cc);
			workspace.onDragStarted(this);
			e.consume();
		});

		header.setOnDragDone(e -> {
			workspace.onDragFinished();
			e.consume();
		});

		return header;
	}

	HBox buildBarHeader(boolean includeDockButton) {
		HBox header = new HBox(6);
		header.setAlignment(Pos.CENTER_LEFT);
		header.getStyleClass().add("dock-max-header");

		Node icon = createIconNode();
		if (icon != null) {
			header.getChildren().add(icon);
		}

		Label titleLabel = new Label();
		I18n.bind(titleLabel.textProperty(), titleSupplier);
		titleLabel.getStyleClass().add("dock-max-title");
		Region spacer = new Region();
		HBox.setHgrow(spacer, Priority.ALWAYS);
		header.getChildren().addAll(titleLabel, spacer);

		if (includeDockButton) {
			Button dockBtn = createToolButton("\u2199", "Dock back into main window",
					() -> workspace.redockView(this));
			header.getChildren().add(dockBtn);
		} else {
			Button restoreBtn = createToolButton("\u2750", "Restore view",
					() -> workspace.toggleMaximize(this));
			Button minBtn = createToolButton("\u2581", "Minimize",
					() -> workspace.minimizeView(this));
			Button closeBtn = createToolButton("\u00D7", "Close",
					() -> workspace.closeView(this));
			header.getChildren().addAll(minBtn, restoreBtn, closeBtn);
		}
		return header;
	}

	static Button createToolButton(String glyph, String tooltip, Runnable action) {
		Button btn = new Button(glyph);
		btn.getStyleClass().add("dock-tool-btn");
		btn.setFocusTraversable(false);
		if (tooltip != null) {
			btn.setTooltip(org.rainbow.fx.util.I18n.tooltip(tooltip));
		}
		btn.setOnAction(e -> {
			action.run();
			e.consume();
		});
		return btn;
	}

	/**
	 * Creates a fresh icon {@link Node} for this view (either from its vector icon factory
	 * or a scaled 16px {@link ImageView}).
	 *
	 * @return newly constructed icon node, or {@code null} if no icon is configured
	 */
	public Node createIconNode() {
		if (iconFactory != null) {
			return iconFactory.get();
		}
		return createIconView();
	}

	/**
	 * Creates a fresh scaled {@link ImageView} of this view's bitmap icon, if configured.
	 *
	 * @return newly constructed 16px {@link ImageView}, or {@code null} if no bitmap icon is configured
	 */
	public ImageView createIconView() {
		if (iconImage == null) {
			return null;
		}
		ImageView iv = new ImageView(iconImage);
		iv.setFitWidth(16);
		iv.setFitHeight(16);
		iv.setPreserveRatio(true);
		iv.setSmooth(true);
		return iv;
	}

	void ensureTabContentAttached() {
		if (tab.getContent() != content) {
			tab.setContent(content);
		}
	}

	void detachTabContent() {
		if (tab.getContent() != null) {
			tab.setContent(null);
		}
	}

	void showFloatingWindow(Window owner, java.util.List<String> stylesheets) {
		if (floatingStage != null) {
			floatingStage.toFront();
			return;
		}
		detachTabContent();

		BorderPane pane = new BorderPane();
		pane.setTop(buildBarHeader(true));
		pane.setCenter(content);

		Scene scene = new Scene(pane, 700, 460);
		if (stylesheets != null) {
			scene.getStylesheets().setAll(stylesheets);
		}

		Stage stage = new Stage();
		stage.titleProperty().bind(I18n.createBinding(titleSupplier));
		if (iconImage != null) {
			stage.getIcons().add(iconImage);
		}
		if (owner != null) {
			stage.initOwner(owner);
		}
		stage.setScene(scene);
		stage.setOnCloseRequest(e -> workspace.closeView(this));

		this.floatingStage = stage;
		stage.show();
	}

	void closeFloatingWindowOnly() {
		if (floatingStage != null) {
			Stage s = floatingStage;
			floatingStage = null;
			if (s.getScene() != null && s.getScene().getRoot() instanceof BorderPane bp) {
				bp.setCenter(null);
			}
			s.close();
		}
	}

	void syncFloatingStylesheets(java.util.List<String> stylesheets) {
		if (floatingStage != null && floatingStage.getScene() != null) {
			floatingStage.getScene().getStylesheets().setAll(stylesheets);
		}
	}

	/**
	 * Returns the unique identifier of this dockable view.
	 *
	 * @return view identifier string
	 */
	public String getId() {
		return id;
	}

	boolean isDefaultOpen() {
		return defaultOpen;
	}

	/**
	 * Returns the localized display title of this view.
	 *
	 * @return view title
	 */
	public String getTitle() {
		return titleSupplier.get();
	}

	Supplier<String> getTitleSupplier() {
		return titleSupplier;
	}

	/**
	 * Returns the JavaFX content node hosted inside this view.
	 *
	 * @return root content node
	 */
	public Node getContent() {
		return content;
	}

	Tab getTab() {
		return tab;
	}

	DockZone getHomeZone() {
		return homeZone;
	}

	void setHomeZone(DockZone homeZone) {
		this.homeZone = homeZone;
	}

	DockZone getDefaultZone() {
		return defaultZone;
	}

	/**
	 * Indicates whether this view is currently open in the workspace.
	 *
	 * @return {@code true} if open (docked, minimized, maximized, or floating)
	 */
	public boolean isOpen() {
		return open;
	}

	void setOpen(boolean open) {
		this.open = open;
	}

	/**
	 * Indicates whether this view is currently collapsed onto the minimized bar.
	 *
	 * @return {@code true} if minimized
	 */
	public boolean isMinimized() {
		return minimized;
	}

	void setMinimized(boolean minimized) {
		this.minimized = minimized;
	}

	/**
	 * Indicates whether this view is currently expanded to fill the workspace.
	 *
	 * @return {@code true} if maximized
	 */
	public boolean isMaximized() {
		return maximized;
	}

	void setMaximized(boolean maximized) {
		this.maximized = maximized;
	}

	/**
	 * Indicates whether this view is currently detached into a floating window.
	 *
	 * @return {@code true} if undocked in a separate {@link Stage}
	 */
	public boolean isFloating() {
		return floatingStage != null;
	}
}
