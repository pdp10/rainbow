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
 * Round Robin scheduling policy. The ready queue is a FIFO list and preemption
 * occurs whenever the running process exhausts its fixed time slice (quantum).
 */
public class RoundRobin extends TimeSharing implements Interactive {

	/** Ready queue ordered by FIFO (FCFS). */
	private final LinkedList<PCB> readyQueue = new LinkedList<>();
	/** Dispatcher callback interface. */
	private ProcessDispatcherInterface dispatcher;
	/** Previously executed process control block. */
	private PCB lastRun;

	/**
	 * Creates a Round Robin policy with the specified time slice.
	 *
	 * @param timeSlice time slice in ticks
	 */
	public RoundRobin(int timeSlice) {
		super(timeSlice);
	}

	@Override
	public void setProcessDispatcherInterface(ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
	}

	@Override
	public void insert(PCB ready) {
		readyQueue.add(ready);
	}

	@Override
	public State execute(int time) {
		PCB running = dispatcher.getCurrentPcb();
		if (!running.equals(lastRun)) {
			reset();
		}
		int executionTime = Math.min(getTimeSlice() - getTick(), time);
		setTick(getTick() + executionTime);
		State state = dispatcher.increaseSchedulerTime(executionTime);
		if (getTick() == getTimeSlice() && running.getRemainingTime() != 0) {
			dispatcher.removeCurrentPcb();
			insert(running);
			reset();
		} else {
			lastRun = running;
		}
		return state;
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
		return "Round Robin";
	}
}
