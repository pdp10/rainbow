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
 * <b>MINIX 3 Microkernel Scheduler</b> (Tanenbaum &amp; Woodhull, {@code NR_SCHED_QUEUES = 16}).
 * <p>
 * Maintains 16 strict-priority round-robin queues ({@code Q0} highest for kernel/driver servers
 * through {@code Q15} idle). Processes consuming a full quantum demote one queue level toward
 * {@code Q14}; a periodic {@code sched} server balance timer re-boosts demoted processes one
 * level back toward their base queue to prevent starvation.
 */
public class Minix3Scheduling extends TimeSharing implements Interactive, Preemptive {

	private static final long serialVersionUID = -5302L;
	private static final int NUM_QUEUES = 16;

	@SuppressWarnings("unchecked")
	private final LinkedList<PCB>[] queues = new LinkedList[NUM_QUEUES];
	private final Map<PCB, Integer> currentQueue = new IdentityHashMap<PCB, Integer>();
	private final Map<PCB, Integer> baseQueue = new IdentityHashMap<PCB, Integer>();
	private ProcessDispatcherInterface dispatcher;
	private PCB lastRun;
	private int nextBalanceTick;
	private final int balanceInterval;
	private boolean preemptedDuringExecute = false;
	private String lastNote = "";

	/**
	 * Creates a MINIX 3 16-level microkernel scheduler with quantum {@code timeSlice}.
	 *
	 * @param timeSlice round-robin quantum per queue level in ticks
	 */
	public Minix3Scheduling(int timeSlice) {
		super(Math.max(1, timeSlice));
		for (int i = 0; i < NUM_QUEUES; i++) {
			queues[i] = new LinkedList<PCB>();
		}
		this.balanceInterval = Math.max(8, getTimeSlice() * 4);
		this.nextBalanceTick = this.balanceInterval;
	}

	@Override
	public void setProcessDispatcherInterface(ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
	}

	private int initialQueueFor(PCB pcb) {
		// Map Rainbow priority [-20..30] into MINIX queue [15..0] (0 = highest server tier)
		int p = pcb.getSimulatedProcess().getInitialPriority();
		int q = 10 - (p / 3);
		return Math.max(0, Math.min(NUM_QUEUES - 1, q));
	}

	private int queueOf(PCB pcb) {
		Integer q = currentQueue.get(pcb);
		if (q == null) {
			int init = initialQueueFor(pcb);
			baseQueue.put(pcb, init);
			currentQueue.put(pcb, init);
			syncActivePriority(pcb, init);
			return init;
		}
		return q.intValue();
	}

	private static void syncActivePriority(PCB pcb, int minixQueue) {
		// Higher Rainbow activePriority corresponds to lower MINIX queue index (Q0 -> 15, Q15 -> 0)
		pcb.setActivePriority((NUM_QUEUES - 1) - minixQueue);
	}

	private void maybeRunSchedBalance() {
		int now = (dispatcher != null) ? dispatcher.getCurrentTime() : 0;
		if (now < nextBalanceTick) {
			return;
		}
		nextBalanceTick = now + balanceInterval;
		for (int q = 1; q < NUM_QUEUES; q++) {
			if (queues[q].isEmpty()) {
				continue;
			}
			LinkedList<PCB> snapshot = new LinkedList<PCB>(queues[q]);
			for (PCB p : snapshot) {
				int targetBase = baseQueue.getOrDefault(p, q);
				if (q > targetBase) {
					queues[q].remove(p);
					int boosted = q - 1;
					currentQueue.put(p, boosted);
					syncActivePriority(p, boosted);
					queues[boosted].addLast(p);
				}
			}
		}
	}

	@Override
	public boolean shouldPreempt(PCB candidate, PCB running) {
		return queueOf(candidate) < queueOf(running);
	}

	@Override
	public void insert(PCB ready) {
		if (ready == null) {
			return;
		}
		int q = queueOf(ready);
		PCB running = (dispatcher != null) ? dispatcher.getCurrentPcb() : null;
		if (running != null && shouldPreempt(ready, running) && dispatcher.canPreemptCurrent(ready)) {
			preemptedDuringExecute = true;
			dispatcher.preemptCurrentPcb();
			queues[queueOf(running)].addLast(running);
		}
		queues[q].addLast(ready);
	}

	@Override
	public PCB extract() {
		maybeRunSchedBalance();
		for (int q = 0; q < NUM_QUEUES; q++) {
			if (!queues[q].isEmpty()) {
				PCB next = queues[q].removeFirst();
				lastNote = "MINIX Q" + q + " (0=sys, 15=idle)";
				return next;
			}
		}
		return null;
	}

	@Override
	public PCB peekReady() {
		for (int q = 0; q < NUM_QUEUES; q++) {
			if (!queues[q].isEmpty()) {
				return queues[q].getFirst();
			}
		}
		return null;
	}

	@Override
	public State execute(int time) {
		preemptedDuringExecute = false;
		PCB running = dispatcher.getCurrentPcb();
		if (!running.equals(lastRun)) {
			reset();
		}
		int remainingSlice = getTimeSlice() - getTick();
		int executionTime = Math.min(remainingSlice, time);
		setTick(getTick() + executionTime);
		State state = dispatcher.increaseSchedulerTime(executionTime);

		if (getTick() == getTimeSlice() && running.getRemainingTime() != 0) {
			dispatcher.removeCurrentPcb();
			if (!preemptedDuringExecute) {
				int curQ = queueOf(running);
				int nextQ = Math.min(NUM_QUEUES - 2, curQ + 1);
				currentQueue.put(running, nextQ);
				syncActivePriority(running, nextQ);
				queues[nextQ].addLast(running);
			}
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
		int total = 0;
		for (int q = 0; q < NUM_QUEUES; q++) {
			total += queues[q].size();
		}
		return total;
	}

	@Override
	public ArrayList<SimulatedProcess> getReadyQueue() {
		ArrayList<SimulatedProcess> out = new ArrayList<SimulatedProcess>();
		for (int q = 0; q < NUM_QUEUES; q++) {
			for (PCB p : queues[q]) {
				out.add(p.getSimulatedProcess());
			}
		}
		return out;
	}

	@Override
	public String toString() {
		return "MINIX 3 Microkernel (16-Level)";
	}
}
