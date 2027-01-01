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

import java.util.ArrayList;
import java.util.LinkedList;
import org.rainbow.data.PCB;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;

/**
 * Highest Response Ratio Next (HRRN) non-preemptive scheduling policy.
 * Computes the response ratio of each waiting process on extraction as:
 * {@code (remaining_execution_time + waiting_time) / remaining_execution_time}.
 */
public class HRRN implements Interactive {

	/** Ready queue containing waiting processes. */
	private final LinkedList<PCB> readyQueue = new LinkedList<>();
	/** Dispatcher callback interface. */
	private ProcessDispatcherInterface dispatcher;

	/**
	 * Creates an HRRN scheduling policy.
	 */
	public HRRN() {
	}

	@Override
	public void setProcessDispatcherInterface(ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
	}

	@Override
	public State execute(int time) {
		return dispatcher.increaseSchedulerTime(time);
	}

	@Override
	public void insert(PCB ready) {
		readyQueue.add(ready);
	}

	@Override
	public PCB extract() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		float maxResponseRatio = -1.0f;
		int bestIndex = 0;
		int idx = 0;
		for (PCB pcb : readyQueue) {
			int remaining = Math.max(1, pcb.getRemainingTime());
			int waited = Math.max(0, dispatcher.getCurrentTime()
					- pcb.getSimulatedProcess().getActivationTime()
					- pcb.getExecutedTime());
			float responseRatio = (float) (remaining + waited) / remaining;
			if (maxResponseRatio < responseRatio) {
				maxResponseRatio = responseRatio;
				bestIndex = idx;
			}
			idx++;
		}
		return readyQueue.remove(bestIndex);
	}

	@Override
	public int size() {
		return readyQueue.size();
	}

	@Override
	public ArrayList<SimulatedProcess> getReadyQueue() {
		ArrayList<SimulatedProcess> ready = new ArrayList<>(readyQueue.size());
		for (PCB pcb : readyQueue) {
			ready.add(pcb.getSimulatedProcess());
		}
		return ready;
	}

	@Override
	public String toString() {
		return "Highest Remaining Ratio Next";
	}
}
