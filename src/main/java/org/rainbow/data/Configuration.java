/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006. E-mail: piero.dallepezze@gmail.com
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
 *
 * You should have received a copy of the GNU General Public License along
 * with this program; if not, write to the Free Software Foundation, Inc.,
 * 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301 USA.
 *
 *
 * File: Configuration.java
 * Package: org.rainbow.data
 * Author: Bertolin Stefano, Dalle Pezze Piero
 * Date: 31/01/2006
 * Version: 1.2
 * 
 * Modifies:
 * v.1.2 (31/01/2007): English translation. Java6 compatible. (Piero Dalle Pezze)
 * v.1.1 (01/02/2006): Class codify.
 * v.1.0 (31/01/2006): Documentation.
 */

package org.rainbow.data;

import java.io.*;
import java.util.*;

/**
 * This class represents an user's configuration.
 * 
 * @author Bertolin Stefano
 * @author Dalle Pezze Piero
 * @version 1.2
 */
public class Configuration implements Serializable {

	/**
	 * To serialize
	 */
	private static final long serialVersionUID = -100L;

	/**
	 * The assignment policy of the resources.
	 */
	private String assignmentPolicy;

	/**
	 * The scheduling policy.
	 */
	private String schedulingPolicy;

	/**
	 * The timeslice for scheduling algorithms with time-sharing.
	 */
	private int timeSlice = -1;

	/**
	 * A flag indicating whether the Immediate Ceiling Priority Protocol is enabled.
	 */
	private boolean icpp = false;

	/** Resource synchronization protocol (None, ICPP, or Linux Priority Inheritance). */
	private ConcurrencyProtocol concurrencyProtocol = ConcurrencyProtocol.NONE;

	/** Optional scenario title metadata. */
	private String title = "";

	/** Optional scenario category metadata. */
	private String category = "";

	/** Optional scenario description explaining the workload and expected behavior. */
	private String description = "";

	/** Number of symmetric CPU execution cores (defaults to {@code 1}). */
	private int cpuCores = 1;

	/** Optional periodic release horizon in ticks ({@code 0} = single shot activations). */
	private int periodicHorizon = 0;

	/** Context-switch penalty in ticks incurred when switching between distinct processes ({@code 0} disables). */
	private int contextSwitchCost = 0;

	/** Cross-core migration penalty in ticks incurred when a process moves to another SMP core ({@code 0} disables). */
	private int migrationCost = 0;

	/**
	 * Optional user-supplied Python scheduling policy source code (explicitly chosen via UI or CLI;
	 * transient and never parsed automatically from untrusted YAML files).
	 */
	private transient String pythonPolicySource = "";

	/** Optional display label or filename for the active custom Python scheduling policy. */
	private transient String pythonPolicyLabel = "";

	/**
	 * A list of processes.
	 */
	private ArrayList<SimulatedProcess> processes = new ArrayList<SimulatedProcess>();

	/**
	 * A list of resources.
	 */
	private ArrayList<Resource> resources = new ArrayList<Resource>();

	/**
	 * It creates a configuration.
	 */
	public Configuration() {
	}

	/**
	 * It creates a configuration.
	 * 
	 * @param assignmentPolicy
	 *            The name of the assignment policy of the resources.
	 * @param schedulingPolicy
	 *            The name of the scheduling policy.
	 * @param processes
	 *            The list of processes.
	 * @param resources
	 *            The list of resources.
	 */
	public Configuration(String assignmentPolicy, String schedulingPolicy,
			ArrayList<SimulatedProcess> processes, ArrayList<Resource> resources) {
		this.assignmentPolicy = assignmentPolicy;
		this.schedulingPolicy = schedulingPolicy;
		this.processes = (processes != null) ? processes : new ArrayList<SimulatedProcess>();
		this.resources = (resources != null) ? resources : new ArrayList<Resource>();
	}

	/**
	 * It creates a configuration.
	 * 
	 * @param assignmentPolicy
	 *            The name of the assignment policy of the resources.
	 * @param schedulingPolicy
	 *            The name of the scheduling policy.
	 * @param processes
	 *            The list of processes.
	 * @param resources
	 *            The list of resources.
	 * @param timeSlice
	 *            The time slice for time-sharing scheduling policy.
	 */
	public Configuration(String assignmentPolicy, String schedulingPolicy,
			ArrayList<SimulatedProcess> processes,
			ArrayList<Resource> resources, int timeSlice) {
		this(assignmentPolicy, schedulingPolicy, processes, resources);
		this.timeSlice = timeSlice;
	}

	/**
	 * It returns the assignment policy of the resources.
	 * 
	 * @return the assignment policy.
	 */
	public String getAssignmentPolicy() {
		return assignmentPolicy;
	}

