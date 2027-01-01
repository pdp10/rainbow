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
import org.rainbow.data.State;

/**
 * Preemptive Multilevel Feedback with Dynamic Quantum (MFDQ) scheduling policy.
 * Doubles the effective time slice at each feedback level:
 * <ul>
 *   <li>level 0: {@code dynamicTimeSlice = timeSlice}</li>
 *   <li>level i: {@code dynamicTimeSlice(i) = 2 * dynamicTimeSlice(i - 1)}</li>
 * </ul>
 */
public class PreemptiveMFDQ extends PreemptiveMF {

	/** Dynamic time slice computed for the currently dispatched process. */
	protected int dynamicTimeSlice;

	/**
	 * Creates a preemptive multilevel feedback policy with dynamic quantum.
	 *
	 * @param timeSlice base time slice in ticks
	 * @param level     maximum number of feedback levels
	 */
	public PreemptiveMFDQ(int timeSlice, int level) {
		super(timeSlice, level);
		dynamicTimeSlice = timeSlice;
	}

	@Override
	public State execute(int time) {
		preemption = false;
		PCB running = dispatcher.getCurrentPcb();
		if (!running.equals(lastRun)) {
			reset();
		}
		int executionTime = Math.min(getDynamicTimeSlice() - getTick(), time);
		setTick(getTick() + executionTime);
		State state = dispatcher.increaseSchedulerTime(executionTime);
		if (running.getRemainingTime() == 0) {
			processLevelMap.remove(running.getSimulatedProcess().getId());
		}
		if (getTick() == getDynamicTimeSlice() && running.getRemainingTime() != 0) {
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
	public PCB extract() {
		PCB extracted = super.extract();
		if (extracted != null) {
			setDynamicTimeSlice(extracted);
		}
		return extracted;
	}

	/**
	 * Computes and stores the dynamic quantum for {@code pcb} based on its current queue level.
	 *
	 * @param pcb process control block whose dynamic quantum is computed
	 */
	protected void setDynamicTimeSlice(PCB pcb) {
		Integer readyId = pcb.getSimulatedProcess().getId();
		int indexQueue = processLevelMap.get(readyId);
		dynamicTimeSlice = getTimeSlice();
		for (int i = 1; i <= indexQueue; i++) {
			dynamicTimeSlice *= 2;
		}
	}

	/**
	 * Returns the dynamic time slice of the currently dispatched process.
	 *
	 * @return dynamic time slice in ticks
	 */
	protected int getDynamicTimeSlice() {
		return dynamicTimeSlice;
	}

	@Override
	public String toString() {
		return "Preemptive Multilevel Feedback Dynamic Quantum";
	}
}
