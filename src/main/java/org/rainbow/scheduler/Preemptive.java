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
 * Generic interface for preemptive scheduling policies.
 */
public interface Preemptive extends SchedulingPolicy {

	/**
	 * Determines whether a newly ready process should preempt the currently running process.
	 *
	 * @param candidate the newly ready process
	 * @param running   the process currently executing on the CPU
	 * @return {@code true} if {@code candidate} should preempt {@code running}
	 */
	boolean shouldPreempt(PCB candidate, PCB running);
}
