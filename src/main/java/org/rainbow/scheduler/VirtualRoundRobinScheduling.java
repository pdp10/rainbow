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
 * <b>Virtual Round Robin (VRR)</b> scheduler (William Stallings, <i>Operating Systems</i>).
 * <p>
 * Eliminates classic Round Robin's bias against I/O-bound and resource-blocking processes:
 * when a process blocks on a resource before consuming its full quantum, its unused remaining
 * ticks are recorded and upon wakeup it enters a high-priority <b>auxiliary queue</b>.
 * The dispatcher always drains the auxiliary queue first for each process's saved remainder
 * before dispatching full-quantum tasks from the standard ready queue.
 */
public class VirtualRoundRobinScheduling extends TimeSharing implements Interactive {

	private static final long serialVersionUID = -5401L;

	/** Standard FIFO ready queue for full-quantum processes. */
	private final LinkedList<PCB> readyQueue = new LinkedList<PCB>();
	/** Priority auxiliary queue for processes returning from resource wait with leftover quantum. */
	private final LinkedList<PCB> auxiliaryQueue = new LinkedList<PCB>();
	/** Remaining unused quantum saved per process upon blocking. */
	private final Map<PCB, Integer> savedRemainder = new IdentityHashMap<PCB, Integer>();
	/** Scheduler dispatcher bridge. */
	private ProcessDispatcherInterface dispatcher;
	/** Previously executed process control block. */
	private PCB lastRun;
	/** Active quantum allowance for the currently dispatched process. */
	private int currentAllowance = 1;
	/** Human-readable trace note for the latest dispatch decision. */
	private String lastNote = "";

	/**
	 * Creates a Virtual Round Robin scheduler with base quantum {@code timeSlice}.
	 *
	 * @param timeSlice base round-robin quantum in ticks
	 */
	public VirtualRoundRobinScheduling(int timeSlice) {
		super(Math.max(1, timeSlice));
	}

	@Override
	public void setProcessDispatcherInterface(ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
	}

	@Override
	public void onWakeup(PCB woken) {
		if (woken == null) {
			return;
		}
		Integer rem = savedRemainder.get(woken);
		if (rem != null && rem.intValue() > 0 && rem.intValue() < getTimeSlice()) {
			if (!auxiliaryQueue.contains(woken)) {
				auxiliaryQueue.addLast(woken);
			}
			return;
		}
		savedRemainder.remove(woken);
		insert(woken);
	}

	@Override
	public void insert(PCB ready) {
		if (ready == null) {
			return;
		}
		if (!readyQueue.contains(ready) && !auxiliaryQueue.contains(ready)) {
			readyQueue.addLast(ready);
		}
	}

	@Override
	public PCB extract() {
		if (!auxiliaryQueue.isEmpty()) {
			PCB aux = auxiliaryQueue.removeFirst();
			int rem = savedRemainder.getOrDefault(aux, getTimeSlice());
			savedRemainder.remove(aux);
			currentAllowance = Math.max(1, Math.min(getTimeSlice(), rem));
			lastNote = "VRR auxiliary queue (leftover quantum=" + currentAllowance + "t)";
			return aux;
		}
		if (readyQueue.isEmpty()) {
			return null;
		}
		PCB next = readyQueue.removeFirst();
		currentAllowance = getTimeSlice();
		lastNote = "VRR ready queue (full quantum=" + currentAllowance + "t)";
		return next;
	}

	@Override
	public PCB peekReady() {
		if (!auxiliaryQueue.isEmpty()) {
			return auxiliaryQueue.getFirst();
		}
		return readyQueue.isEmpty() ? null : readyQueue.getFirst();
	}

	@Override
	public State execute(int time) {
		PCB running = dispatcher.getCurrentPcb();
		if (!running.equals(lastRun)) {
			reset();
		}
		int remainingSlice = Math.max(1, currentAllowance - getTick());
		int executionTime = Math.min(remainingSlice, time);
		setTick(getTick() + executionTime);
		State state = dispatcher.increaseSchedulerTime(executionTime);

		if (running.getRemainingTime() == 0) {
			savedRemainder.remove(running);
			reset();
		} else if (getTick() >= currentAllowance) {
			savedRemainder.remove(running);
			dispatcher.removeCurrentPcb();
			readyQueue.addLast(running);
			reset();
		} else {
			// If this process blocks before consuming its quantum, remember leftover ticks
			savedRemainder.put(running, currentAllowance - getTick());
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
		return auxiliaryQueue.size() + readyQueue.size();
	}

	@Override
	public ArrayList<SimulatedProcess> getReadyQueue() {
		ArrayList<SimulatedProcess> out = new ArrayList<SimulatedProcess>(size());
		for (PCB p : auxiliaryQueue) {
			out.add(p.getSimulatedProcess());
		}
		for (PCB p : readyQueue) {
			out.add(p.getSimulatedProcess());
		}
		return out;
	}

	@Override
	public String toString() {
		return "Virtual Round Robin (VRR)";
	}
}
