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

/**
 * Linux Real-Time FIFO ({@code SCHED_FIFO}) scheduler.
 * <p>
 * Runs strictly by active static/boosted priority without time slicing.
 * Higher-priority arrivals or unblocked tasks preempt the runner immediately,
 * placing the preempted task back at the head of its priority FIFO queue per POSIX/Linux semantics.
 */
public class LinuxRealTimeFIFO extends HPF implements Preemptive {

	private static final long serialVersionUID = -5103L;

	/**
	 * Creates a Linux {@code SCHED_FIFO} scheduler for the configured priority range.
	 *
	 * @param minPriority minimum configured priority
	 * @param maxPriority maximum configured priority
	 */
	public LinuxRealTimeFIFO(int minPriority, int maxPriority) {
		super(minPriority, maxPriority);
	}

	@Override
	public boolean shouldPreempt(PCB candidate, PCB running) {
		return candidate.getActivePriority() > running.getActivePriority();
	}

	@Override
	public void insert(PCB ready) {
		PCB running = (dispatcher != null) ? dispatcher.getCurrentPcb() : null;
		if (running != null && shouldPreempt(ready, running) && dispatcher.canPreemptCurrent(ready)) {
			dispatcher.preemptCurrentPcb();
			queueForPriority(running.getActivePriority()).addFirst(running);
		}
		queueForPriority(ready.getActivePriority()).addLast(ready);
	}

	@Override
	public String toString() {
		return "Linux SCHED_FIFO (Real-Time)";
	}
}
