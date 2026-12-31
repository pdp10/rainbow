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
 *
 * You should have received a copy of the GNU General Public License along
 * with this program; if not, write to the Free Software Foundation, Inc.,
 * 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301 USA.
 */
package org.rainbow.data;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Immutable discrete scheduler state snapshot holding the executing process(es), defensively copied
 * unmodifiable ready/blocked/terminated/resource collections, active priorities, and
 * protocol/deadlock flags for a contiguous tick interval.
 *
 * @author Bertolin Stefano
 * @author Dalle Pezze Piero
 */
public final class State {

	private final int duration;
	private final boolean deadlock;
	private final List<ResourceAttribution> attributedResources;
	private final SimulatedProcess running;
	private final List<SimulatedProcess> runningProcesses;
	private final Map<Integer, Integer> activePriorities;
	private final boolean priorityInversion;
	private final boolean ceilingPriority;
	private final boolean deadlineMissed;
	private final String decisionReason;
	private final List<SimulatedProcess> readyQueue;
	private final List<ResourceAttribution> blockedQueues;
	private final List<SimulatedProcess> terminatedProcesses;

	private State(Builder builder) {
		this.duration = builder.duration;
		this.deadlock = builder.deadlock;
		this.attributedResources = (builder.attributedResources != null && !builder.attributedResources.isEmpty())
				? Collections.unmodifiableList(new ArrayList<>(builder.attributedResources))
				: Collections.emptyList();
		this.running = builder.running;
		this.runningProcesses = (builder.runningProcesses != null && !builder.runningProcesses.isEmpty())
				? Collections.unmodifiableList(new ArrayList<>(builder.runningProcesses))
				: Collections.emptyList();
		this.activePriorities = (builder.activePriorities != null && !builder.activePriorities.isEmpty())
				? Collections.unmodifiableMap(new HashMap<>(builder.activePriorities))
				: Collections.emptyMap();
		this.priorityInversion = builder.priorityInversion;
		this.ceilingPriority = builder.ceilingPriority;
		this.deadlineMissed = builder.deadlineMissed;
		this.decisionReason = builder.decisionReason;
		this.readyQueue = (builder.readyQueue != null && !builder.readyQueue.isEmpty())
				? Collections.unmodifiableList(new ArrayList<>(builder.readyQueue))
				: Collections.emptyList();
		this.blockedQueues = (builder.blockedQueues != null && !builder.blockedQueues.isEmpty())
				? Collections.unmodifiableList(new ArrayList<>(builder.blockedQueues))
				: Collections.emptyList();
		this.terminatedProcesses = (builder.terminatedProcesses != null && !builder.terminatedProcesses.isEmpty())
				? Collections.unmodifiableList(new ArrayList<>(builder.terminatedProcesses))
				: Collections.emptyList();
	}

	/**
	 * Creates a new builder for a state interval clamped to a minimum duration of 1 tick.
	 *
	 * @param duration duration of this state in ticks
	 * @return mutable {@link Builder} instance
	 */
	public static Builder builder(int duration) {
		return new Builder(duration);
	}

	/**
	 * Creates an idle/empty immutable state interval clamped to a minimum duration of 1 tick.
	 *
	 * @param duration duration of this state in ticks
	 * @return immutable empty {@link State}
	 */
	public static State ofDuration(int duration) {
		return new Builder(duration).build();
	}

	/**
	 * Creates a pre-populated {@link Builder} initialized from this snapshot's fields and duration.
	 *
	 * @return builder initialized with this state's fields
	 */
	public Builder toBuilder() {
		return toBuilder(this.duration);
	}

