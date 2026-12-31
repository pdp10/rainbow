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
 * File: SchedulingPolicy.java
 * Package: org.rainbow.scheduler
 * Author: Marin Pier Giorgio, Dalle Pezze Piero
 * Date: 03/02/2006
 * Version: 1.1
 *
 * Modifies:
 *  - v.1.1 (31/01/2007): English translation. Java6 compatible. (Piero Dalle Pezze)
 *  - v.1.0 (03/02/2006): Codify and documentation.
 */
package org.rainbow.scheduler;

import java.util.*;
import java.util.function.Predicate;

import org.rainbow.data.*;

/**
 * This is a generic scheduling policy.
 *
 * @author Marin Pier Giorgio
 * @author Piero Dalle Pezze
 * @version 1.1
 */
public interface SchedulingPolicy extends AutoCloseable {

	/** Base offset used by deadline- and period-driven policies to compute static SRP preemption levels. */
	public static final int SRP_DEADLINE_LEVEL_BASE = 100_000;

	/**
	 * It executes the process in execution for a time passed as parameter.
	 *
	 * @param time
	 *            the time to execute.
	 * @return It return the state of the scheduler.
	 */
	public State execute(int time);

	/**
	 * It returns the ready queue.
	 *
	 * @return the ready queue.
	 */
	public ArrayList<SimulatedProcess> getReadyQueue();

	/**
	 * It sets the refered process dispatcher interface of the scheduler.
	 *
	 * @param dispatcher
	 *            the referenced dispatcher.
	 */
	public void setProcessDispatcherInterface(
			ProcessDispatcherInterface dispatcher);

	/**
	 * It adds a new PCB in the queue.
	 *
	 * @param pcb
	 *            the object to add.
	 */
	public void insert(PCB pcb);

	/**
	 * It extract a PCB from the queue.
	 *
	 * @return the pcb extracted.
	 */
	public PCB extract();

	/**
	 * It returns the number of elements in the structure.
	 *
	 * @return the size of the structure.
	 */
	public int size();

	/**
	 * Extracts the highest-priority ready {@link PCB} satisfying {@code predicate} without
	 * losing non-matching entries, or returns {@code null} if no ready process matches.
	 * Policies backed by direct collections may override this method for {@code O(P)} selection
	 * instead of draining and reinserting the full ready queue.
	 *
	 * @param predicate eligibility filter (must not be {@code null})
	 * @return first eligible ready PCB, or {@code null} if none matches
	 */
	public default PCB extractMatching(Predicate<PCB> predicate) {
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
	public default PCB peekReady() {
		return null;
	}

	/**
	 * Notifies the ready queue that {@code pcb}'s active priority changed from {@code oldPriority}
	 * (for instance under ICPP or Priority Inheritance), allowing bucketed queues to reposition it.
	 *
	 * @param pcb         ready process whose priority changed
	 * @param oldPriority prior active priority value
	 */
	public default void refreshPriority(PCB pcb, int oldPriority) {
	}

	/**
	 * Inserts a process that just woke up from blocking on a resource wait.
	 * Policies such as Windows NT Priority override this to apply wakeup priority boosts
	 * before delegating to {@link #insert(PCB)}.
	 *
	 * @param pcb woken process control block
	 */
	public default void onWakeup(PCB pcb) {
		insert(pcb);
	}

	/**
	 * Hook invoked once per execution tick by the SMP multi-core scheduler for each running process,
	 * allowing policies to advance virtual runtimes, CPU usage decay, or budget overrun monitors.
	 *
	 * @param running     process executing on a CPU core during the tick
	 * @param currentTime simulation tick after advancing
	 */
	public default void onCoreTick(PCB running, int currentTime) {
	}

	/**
	 * Returns the effective time slice quantum for {@code pcb} on SMP cores (defaults to {@code defaultSlice}).
	 *
	 * @param pcb          executing process control block
	 * @param defaultSlice configured simulation time slice
	 * @return positive quantum in ticks for {@code pcb}
	 */
	public default int sliceFor(PCB pcb, int defaultSlice) {
		return Math.max(1, defaultSlice);
	}

	/**
	 * Compares two PCBs for relative dispatch urgency on SMP victim-core selection.
	 *
	 * @param candidate candidate PCB
	 * @param running   currently executing PCB
	 * @return {@code true} if {@code candidate} has strictly higher scheduling urgency than {@code running}
	 */
	public default boolean isHigherUrgency(PCB candidate, PCB running) {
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
	public default int preemptionLevel(SimulatedProcess proc) {
		return (proc != null) ? proc.getInitialPriority() : Integer.MIN_VALUE;
	}

	/**
	 * Optional status note appended to the state's decision reason when special policy modes
	 * are active (for example Balance Set boost, ARINC 653 active partition, or Mixed-Criticality HI mode).
	 *
	 * @return concise status note, or empty string when none applies
	 */
	public default String getStatusNote() {
		return "";
	}

	/**
	 * Releases any external resources held by this policy (for example a persistent Python
	 * worker process used by {@link PythonScriptScheduling}) once simulation execution finishes.
	 */
	@Override
	public default void close() {
	}

}
