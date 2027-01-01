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
import java.util.Iterator;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Predicate;
import org.rainbow.data.PCB;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;

/**
 * Shortest Job First (SJF) non-preemptive scheduling policy. Selects the process
 * with the minimum remaining execution time (breaking ties in FIFO arrival order)
 * using an {@code O(log P)} balanced tree.
 */
public class SJF implements Batch {

	/** Monotonic insertion sequence for FIFO tie-breaking among equal remaining times. */
	private final Map<PCB, Long> insertionSeq = new IdentityHashMap<>();
	/** Next insertion sequence value. */
	private long nextSeq;
	/** Balanced tree ordered by remaining execution time ascending with FIFO tie-breaking. */
	private final TreeSet<PCB> readyQueue = new TreeSet<>((a, b) -> {
		int cmp = Integer.compare(a.getRemainingTime(), b.getRemainingTime());
		if (cmp != 0) {
			return cmp;
		}
		long sa = insertionSeq.getOrDefault(a, 0L);
		long sb = insertionSeq.getOrDefault(b, 0L);
		cmp = Long.compare(sa, sb);
		if (cmp != 0) {
			return cmp;
		}
		return Integer.compare(a.getSimulatedProcess().getId(), b.getSimulatedProcess().getId());
	});
	/** Dispatcher callback interface. */
	protected ProcessDispatcherInterface dispatcher;

	/**
	 * Creates an SJF scheduling policy.
	 */
	public SJF() {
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
		if (ready == null) {
			return;
		}
		insertionSeq.put(ready, nextSeq++);
		readyQueue.add(ready);
	}

	@Override
	public PCB extract() {
		PCB next = readyQueue.pollFirst();
		if (next != null) {
			insertionSeq.remove(next);
		}
		return next;
	}

	@Override
	public PCB extractMatching(Predicate<PCB> predicate) {
		for (Iterator<PCB> it = readyQueue.iterator(); it.hasNext();) {
			PCB candidate = it.next();
			if (predicate.test(candidate)) {
				it.remove();
				insertionSeq.remove(candidate);
				return candidate;
			}
		}
		return null;
	}

	@Override
	public PCB peekReady() {
		return readyQueue.isEmpty() ? null : readyQueue.first();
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
		return "Shortest Job First";
	}
}
