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

import java.util.HashMap;
import org.rainbow.data.PCB;
import org.rainbow.data.State;

/**
 * Callback interface specifying how a {@link SchedulingPolicy} interacts with a {@link Scheduler}.
 */
interface ProcessDispatcherInterface {

	/**
	 * Advances the scheduler clock by at most {@code time} ticks (clamped to valid bounds)
	 * and decreases the remaining time until the next event.
	 *
	 * @param time number of ticks to advance
	 * @return the resulting scheduler state
	 */
	State increaseSchedulerTime(int time);

	/**
	 * Returns the currently executing process control block.
	 *
	 * @return the running PCB, or {@code null} if the CPU is idle
	 */
	PCB getCurrentPcb();

	/**
	 * Returns the current simulation time in ticks.
	 *
	 * @return current simulation tick
	 */
	int getCurrentTime();

	/**
	 * Returns the scheduler's active process table.
	 *
	 * @return map from process ID to PCB
	 */
	HashMap<Integer, PCB> getPcbTable();

	/**
	 * Preempts {@code currentPcb} from the CPU so another process can be
	 * extracted from the ready queue.
	 */
	void preemptCurrentPcb();

	/**
	 * Removes {@code currentPcb} from the CPU when its time slice expires,
	 * handling any pending termination or resource release events.
	 */
	void removeCurrentPcb();

	/**
	 * Checks whether the currently executing process may be preempted by {@code candidate}
	 * under the active lock concurrency protocol (for example SRP system ceiling or NPCS).
	 *
	 * @param candidate arriving or woken ready process requesting preemption
	 * @return {@code true} if preemption is permitted
	 */
	default boolean canPreemptCurrent(PCB candidate) {
		return true;
	}
}
