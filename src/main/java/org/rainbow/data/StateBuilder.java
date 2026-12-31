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
package org.rainbow.data;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Fluent builder constructing immutable {@link State} snapshots.
 */
public final class StateBuilder {

	final int duration;
	boolean deadlock;
	List<ResourceAttribution> attributedResources = Collections.emptyList();
	SimulatedProcess running;
	List<SimulatedProcess> runningProcesses = Collections.emptyList();
	Map<Integer, Integer> activePriorities = Collections.emptyMap();
	boolean priorityInversion;
	boolean ceilingPriority;
	boolean deadlineMissed;
	String decisionReason = "";
	List<SimulatedProcess> readyQueue = Collections.emptyList();
	List<ResourceAttribution> blockedQueues = Collections.emptyList();
	List<SimulatedProcess> terminatedProcesses = Collections.emptyList();

	StateBuilder(int duration) {
		this.duration = Math.max(1, duration);
	}

	/**
	 * Sets whether this state represents a deadlock.
	 *
	 * @param deadlock {@code true} if deadlock occurred
	 * @return this builder
	 */
	public StateBuilder deadlock(boolean deadlock) {
		this.deadlock = deadlock;
		return this;
	}

	/**
	 * Sets whether a ceiling priority violation occurred under ICPP.
	 *
	 * @param ceilingPriorityViolation {@code true} if a violation was detected
	 * @return this builder
	 */
	public StateBuilder ceilingPriorityViolation(boolean ceilingPriorityViolation) {
		this.ceilingPriority = ceilingPriorityViolation;
		return this;
	}

	/**
	 * Sets whether priority inversion prevention triggered in this state.
	 *
	 * @param priorityInversion {@code true} if priority inversion occurred
	 * @return this builder
	 */
	public StateBuilder priorityInversion(boolean priorityInversion) {
		this.priorityInversion = priorityInversion;
		return this;
	}

	/**
	 * Sets whether a deadline miss occurred in this state snapshot.
	 *
	 * @param deadlineMissed {@code true} if a deadline miss is active
	 * @return this builder
	 */
	public StateBuilder deadlineMissed(boolean deadlineMissed) {
		this.deadlineMissed = deadlineMissed;
		return this;
	}

	/**
	 * Sets a concise human-readable explanation of the scheduler decision for this state.
	 *
	 * @param decisionReason decision explanation text
	 * @return this builder
	 */
	public StateBuilder decisionReason(String decisionReason) {
		this.decisionReason = (decisionReason != null) ? decisionReason : "";
		return this;
	}

	/**
	 * Sets the single-core running process during this state interval.
	 *
	 * @param running running process, or {@code null} when CPU is idle
	 * @return this builder
	 */
	public StateBuilder running(SimulatedProcess running) {
		this.running = running;
		this.runningProcesses = (running != null)
				? Collections.singletonList(running)
				: Collections.emptyList();
		return this;
	}

	/**
	 * Sets per-core executing processes for SMP intervals while maintaining {@link State#getRunning()}.
	 *
	 * @param runningProcesses per-core executing process list (may contain {@code null} idle cores)
	 * @return this builder
	 */
	public StateBuilder runningProcesses(List<SimulatedProcess> runningProcesses) {
		if (runningProcesses == null || runningProcesses.isEmpty()) {
			this.runningProcesses = Collections.emptyList();
			this.running = null;
			return this;
		}
		this.runningProcesses = copyUnmodifiableList(runningProcesses);
		SimulatedProcess firstActive = null;
		for (SimulatedProcess p : this.runningProcesses) {
			if (p != null) {
				firstActive = p;
				break;
			}
		}
		this.running = firstActive;
		return this;
	}

	/**
	 * Sets the ready queue snapshot.
	 *
	 * @param readyQueue list of ready processes
	 * @return this builder
	 */
	public StateBuilder ready(List<SimulatedProcess> readyQueue) {
		this.readyQueue = copyUnmodifiableList(readyQueue);
		return this;
	}

	/**
	 * Sets current resource attributions.
	 *
	 * @param attributedResources list of attributed resource pairs
	 * @return this builder
	 */
	public StateBuilder attributedResources(List<ResourceAttribution> attributedResources) {
		this.attributedResources = copyUnmodifiableList(attributedResources);
		return this;
	}

	/**
	 * Sets blocked queues per resource.
	 *
	 * @param blockedQueues list of blocked process queues by resource
	 * @return this builder
	 */
	public StateBuilder blocked(List<ResourceAttribution> blockedQueues) {
		this.blockedQueues = copyUnmodifiableList(blockedQueues);
		return this;
	}

	/**
	 * Sets terminated processes.
	 *
	 * @param terminatedProcesses list of completed processes
	 * @return this builder
	 */
	public StateBuilder terminated(List<SimulatedProcess> terminatedProcesses) {
		this.terminatedProcesses = copyUnmodifiableList(terminatedProcesses);
		return this;
	}

	/**
	 * Sets live active priorities per process ID.
	 *
	 * @param activePriorities process ID to active priority mapping
	 * @return this builder
	 */
	public StateBuilder activePriorities(Map<Integer, Integer> activePriorities) {
		this.activePriorities = copyUnmodifiableMap(activePriorities);
		return this;
	}

	/**
	 * Builds the immutable {@link State} snapshot.
	 *
	 * @return immutable {@link State} instance
	 */
	public State build() {
		return new State(this);
	}

	private static <T> List<T> copyUnmodifiableList(List<T> source) {
		return (source != null && !source.isEmpty())
				? Collections.unmodifiableList(new ArrayList<>(source))
				: Collections.emptyList();
	}

	private static Map<Integer, Integer> copyUnmodifiableMap(Map<Integer, Integer> source) {
		return (source != null && !source.isEmpty())
				? Collections.unmodifiableMap(new HashMap<>(source))
				: Collections.emptyMap();
	}
}
