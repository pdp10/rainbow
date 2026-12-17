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
 * Immutable-duration discrete scheduler state snapshot holding the executing process,
 * ready queue, resource attributions, blocked queues, terminated list, and ICPP/deadlock flags.
 *
 * @author Bertolin Stefano
 * @author Dalle Pezze Piero
 */
public class State {

	private final int duration;
	private boolean deadlock;
	private ArrayList<ResourceAttribution> attributedResources;
	private SimulatedProcess running = null;
	private List<SimulatedProcess> runningProcesses = Collections.emptyList();
	private Map<Integer, Integer> activePriorities = Collections.emptyMap();
	private boolean priorityInversion = false;
	private boolean ceilingPriority = false;
	private boolean deadlineMissed = false;
	private String decisionReason = "";
	private ArrayList<SimulatedProcess> readyQueue;
	private ArrayList<ResourceAttribution> blockedQueues;
	private ArrayList<SimulatedProcess> terminatedProcesses;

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
	 * Returns the current resource attributions.
	 *
	 * @return list of attributed resource pairs
	 */
	public ArrayList<ResourceAttribution> getAttributedResources() {
		return attributedResources;
	}

	/**
	 * Sets the current resource attributions.
	 *
	 * @param attributedResources list of attributed resource pairs
	 */
	public void setAttributedResources(ArrayList<ResourceAttribution> attributedResources) {
		this.attributedResources = attributedResources;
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
	 * Returns all processes executing concurrently across CPU cores during this state interval.
	 * Slot index corresponds to CPU core id ({@code null} slots omitted in uniprocessor mode or
	 * represented cleanly per core when multi-core SMP is enabled).
	 *
	 * @return list of executing processes (never {@code null})
	 */
	public List<SimulatedProcess> getRunningProcesses() {
		if (runningProcesses != null && !runningProcesses.isEmpty()) {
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
	 * @return map of process ID to active priority
	 */
	public Map<Integer, Integer> getActivePriorities() {
		return activePriorities != null ? activePriorities : Collections.emptyMap();
	}

	/**
	 * Stores live active priorities per process ID for this state interval.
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
	 * Returns the ready queue snapshot.
	 *
	 * @return list of ready processes
	 */
	public ArrayList<SimulatedProcess> getReady() {
		return readyQueue;
	}

	/**
	 * Sets the ready queue snapshot.
	 *
	 * @param readyQueue list of ready processes
	 */
	public void setReady(ArrayList<SimulatedProcess> readyQueue) {
		this.readyQueue = readyQueue;
	}

	/**
	 * Returns the list of terminated processes.
	 *
	 * @return list of completed processes
	 */
	public ArrayList<SimulatedProcess> getTerminated() {
		return terminatedProcesses;
	}

	/**
	 * Sets the list of terminated processes.
	 *
	 * @param terminatedProcesses list of completed processes
	 */
	public void setTerminated(ArrayList<SimulatedProcess> terminatedProcesses) {
		this.terminatedProcesses = terminatedProcesses;
	}

	/**
	 * Returns blocked queues per resource.
	 *
	 * @return list of blocked process queues by resource
	 */
	public ArrayList<ResourceAttribution> getBlockedQueues() {
		return blockedQueues;
	}

	/**
	 * Sets blocked queues per resource.
	 *
	 * @param blockedQueues list of blocked process queues by resource
	 */
	public void setBlocked(ArrayList<ResourceAttribution> blockedQueues) {
		this.blockedQueues = blockedQueues;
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
