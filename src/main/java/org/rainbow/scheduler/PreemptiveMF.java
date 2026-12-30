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
 */
package org.rainbow.scheduler;

import java.util.*;
import org.rainbow.data.*;

/**
 * Preemptive Multilevel Feedback scheduling policy. A newly ready process at
 * a lower queue level index preempts a running process from a higher level index.
 *
 * @author Dalle Pezze Piero
 */
public class PreemptiveMF extends MF implements Preemptive {

	private static final long serialVersionUID = -5010L;

	/** Tracks whether a preemption happened during the current dispatch cycle. */
	protected boolean preemption = false;

	/**
	 * Creates a preemptive multilevel feedback scheduling policy.
	 *
	 * @param timeSlice base time slice in ticks
	 * @param level     maximum number of priority queue levels
	 */
	public PreemptiveMF(int timeSlice, int level) {
		super(timeSlice, level);
	}

	@Override
	public boolean shouldPreempt(PCB candidate, PCB running) {
		return processLevelMap.get(running.getSimulatedProcess().getId()).intValue()
				> processLevelMap.get(candidate.getSimulatedProcess().getId()).intValue();
	}

	@Override
	public void insert(PCB ready) {
		Integer readyId = ready.getSimulatedProcess().getId();
		if (!processLevelMap.containsKey(readyId)) {
			processLevelMap.put(readyId, Integer.valueOf(0));
		} else {
			promoteOrDemoteLevel(ready);
		}
		PCB running = dispatcher.getCurrentPcb();
		if (running != null && shouldPreempt(ready, running) && dispatcher.canPreemptCurrent(ready)) {
			preemption = true;
			dispatcher.preemptCurrentPcb();
			Integer runningId = running.getSimulatedProcess().getId();
			int indexQueue = processLevelMap.get(runningId).intValue();
			levelQueues.get(indexQueue).addFirst(running);
		}
		int indexQueue = processLevelMap.get(readyId).intValue();
		levelQueues.get(indexQueue).addLast(ready);
	}

	private void promoteOrDemoteLevel(PCB ready) {
		Integer readyId = ready.getSimulatedProcess().getId();
		int indexQueue = processLevelMap.get(readyId).intValue();
		if (indexQueue + 1 >= levelQueues.size()) {
			if (levelQueues.size() < levels) {
				indexQueue = indexQueue + 1;
				levelQueues.add(new LinkedList<PCB>());
				processLevelMap.put(readyId, Integer.valueOf(indexQueue));
			}
		} else {
			indexQueue = indexQueue + 1;
			processLevelMap.put(readyId, Integer.valueOf(indexQueue));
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
		if (running.getRemainingTime() == 0) {
			processLevelMap.remove(running.getSimulatedProcess().getId());
		} else if (getTick() == getTimeSlice()) {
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
		return "Preemptive Multilevel Feedback";
	}
}
