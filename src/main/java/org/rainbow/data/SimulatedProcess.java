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
 * File: SimulatedSimulatedProcess.java
 * Package: org.rainbow.data
 * Author: Dalle Pezze Piero
 * Date: 03/02/2006
 * Version: 1.2
 *
 * Modifies:
 * v.1.2 (31/01/2007): English translation. Java6 compatible.
 *                      More generalization of the class. Priority management.
 * v.1.1 (06/02/2006): Class codify.
 * v.1.0 (03/02/2006): Class documentation.
 */

package org.rainbow.data;

import java.util.*;
import java.io.Serializable;

/**
 * The generated hierarchy represents simulated processes from a static point of
 * view except the dynamic priority of a process that can be changed.
 *
 * @author Dalle Pezze Piero
 * @version 1.2
 */
public class SimulatedProcess implements Serializable {

	/**
	 * A serial number between 200 and 299.
	 */
	private static final long serialVersionUID = 200L;

	/**
	 * The unique process identification. It must initialized by calling methods
	 * in the Id class.
	 */
	private Integer id;

	/**
	 * It returns the process identification.
	 *
	 * @return the process identification.
	 */
	public Integer getId() {
		return id;
	}

	/**
	 * It decreases the counter id.
	 */
	public final void decrementId() {
		id--;
	}

	/**
	 * The accesses list to resources, sorted by request time increasing.
	 */
	private ArrayList<Access> accessesList = new ArrayList<Access>();

	/**
	 * It returns the list of accesses to resources, sorted by execution time
	 * increasing.
	 *
	 * @return returns a list of accesses to resources.
	 */
	public ArrayList<Access> getAccessesList() {
		return accessesList;
	}

	/**
	 * It adds a new access request to the accesses list. Every new insert has
	 * to mantain the accesses list sorted by execution time increasing. It
	 * returns true if it inserts the new request correctly, false otherwise.
	 *
	 * @param resource
	 *            The resource that the process want to access.
	 * @param requestTime
	 *            The request time of the resource.
	 * @param duration
	 *            The duration of the request time.
	 * @return true if it inserts the new request correctly, false otherwise.
	 */
	public boolean addNewAccessRequest(Resource resource, int requestTime,
			int duration) {
		return addNewAccessRequest(resource, requestTime, duration, AccessMode.EXCLUSIVE);
	}

	/**
	 * Adds a new access request with explicit lock acquisition mode while keeping the
	 * access list ordered by increasing request time.
	 *
	 * @param resource    target resource
	 * @param requestTime relative execution tick when the request is issued
	 * @param duration    hold duration in execution ticks
	 * @param mode        exclusive or shared acquisition mode
	 * @return {@code true} if the request is non-conflicting and was inserted
	 */
	public boolean addNewAccessRequest(Resource resource, int requestTime,
			int duration, AccessMode mode) {
		if (resource == null) {
			return false;
		}
		boolean added = false, error = false;
		Access readAccess = null;
		Access access = new Access(resource, requestTime, duration, mode);

		// It checks releases.
		for (int i = 0; i < accessesList.size() && !error; i++) {
			readAccess = accessesList.get(i);
			// two release at the same time
			if (requestTime + duration == readAccess.getRequestTime()
					+ readAccess.getDuration()) {
				error = true;
				continue;
			}
			// this new resource will be released at the same time of an
			// inserted request.
			if (requestTime + duration == readAccess.getRequestTime()) {
				error = true;
				continue;
			}
			// a resource will be released at the same time of this new request.
			if (requestTime == readAccess.getRequestTime()
					+ readAccess.getDuration()) {
				error = true;
				continue;
			}
		}
		// It checks requests.
		for (int i = 0; i < accessesList.size() && !added && !error; i++) {
			/* it mantains the sorted list. */
			readAccess = accessesList.get(i);

			// same resource, common intervals
			if (readAccess.getResource().equals(resource)) {

				// --------------
				// ------------
				if (requestTime <= readAccess.getRequestTime()
						&& requestTime + duration >= readAccess
								.getRequestTime()) {
					error = true;
					continue;
				}

				// ----------------
				// -----------
				if (readAccess.getRequestTime() <= requestTime
						&& readAccess.getRequestTime()
								+ readAccess.getDuration() >= requestTime) {
					error = true;
					continue;
				}

				// -----
				// -----------
				if (readAccess.getRequestTime() <= requestTime
						&& readAccess.getRequestTime()
								+ readAccess.getDuration() >= requestTime
								+ duration) {
					error = true;
					continue;
				}

				// --------------
				// -------
				if (requestTime <= readAccess.getRequestTime()
						&& requestTime + duration >= readAccess
								.getRequestTime() + readAccess.getDuration()) {
					error = true;
					continue;
				}

			}

			if (readAccess.getRequestTime() > requestTime) {
				accessesList.add(i, access);
				added = true;
			} else {
				if (readAccess.getRequestTime() == requestTime) {
					error = true;
				}
			}
		}
		if (error) {
			return false;
		}
		if (added) {
			return true;
		}
		/* insert at the end. */
		return accessesList.add(access);
	}

