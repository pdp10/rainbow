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
 * File: PreemptiveHPF.java
 * Package: org.rainbow.scheduler
 * Author: Dalle Pezze Piero
 * Date: 03/02/2006
 * Version: 1.1
 * 
 * Modifies:
 *  - v.1.1 (31/01/2007): English translation. Java6 compatible. (Piero Dalle Pezze)
 *  - v.1.0 (03/02/2006): Codify and documentation.
 */
package org.rainbow.scheduler;

import org.rainbow.data.*;

/**
 * This class implements the Highest Priority First scheduling policy. The index
 * of the ArrayList represents the priority. This policy extracts the process
 * with the highest priority (the queue with the highest index). This variant is
 * preemptive.
 * 
 * @author Dalle Pezze Piero
 * @version 1.1
 */
public class PreemptiveHPF extends HPF implements Preemptive {

	/**
	 * To serializable
	 */
	private static final long serialVersionUID = -5009L;

	/**
	 * It creates the Highest Priority First scheduling policy with preemption.
	 * 
	 * @param minPriority
	 *            The minimum priority.
	 * @param maxPriority
	 *            The maximum priority.
	 */
	public PreemptiveHPF(int minPriority, int maxPriority) {
		super(minPriority, maxPriority);
	}

	/**
	 * Determines whether {@code candidate} has strictly higher active priority than {@code running}.
	 *
	 * @param candidate newly arriving ready process
	 * @param running   currently executing process
	 * @return {@code true} if {@code candidate} should preempt {@code running}
	 */
	@Override
	public boolean shouldPreempt(PCB candidate, PCB running) {
		return running.getActivePriority() < candidate.getActivePriority();
	}

	/**
	 * Inserts the ready process, preempting the running process if the new
	 * process has strictly higher priority.
	 *
	 * @param ready the process to insert in the ready queue
	 */
	@Override
	public void insert(PCB ready) {
		PCB running = dispatcher.getCurrentPcb();
		if (running != null && shouldPreempt(ready, running) && dispatcher.canPreemptCurrent(ready)) {
			dispatcher.preemptCurrentPcb();
			super.insert(running);
		}
		super.insert(ready);
	}

	/**
	 * {@inheritDoc}
	 */
	public String toString() {
		return "Preemptive Highest Priority First";
	}
}
