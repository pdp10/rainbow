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
 * <b>FreeBSD ULE Interactive Scheduler</b> ({@code sys/kern/sched_ule.c}).
 * <p>
 * Computes an interactivity score ({@code 0..100}, lower = more interactive) from the ratio
 * of each thread's sleep/blocked time to its CPU run time. Threads scoring below
 * {@code INTERACT_THRESH = 30} are dispatched in the high-priority interactive band and
 * preempt CPU-bound batch threads; CPU-heavy threads decay smoothly across timeshare priorities.
 */
public class FreeBSDULEScheduling extends TimeSharing implements Interactive, Preemptive {

	private static final long serialVersionUID = -5301L;
	private static final int INTERACT_THRESH = 30;

	private final LinkedList<PCB> readyQueue = new LinkedList<PCB>();
	private final Map<PCB, Integer> runTicks = new IdentityHashMap<PCB, Integer>();
	private final Map<PCB, Integer> sleepTicks = new IdentityHashMap<PCB, Integer>();
	private final Map<PCB, Integer> lastSeenTick = new IdentityHashMap<PCB, Integer>();
	private ProcessDispatcherInterface dispatcher;
	private PCB lastRun;
	private boolean preemptedDuringExecute = false;
	private String lastNote = "";

	/**
	 * Creates a FreeBSD ULE scheduler with base timeshare quantum {@code timeSlice}.
	 *
	 * @param timeSlice base timeshare quantum in ticks
	 */
	public FreeBSDULEScheduling(int timeSlice) {
		super(Math.max(1, timeSlice));
	}

	@Override
	public void setProcessDispatcherInterface(ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
	}

	private int now() {
		return (dispatcher != null) ? dispatcher.getCurrentTime() : 0;
	}

	/**
	 * Computes FreeBSD ULE interactivity score in {@code [0, 100]} (lower = more interactive).
	 *
	 * @param pcb target process control block
	 * @return interactivity score
	 */
	public int interactivityScore(PCB pcb) {
		int run = runTicks.getOrDefault(pcb, 0);
		int slp = sleepTicks.getOrDefault(pcb, 0);
		if (run == 0 && slp == 0) {
			return 20;
		}
		if (slp > run) {
			return Math.max(0, (50 * run) / Math.max(1, slp));
		}
		return Math.min(100, 100 - (50 * slp) / Math.max(1, run));
	}

	private int effectiveRank(PCB pcb) {
		int score = interactivityScore(pcb);
		int base = pcb.getSimulatedProcess().getInitialPriority();
		int boost = (score <= INTERACT_THRESH) ? (INTERACT_THRESH - score) : -(score - INTERACT_THRESH) / 3;
		int effective = Math.max(-50, Math.min(50, base + boost));
		pcb.setActivePriority(effective);
		return effective;
	}

	private final Comparator<PCB> uleOrder = (a, b) -> {
		boolean ia = interactivityScore(a) <= INTERACT_THRESH;
		boolean ib = interactivityScore(b) <= INTERACT_THRESH;
		if (ia != ib) {
			return ia ? -1 : 1;
		}
		int cmpRank = Integer.compare(effectiveRank(b), effectiveRank(a));
		if (cmpRank != 0) {
			return cmpRank;
		}
		return Integer.compare(a.getSimulatedProcess().getId(), b.getSimulatedProcess().getId());
	};

	private void recordSleepCredit(PCB pcb) {
		Integer prev = lastSeenTick.get(pcb);
		int t = now();
		if (prev != null && t > prev.intValue()) {
			sleepTicks.merge(pcb, t - prev.intValue(), Integer::sum);
		}
		lastSeenTick.put(pcb, t);
	}

	@Override
	public boolean shouldPreempt(PCB candidate, PCB running) {
		int candScore = interactivityScore(candidate);
		int runScore = interactivityScore(running);
		if (candScore <= INTERACT_THRESH && runScore > INTERACT_THRESH) {
			return true;
		}
		return effectiveRank(candidate) > effectiveRank(running);
	}

	@Override
	public void insert(PCB ready) {
		if (ready == null) {
			return;
		}
		recordSleepCredit(ready);
		effectiveRank(ready);
		PCB running = (dispatcher != null) ? dispatcher.getCurrentPcb() : null;
		if (running != null && shouldPreempt(ready, running) && dispatcher.canPreemptCurrent(ready)) {
			preemptedDuringExecute = true;
			dispatcher.preemptCurrentPcb();
			readyQueue.add(running);
		}
		readyQueue.add(ready);
		readyQueue.sort(uleOrder);
	}

	@Override
	public PCB extract() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		readyQueue.sort(uleOrder);
		PCB next = readyQueue.removeFirst();
		int score = interactivityScore(next);
		lastNote = (score <= INTERACT_THRESH)
				? "ULE interactive band (score=" + score + ")"
				: "ULE timeshare band (score=" + score + ")";
		return next;
	}

	@Override
	public PCB peekReady() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		readyQueue.sort(uleOrder);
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
		runTicks.merge(running, executionTime, Integer::sum);
		setTick(getTick() + executionTime);
		State state = dispatcher.increaseSchedulerTime(executionTime);
		lastSeenTick.put(running, now());
		effectiveRank(running);

		if (getTick() == getTimeSlice() && running.getRemainingTime() != 0) {
			dispatcher.removeCurrentPcb();
			if (!preemptedDuringExecute) {
				readyQueue.add(running);
				readyQueue.sort(uleOrder);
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
		return "FreeBSD ULE (Interactive)";
	}
}