	/**
	 * It removes an old access request to the accesses list. It returns true if
	 * it removes the old request correctly, false otherwise.
	 *
	 * @param resource
	 *            The resource that the process want to access.
	 * @return true if it removes the old request, false otherwise.
	 */
	public boolean removeRequest(Resource resource) {
		if (resource == null) {
			return false;
		}
		boolean removed = false;
		for (int i = 0; i < accessesList.size(); i++) {
			System.out.println("resource " + resource + " - accessesList "
					+ accessesList.get(i).getResource());
			if (resource.equals(accessesList.get(i).getResource())) {
				accessesList.remove(i);
				removed = true;
				i--;
			}
		}
		return removed;
	}

	/**
	 * The process activation time.
	 */
	private int activationTime;

	/**
	 * It returns the process activation time.
	 *
	 * @return the process activation time.
	 */
	public int getActivationTime() {
		return activationTime;
	}

	/**
	 * The process name.
	 */
	private String name = "";

	/**
	 * It returns the process name.
	 *
	 * @return the process name.
	 */
	public String getName() {
		return name;
	}

	/**
	 * The process execution time.
	 */
	private int executionTime;

	/**
	 * It returns the process execution time.
	 *
	 * @return the process execution time.
	 */
	public int getExecutionTime() {
		return executionTime;
	}

	/**
	 * The process initial priority. If no changing occurs, all processes will
	 * have priority equals to 1. This priority is assigned when the process is
	 * created and never can change in the future;
	 */
	private int initialPriority;

	/**
	 * It returns the process initial priority.
	 *
	 * @return The process initial priority.
	 */
	public int getInitialPriority() {
		return initialPriority;
	}

	/** Optional Linux scheduling class metadata (defaults to {@link SchedulingClass#AUTO}). */
	private SchedulingClass schedulingClass = SchedulingClass.AUTO;

	/** Optional relative deadline in ticks for EDF/DEADLINE policies ({@code 0} when unspecified). */
	private int relativeDeadline = 0;

	/** Optional activation period in ticks for periodic real-time workloads ({@code 0} when sporadic). */
	private int period = 0;

	/** Optional CPU runtime budget per period ({@code 0} when equal to {@code executionTime}). */
	private int runtimeBudget = 0;

	/**
	 * Creates a process allocating a sequential identifier from {@link Id#nextId()}.
	 *
	 * @param name            the process name
	 * @param activationTime  the process activation time
	 * @param executionTime   the process execution time
	 * @param initialPriority the process initial priority
	 * @see Id#nextId()
	 */
	public SimulatedProcess(String name, int activationTime, int executionTime,
			int initialPriority) {
		this(Id.nextId(), name, activationTime, executionTime, initialPriority);
	}

	/**
	 * Creates a process with an explicit caller-scoped identifier, avoiding global
	 * mutable counter contention across concurrent configurations.
	 *
	 * @param id              explicit unique process identifier within the configuration
	 * @param name            the process name
	 * @param activationTime  the process activation time
	 * @param executionTime   the process execution time
	 * @param initialPriority the process initial priority
	 */
	public SimulatedProcess(int id, String name, int activationTime, int executionTime,
			int initialPriority) {
		this.id = Integer.valueOf(id);
		this.name = name;
		this.activationTime = activationTime;
		this.executionTime = executionTime;
		this.initialPriority = initialPriority;
	}

	/**
	 * It returns true if both processes have the same id, false otherwise.
	 *
	 * @param process
	 *            The second process.
	 * @return true if they are the same id, false otherwise.
	 */
	public boolean equals(Object process) {
		if (process instanceof SimulatedProcess) {
			SimulatedProcess proc = (SimulatedProcess) process;
			return Objects.equals(this.id, proc.getId());
		}
		return false;
	}

	@Override
	public int hashCode() {
		return Objects.hashCode(this.id);
	}

	/**
	 * It converces the process to a string.
	 *
	 * @return the process name.
	 */
	public String toString() {
		return name;
	}

	/**
	 * It sets the activation time of the process.
	 *
	 * @param activationTime
	 *            the activation time of the process.
	 */
	public void setActivationTime(int activationTime) {
		this.activationTime = activationTime;
	}

	/**
	 * It sets the execution time of the process.
	 *
	 * @param executionTime
	 *            the execution time of the process.
	 */
	public void setExecutionTime(int executionTime) {
		this.executionTime = executionTime;
	}

	/**
	 * It sets the initial priority of the process.
	 *
	 * @param initialPriority
	 *            the initial priority of the process.
	 */
	public void setInitialPriority(int initialPriority) {
		this.initialPriority = initialPriority;
	}

	/**
	 * It sets the name of the process.
	 *
	 * @param name
	 *            the name of the process.
	 */
	public void setName(String name) {
		this.name = name;
	}

