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
 * File: TimeSharing.java
 * Package: org.rainbow.scheduler
 * Author: Marin Pier Giorgio, Piero Dalle Pezze
 * Date: 29/04/01/2006
 * Version: 1.2
 * 
 * Modifies:
 * v1.2 (04/02/2007): English translation. Java6 compatible. (Dalle Pezze Piero)
 * v1.1 (30/01/2006): Class codify.
 * v1.0 (29/01/2006): Class documentation.
 */
package org.rainbow.scheduler;

import org.rainbow.data.*;

/**
 * This class implements a round robin scheduling policy which is preemptive on
 * the priority of processes.
 * 
 * @author Marin Pier Giorgio
 * @author Dalle Pezze Piero
 * @version 1.2
 */
public class PreemptiveOnPriorityRoundRobin extends PriorityRoundRobin
		implements Preemptive {

	/**
	 * To serializable
	 */
	private static final long serialVersionUID = -5012L;

	/**
	 * It is true if there is the preemption of the pcbCurrent, false otherwise.
	 */
	protected boolean preemption = false;

	/**
	 * Creates a preemptive priority round-robin policy with the specified time
	 * slice and priority range (requires {@code minPriority < maxPriority}).
	 *
	 * @param timeSlice   time slice in ticks
	 * @param minPriority minimum configured priority
	 * @param maxPriority maximum configured priority
	 */
	public PreemptiveOnPriorityRoundRobin(int timeSlice, int minPriority,
			int maxPriority) {
		super(timeSlice, minPriority, maxPriority);
	}

	/**
	 * Determines whether {@code candidate} has strictly higher active priority than {@code running}.
	 *
	 * @param candidate newly ready process
	 * @param running   currently running process
	 * @return {@code true} if {@code candidate} should preempt {@code running}
	 */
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
		State state;
		PCB running = dispatcher.getCurrentPcb();
		if (!(running.equals(lastRun))) {
			this.reset();
		}
		int executionTime;
		int remainingSlice = getTimeSlice() - getTick();
		if (remainingSlice <= time) {
			executionTime = remainingSlice;
		} else {
			executionTime = time;
		}
		setTick(getTick() + executionTime);
		state = dispatcher.increaseSchedulerTime(executionTime);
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

	/**
	 * {@inheritDoc}
	 */
	public String toString() {
		return "Preemptive on Priority Round Robin";
	}

}
