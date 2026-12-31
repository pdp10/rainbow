/*
 * Rainbow - A simulator for process scheduling algorithms
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */
package org.rainbow.fx.views;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import org.rainbow.data.NoPreemptiveResource;
import org.rainbow.data.PreemptiveResource;
import org.rainbow.data.Resource;
import org.rainbow.data.ResourceAttribution;
import org.rainbow.data.SchedulingClass;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.fx.util.I18n;
import org.rainbow.language.Language;
import org.rainbow.data.State;

/**
 * Manages the four simulation table views (Processes, Ready Queue, Resources, Terminated)
 * so each can be docked, moved, minimized, or maximized independently.
 */
public class SimulationTables {

	/**
	 * Immutable table row model displaying a process and its runtime status.
	 */
	public static final class ProcessRow {
		final String name;
		final String activationTime;
		final String executionTime;
		final String progress;
		final String priority;
		final String schedClass;
		final String state;

		ProcessRow(String name, String activationTime, String executionTime,
				String progress, String priority, String schedClass, String state) {
			this.name = name;
			this.activationTime = activationTime;
			this.executionTime = executionTime;
			this.progress = progress;
			this.priority = priority;
			this.schedClass = schedClass;
			this.state = state;
		}
	}

	/**
	 * Immutable table row model displaying a resource and its allocations/blocked waiters.
	 */
	public static final class ResourceRow {
		final String name;
		final String preemptive;
		final String multiplicity;
		final String ceiling;
		final String attributed;
		final String blocked;

		ResourceRow(String name, String preemptive, String multiplicity, String ceiling,
				String attributed, String blocked) {
			this.name = name;
			this.preemptive = preemptive;
			this.multiplicity = multiplicity;
			this.ceiling = ceiling;
			this.attributed = attributed;
			this.blocked = blocked;
		}
	}

	private final TableView<ProcessRow> processesTable = new TableView<>();
	private final TableView<ProcessRow> readyTable = new TableView<>();
	private final TableView<ResourceRow> resourcesTable = new TableView<>();
	private final TableView<ProcessRow> terminatedTable = new TableView<>();

	private List<SimulatedProcess> configuredProcesses = new ArrayList<>();
	private List<Resource> configuredResources = new ArrayList<>();
	private Map<Integer, Integer> executedTicksByProcessId = new HashMap<>();
	private State lastState = null;
	private Consumer<String> onProcessSelected;
	private boolean syncingSelection = false;

	/**
	 * Initializes all four independent {@link TableView} components and their columns.
	 */
	public SimulationTables() {
		setupProcessTable(processesTable, true);
		setupProcessTable(readyTable, false);
		setupProcessTable(terminatedTable, false);
		setupResourcesTable();
		wireProcessSelection(processesTable);
		wireProcessSelection(readyTable);
		wireProcessSelection(terminatedTable);
	}

	private void wireProcessSelection(TableView<ProcessRow> table) {
		table.setOnMouseClicked(ev -> {
			if (syncingSelection || onProcessSelected == null) {
				return;
			}
			ProcessRow sel = table.getSelectionModel().getSelectedItem();
			if (sel != null) {
				onProcessSelected.accept(sel.name);
			}
		});
	}

	/**
	 * Registers a callback invoked when the user clicks a process row in any process table.
	 *
	 * @param listener process selection handler
	 */
	public void setOnProcessSelected(Consumer<String> listener) {
		this.onProcessSelected = listener;
	}

	/**
	 * Synchronizes row selection in the Processes table to match {@code processName}.
	 *
	 * @param processName highlighted process name, or {@code null} to clear selection
	 */
	public void setHighlightedProcess(String processName) {
		syncingSelection = true;
		try {
			if (processName == null || processName.isBlank()) {
				processesTable.getSelectionModel().clearSelection();
				return;
			}
			for (int i = 0; i < processesTable.getItems().size(); i++) {
				if (processName.equals(processesTable.getItems().get(i).name)) {
					processesTable.getSelectionModel().select(i);
					return;
				}
			}
			processesTable.getSelectionModel().clearSelection();
		} finally {
			syncingSelection = false;
		}
	}

	/**
	 * Returns the Processes overview table.
	 *
	 * @return processes {@link TableView}
	 */
	public TableView<ProcessRow> getProcessesTable() {
		return processesTable;
	}

	/**
	 * Returns the Ready Queue table.
	 *
	 * @return ready-queue {@link TableView}
	 */
	public TableView<ProcessRow> getReadyTable() {
		return readyTable;
	}

	/**
	 * Returns the Resources attribution and blocked-queue table.
	 *
	 * @return resources {@link TableView}
	 */
	public TableView<ResourceRow> getResourcesTable() {
		return resourcesTable;
	}

	/**
	 * Returns the Terminated processes table.
	 *
	 * @return terminated-processes {@link TableView}
	 */
	public TableView<ProcessRow> getTerminatedTable() {
		return terminatedTable;
	}

