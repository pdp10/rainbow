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
 * First In First Out (FIFO) non-preemptive batch scheduling policy.
 */
public class FIFO implements Batch {

	/** Ready queue ordered by arrival (FIFO). */
	private final LinkedList<PCB> readyQueue = new LinkedList<>();
	/** Dispatcher callback interface. */
	private ProcessDispatcherInterface dispatcher;

	/**
	 * Creates a FIFO scheduling policy.
	 */
	public FIFO() {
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
		return readyQueue.isEmpty() ? null : readyQueue.removeFirst();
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
		return "First In First Out";
	}
}
