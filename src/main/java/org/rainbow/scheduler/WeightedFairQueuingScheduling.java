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
import java.util.IdentityHashMap;
import java.util.LinkedList;
import java.util.Map;
import org.rainbow.data.PCB;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;

/**
 * <b>Weighted Fair Queuing / Deficit Round Robin (WFQ / DRR)</b> scheduler.
 * <p>
 * Widely used in multi-tenant cloud schedulers, Linux BFQ storage I/O, and network routers.
 * Assigns each process a weight derived from its priority (or explicit {@code runtimeBudget})
 * and allocates weighted quantum budgets per round via a per-task deficit counter, delivering
 * starvation-free proportional throughput with O(1) round-robin overhead.
 */
public class WeightedFairQueuingScheduling extends TimeSharing implements Interactive {

	private static final long serialVersionUID = -5305L;

	private final LinkedList<PCB> readyQueue = new LinkedList<PCB>();
	private final Map<PCB, Integer> deficitMap = new IdentityHashMap<PCB, Integer>();
	private ProcessDispatcherInterface dispatcher;
	private PCB lastRun;
	private int activeBudget = 1;
	private String lastNote = "";

	/**
	 * Creates a WFQ/DRR scheduler with base unit quantum {@code timeSlice}.
	 *
	 * @param timeSlice base quantum per weight unit in ticks
	 */
	public WeightedFairQueuingScheduling(int timeSlice) {
		super(Math.max(1, timeSlice));
	}

	@Override
	public void setProcessDispatcherInterface(ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
	}

	private static int weightFor(PCB pcb) {
		int budget = pcb.getSimulatedProcess().getRuntimeBudget();
		if (budget > 0) {
			return Math.min(8, budget);
		}
		int p = pcb.getActivePriority();
		if (p >= 20) {
			return 4;
		}
		if (p >= 10) {
			return 3;
		}
		if (p >= 4) {
			return 2;
		}
		return 1;
	}

	@Override
	public void insert(PCB ready) {
		if (ready != null) {
			deficitMap.putIfAbsent(ready, 0);
			readyQueue.addLast(ready);
		}
	}

	@Override
	public PCB extract() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		PCB next = readyQueue.removeFirst();
		int w = weightFor(next);
		int credit = deficitMap.getOrDefault(next, 0) + w * getTimeSlice();
		activeBudget = Math.max(1, credit);
		deficitMap.put(next, 0);
		lastNote = "WFQ/DRR weight=" + w + "x (budget=" + activeBudget + "t)";
		return next;
	}

	@Override
	public PCB peekReady() {
		return readyQueue.isEmpty() ? null : readyQueue.getFirst();
	}

	@Override
	public State execute(int time) {
		PCB running = dispatcher.getCurrentPcb();
		if (!running.equals(lastRun)) {
			reset();
		}
		int remainingSlice = Math.max(1, activeBudget - getTick());
		int executionTime = Math.min(remainingSlice, time);
		setTick(getTick() + executionTime);
		State state = dispatcher.increaseSchedulerTime(executionTime);

		if (getTick() >= activeBudget && running.getRemainingTime() != 0) {
			dispatcher.removeCurrentPcb();
			readyQueue.addLast(running);
			reset();
		} else {
			lastRun = running;
		}
		return state;
	}

	@Override
	public String getStatusNote() {
		return lastNote;
	}

	@Override
	public int size() {
		return readyQueue.size();
	}

	@Override
	public ArrayList<SimulatedProcess> getReadyQueue() {
		ArrayList<SimulatedProcess> out = new ArrayList<SimulatedProcess>(readyQueue.size());
		for (PCB p : readyQueue) {
			out.add(p.getSimulatedProcess());
		}
		return out;
	}

	@Override
	public String toString() {
		return "Weighted Fair Queuing (WFQ / DRR)";
	}
}
