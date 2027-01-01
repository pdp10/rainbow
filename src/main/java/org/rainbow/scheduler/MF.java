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
import java.util.TreeMap;
import org.rainbow.data.PCB;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;

/**
 * Multilevel Feedback (MF) time-sharing scheduling policy.
 * A newly activated process enters level 0 ({@code C0}) and is demoted one level
 * each time it exhausts its quantum. Extraction always picks the head of the
 * lowest-index non-empty queue.
 */
public class MF extends TimeSharing implements Interactive {

	/** Ready queues ordered from highest priority (index 0) to lowest. */
	protected final ArrayList<LinkedList<PCB>> levelQueues;
	/** Maps each active process ID to its current feedback queue level. */
	protected final TreeMap<Integer, Integer> processLevelMap = new TreeMap<>();
	/** Previously executed process control block. */
	protected PCB lastRun;
	/** Maximum number of feedback queue levels. */
	protected final int levels;
	/** Dispatcher callback interface. */
	protected ProcessDispatcherInterface dispatcher;

	/**
	 * Creates a multilevel feedback scheduling policy.
	 *
	 * @param timeSlice time slice in ticks
	 * @param level     maximum number of feedback levels
	 */
	public MF(int timeSlice, int level) {
		super(timeSlice);
		this.levels = level;
		levelQueues = new ArrayList<>(levels);
		levelQueues.add(new LinkedList<>());
	}

	@Override
	public void setProcessDispatcherInterface(ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
	}

	@Override
	public void insert(PCB ready) {
		Integer readyId = ready.getSimulatedProcess().getId();
		if (!processLevelMap.containsKey(readyId)) {
			processLevelMap.put(readyId, 0);
			levelQueues.get(0).addLast(ready);
		} else {
			int indexQueue = processLevelMap.get(readyId);
			if (indexQueue + 1 >= levelQueues.size()) {
				if (levelQueues.size() < levels) {
					levelQueues.add(new LinkedList<>());
					processLevelMap.put(readyId, indexQueue + 1);
				}
				levelQueues.get(levelQueues.size() - 1).addLast(ready);
			} else {
				processLevelMap.put(readyId, indexQueue + 1);
				levelQueues.get(indexQueue + 1).addLast(ready);
			}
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
		ArrayList<SimulatedProcess> ready = new ArrayList<>(size() + levelQueues.size());
		for (int i = 0; i < levelQueues.size(); i++) {
			LinkedList<PCB> queue = levelQueues.get(i);
			ready.add(new SimulatedProcess("Queue of level " + i, -1, -1, 1));
			for (PCB pcb : queue) {
				ready.add(pcb.getSimulatedProcess());
			}
		}
		return ready;
	}

	@Override
	public String toString() {
		return "Multilevel Feedback";
	}
}
