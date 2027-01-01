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
import java.util.Iterator;
import java.util.LinkedList;
import java.util.function.Predicate;
import org.rainbow.data.PCB;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;

/**
 * Highest Priority First (HPF) non-preemptive scheduling policy.
 * Maintains a FIFO ready queue per integer priority level and extracts
 * from the highest non-empty priority bucket.
 */
public class HPF implements Interactive {

	/** Ready queues keyed by active priority level. */
	private final HashMap<Integer, LinkedList<PCB>> readyQueue;
	/** Dispatcher callback interface. */
	protected ProcessDispatcherInterface dispatcher;
	/** Minimum tracked priority bucket. */
	private int minPriority;
	/** Maximum tracked priority bucket. */
	private int maxPriority;

	/**
	 * Creates a non-preemptive HPF scheduling policy.
	 *
	 * @param minPriority minimum priority
	 * @param maxPriority maximum priority
	 */
	public HPF(int minPriority, int maxPriority) {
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

	@Override
	public State execute(int time) {
		return dispatcher.increaseSchedulerTime(time);
	}

	@Override
	public void insert(PCB ready) {
		queueForPriority(ready.getActivePriority()).addLast(ready);
	}

	/**
	 * Returns the FIFO queue for {@code prio}, expanding tracked bounds when an elevated
	 * priority falls outside the initial range.
	 *
	 * @param prio priority bucket key
	 * @return ready queue for {@code prio}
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
	public PCB extractMatching(Predicate<PCB> predicate) {
		for (int key = maxPriority; key >= minPriority; key--) {
			LinkedList<PCB> queue = readyQueue.get(key);
			if (queue != null && !queue.isEmpty()) {
				for (Iterator<PCB> it = queue.iterator(); it.hasNext();) {
					PCB candidate = it.next();
					if (predicate.test(candidate)) {
						it.remove();
						return candidate;
					}
				}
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
			insert(pcb);
		}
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
		return "Highest Priority First";
	}
}