	/**
	 * It returns true if the Immediate Ceiling Priority Protocol is enabled.
	 * 
	 * @return true if ICPP is enabled.
	 */
	public boolean isICPP() {
		return concurrencyProtocol == ConcurrencyProtocol.ICPP || icpp;
	}

	/**
	 * Enables or disables the Immediate Ceiling Priority Protocol.
	 *
	 * @param icpp {@code true} to enable ICPP, {@code false} to disable it
	 */
	public void setICPP(boolean icpp) {
		this.icpp = icpp;
		if (icpp) {
			this.concurrencyProtocol = ConcurrencyProtocol.ICPP;
		} else if (this.concurrencyProtocol == ConcurrencyProtocol.ICPP) {
			this.concurrencyProtocol = ConcurrencyProtocol.NONE;
		}
	}

	/**
	 * Returns the resource synchronization protocol configured for this simulation.
	 *
	 * @return concurrency protocol (never {@code null})
	 */
	public ConcurrencyProtocol getConcurrencyProtocol() {
		if (concurrencyProtocol != null) {
			return concurrencyProtocol;
		}
		return icpp ? ConcurrencyProtocol.ICPP : ConcurrencyProtocol.NONE;
	}

	/**
	 * Sets the resource synchronization protocol ({@link ConcurrencyProtocol#NONE},
	 * {@link ConcurrencyProtocol#ICPP}, or {@link ConcurrencyProtocol#PRIORITY_INHERITANCE}).
	 *
	 * @param protocol lock synchronization protocol
	 */
	public void setConcurrencyProtocol(ConcurrencyProtocol protocol) {
		this.concurrencyProtocol = (protocol != null) ? protocol : ConcurrencyProtocol.NONE;
		this.icpp = (this.concurrencyProtocol == ConcurrencyProtocol.ICPP);
	}

	/**
	 * Returns the optional scenario title metadata.
	 *
	 * @return scenario title (empty if unset)
	 */
	public String getTitle() {
		return title != null ? title : "";
	}

	/**
	 * Sets the optional scenario title metadata.
	 *
	 * @param title scenario title
	 */
	public void setTitle(String title) {
		this.title = (title != null) ? title.trim() : "";
	}

	/**
	 * Returns the optional scenario category metadata.
	 *
	 * @return scenario category (empty if unset)
	 */
	public String getCategory() {
		return category != null ? category : "";
	}

	/**
	 * Sets the optional scenario category metadata.
	 *
	 * @param category scenario category
	 */
	public void setCategory(String category) {
		this.category = (category != null) ? category.trim() : "";
	}

	/**
	 * Returns the optional scenario description metadata.
	 *
	 * @return scenario description (empty if unset)
	 */
	public String getDescription() {
		return description != null ? description : "";
	}

	/**
	 * Sets the optional scenario description metadata.
	 *
	 * @param description scenario description
	 */
	public void setDescription(String description) {
		this.description = (description != null) ? description.trim() : "";
	}

	/**
	 * Returns the configured symmetric CPU core count ({@code 1}..{@code 16}).
	 *
	 * @return number of CPU cores
	 */
	public int getCpuCores() {
		return Math.max(1, cpuCores);
	}

	/**
	 * Sets the configured symmetric CPU core count (clamped to {@code [1, 16]}).
	 *
	 * @param cpuCores desired CPU core count
	 */
	public void setCpuCores(int cpuCores) {
		this.cpuCores = Math.max(1, Math.min(16, cpuCores));
	}

	/**
	 * Returns the periodic job release horizon in ticks ({@code 0} disables periodic expansion).
	 *
	 * @return periodic release horizon in ticks
	 */
	public int getPeriodicHorizon() {
		return Math.max(0, periodicHorizon);
	}

	/**
	 * Sets the periodic job release horizon in ticks ({@code 0} disables periodic expansion).
	 *
	 * @param periodicHorizon horizon in ticks
	 */
	public void setPeriodicHorizon(int periodicHorizon) {
		this.periodicHorizon = Math.max(0, periodicHorizon);
	}

	/**
	 * Returns the configured context-switch overhead in ticks ({@code 0} disables).
	 *
	 * @return non-negative context-switch cost in ticks
	 */
	public int getContextSwitchCost() {
		return Math.max(0, contextSwitchCost);
	}

	/**
	 * Sets the context-switch overhead in ticks incurred when switching processes.
	 *
	 * @param contextSwitchCost non-negative overhead in ticks
	 */
	public void setContextSwitchCost(int contextSwitchCost) {
		this.contextSwitchCost = Math.max(0, contextSwitchCost);
	}

	/**
	 * Returns the SMP cross-core migration penalty in ticks ({@code 0} disables).
	 *
	 * @return non-negative migration cost in ticks
	 */
	public int getMigrationCost() {
		return Math.max(0, migrationCost);
	}