	/**
	 * Creates a pre-populated {@link Builder} initialized from this snapshot's fields with a new duration.
	 *
	 * @param newDuration replacement duration in ticks (clamped to at least 1)
	 * @return builder initialized with this state's fields and {@code newDuration}
	 */
	public Builder toBuilder(int newDuration) {
		Builder b = new Builder(newDuration);
		b.deadlock = this.deadlock;
		b.attributedResources = this.attributedResources;
		b.running = this.running;
		b.runningProcesses = this.runningProcesses;
		b.activePriorities = this.activePriorities;
		b.priorityInversion = this.priorityInversion;
		b.ceilingPriority = this.ceilingPriority;
		b.deadlineMissed = this.deadlineMissed;
		b.decisionReason = this.decisionReason;
		b.readyQueue = this.readyQueue;
		b.blockedQueues = this.blockedQueues;
		b.terminatedProcesses = this.terminatedProcesses;
		return b;
	}

	/**
	 * Checks whether this snapshot and {@code other} represent the exact same discrete scheduler
	 * state independent of interval duration (used for run-length trace compression).
	 *
	 * @param other comparison snapshot
	 * @return {@code true} if all state fields except duration are equivalent
	 */
	public boolean isEquivalentTo(State other) {
		if (this == other) {
			return true;
		}
		if (other == null) {
			return false;
		}
		return this.deadlock == other.deadlock
				&& this.ceilingPriority == other.ceilingPriority
				&& this.priorityInversion == other.priorityInversion
				&& this.deadlineMissed == other.deadlineMissed
				&& Objects.equals(this.decisionReason, other.decisionReason)
				&& Objects.equals(this.getRunningProcesses(), other.getRunningProcesses())
				&& Objects.equals(this.readyQueue, other.readyQueue)
				&& Objects.equals(this.terminatedProcesses, other.terminatedProcesses)
				&& Objects.equals(this.activePriorities, other.activePriorities)
				&& attributionsEqual(this.attributedResources, other.attributedResources)
				&& attributionsEqual(this.blockedQueues, other.blockedQueues);
	}

