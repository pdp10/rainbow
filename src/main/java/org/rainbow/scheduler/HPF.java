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
 * File: HPF.java
 * Package: org.rainbow.scheduler
 * Author: Dalle Pezze Piero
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
 * This class implements the Highest Priority First scheduling policy. The index
 * of the ArrayList represents the priority. This policy extracts the process
 * with the highest priority (the queue with the highest index). This variant is
 * not preemptive.
 *
 * @author Dalle Pezze Piero
 * @version 1.2
 */
public class HPF implements Interactive {

	/**
	 * The ready queue. For each index of the ArrayList there is a FIFO queue.
	 * The index of the ArrayList represents the priority. This policy extracts
	 * the process with the highest priority (the queue with the highest index).
	 */
	protected HashMap<Integer, LinkedList<PCB>> readyQueue;

	/**
	 * The refered dispatcher.
	 */
	protected ProcessDispatcherInterface dispatcher = null;

	/**
	 * The minimum and the maximum priority available.
	 */
	protected int minPriority, maxPriority;

	/**
	 * It creates the Highest Priority First scheduling policy.
	 *
	 * @param minPriority
	 *            The minimum priority.
	 * @param maxPriority
	 *            The maximum priority.
	 */
	public HPF(int minPriority, int maxPriority) {
		this.minPriority = minPriority;
		this.maxPriority = maxPriority;
		readyQueue = new HashMap<Integer, LinkedList<PCB>>(maxPriority
				- minPriority + 1);
		for (int i = minPriority; i <= maxPriority; i++) {
			readyQueue.put(i, new LinkedList<PCB>());
		}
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
	 * It inserts the yield the queue sorted by priority decreasing. So more
	 * high is the priority, more important is the process.
	 *
	 * @param ready
	 *            The process just activated.
	 */
	@Override
	public void insert(PCB ready) {
		int prio = ready.getActivePriority();
		queueForPriority(prio).addLast(ready);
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

	/**
	 * Extract the process from the head of the queue.
	 *
	 * @return the process that must execute.
	 */
	@Override
	public PCB extract() {
		for (int key = maxPriority; key >= minPriority; key--) {
			LinkedList<PCB> queue = readyQueue.get(key);
			if (queue != null && queue.size() > 0) {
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

	/**
	 * {@inheritDoc}
	 */
	@Override
	public int size() {
		int size = 0;
		for (LinkedList<PCB> queue : readyQueue.values()) {
			size += queue.size();
		}
		return size;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public ArrayList<SimulatedProcess> getReadyQueue() {
		ArrayList<SimulatedProcess> ready = new ArrayList<>(
				size() + readyQueue.size());
		for (int i = maxPriority; i >= minPriority; i--) {
			LinkedList<PCB> tmp = readyQueue.get(i);
			if (tmp == null) {
				continue;
			}
			/*
			 * IMPORTANT NOTICE: THIS IS NOT CLEAN! ArrayList ids templated with
			 * SimulatedProcess object. So it is impossible to add a particular
			 * message as the following one. Here it is necessary to print the
			 * queues otherwise the user don't understand the behaviour of the
			 * this policy. The processes here created are only used to print
			 * the sentence "Queue with priority i-th", NOT for other cases.
			 */
			ready.add(new SimulatedProcess(("Queue with priority " + i), -1,
					-1, 1));
			Iterator<PCB> itTmp = tmp.iterator();
			while (itTmp.hasNext()) {
				ready.add(itTmp.next().getSimulatedProcess());
			}
		}
		return ready;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public String toString() {
		return "Highest Priority First";
	}

}