	/**
	 * Sets the SMP cross-core migration penalty in ticks incurred when moving between cores.
	 *
	 * @param migrationCost non-negative migration overhead in ticks
	 */
	public void setMigrationCost(int migrationCost) {
		this.migrationCost = Math.max(0, migrationCost);
	}

	/**
	 * Creates a copy of this configuration with overridden scheduling policy, assignment policy,
	 * lock protocol, and CPU core count for safe policy switching and side-by-side comparison.
	 *
	 * @param newSchedulingPolicy scheduling policy display name
	 * @param newAssignmentPolicy assignment policy display name
	 * @param newProtocol         lock protocol
	 * @param newCpuCores         CPU core count
	 * @return shallowly cloned configuration preserving processes and resources
	 */
	public Configuration copyWith(String newSchedulingPolicy, String newAssignmentPolicy,
			ConcurrencyProtocol newProtocol, int newCpuCores) {
		Configuration copy = new Configuration(
				newAssignmentPolicy,
				newSchedulingPolicy,
				new ArrayList<SimulatedProcess>(processes),
				new ArrayList<Resource>(resources),
				timeSlice);
		copy.setConcurrencyProtocol(newProtocol);
		copy.setCpuCores(newCpuCores);
		copy.setPeriodicHorizon(periodicHorizon);
		copy.setContextSwitchCost(contextSwitchCost);
		copy.setMigrationCost(migrationCost);
		copy.setTitle(title);
		copy.setCategory(category);
		copy.setDescription(description);
		copy.setPythonPolicy(pythonPolicyLabel, pythonPolicySource);
		return copy;
	}

	/**
	 * Returns the explicitly attached Python scheduling policy source code, or an empty string if unset.
	 *
	 * @return Python policy source text (never {@code null})
	 */
	public String getPythonPolicySource() {
		return pythonPolicySource != null ? pythonPolicySource : "";
	}

	/**
	 * Returns the label or filename of the explicitly attached Python scheduling policy.
	 *
	 * @return Python policy label (never {@code null})
	 */
	public String getPythonPolicyLabel() {
		return pythonPolicyLabel != null ? pythonPolicyLabel : "";
	}

	/**
	 * Indicates whether an explicit custom Python scheduling policy script is attached.
	 *
	 * @return {@code true} if non-blank Python policy source is configured
	 */
	public boolean hasPythonPolicy() {
		return pythonPolicySource != null && !pythonPolicySource.isBlank();
	}

	/**
	 * Attaches (or clears when blank/{@code null}) an explicit user-chosen Python scheduling policy.
	 *
	 * @param label  friendly label or script filename
	 * @param source Python policy source code
	 */
	public void setPythonPolicy(String label, String source) {
		this.pythonPolicyLabel = (label != null) ? label.trim() : "";
		this.pythonPolicySource = (source != null) ? source : "";
	}

	/**
	 * It sets the assignment policy of the resources.
	 * 
	 * @param assignmentPolicy
	 *            The name of the assignment policy.
	 */
	public void setAssignmentPolicy(String assignmentPolicy) {
		this.assignmentPolicy = assignmentPolicy;
	}

	/**
	 * It returns the scheduling policy.
	 * 
	 * @return The scheduling policy.
	 */
	public String getSchedulingPolicy() {
		return schedulingPolicy;
	}

	/**
	 * It sets the scheduling policy.
	 * 
	 * @param schedulingPolicy
	 *            The scheduling policy.
	 */
	public void setSchedulingPolicy(String schedulingPolicy) {
		this.schedulingPolicy = schedulingPolicy;
	}

	/**
	 * It returns the timeslice value. (-1) if the scheduling policy is no a
	 * time-sharing policy.
	 * 
	 * @return Timeslice.
	 */
	public int getTimeSlice() {
		return timeSlice;
	}

	/**
	 * Sets the time slice value (only for time-sharing scheduling policies).
	 * 
	 * @param timeSlice the time slice value.
	 */
	public void setTimeSlice(int timeSlice) {
		this.timeSlice = timeSlice;
	}

	/**
	 * It returns a list of processes.
	 * 
	 * @return A list of processes.
	 */
	public ArrayList<SimulatedProcess> getProcesses() {
		return processes;
	}

	/**
	 * It sets a list of processes.
	 * 
	 * @param processes
	 *            A vector of processes.
	 */
	public void setProcesses(ArrayList<SimulatedProcess> processes) {
		this.processes = (processes != null) ? processes : new ArrayList<SimulatedProcess>();
	}

	/**
	 * It returns a list of resources.
	 * 
	 * @return A list of resources.
	 */
	public ArrayList<Resource> getResources() {
		return resources;
	}

	/**
	 * It sets a list of resources.
	 * 
	 * @param resources
	 *            A vector of resources.
	 */
	public void setResources(ArrayList<Resource> resources) {
		this.resources = (resources != null) ? resources : new ArrayList<Resource>();
	}

}
