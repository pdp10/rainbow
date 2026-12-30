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
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedList;
import java.util.Map;
import org.rainbow.data.PCB;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;

/**
 * <b>Stride Scheduling</b> (Waldspurger &amp; Weihl, 1995 — deterministic proportional-share).
 * <p>
 * Each process receives {@code tickets} proportional to its priority (or explicit {@code runtimeBudget}),
 * yielding a deterministic stride {@code S = 100000 / tickets}. The scheduler always dispatches
 * the runnable process with the lowest accumulated {@code pass} value and increments
 * {@code pass += stride * ticks} upon execution.
 */
public class StrideScheduling extends TimeSharing implements Interactive, Preemptive {

	private static final long serialVersionUID = -5303L;
	private static final long STRIDE_CONSTANT = 100_000L;

	private final LinkedList<PCB> readyQueue = new LinkedList<PCB>();
	private final Map<PCB, Long> passMap = new IdentityHashMap<PCB, Long>();
	private ProcessDispatcherInterface dispatcher;
	private PCB lastRun;
	private long globalMinPass = 0L;
	private boolean preemptedDuringExecute = false;
	private String lastNote = "";

	/**
	 * Creates a Stride scheduler with quantum {@code timeSlice}.
	 *
	 * @param timeSlice dispatch quantum in ticks
	 */
	public StrideScheduling(int timeSlice) {
		super(Math.max(1, timeSlice));
	}

	@Override
	public void setProcessDispatcherInterface(ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
	}

	/**
	 * Computes ticket count for {@code pcb} (uses explicit {@code runtimeBudget} if configured,
	 * otherwise {@code max(1, activePriority + 21)}).
	 *
	 * @param pcb process control block
	 * @return positive ticket count
	 */
	public static int ticketsFor(PCB pcb) {
		int budget = pcb.getSimulatedProcess().getRuntimeBudget();
		if (budget > 0) {
			return budget;
		}
		return Math.max(1, pcb.getActivePriority() + 21);
	}

	private static long strideFor(PCB pcb) {
		return Math.max(1L, STRIDE_CONSTANT / ticketsFor(pcb));
	}

	private long passOf(PCB pcb) {
		return passMap.computeIfAbsent(pcb, k -> globalMinPass);
	}

	private final Comparator<PCB> strideOrder = (a, b) -> {
		int cmp = Long.compare(passOf(a), passOf(b));
		if (cmp != 0) {
			return cmp;
		}
		return Integer.compare(a.getSimulatedProcess().getId(), b.getSimulatedProcess().getId());
	};

	private void refreshGlobalMinPass(PCB running) {
		long min = Long.MAX_VALUE;
		if (running != null && running.getRemainingTime() > 0) {
			min = Math.min(min, passOf(running));
		}
		for (PCB p : readyQueue) {
			min = Math.min(min, passOf(p));
		}
		if (min != Long.MAX_VALUE && min > globalMinPass) {
			globalMinPass = min;
		}
	}

	@Override
	public boolean shouldPreempt(PCB candidate, PCB running) {
		return passOf(candidate) < passOf(running);
	}

	@Override
	public void insert(PCB ready) {
		if (ready == null) {
			return;
		}
		long p = passOf(ready);
		if (p < globalMinPass) {
			passMap.put(ready, globalMinPass);
		}
		PCB running = (dispatcher != null) ? dispatcher.getCurrentPcb() : null;
		if (running != null && shouldPreempt(ready, running) && dispatcher.canPreemptCurrent(ready)) {
			preemptedDuringExecute = true;
			dispatcher.preemptCurrentPcb();
			readyQueue.add(running);
		}
		readyQueue.add(ready);
		readyQueue.sort(strideOrder);
	}

	@Override
	public PCB extract() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		readyQueue.sort(strideOrder);
		PCB next = readyQueue.removeFirst();
		lastNote = "tickets=" + ticketsFor(next) + ", pass=" + passOf(next);
		return next;
	}

	@Override
	public PCB peekReady() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		readyQueue.sort(strideOrder);
		return readyQueue.getFirst();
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
		passMap.put(running, passOf(running) + strideFor(running) * executionTime);
		setTick(getTick() + executionTime);
		State state = dispatcher.increaseSchedulerTime(executionTime);
		refreshGlobalMinPass(running.getRemainingTime() > 0 ? running : null);

		if (getTick() == getTimeSlice() && running.getRemainingTime() != 0) {
			dispatcher.removeCurrentPcb();
			if (!preemptedDuringExecute) {
				readyQueue.add(running);
				readyQueue.sort(strideOrder);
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
		return "Stride Scheduling (Proportional Share)";
	}
}
