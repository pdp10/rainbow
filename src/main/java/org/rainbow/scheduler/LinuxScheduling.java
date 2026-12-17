/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006. E-mail: piero.dallepezze@gmail.com
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 *
 * File: LinuxScheduling.java
 * Package: org.rainbow.scheduler
 * Author: Dalle Pezze Piero
 */
package org.rainbow.scheduler;

import java.util.LinkedList;
import org.rainbow.data.PCB;

/**
 * Linux-inspired virtual-runtime fair scheduler layered onto priority queues.
 * Within the highest active priority bucket, selects the ready process with the
 * lowest accumulated CPU execution time ({@link PCB#getExecutedTime()}), breaking
 * ties in FIFO order.
 *
 * @author Dalle Pezze Piero
 */
public class LinuxScheduling extends PriorityRoundRobin {

	private static final long serialVersionUID = -5005L;

	/**
	 * Creates a Linux-style virtual-runtime priority scheduler with the specified time
	 * slice and priority range (requires {@code minPriority < maxPriority}).
	 *
	 * @param timeSlice   time slice in simulation ticks
	 * @param minPriority minimum base priority bound
	 * @param maxPriority maximum base priority bound
	 */
	public LinuxScheduling(int timeSlice, int minPriority, int maxPriority) {
		super(timeSlice, minPriority, maxPriority);
	}

	/**
	 * Extracts the process from the highest active priority bucket that has accrued the
	 * least CPU time so far, favoring newly active or I/O-bound processes.
	 *
	 * @return next {@link PCB} to dispatch, or {@code null} if empty
	 */
	@Override
	public PCB extract() {
		for (int key = maxPriority; key >= minPriority; key--) {
			LinkedList<PCB> queue = readyQueue.get(key);
			if (queue == null || queue.isEmpty()) {
				continue;
			}
			int bestIdx = 0;
			int minExecuted = queue.getFirst().getExecutedTime();
			int idx = 0;
			for (PCB candidate : queue) {
				if (candidate.getExecutedTime() < minExecuted) {
					minExecuted = candidate.getExecutedTime();
					bestIdx = idx;
				}
				idx++;
			}
			return queue.remove(bestIdx);
		}
		return null;
	}

	@Override
	public String toString() {
		return "Linux";
	}
}
