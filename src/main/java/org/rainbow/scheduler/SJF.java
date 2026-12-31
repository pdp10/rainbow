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
 *
 *
 * File: SJF.java
 * Package: org.rainbow.scheduler
 * Author: Marin Pier Giorgio, Dalle Pezze Piero
 * Date: 03/02/2006
 * Version: 1.1
 *
 * Modifies:
 *  - v.1.2 (13/11/2014): Added iterators.
 *  - v.1.1 (31/01/2007): English translation. Java6 compatible. (Piero Dalle Pezze)
 *  - v.1.0 (03/02/2006): Codify and documentation.
 */
package org.rainbow.scheduler;

import java.util.*;
import java.util.function.Predicate;

import org.rainbow.data.*;

/**
 * This class implements the Shortest Job First scheduling policy. It chooses the
 * process with the minimum remaining execution time (breaking ties in FIFO arrival order)
 * using an {@code O(log P)} balanced tree. This variant is not preemptive.
 *
 * @author Marin Pier Giorgio
 * @author Dalle Pezze Piero
 * @version 1.2
 */
public class SJF implements Batch {

	private final Map<PCB, Long> insertionSeq = new IdentityHashMap<>();
	private long nextSeq = 0L;

	/**
	 * Balanced tree ordered by remaining execution time ascending with FIFO tie-breaking.
	 */
	protected TreeSet<PCB> readyQueue;

	/**
	 * The refered dispatcher.
	 */
	protected ProcessDispatcherInterface dispatcher = null;

	/**
	 * It creates the SJF policy.
	 */
	public SJF() {
		readyQueue = new TreeSet<>((a, b) -> {
			int cmp = Integer.compare(a.getRemainingTime(), b.getRemainingTime());
			if (cmp != 0) {
				return cmp;
			}
			long sa = insertionSeq.getOrDefault(a, Long.valueOf(0L)).longValue();
			long sb = insertionSeq.getOrDefault(b, Long.valueOf(0L)).longValue();
			cmp = Long.compare(sa, sb);
			if (cmp != 0) {
				return cmp;
			}
			return Integer.compare(a.getSimulatedProcess().getId(), b.getSimulatedProcess().getId());
		});
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void setProcessDispatcherInterface(
			ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public State execute(int time) {
		return dispatcher.increaseSchedulerTime(time);
	}

	/**
	 * Inserts {@code ready} into the balanced tree ordered by remaining time ascending in {@code O(log P)}.
	 *
	 * @param ready
	 *            The process just activated.
	 */
	@Override
	public void insert(PCB ready) {
		if (ready == null) {
			return;
		}
		insertionSeq.put(ready, Long.valueOf(nextSeq++));
		readyQueue.add(ready);
	}

	/**
	 * Extract the process from the head of the queue.
	 *
	 * @return the process that must execute.
	 */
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

	/**
	 * {@inheritDoc}
	 */
	@Override
	public int size() {
		return readyQueue.size();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public ArrayList<SimulatedProcess> getReadyQueue() {
		ArrayList<SimulatedProcess> sp = new ArrayList<>(
				readyQueue.size());
		Iterator<PCB> itReadyQueue = readyQueue.iterator();
		while (itReadyQueue.hasNext()) {
			sp.add(itReadyQueue.next().getSimulatedProcess());
		}
		return sp;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public String toString() {
		return "Shortest Job First";
	}

}
