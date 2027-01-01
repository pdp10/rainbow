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

import java.util.LinkedList;
import org.rainbow.data.PCB;
import org.rainbow.data.State;

/**
 * Preemptive Multilevel Feedback scheduling policy. A newly ready process at
 * a lower queue level index preempts a running process from a higher level index.
 */
public class PreemptiveMF extends MF implements Preemptive {

	/** Tracks whether a preemption occurred during the current dispatch cycle. */
	protected boolean preemption;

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
		return processLevelMap.get(running.getSimulatedProcess().getId())
				> processLevelMap.get(candidate.getSimulatedProcess().getId());
	}

	@Override
	public void insert(PCB ready) {
		Integer readyId = ready.getSimulatedProcess().getId();
		if (!processLevelMap.containsKey(readyId)) {
			processLevelMap.put(readyId, 0);
		} else {
			promoteOrDemoteLevel(ready);
		}
		PCB running = dispatcher.getCurrentPcb();
		if (running != null && shouldPreempt(ready, running) && dispatcher.canPreemptCurrent(ready)) {
			preemption = true;
			dispatcher.preemptCurrentPcb();
			int runningQueue = processLevelMap.get(running.getSimulatedProcess().getId());
			levelQueues.get(runningQueue).addFirst(running);
		}
		int indexQueue = processLevelMap.get(readyId);
		levelQueues.get(indexQueue).addLast(ready);
	}

	private void promoteOrDemoteLevel(PCB ready) {
		Integer readyId = ready.getSimulatedProcess().getId();
		int indexQueue = processLevelMap.get(readyId);
		if (indexQueue + 1 >= levelQueues.size()) {
			if (levelQueues.size() < levels) {
				levelQueues.add(new LinkedList<>());
				processLevelMap.put(readyId, indexQueue + 1);
			}
		} else {
			processLevelMap.put(readyId, indexQueue + 1);
		}
	}

	@Override
	public State execute(int time) {
		preemption = false;
		PCB running = dispatcher.getCurrentPcb();
		if (!running.equals(lastRun)) {
			reset();
		}
		int executionTime = Math.min(getTimeSlice() - getTick(), time);
		setTick(getTick() + executionTime);
		State state = dispatcher.increaseSchedulerTime(executionTime);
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
