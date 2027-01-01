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
 * Preemptive Highest Priority First (HPF) scheduling policy.
 * Preempts the running process when a newly ready process has strictly higher active priority.
 */
public class PreemptiveHPF extends HPF implements Preemptive {

	/**
	 * Creates a preemptive HPF scheduling policy.
	 *
	 * @param minPriority minimum priority
	 * @param maxPriority maximum priority
	 */
	public PreemptiveHPF(int minPriority, int maxPriority) {
		super(minPriority, maxPriority);
	}

	@Override
	public boolean shouldPreempt(PCB candidate, PCB running) {
		return running.getActivePriority() < candidate.getActivePriority();
	}

	@Override
	public void insert(PCB ready) {
		PCB running = dispatcher.getCurrentPcb();
		if (running != null && shouldPreempt(ready, running) && dispatcher.canPreemptCurrent(ready)) {
			dispatcher.preemptCurrentPcb();
			super.insert(running);
		}
		super.insert(ready);
	}

	@Override
	public String toString() {
		return "Preemptive Highest Priority First";
	}
}
