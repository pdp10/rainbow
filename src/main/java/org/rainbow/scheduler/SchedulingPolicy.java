/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */
package org.rainbow.scheduler;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import org.rainbow.data.PCB;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;

/**
 * Common contract implemented by all CPU scheduling policies.
 */
public interface SchedulingPolicy extends AutoCloseable {

	/** Base offset used by deadline- and period-driven policies to compute static SRP preemption levels. */
	int SRP_DEADLINE_LEVEL_BASE = 100_000;

	/**
	 * Executes the currently running process for at most {@code time} ticks.
	 *
	 * @param time maximum number of ticks to execute
	 * @return the resulting scheduler state
	 */
	State execute(int time);

	/**
	 * Returns a snapshot of the processes currently waiting in the ready queue.
	 *
	 * @return ordered list of ready processes
	 */
	ArrayList<SimulatedProcess> getReadyQueue();

	/**
	 * Registers the dispatcher callback interface used by this policy.
	 *
	 * @param dispatcher process dispatcher interface
	 */
	void setProcessDispatcherInterface(ProcessDispatcherInterface dispatcher);

	/**
	 * Inserts a ready process control block into the ready queue.
	 *
	 * @param pcb process control block to insert
	 */
	void insert(PCB pcb);

	/**
	 * Removes and returns the next process control block to dispatch.
	 *
	 * @return next ready PCB, or {@code null} if the queue is empty
	 */
	PCB extract();

	/**
	 * Returns the number of processes waiting in the ready queue.
	 *
	 * @return ready queue size
	 */
	int size();

	/**
	 * Extracts the highest-priority ready {@link PCB} satisfying {@code predicate} without
	 * losing non-matching entries, or returns {@code null} if no ready process matches.
	 * Policies backed by direct collections may override this method for {@code O(P)} selection
	 * instead of draining and reinserting the full ready queue.
	 *
	 * @param predicate eligibility filter (must not be {@code null})
	 * @return first eligible ready PCB, or {@code null} if none matches
	 */
	default PCB extractMatching(Predicate<PCB> predicate) {
		int count = size();
		if (count <= 0) {
			return null;
		}
		List<PCB> drained = new ArrayList<>(count);
		PCB picked = null;
		for (int i = 0; i < count; i++) {
			PCB item = extract();
			if (item == null) {
				break;
			}
			if (picked == null && predicate.test(item)) {
				picked = item;
			} else {
				drained.add(item);
			}
		}
		for (PCB rem : drained) {
			insert(rem);
		}
		return picked;
	}

	/**
	 * Peeks the next ready {@link PCB} that {@link #extract()} would dispatch without removing it,
	 * or returns {@code null} if empty or unsupported.
	 *
	 * @return highest-priority ready PCB, or {@code null}
	 */
	default PCB peekReady() {
		return null;
	}

	/**
	 * Notifies the ready queue that {@code pcb}'s active priority changed from {@code oldPriority}
	 * (for instance under ICPP or Priority Inheritance), allowing bucketed queues to reposition it.
	 *
	 * @param pcb         ready process whose priority changed
	 * @param oldPriority prior active priority value
	 */
	default void refreshPriority(PCB pcb, int oldPriority) {
	}

	/**
	 * Inserts a process that just woke up from blocking on a resource wait.
	 * Policies such as Windows NT Priority override this to apply wakeup priority boosts
	 * before delegating to {@link #insert(PCB)}.
	 *
	 * @param pcb woken process control block
	 */
	default void onWakeup(PCB pcb) {
		insert(pcb);
	}

	/**
	 * Hook invoked once per execution tick by the SMP multi-core scheduler for each running process,
	 * allowing policies to advance virtual runtimes, CPU usage decay, or budget overrun monitors.
	 *
	 * @param running     process executing on a CPU core during the tick
	 * @param currentTime simulation tick after advancing
	 */
	default void onCoreTick(PCB running, int currentTime) {
	}

	/**
	 * Returns the effective time slice quantum for {@code pcb} on SMP cores (defaults to {@code defaultSlice}).
	 *
	 * @param pcb          executing process control block
	 * @param defaultSlice configured simulation time slice
	 * @return positive quantum in ticks for {@code pcb}
	 */
	default int sliceFor(PCB pcb, int defaultSlice) {
		return Math.max(1, defaultSlice);
	}

	/**
	 * Compares two PCBs for relative dispatch urgency on SMP victim-core selection.
	 *
	 * @param candidate candidate PCB
	 * @param running   currently executing PCB
	 * @return {@code true} if {@code candidate} has strictly higher scheduling urgency than {@code running}
	 */
	default boolean isHigherUrgency(PCB candidate, PCB running) {
		if (this instanceof Preemptive pre) {
			return pre.shouldPreempt(candidate, running);
		}
		return candidate.getActivePriority() > running.getActivePriority();
	}

	/**
	 * Computes the static Stack Resource Policy (SRP) preemption level for {@code proc}
	 * matching this scheduling policy family (larger value = higher preemption level).
	 * <p>
	 * Defaults to {@link SimulatedProcess#getInitialPriority()}; deadline-driven (EDF/DMS/LLF)
	 * and period-driven (RMS) policies override this method to return inverse relative deadline
	 * or inverse period.
	 *
	 * @param proc simulated process
	 * @return static SRP preemption level, or {@link Integer#MIN_VALUE} if {@code proc} is {@code null}
	 */
	default int preemptionLevel(SimulatedProcess proc) {
		return (proc != null) ? proc.getInitialPriority() : Integer.MIN_VALUE;
	}

	/**
	 * Optional status note appended to the state's decision reason when special policy modes
	 * are active (for example Balance Set boost, ARINC 653 active partition, or Mixed-Criticality HI mode).
	 *
	 * @return concise status note, or empty string when none applies
	 */
	default String getStatusNote() {
		return "";
	}

	/**
	 * Releases any external resources held by this policy (for example a persistent Python
	 * worker process used by {@link PythonScriptScheduling}) once simulation execution finishes.
	 */
	@Override
	default void close() {
	}
}