	/**
	 * Populates initial rows from the loaded simulation configuration.
	 *
	 * @param processes configured simulation processes
	 * @param resources configured system resources
	 */
	public void initialize(List<SimulatedProcess> processes, List<Resource> resources) {
		this.configuredProcesses = (processes == null)
				? new ArrayList<SimulatedProcess>()
				: new ArrayList<SimulatedProcess>(processes);
		this.configuredResources = (resources == null)
				? new ArrayList<Resource>()
				: new ArrayList<Resource>(resources);
		this.executedTicksByProcessId.clear();
		this.lastState = null;
		updateState(null);
	}

	/**
	 * Updates live per-process executed CPU ticks from a single-core timeline and refreshes tables.
	 *
	 * @param executed tick-ordered executed process list
	 */
	public void updateExecutedProgress(List<SimulatedProcess> executed) {
		executedTicksByProcessId.clear();
		if (executed != null) {
			for (SimulatedProcess p : executed) {
				if (p != null) {
					executedTicksByProcessId.merge(p.getId(), 1, Integer::sum);
				}
			}
		}
		updateState(lastState);
	}

	/**
	 * Updates live per-process executed CPU ticks from an SMP multi-core timeline and refreshes tables.
	 *
	 * @param perTickRunning tick-ordered active processes per core
	 */
	public void updateMultiCoreProgress(List<List<SimulatedProcess>> perTickRunning) {
		executedTicksByProcessId.clear();
		if (perTickRunning != null) {
			for (List<SimulatedProcess> slot : perTickRunning) {
				if (slot != null) {
					for (SimulatedProcess p : slot) {
						if (p != null) {
							executedTicksByProcessId.merge(p.getId(), 1, Integer::sum);
						}
					}
				}
			}
		}
		updateState(lastState);
	}

	/**
	 * Refreshes all four tables to reflect the supplied simulation state.
	 *
	 * @param state current simulation state snapshot, or {@code null} for initial state
	 */
	public void updateState(State state) {
		this.lastState = state;
		if (state == null) {
			executedTicksByProcessId.clear();
		}
		Map<Integer, String> stateMap = new HashMap<>();
		List<ProcessRow> readyRows = new ArrayList<>();
		List<ProcessRow> termRows = new ArrayList<>();
		Map<String, String> attrMap = new HashMap<>();
		Map<String, String> blockedMap = new HashMap<>();

		if (state != null) {
			for (SimulatedProcess running : state.getRunningProcesses()) {
				if (running != null) {
					stateMap.put(running.getId(), Language.getExecutingState());
				}
			}
			if (state.getReady() != null) {
				for (SimulatedProcess p : state.getReady()) {
					if (p.getActivationTime() != -1) {
						stateMap.put(p.getId(), Language.getReadyState());
						readyRows.add(toProcessRow(p, Language.getReadyState(), state));
					}
				}
			}
			if (state.getBlockedQueues() != null) {
				for (ResourceAttribution ra : state.getBlockedQueues()) {
					if (ra == null || ra.getResource() == null || ra.getProcessList() == null) {
						continue;
					}
					String names = ra.getProcessList().stream()
							.map(SimulatedProcess::getName)
							.collect(Collectors.joining(", "));
					blockedMap.put(ra.getResource().getName(), names);
					for (SimulatedProcess p : ra.getProcessList()) {
						stateMap.put(p.getId(), Language.getBlockedState());
					}
				}
			}
			if (state.getAttributedResources() != null) {
				for (ResourceAttribution ra : state.getAttributedResources()) {
					if (ra == null || ra.getResource() == null || ra.getProcessList() == null) {
						continue;
					}
					String names = ra.getProcessList().stream()
							.map(SimulatedProcess::getName)
							.collect(Collectors.joining(", "));
					attrMap.put(ra.getResource().getName(), names);
				}
			}
			if (state.getTerminated() != null) {
				for (SimulatedProcess p : state.getTerminated()) {
					stateMap.put(p.getId(), Language.getTerminatedState());
					termRows.add(toProcessRow(p, Language.getTerminatedState(), state));
				}
			}
		}

		List<ProcessRow> allProcRows = new ArrayList<>(configuredProcesses.size());
		for (SimulatedProcess p : configuredProcesses) {
			String st = stateMap.getOrDefault(p.getId(), Language.getToActivateState());
			allProcRows.add(toProcessRow(p, st, state));
		}
		processesTable.setItems(FXCollections.observableArrayList(allProcRows));
		readyTable.setItems(FXCollections.observableArrayList(readyRows));
		terminatedTable.setItems(FXCollections.observableArrayList(termRows));

		List<ResourceRow> resRows = new ArrayList<>(configuredResources.size());
		for (Resource r : configuredResources) {
			boolean pre = r instanceof PreemptiveResource;
			String ceil = pre ? "--" : String.valueOf(((NoPreemptiveResource) r).getCeilingPriority());
			resRows.add(new ResourceRow(
					r.getName(),
					pre ? Language.getYes() : Language.getNo(),
					String.valueOf(r.getMultiplicity()),
					ceil,
					attrMap.getOrDefault(r.getName(), ""),
					blockedMap.getOrDefault(r.getName(), "")));
		}
		resourcesTable.setItems(FXCollections.observableArrayList(resRows));
	}

