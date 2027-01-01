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
import java.util.HashMap;
import java.util.LinkedList;
import org.rainbow.data.PCB;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;

/**
 * Non-preemptive Priority Round Robin scheduling policy.
 * Maintains a Round Robin FIFO queue per priority level and dispatches
 * from the highest non-empty priority bucket.
 */
public class PriorityRoundRobin extends TimeSharing implements Interactive {

	/** Ready queues keyed by active priority level. */
	private final HashMap<Integer, LinkedList<PCB>> readyQueue;
	/** Dispatcher callback interface. */
	protected ProcessDispatcherInterface dispatcher;
	/** Previously executed process control block. */
	protected PCB lastRun;
	/** Minimum tracked priority bucket. */
	private int minPriority;
	/** Maximum tracked priority bucket. */
	private int maxPriority;

	/**
	 * Creates a priority round-robin policy with the given time slice and priority range
	 * (requires {@code minPriority < maxPriority}).
	 *
	 * @param timeSlice   time slice in ticks
	 * @param minPriority minimum configured priority
	 * @param maxPriority maximum configured priority
	 */
	public PriorityRoundRobin(int timeSlice, int minPriority, int maxPriority) {
		super(timeSlice);
		this.minPriority = minPriority;
		this.maxPriority = maxPriority;
		readyQueue = new HashMap<>(maxPriority - minPriority + 1);
		for (int i = minPriority; i <= maxPriority; i++) {
			readyQueue.put(i, new LinkedList<>());
		}
	}

	@Override
	public void setProcessDispatcherInterface(ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
	}

	/**
	 * Returns the FIFO ready queue associated with {@code prio}, dynamically creating
	 * one if {@code prio} falls outside the initial range (for instance under ICPP ceiling elevation).
	 *
	 * @param prio active priority bucket key
	 * @return the FIFO queue for that priority
	 */
	protected LinkedList<PCB> queueForPriority(int prio) {
		LinkedList<PCB> queue = readyQueue.get(prio);
		if (queue == null) {
			queue = new LinkedList<>();
			readyQueue.put(prio, queue);
			if (prio < minPriority) {
				minPriority = prio;
			}
			if (prio > maxPriority) {
				maxPriority = prio;
			}
		}
		return queue;
	}

	@Override
	public void insert(PCB ready) {
		queueForPriority(ready.getActivePriority()).add(ready);
	}

	@Override
	public PCB extract() {
		for (int key = maxPriority; key >= minPriority; key--) {
			LinkedList<PCB> queue = readyQueue.get(key);
			if (queue != null && !queue.isEmpty()) {
				return queue.removeFirst();
			}
		}
		return null;
	}

	@Override
	public PCB peekReady() {
		for (int key = maxPriority; key >= minPriority; key--) {
			LinkedList<PCB> queue = readyQueue.get(key);
			if (queue != null && !queue.isEmpty()) {
				return queue.getFirst();
			}
		}
		return null;
	}

	@Override
	public void refreshPriority(PCB pcb, int oldPriority) {
		if (pcb == null || oldPriority == pcb.getActivePriority()) {
			return;
		}
		LinkedList<PCB> oldQueue = readyQueue.get(oldPriority);
		if (oldQueue != null && oldQueue.remove(pcb)) {
			queueForPriority(pcb.getActivePriority()).addLast(pcb);
		}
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
	public int size() {
		int size = 0;
		for (LinkedList<PCB> queue : readyQueue.values()) {
			size += queue.size();
		}
		return size;
	}

	@Override
	public ArrayList<SimulatedProcess> getReadyQueue() {
		ArrayList<SimulatedProcess> ready = new ArrayList<>(size() + readyQueue.size());
		for (int i = maxPriority; i >= minPriority; i--) {
			LinkedList<PCB> tmp = readyQueue.get(i);
			if (tmp == null) {
				continue;
			}
			// Sentinel header entry used by the UI to group ready processes by priority bucket.
			ready.add(new SimulatedProcess("Queue with priority " + i, -1, -1, 1));
			for (PCB pcb : tmp) {
				ready.add(pcb.getSimulatedProcess());
			}
		}
		return ready;
	}

	@Override
	public String toString() {
		return "Priority Round Robin";
	}
}
