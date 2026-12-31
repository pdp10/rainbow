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

import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.Spinner;
import javafx.scene.control.ToolBar;
import javafx.scene.control.Tooltip;
import org.rainbow.config.RainbowConfig;
import org.rainbow.data.ConcurrencyProtocol;
import org.rainbow.data.Configuration;
import org.rainbow.fx.util.I18n;
import org.rainbow.language.Language;
import org.rainbow.scheduler.SchedulingPolicyType;
import org.rainbow.scheduler.assignment.AssignmentPolicyType;

/**
 * Self-contained Quick Policy Bar component allowing live overrides of scheduling policy,
 * assignment policy, lock protocol, CPU core count, quantum, context-switch cost, and
 * SMP migration cost without opening the full configuration editor.
 */
final class QuickPolicyBar {

	private final ToolBar toolBar;
	private final ComboBox<String> schedCombo;
	private final ComboBox<String> assignCombo;
	private final ComboBox<ConcurrencyProtocol> protocolCombo;
	private final Spinner<Integer> coresSpinner;
	private final Spinner<Integer> quantumSpinner;
	private final Spinner<Integer> ctxSwitchSpinner;
	private final Spinner<Integer> migrationSpinner;
	private final Tooltip schedTooltip;
	private final Tooltip assignTooltip;
	private final Tooltip protocolTooltip;
	private final Supplier<Configuration> configurationSupplier;
	private final Consumer<Configuration> onConfigurationUpdated;
	private boolean syncing = false;

	QuickPolicyBar(
			Supplier<Configuration> configurationSupplier,
			Consumer<Configuration> onConfigurationUpdated) {
		this.configurationSupplier = configurationSupplier;
		this.onConfigurationUpdated = onConfigurationUpdated;

		this.schedCombo = new ComboBox<>();
		schedCombo.getItems().setAll(SchedulingPolicyType.selectableDisplayNames());
		schedCombo.setPrefWidth(220);
		this.schedTooltip = I18n.tooltip(Language.getSchedulingPolicy());
		this.schedTooltip.setWrapText(true);
		this.schedTooltip.setMaxWidth(420);
		schedCombo.setTooltip(schedTooltip);
		schedCombo.setCellFactory(listView -> new ListCell<String>() {
			@Override
			protected void updateItem(String item, boolean empty) {
				super.updateItem(item, empty);
				if (empty || item == null) {
					setText(null);
					setTooltip(null);
				} else {
					setText(item);
					Tooltip cellTip = I18n.tooltip(SimulationEventMatcher.buildSchedulingPolicyTooltip(null, item));
					cellTip.setWrapText(true);
					cellTip.setMaxWidth(420);
					setTooltip(cellTip);
				}
			}
		});
		schedCombo.setOnAction(e -> applyOverride());

		this.assignCombo = new ComboBox<>();
		assignCombo.getItems().setAll(AssignmentPolicyType.displayNames());
		assignCombo.setPrefWidth(185);
		this.assignTooltip = I18n.tooltip(Language.getAssignmentPolicy());
		this.assignTooltip.setWrapText(true);
		this.assignTooltip.setMaxWidth(420);
		assignCombo.setTooltip(assignTooltip);
		assignCombo.setCellFactory(listView -> new ListCell<String>() {
			@Override
			protected void updateItem(String item, boolean empty) {
				super.updateItem(item, empty);
				if (empty || item == null) {
					setText(null);
					setTooltip(null);
				} else {
					setText(item);
					Tooltip cellTip = I18n.tooltip(SimulationEventMatcher.buildAssignmentPolicyTooltip(null, item));
					cellTip.setWrapText(true);
					cellTip.setMaxWidth(420);
					setTooltip(cellTip);
				}
			}
		});
		assignCombo.setOnAction(e -> applyOverride());

		this.protocolCombo = new ComboBox<>();
		protocolCombo.getItems().setAll(ConcurrencyProtocol.values());
		protocolCombo.setPrefWidth(165);
		this.protocolTooltip = I18n.tooltip(Language.getLockProtocol());
		this.protocolTooltip.setWrapText(true);
		this.protocolTooltip.setMaxWidth(420);
		protocolCombo.setTooltip(protocolTooltip);
		protocolCombo.setCellFactory(listView -> new ListCell<ConcurrencyProtocol>() {
			@Override
			protected void updateItem(ConcurrencyProtocol item, boolean empty) {
				super.updateItem(item, empty);
				if (empty || item == null) {
					setText(null);
					setTooltip(null);
				} else {
					setText(item.getDisplayName());
					Tooltip cellTip = I18n.tooltip(SimulationEventMatcher.buildLockProtocolTooltip(null, item));
					cellTip.setWrapText(true);
					cellTip.setMaxWidth(420);
					setTooltip(cellTip);
				}
			}
		});
		protocolCombo.setOnAction(e -> applyOverride());

		this.coresSpinner = new Spinner<>(1, 16, 1);
		coresSpinner.setPrefWidth(64);
		coresSpinner.setTooltip(I18n.tooltip(Language::getCpuCores));
		coresSpinner.valueProperty().addListener((obs, o, n) -> applyOverride());

		Label coresLbl = new Label();
		I18n.bind(coresLbl.textProperty(), () -> Language.getCpuCores() + ":");

		this.quantumSpinner = new Spinner<>(1, Math.max(20, RainbowConfig.getMaxQuantum()), 2);
		quantumSpinner.setPrefWidth(64);
		quantumSpinner.setTooltip(I18n.tooltip(Language::getQuantum));
		quantumSpinner.valueProperty().addListener((obs, o, n) -> applyOverride());

		Label quantumLbl = new Label();
		I18n.bind(quantumLbl.textProperty(), () -> Language.getQuantum() + ":");

		this.ctxSwitchSpinner = new Spinner<>(0, 20, 0);
		ctxSwitchSpinner.setPrefWidth(64);
		ctxSwitchSpinner.setTooltip(I18n.tooltip(Language::getContextSwitchCost));
		ctxSwitchSpinner.valueProperty().addListener((obs, o, n) -> applyOverride());

		Label ctxLbl = new Label();
		I18n.bind(ctxLbl.textProperty(), () -> Language.getContextSwitchCost() + ":");

		this.migrationSpinner = new Spinner<>(0, 20, 0);
		migrationSpinner.setPrefWidth(64);
		migrationSpinner.setTooltip(I18n.tooltip(
				"SMP cross-core migration penalty in ticks (applies when CPU Cores > 1)"));
		migrationSpinner.valueProperty().addListener((obs, o, n) -> applyOverride());

		Label migLbl = new Label();
		I18n.bind(migLbl.textProperty(), () -> Language.getMigrationCost() + ":");

		this.toolBar = new ToolBar(
				schedCombo, assignCombo, protocolCombo,
				coresLbl, coresSpinner,
				quantumLbl, quantumSpinner,
				ctxLbl, ctxSwitchSpinner,
				migLbl, migrationSpinner);
	}