	private ProcessRow toProcessRow(SimulatedProcess p, String stateLabel, State simState) {
		String cls = (p.getSchedulingClass() != SchedulingClass.AUTO)
				? p.getSchedulingClass().getDisplayName()
				: "--";
		int basePrio = p.getInitialPriority();
		Integer active = (simState != null) ? simState.getActivePriorities().get(p.getId()) : null;
		String prioText = (active != null && active.intValue() != basePrio)
				? basePrio + " \u2192 " + active + " \u2191"
				: String.valueOf(basePrio);
		int done = executedTicksByProcessId.getOrDefault(p.getId(), 0);
		int total = Math.max(0, p.getExecutionTime());
		int rem = Math.max(0, total - done);
		String progText = done + " / " + total + " (" + rem + " rem)";
		return new ProcessRow(
				p.getName(),
				String.valueOf(p.getActivationTime()),
				String.valueOf(total),
				progText,
				prioText,
				cls,
				stateLabel);
	}

	@SuppressWarnings("unchecked")
	private static void setupProcessTable(TableView<ProcessRow> table, boolean includeState) {
		TableColumn<ProcessRow, String> cName = new TableColumn<ProcessRow, String>();
		I18n.bind(cName.textProperty(), Language::getName);
		cName.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().name));

		TableColumn<ProcessRow, String> cAct = new TableColumn<ProcessRow, String>();
		I18n.bind(cAct.textProperty(), Language::getActivationTime);
		cAct.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().activationTime));

		TableColumn<ProcessRow, String> cExec = new TableColumn<ProcessRow, String>();
		I18n.bind(cExec.textProperty(), Language::getExecutionTime);
		cExec.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().executionTime));

		TableColumn<ProcessRow, String> cProg = new TableColumn<ProcessRow, String>("Progress");
		cProg.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().progress));

		TableColumn<ProcessRow, String> cPrio = new TableColumn<ProcessRow, String>();
		I18n.bind(cPrio.textProperty(), Language::getBasePriority);
		cPrio.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().priority));

		TableColumn<ProcessRow, String> cClass = new TableColumn<ProcessRow, String>();
		I18n.bind(cClass.textProperty(), Language::getSchedulingClass);
		cClass.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().schedClass));

		table.getColumns().addAll(cName, cAct, cExec, cProg, cPrio, cClass);

		if (includeState) {
			TableColumn<ProcessRow, String> cState = new TableColumn<ProcessRow, String>();
			I18n.bind(cState.textProperty(), Language::getState);
			cState.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().state));
			cState.setCellFactory(col -> new TableCell<ProcessRow, String>() {
				@Override
				protected void updateItem(String item, boolean empty) {
					super.updateItem(item, empty);
					if (empty || item == null) {
						setText(null);
						setStyle("");
						return;
					}
					setText(item);
					if (item.equals(Language.getExecutingState())) {
						setStyle("-fx-text-fill: #16a34a; -fx-font-weight: bold;");
					} else if (item.equals(Language.getBlockedState())) {
						setStyle("-fx-text-fill: #dc2626; -fx-font-weight: bold;");
					} else if (item.equals(Language.getReadyState())) {
						setStyle("-fx-text-fill: #2563eb; -fx-font-weight: bold;");
					} else {
						setStyle("-fx-text-fill: #64748b;");
					}
				}
			});
			table.getColumns().add(cState);
		}
		table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
	}

	@SuppressWarnings("unchecked")
	private void setupResourcesTable() {
		TableColumn<ResourceRow, String> cName = new TableColumn<ResourceRow, String>();
		I18n.bind(cName.textProperty(), Language::getName);
		cName.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().name));

		TableColumn<ResourceRow, String> cPre = new TableColumn<ResourceRow, String>();
		I18n.bind(cPre.textProperty(), Language::getPreemptive);
		cPre.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().preemptive));

		TableColumn<ResourceRow, String> cMult = new TableColumn<ResourceRow, String>();
		I18n.bind(cMult.textProperty(), Language::getMultiplicity);
		cMult.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().multiplicity));

		TableColumn<ResourceRow, String> cCeil = new TableColumn<ResourceRow, String>();
		I18n.bind(cCeil.textProperty(), Language::getCeilingPriority);
		cCeil.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().ceiling));

		TableColumn<ResourceRow, String> cAttr = new TableColumn<ResourceRow, String>();
		I18n.bind(cAttr.textProperty(), Language::getAssignment);
		cAttr.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().attributed));

		TableColumn<ResourceRow, String> cBlock = new TableColumn<ResourceRow, String>();
		I18n.bind(cBlock.textProperty(), Language::getBlockedProcesses);
		cBlock.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().blocked));

		resourcesTable.getColumns().addAll(cName, cPre, cMult, cCeil, cAttr, cBlock);
		resourcesTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
	}
}
