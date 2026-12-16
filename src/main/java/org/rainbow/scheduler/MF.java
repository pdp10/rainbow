/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006. E-mail: piero.dallepezze@gmail.com
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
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
 * File: MF.java
 * Package: org.rainbow.scheduler
 * Author: Piero Dalle Pezze
 * Date: 29/01/2006
 * Version: 1.2
 * 
 * Modifies:
 * v1.3 (13/11/2014): Added iterators.    
 * v1.2 (04/02/2007): English translation. Java6 compatible.
 * v1.1 (30/01/2006): Class codify.
 * v1.0 (29/01/2006): Class documentation.
 */
package org.rainbow.scheduler;

import java.util.*;

import org.rainbow.data.*;
import org.rainbow.simulation.*;

/**
 * This class implements the Feedback Multilevel scheduling policy which is time
 * sharing. A just activated process is added in the first queue (C0) using a
 * round robin scheduling. After it is executed (after the quantum is elapsed),
 * it is put in the second queue (C1), and so on. The process that is extracted,
 * is the first of the queue with the lower index, if it exists.
 * 
 * @author Dalle Pezze Piero
 * @version 1.3
 */
public class MF extends TimeSharing implements Interactive {

	/**
	 * To serializable
	 */
	private static final long serialVersionUID = -5006L;

	/**
	 * The vector containing the queues.
	 */
	protected ArrayList<LinkedList<PCB>> levelQueues;

	/**
	 * Maps each active process ID to its current feedback queue level.
	 */
	protected TreeMap<Integer, Integer> processLevelMap;

	/**
	 * The last running process
	 */
	protected PCB lastRun = null;

	/**
	 * The number of levels.
	 */
	protected int levels = 10;

	/**
	 * The reference to the dispatcher.
	 */
	protected ProcessDispatcherInterface dispatcher = null;

	/**
	 * It creates a multilevel feedback policy.
	 * 
	 * @param timeSlice
	 *            The time slice value.
	 * @param level
	 *            The number of levels of the multilevel feedback policy.
	 */
	public MF(int timeSlice, int level) {
		super(timeSlice);
		this.levels = level;
		levelQueues = new ArrayList<LinkedList<PCB>>(levels);
		processLevelMap = new TreeMap<Integer, Integer>();
		levelQueues.add(new LinkedList<PCB>());
	}

	/**
	 * {@inheritDoc}
	 */
	public void setProcessDispatcherInterface(
			ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
	}

	/**
	 * It inserts the process in tail of the queue i-th if before it was ready
	 * in the queue (i-1)-th, for i=1..levels
	 * 
	 * @param ready
	 *            The process just activated.
	 */
	public void insert(PCB ready) {
		Integer readyId = ready.getSimulatedProcess().getId();
		if (!processLevelMap.containsKey(readyId)) {
			processLevelMap.put(readyId, Integer.valueOf(0));
			levelQueues.get(0).addLast(ready);
		} else {
			int indexQueue = processLevelMap.get(readyId).intValue();
			if (indexQueue + 1 >= levelQueues.size()) {
				if (levelQueues.size() < levels) {
					levelQueues.add(new LinkedList<PCB>());
					processLevelMap.put(readyId, Integer.valueOf(indexQueue + 1));
				}
				levelQueues.get(levelQueues.size() - 1).addLast(ready);
			} else {
				processLevelMap.put(readyId, Integer.valueOf(indexQueue + 1));
				levelQueues.get(indexQueue + 1).addLast(ready);
			}
		}
	}

	@Override
	public State execute(int time) {
		State state;
		PCB running = dispatcher.getCurrentPcb();
		if (!(running.equals(lastRun))) {
			this.reset();
		}
		int executionTime;
		int remainingSlice = getTimeSlice() - getTick();
		if (remainingSlice <= time) {
			executionTime = remainingSlice;
		} else {
			executionTime = time;
		}
		setTick(getTick() + executionTime);
		state = dispatcher.increaseSchedulerTime(executionTime);
		if (running.getRemainingTime() == 0) {
			processLevelMap.remove(running.getSimulatedProcess().getId());
		} else if (getTick() == getTimeSlice()) {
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
		for (LinkedList<PCB> queue : levelQueues) {
			if (!queue.isEmpty()) {
				return queue.removeFirst();
			}
		}
		return null;
	}

	@Override
	public int size() {
		int size = 0;
		for (LinkedList<PCB> queue : levelQueues) {
			size += queue.size();
		}
		return size;
	}

	@Override
	public ArrayList<SimulatedProcess> getReadyQueue() {
		ArrayList<SimulatedProcess> ready = new ArrayList<SimulatedProcess>(
				size() + levelQueues.size());
		for (int i = 0; i < levelQueues.size(); i++) {
			LinkedList<PCB> queue = levelQueues.get(i);
			ready.add(new SimulatedProcess("Queue of level " + i, -1, -1, 1));
			for (PCB pcb : queue) {
				ready.add(pcb.getSimulatedProcess());
			}
		}
		return ready;
	}

	/**
	 * {@inheritDoc}
	 */
	public String toString() {
		return "Multilevel Feedback";
	}

}
