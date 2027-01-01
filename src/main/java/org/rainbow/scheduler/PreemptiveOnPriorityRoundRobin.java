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

import org.rainbow.data.PCB;
import org.rainbow.data.State;

/**
 * Preemptive Priority Round Robin scheduling policy.
 * Preempts the running process when a newly ready process has strictly higher active priority.
 */
public class PreemptiveOnPriorityRoundRobin extends PriorityRoundRobin implements Preemptive {

	/** Tracks whether a preemption occurred during the current dispatch cycle. */
	protected boolean preemption;

	/**
	 * Creates a preemptive priority round-robin policy with the specified time
	 * slice and priority range (requires {@code minPriority < maxPriority}).
	 *
	 * @param timeSlice   time slice in ticks
	 * @param minPriority minimum configured priority
	 * @param maxPriority maximum configured priority
	 */
	public PreemptiveOnPriorityRoundRobin(int timeSlice, int minPriority, int maxPriority) {
		super(timeSlice, minPriority, maxPriority);
	}

	@Override
	public boolean shouldPreempt(PCB candidate, PCB running) {
		return running.getActivePriority() < candidate.getActivePriority();
	}

	@Override
	public void insert(PCB ready) {
		PCB running = dispatcher.getCurrentPcb();
		if (running != null && shouldPreempt(ready, running) && dispatcher.canPreemptCurrent(ready)) {
			preemption = true;
			dispatcher.preemptCurrentPcb();
			queueForPriority(running.getActivePriority()).addFirst(running);
			queueForPriority(ready.getActivePriority()).addLast(ready);
		} else {
			super.insert(ready);
		}
	}

	@Override
	public State execute(int time) {
		preemption = false;
		PCB running = dispatcher.getCurrentPcb();
		if (!running.equals(lastRun)) {
			reset();
		}
		int executionTime = Math.min(getTimeSlice() - getTick(), time);
		setTick(getTick() + executionTime);
		State state = dispatcher.increaseSchedulerTime(executionTime);
		if (getTick() == getTimeSlice() && running.getRemainingTime() != 0) {
			dispatcher.removeCurrentPcb();
			if (!preemption) {
				insert(running);
			}
			reset();
		} else {
			lastRun = running;
		}
		return state;
	}

	@Override
	public String toString() {
		return "Preemptive on Priority Round Robin";
	}
}