	private static boolean attributionsEqual(
			List<ResourceAttribution> l1,
			List<ResourceAttribution> l2) {
		if (l1 == l2) {
			return true;
		}
		if (l1 == null || l2 == null || l1.size() != l2.size()) {
			return false;
		}
		for (int i = 0; i < l1.size(); i++) {
			ResourceAttribution a1 = l1.get(i);
			ResourceAttribution a2 = l2.get(i);
			if (!Objects.equals(a1.getResource(), a2.getResource())
					|| !Objects.equals(a1.getProcessList(), a2.getProcessList())
					|| !Objects.equals(a1.getAccessModes(), a2.getAccessModes())) {
				return false;
			}
		}
		return true;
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
	 * Indicates whether any active or blocked process has missed its effective deadline in this state.
	 *
	 * @return {@code true} if a deadline miss occurred on or before this state
	 */
	public boolean isDeadlineMissed() {
		return deadlineMissed;
	}

	/**
	 * Returns a concise human-readable explanation of why the scheduler chose this state.
	 *
	 * @return decision explanation string (never {@code null})
	 */
	public String getDecisionReason() {
		return decisionReason;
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
	 * Returns an unmodifiable snapshot of current resource attributions.
	 *
	 * @return unmodifiable list of attributed resource pairs (never {@code null})
	 */
	public List<ResourceAttribution> getAttributedResources() {
		return attributedResources;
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
	 * Returns an unmodifiable map of process identifier to live active priority during this state
	 * (reflecting ICPP or Priority Inheritance elevation when active).
	 *
	 * @return unmodifiable map of process ID to active priority (never {@code null})
	 */
	public Map<Integer, Integer> getActivePriorities() {
		return activePriorities;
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
	 * Returns an unmodifiable snapshot of terminated processes.
	 *
	 * @return unmodifiable list of completed processes (never {@code null})
	 */
	public List<SimulatedProcess> getTerminated() {
		return terminatedProcesses;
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
	 * Returns the duration of this state interval in ticks.
	 *
	 * @return positive tick duration
	 */
	public int getDuration() {
		return duration;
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

	/**
	 * Fluent builder constructing immutable {@link State} snapshots.
	 */
	public static final class Builder {

		private final int duration;
		private boolean deadlock;
		private List<ResourceAttribution> attributedResources = Collections.emptyList();
		private SimulatedProcess running;
		private List<SimulatedProcess> runningProcesses = Collections.emptyList();
		private Map<Integer, Integer> activePriorities = Collections.emptyMap();
		private boolean priorityInversion;
		private boolean ceilingPriority;
		private boolean deadlineMissed;
		private String decisionReason = "";
		private List<SimulatedProcess> readyQueue = Collections.emptyList();
		private List<ResourceAttribution> blockedQueues = Collections.emptyList();
		private List<SimulatedProcess> terminatedProcesses = Collections.emptyList();

		private Builder(int duration) {
			this.duration = Math.max(1, duration);
		}

		/**
		 * Sets whether this state represents a deadlock.
		 *
		 * @param deadlock {@code true} if deadlock occurred
		 * @return this builder
		 */
		public Builder deadlock(boolean deadlock) {
			this.deadlock = deadlock;
			return this;
		}

		/**
		 * Sets whether a ceiling priority violation occurred under ICPP.
		 *
		 * @param ceilingPriorityViolation {@code true} if a violation was detected
		 * @return this builder
		 */
		public Builder ceilingPriorityViolation(boolean ceilingPriorityViolation) {
			this.ceilingPriority = ceilingPriorityViolation;
			return this;
		}

		/**
		 * Sets whether priority inversion prevention triggered in this state.
		 *
		 * @param priorityInversion {@code true} if priority inversion occurred
		 * @return this builder
		 */
		public Builder priorityInversion(boolean priorityInversion) {
			this.priorityInversion = priorityInversion;
			return this;
		}

		/**
		 * Sets whether a deadline miss occurred in this state snapshot.
		 *
		 * @param deadlineMissed {@code true} if a deadline miss is active
		 * @return this builder
		 */
		public Builder deadlineMissed(boolean deadlineMissed) {
			this.deadlineMissed = deadlineMissed;
			return this;
		}

		/**
		 * Sets a concise human-readable explanation of the scheduler decision for this state.
		 *
		 * @param decisionReason decision explanation text
		 * @return this builder
		 */
		public Builder decisionReason(String decisionReason) {
			this.decisionReason = (decisionReason != null) ? decisionReason : "";
			return this;
		}

		/**
		 * Sets the single-core running process during this state interval.
		 *
		 * @param running running process, or {@code null} when CPU is idle
		 * @return this builder
		 */
		public Builder running(SimulatedProcess running) {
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
		public Builder runningProcesses(List<SimulatedProcess> runningProcesses) {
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
		public Builder ready(List<SimulatedProcess> readyQueue) {
			this.readyQueue = copyUnmodifiableList(readyQueue);
			return this;
		}

		/**
		 * Sets current resource attributions.
		 *
		 * @param attributedResources list of attributed resource pairs
		 * @return this builder
		 */
		public Builder attributedResources(List<ResourceAttribution> attributedResources) {
			this.attributedResources = copyUnmodifiableList(attributedResources);
			return this;
		}

		/**
		 * Sets blocked queues per resource.
		 *
		 * @param blockedQueues list of blocked process queues by resource
		 * @return this builder
		 */
		public Builder blocked(List<ResourceAttribution> blockedQueues) {
			this.blockedQueues = copyUnmodifiableList(blockedQueues);
			return this;
		}

		/**
		 * Sets terminated processes.
		 *
		 * @param terminatedProcesses list of completed processes
		 * @return this builder
		 */
		public Builder terminated(List<SimulatedProcess> terminatedProcesses) {
			this.terminatedProcesses = copyUnmodifiableList(terminatedProcesses);
			return this;
		}

		/**
		 * Sets live active priorities per process ID.
		 *
		 * @param activePriorities process ID to active priority mapping
		 * @return this builder
		 */
		public Builder activePriorities(Map<Integer, Integer> activePriorities) {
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
	}
}
