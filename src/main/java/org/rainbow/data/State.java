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
 * File: State.java
 * Package: org.rainbow.data
 * Author: Stefano Bertolin, Piero Dalle Pezze
 * Date: 28/01/2006
 */
package org.rainbow.data;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Discrete scheduler state snapshot holding the executing process(es), defensively copied
 * unmodifiable ready/blocked/terminated/resource collections, active priorities, and
 * protocol/deadlock flags for a contiguous tick interval.
 *
 * @author Bertolin Stefano
 * @author Dalle Pezze Piero
 */
public class State {

	private final int duration;
	private boolean deadlock;
	private List<ResourceAttribution> attributedResources = Collections.emptyList();
	private SimulatedProcess running = null;
	private List<SimulatedProcess> runningProcesses = Collections.emptyList();
	private Map<Integer, Integer> activePriorities = Collections.emptyMap();
	private boolean priorityInversion = false;
	private boolean ceilingPriority = false;
	private boolean deadlineMissed = false;
	private String decisionReason = "";
	private List<SimulatedProcess> readyQueue = Collections.emptyList();
	private List<ResourceAttribution> blockedQueues = Collections.emptyList();
	private List<SimulatedProcess> terminatedProcesses = Collections.emptyList();

	/**
	 * Creates a scheduler state interval clamped to a minimum duration of 1 tick.
	 *
	 * @param duration duration of this state in ticks
	 */
	public State(int duration) {
		this.duration = Math.max(1, duration);
	}

	/**
	 * Returns whether this state represents a deadlock.
	 *
	 * @return {@code true} if deadlock occurred
	 */
	public boolean isDeadlock() {
		return deadlock;
	}

	/**
	 * Indicates whether a ceiling priority violation occurred under ICPP.
	 *
	 * @return {@code true} if a ceiling priority violation was detected
	 */
	public boolean isCeilingPriorityViolation() {
		return ceilingPriority;
	}

	/**
	 * Sets whether a ceiling priority violation occurred in this state.
	 *
	 * @param ceilingPriorityViolation {@code true} if a violation was detected
	 */
	public void setCeilingPriorityViolation(boolean ceilingPriorityViolation) {
		this.ceilingPriority = ceilingPriorityViolation;
	}

	/**
	 * Indicates whether any active or blocked process has missed its effective deadline in this state.
	 *
	 * @return {@code true} if a deadline miss occurred on or before this state
	 */
	public boolean isDeadlineMissed() {
		return deadlineMissed;
	}

	/**
	 * Marks whether a deadline miss occurred in this state snapshot.
	 *
	 * @param deadlineMissed {@code true} if a deadline miss is active
	 */
	public void setDeadlineMissed(boolean deadlineMissed) {
		this.deadlineMissed = deadlineMissed;
	}

	/**
	 * Returns a concise human-readable explanation of why the scheduler chose this state.
	 *
	 * @return decision explanation string (never {@code null})
	 */
	public String getDecisionReason() {
		return decisionReason != null ? decisionReason : "";
	}

	/**
	 * Sets a concise human-readable explanation of the scheduler decision for this state.
	 *
	 * @param decisionReason decision explanation text
	 */
	public void setDecisionReason(String decisionReason) {
		this.decisionReason = (decisionReason != null) ? decisionReason : "";
	}

	/**
	 * Indicates whether priority inversion prevention triggered in this state.
	 *
	 * @return {@code true} if priority inversion occurred
	 */
	public boolean isPriorityInversion() {
		return priorityInversion;
	}

	/**
	 * Sets whether priority inversion occurred in this state.
	 *
	 * @param priorityInversion {@code true} if priority inversion occurred
	 */
	public void setPriorityInversion(boolean priorityInversion) {
		this.priorityInversion = priorityInversion;
	}

	/**
	 * Sets whether this state represents a deadlock.
	 *
	 * @param deadlock {@code true} if deadlock occurred
	 */
	public void setDeadlock(boolean deadlock) {
		this.deadlock = deadlock;
	}

	/**
	 * Returns an unmodifiable snapshot of current resource attributions.
	 *
	 * @return unmodifiable list of attributed resource pairs (never {@code null})
	 */
	public List<ResourceAttribution> getAttributedResources() {
		return attributedResources;
	}

	/**
	 * Stores a defensive unmodifiable copy of current resource attributions.
	 *
	 * @param attributedResources list of attributed resource pairs
	 */
	public void setAttributedResources(List<ResourceAttribution> attributedResources) {
		this.attributedResources = (attributedResources != null && !attributedResources.isEmpty())
				? Collections.unmodifiableList(new ArrayList<ResourceAttribution>(attributedResources))
				: Collections.emptyList();
	}

	/**
	 * Returns the process running during this state interval.
	 *
	 * @return running process, or {@code null} when CPU is idle
	 */
	public SimulatedProcess getRunning() {
		return running;
	}