	ToolBar getToolBar() {
		return toolBar;
	}

	void setVisible(boolean visible) {
		toolBar.setVisible(visible);
		toolBar.setManaged(visible);
	}

	void syncFromConfiguration(Configuration configuration) {
		boolean hasConf = configuration != null;
		syncing = true;
		try {
			schedCombo.setDisable(!hasConf);
			assignCombo.setDisable(!hasConf);
			protocolCombo.setDisable(!hasConf);
			coresSpinner.setDisable(!hasConf);
			boolean timeSharing = hasConf
					&& (SchedulingPolicyType.fromName(configuration.getSchedulingPolicy()).isTimeSharing()
							|| configuration.hasPythonPolicy());
			quantumSpinner.setDisable(!timeSharing);
			ctxSwitchSpinner.setDisable(!hasConf);
			migrationSpinner.setDisable(!hasConf || configuration.getCpuCores() <= 1);
			if (hasConf) {
				schedCombo.setValue(configuration.getSchedulingPolicy());
				assignCombo.setValue(configuration.getAssignmentPolicy());
				protocolCombo.setValue(configuration.getConcurrencyProtocol());
				coresSpinner.getValueFactory().setValue(configuration.getCpuCores());
				quantumSpinner.getValueFactory().setValue(Math.max(1, configuration.getTimeSlice()));
				ctxSwitchSpinner.getValueFactory().setValue(Math.max(0, configuration.getContextSwitchCost()));
				migrationSpinner.getValueFactory().setValue(Math.max(0, configuration.getMigrationCost()));
			}
		} finally {
			syncing = false;
		}
		updateTooltip(configuration, null);
	}

	void updateTooltip(Configuration configuration, String lastDecisionReason) {
		schedTooltip.setText(SimulationEventMatcher.buildSchedulingPolicyTooltip(
				configuration, schedCombo.getValue()));
		assignTooltip.setText(SimulationEventMatcher.buildAssignmentPolicyTooltip(
				configuration, assignCombo.getValue()));
		protocolTooltip.setText(SimulationEventMatcher.buildLockProtocolTooltip(
				configuration, protocolCombo.getValue()));
	}

	private void applyOverride() {
		Configuration current = configurationSupplier.get();
		if (syncing || current == null) {
			return;
		}
		String sched = schedCombo.getValue();
		String assign = assignCombo.getValue();
		ConcurrencyProtocol proto = protocolCombo.getValue();
		int cores = coresSpinner.getValue() != null ? coresSpinner.getValue() : 1;
		if (sched == null || assign == null || proto == null) {
			return;
		}
		if (proto == ConcurrencyProtocol.ICPP && !SchedulingPolicyType.fromName(sched).isIcppSupported()) {
			proto = ConcurrencyProtocol.NONE;
			syncing = true;
			try {
				protocolCombo.setValue(proto);
			} finally {
				syncing = false;
			}
		}
		Configuration updated = current.copyWith(sched, assign, proto, cores);
		if (quantumSpinner.getValue() != null) {
			updated.setTimeSlice(quantumSpinner.getValue().intValue());
		}
		if (ctxSwitchSpinner.getValue() != null) {
			updated.setContextSwitchCost(ctxSwitchSpinner.getValue().intValue());
		}
		if (migrationSpinner.getValue() != null) {
			updated.setMigrationCost(migrationSpinner.getValue().intValue());
		}
		onConfigurationUpdated.accept(updated);
	}
}
