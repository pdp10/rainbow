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
 * Shortest Remaining Time First (SRTF) preemptive variant of {@link SJF}.
 * Preempts the running process when a newly ready process has strictly less remaining time.
 */
public class SRTF extends SJF implements Preemptive {

	/**
	 * Creates an SRTF scheduling policy.
	 */
	public SRTF() {
	}

	@Override
	public boolean shouldPreempt(PCB candidate, PCB running) {
		return candidate.getRemainingTime() < running.getRemainingTime();
	}

	@Override
	public void insert(PCB ready) {
		PCB inExecution = dispatcher.getCurrentPcb();
		if (inExecution != null && shouldPreempt(ready, inExecution) && dispatcher.canPreemptCurrent(ready)) {
			dispatcher.preemptCurrentPcb();
			super.insert(inExecution);
		}
		super.insert(ready);
	}

	@Override
	public String toString() {
		return "Shortest Remaining Time First";
	}
}
