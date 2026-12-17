/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006. E-mail: piero.dallepezze@gmail.com
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 *
 * File: UNIXScheduling.java
 * Package: org.rainbow.scheduler
 * Author: Dalle Pezze Piero
 */
package org.rainbow.scheduler;

import org.rainbow.data.PCB;

/**
 * UNIX-inspired dynamic priority-decay round-robin scheduler. Processes that have
 * consumed CPU quanta decay proportionally in ready-queue priority, mitigating
 * CPU-hog starvation of slightly lower-priority processes.
 *
 * @author Dalle Pezze Piero
 */
public class UNIXScheduling extends PriorityRoundRobin {

	private static final long serialVersionUID = -5018L;

	/**
	 * Creates a UNIX-style priority-decay scheduler with the specified time slice
	 * and priority range (requires {@code minPriority < maxPriority}).
	 *
	 * @param timeSlice   time slice in simulation ticks
	 * @param minPriority minimum base priority bound
	 * @param maxPriority maximum base priority bound
	 */
	public UNIXScheduling(int timeSlice, int minPriority, int maxPriority) {
		super(timeSlice, minPriority, maxPriority);
	}

	/**
	 * Inserts {@code ready} into the queue matching its decayed effective priority:
	 * {@code max(minPriority, activePriority - executedTime / timeSlice)}.
	 *
	 * @param ready ready {@link PCB} to enqueue
	 */
	@Override
	public void insert(PCB ready) {
		if (ready == null) {
			return;
		}
		int completedQuanta = ready.getExecutedTime() / Math.max(1, getTimeSlice());
		int effectivePriority = Math.max(minPriority, ready.getActivePriority() - completedQuanta);
		queueForPriority(effectivePriority).add(ready);
	}

	@Override
	public String toString() {
		return "UNIX";
	}
}
