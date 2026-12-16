/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
 * (at your option) any later version.
 */
package org.rainbow.scheduler;

/**
 * Linux Real-Time Round-Robin ({@code SCHED_RR}) scheduler.
 * <p>
 * Strictly preemptive across priority levels while rotating equal-priority real-time
 * tasks at configured {@code timeSlice} boundaries.
 */
public class LinuxRealTimeRR extends PreemptiveOnPriorityRoundRobin {

	private static final long serialVersionUID = -5104L;

	/**
	 * Creates a Linux {@code SCHED_RR} scheduler with the given time slice and priority bounds.
	 *
	 * @param timeSlice   real-time quantum in ticks
	 * @param minPriority minimum configured priority
	 * @param maxPriority maximum configured priority
	 */
	public LinuxRealTimeRR(int timeSlice, int minPriority, int maxPriority) {
		super(Math.max(1, timeSlice), minPriority, maxPriority);
	}

	@Override
	public String toString() {
		return "Linux SCHED_RR (Real-Time)";
	}
}