	/**
	 * Returns the Linux scheduling class hint for this process.
	 *
	 * @return scheduling class (never {@code null})
	 */
	public SchedulingClass getSchedulingClass() {
		return schedulingClass != null ? schedulingClass : SchedulingClass.AUTO;
	}

	/**
	 * Sets the Linux scheduling class hint for this process.
	 *
	 * @param schedulingClass scheduling class (defaults to {@link SchedulingClass#AUTO} if {@code null})
	 */
	public void setSchedulingClass(SchedulingClass schedulingClass) {
		this.schedulingClass = (schedulingClass != null) ? schedulingClass : SchedulingClass.AUTO;
	}

	/**
	 * Returns the configured relative deadline in ticks ({@code 0} if unspecified).
	 *
	 * @return relative deadline in ticks
	 */
	public int getRelativeDeadline() {
		return Math.max(0, relativeDeadline);
	}

	/**
	 * Sets the relative deadline in ticks ({@code 0} clears explicit deadline).
	 *
	 * @param relativeDeadline relative deadline in ticks
	 */
	public void setRelativeDeadline(int relativeDeadline) {
		this.relativeDeadline = Math.max(0, relativeDeadline);
	}

	/**
	 * Indicates whether an explicit positive relative deadline was configured.
	 *
	 * @return {@code true} if {@link #getRelativeDeadline()} &gt; 0
	 */
	public boolean hasExplicitDeadline() {
		return relativeDeadline > 0;
	}

	/**
	 * Returns the effective absolute deadline tick, using {@code activationTime + relativeDeadline}
	 * when explicitly specified or deriving a priority-ordered heuristic deadline otherwise.
	 *
	 * @return effective absolute deadline tick
	 */
	public int getEffectiveAbsoluteDeadline() {
		if (relativeDeadline > 0) {
			return activationTime + relativeDeadline;
		}
		return activationTime + executionTime + Math.max(0, 50 - initialPriority);
	}

	/**
	 * Returns the optional period in ticks ({@code 0} for one-shot/aperiodic tasks).
	 *
	 * @return period in ticks
	 */
	public int getPeriod() {
		return Math.max(0, period);
	}

	/**
	 * Sets the optional period in ticks.
	 *
	 * @param period period in ticks
	 */
	public void setPeriod(int period) {
		this.period = Math.max(0, period);
	}

	/**
	 * Returns the reserved CPU runtime budget in ticks ({@code 0} when matching {@link #getExecutionTime()}).
	 *
	 * @return runtime budget in ticks
	 */
	public int getRuntimeBudget() {
		return Math.max(0, runtimeBudget);
	}

	/**
	 * Sets the reserved CPU runtime budget in ticks.
	 *
	 * @param runtimeBudget runtime budget in ticks
	 */
	public void setRuntimeBudget(int runtimeBudget) {
		this.runtimeBudget = Math.max(0, runtimeBudget);
	}

	/** Optional allowed SMP core indices (empty means allowed on any CPU core). */
	private ArrayList<Integer> cpuAffinity = new ArrayList<Integer>();

	/**
	 * Returns an unmodifiable view of allowed SMP CPU core indices (empty when unrestricted).
	 *
	 * @return allowed 0-based core indices
	 */
	public List<Integer> getCpuAffinity() {
		return (cpuAffinity != null) ? Collections.unmodifiableList(cpuAffinity) : Collections.emptyList();
	}

	/**
	 * Restricts execution on SMP systems to the supplied 0-based CPU core indices.
	 * Passing {@code null} or an empty list clears pinning so any core is allowed.
	 *
	 * @param affinity allowed 0-based core indices
	 */
	public void setCpuAffinity(List<Integer> affinity) {
		this.cpuAffinity = new ArrayList<Integer>();
		if (affinity != null) {
			for (Integer core : affinity) {
				if (core != null && core >= 0 && !this.cpuAffinity.contains(core)) {
					this.cpuAffinity.add(core);
				}
			}
			Collections.sort(this.cpuAffinity);
		}
	}

	/**
	 * Checks whether this process is permitted to run on CPU core {@code coreIndex}.
	 * Always returns {@code true} if no affinity mask is configured or if none of the
	 * configured cores exist within {@code cpuCores} (safe single-core fallback).
	 *
	 * @param coreIndex 0-based candidate core index
	 * @param cpuCores  total active CPU cores in the current configuration
	 * @return {@code true} if eligible to run on {@code coreIndex}
	 */
	public boolean isCoreAllowed(int coreIndex, int cpuCores) {
		if (cpuAffinity == null || cpuAffinity.isEmpty()) {
			return true;
		}
		boolean anyReachable = false;
		for (int c : cpuAffinity) {
			if (c >= 0 && c < cpuCores) {
				anyReachable = true;
				if (c == coreIndex) {
					return true;
				}
			}
		}
		return !anyReachable;
	}
}