	/**
	 * Sets the process running during this state interval.
	 *
	 * @param running running process, or {@code null} when idle
	 */
	public void setRunning(SimulatedProcess running) {
		this.running = running;
		this.runningProcesses = (running != null)
				? Collections.singletonList(running)
				: Collections.emptyList();
	}

	/**
	 * Returns an unmodifiable list of processes executing concurrently across CPU cores during
	 * this state interval. Slot index corresponds to CPU core id ({@code null} slots indicate
	 * idle cores in multi-core SMP mode).
	 *
	 * @return unmodifiable list of executing processes (never {@code null})
	 */
	public List<SimulatedProcess> getRunningProcesses() {
		if (!runningProcesses.isEmpty()) {
			return runningProcesses;
		}
		return (running != null) ? Collections.singletonList(running) : Collections.emptyList();
	}

	/**
	 * Sets per-core executing processes for SMP intervals while maintaining {@link #getRunning()}.
	 *
	 * @param runningProcesses per-core executing process list (may contain {@code null} idle cores)
	 */
	public void setRunningProcesses(List<SimulatedProcess> runningProcesses) {
		if (runningProcesses == null || runningProcesses.isEmpty()) {
			this.runningProcesses = Collections.emptyList();
			this.running = null;
			return;
		}
		this.runningProcesses = Collections.unmodifiableList(new ArrayList<SimulatedProcess>(runningProcesses));
		SimulatedProcess firstActive = null;
		for (SimulatedProcess p : this.runningProcesses) {
			if (p != null) {
				firstActive = p;
				break;
			}
		}
		this.running = firstActive;
	}

	/**
	 * Returns an unmodifiable map of process identifier to live active priority during this state
	 * (reflecting ICPP or Priority Inheritance elevation when active).
	 *
	 * @return unmodifiable map of process ID to active priority (never {@code null})
	 */
	public Map<Integer, Integer> getActivePriorities() {
		return activePriorities;
	}

	/**
	 * Stores a defensive unmodifiable copy of live active priorities per process ID.
	 *
	 * @param activePriorities process ID to active priority mapping
	 */
	public void setActivePriorities(Map<Integer, Integer> activePriorities) {
		if (activePriorities == null || activePriorities.isEmpty()) {
			this.activePriorities = Collections.emptyMap();
		} else {
			this.activePriorities = Collections.unmodifiableMap(new HashMap<Integer, Integer>(activePriorities));
		}
	}

	/**
	 * Returns an unmodifiable snapshot of the ready queue.
	 *
	 * @return unmodifiable list of ready processes (never {@code null})
	 */
	public List<SimulatedProcess> getReady() {
		return readyQueue;
	}

	/**
	 * Stores a defensive unmodifiable copy of the ready queue snapshot.
	 *
	 * @param readyQueue list of ready processes
	 */
	public void setReady(List<SimulatedProcess> readyQueue) {
		this.readyQueue = (readyQueue != null && !readyQueue.isEmpty())
				? Collections.unmodifiableList(new ArrayList<SimulatedProcess>(readyQueue))
				: Collections.emptyList();
	}

	/**
	 * Returns an unmodifiable snapshot of terminated processes.
	 *
	 * @return unmodifiable list of completed processes (never {@code null})
	 */
	public List<SimulatedProcess> getTerminated() {
		return terminatedProcesses;
	}

	/**
	 * Stores a defensive unmodifiable copy of terminated processes.
	 *
	 * @param terminatedProcesses list of completed processes
	 */
	public void setTerminated(List<SimulatedProcess> terminatedProcesses) {
		this.terminatedProcesses = (terminatedProcesses != null && !terminatedProcesses.isEmpty())
				? Collections.unmodifiableList(new ArrayList<SimulatedProcess>(terminatedProcesses))
				: Collections.emptyList();
	}

	/**
	 * Returns an unmodifiable snapshot of blocked queues per resource.
	 *
	 * @return unmodifiable list of blocked process queues by resource (never {@code null})
	 */
	public List<ResourceAttribution> getBlockedQueues() {
		return blockedQueues;
	}

	/**
	 * Stores a defensive unmodifiable copy of blocked queues per resource.
	 *
	 * @param blockedQueues list of blocked process queues by resource
	 */
	public void setBlocked(List<ResourceAttribution> blockedQueues) {
		this.blockedQueues = (blockedQueues != null && !blockedQueues.isEmpty())
				? Collections.unmodifiableList(new ArrayList<ResourceAttribution>(blockedQueues))
				: Collections.emptyList();
	}

	/**
	 * Returns the duration of this state interval in ticks.
	 *
	 * @return positive tick duration
	 */
	public int getDuration() {
		return duration;
	}
}
