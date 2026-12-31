/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 */
package org.rainbow.fx;

import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Separator;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.rainbow.fx.util.FxIcons;
import org.rainbow.fx.util.I18n;
import org.rainbow.language.Language;

/**
 * Constructs Rainbow's slim Left Graphical Activity Rail containing view-toggle buttons
 * (default 3-view group + optional views) and quick-tool buttons.
 */
final class ActivityRailBuilder {

	record RailNodes(VBox rail, Button policyBarButton, Button compareButton) {
	}

	private ActivityRailBuilder() {
	}

	static RailNodes build(
			Map<String, Button> viewButtonsOut,
			Consumer<String> onToggleView,
			Runnable onTogglePolicyBar,
			Runnable onBrowseExamples,
			Runnable onComparePolicies,
			Runnable onPythonPolicy,
			Runnable onKeyboardShortcuts) {
		VBox rail = new VBox(4);
		rail.getStyleClass().add("activity-bar");
		rail.setAlignment(Pos.TOP_CENTER);
		rail.setPrefWidth(46);
		rail.setMinWidth(46);
		rail.setMaxWidth(46);
		rail.setPadding(new Insets(6, 3, 6, 3));

		Button bGantt = activityViewButton(viewButtonsOut, "running", "gantt",
				Language::getGraphOfRunningProcesses, onToggleView);
		Button bRag = activityViewButton(viewButtonsOut, "rag", "graph",
				Language::getGraphOfResourcesAssignment, onToggleView);
		Button bStats = activityViewButton(viewButtonsOut, "statistics", "stats",
				Language::getStatistics, onToggleView);

		Separator sepMid = new Separator();
		sepMid.setMaxWidth(28);

		Button bProcs = activityViewButton(viewButtonsOut, "processes", "table",
				Language::getProcesses, onToggleView);
		Button bLog = activityViewButton(viewButtonsOut, "event_log", "log",
				Language::getEventLog, onToggleView);
		Button bRes = activityViewButton(viewButtonsOut, "resources", "resources",
				Language::getResources, onToggleView);
		Button bReady = activityViewButton(viewButtonsOut, "ready", "ready",
				Language::getReadyQueue, onToggleView);
		Button bTerm = activityViewButton(viewButtonsOut, "terminated", "done",
				Language::getTerminated, onToggleView);

		Region spacer = new Region();
		VBox.setVgrow(spacer, Priority.ALWAYS);

		Separator sepBot = new Separator();
		sepBot.setMaxWidth(28);

		Button btnPolicyBar = activityToolButton("sliders", () -> "Toggle Quick Policy Bar",
				e -> onTogglePolicyBar.run());
		Button bBrowse = activityToolButton("search", Language::getBrowseExamples,
				e -> onBrowseExamples.run());
		Button btnCompare = activityToolButton("compare", Language::getComparePolicies,
				e -> onComparePolicies.run());
		Button bPython = activityToolButton("code", Language::getPythonPolicy,
				e -> onPythonPolicy.run());
		Button bKeys = activityToolButton("keyboard", Language::getKeyboardShortcuts,
				e -> onKeyboardShortcuts.run());

		rail.getChildren().addAll(
				bGantt, bRag, bStats,
				sepMid,
				bProcs, bLog, bRes, bReady, bTerm,
				spacer,
				sepBot,
				btnPolicyBar, bBrowse, btnCompare, bPython, bKeys);
		return new RailNodes(rail, btnPolicyBar, btnCompare);
	}

	private static Button activityViewButton(
			Map<String, Button> viewButtonsOut,
			String viewId,
			String iconKey,
			Supplier<String> tipSupplier,
			Consumer<String> onToggleView) {
		Button btn = new Button();
		btn.setGraphic(FxIcons.vector(iconKey, 18));
		btn.setTooltip(I18n.tooltip(tipSupplier));
		btn.setFocusTraversable(false);
		btn.getStyleClass().add("activity-btn");
		btn.setPrefSize(38, 34);
		btn.setOnAction(e -> onToggleView.accept(viewId));
		viewButtonsOut.put(viewId, btn);
		return btn;
	}

	private static Button activityToolButton(
			String iconKey,
			Supplier<String> tipSupplier,
			EventHandler<ActionEvent> action) {
		Button btn = new Button();
		btn.setGraphic(FxIcons.vector(iconKey, 17));
		btn.setTooltip(I18n.tooltip(tipSupplier));
		btn.setFocusTraversable(false);
		btn.getStyleClass().add("activity-btn");
		btn.setPrefSize(38, 32);
		btn.setOnAction(action);
		return btn;
	}
}
