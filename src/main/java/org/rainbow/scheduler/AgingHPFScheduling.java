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
 * <b>HPF with Aging (Starvation-Free CPU Priority)</b> (Silberschatz, <i>Operating System Concepts</i> Ch. 5).
 * <p>
 * Classic priority scheduling suffers from indefinite starvation when higher-priority processes arrive
 * continuously. This policy computes an effective dynamic priority for every waiting ready process:
 * {@code effectivePriority = basePriority + (waitedTicks / agingInterval)}, raising low-priority
 * processes steadily until they preempt and run, then resetting their aging bonus upon dispatch.
 */
public class AgingHPFScheduling extends TimeSharing implements Interactive, Preemptive {

	private static final long serialVersionUID = -5405L;

	/** Minimum base priority floor. */
	private final int minPriority;
	/** Maximum priority ceiling cap. */
	private final int maxPriority;
	/** Aging period in ticks for each +1 priority increment. */
	private final int agingInterval;
	/** Ready queue ordered by aged effective priority. */
	private final LinkedList<PCB> readyQueue = new LinkedList<PCB>();
	/** Simulation tick at which each ready process entered the ready queue. */
	private final Map<PCB, Integer> enqueueTick = new IdentityHashMap<PCB, Integer>();
	/** Scheduler dispatcher bridge. */
	private ProcessDispatcherInterface dispatcher;
	/** Previously executed process control block. */
	private PCB lastRun;
	/** Flag tracking whether current execution was preempted mid-slice. */
	private boolean preemptedDuringExecute = false;
	/** Human-readable trace note for the latest dispatch decision. */
	private String lastNote = "";

	/**
	 * Creates a starvation-free HPF-with-Aging scheduler.
	 *
	 * @param timeSlice   dispatch check quantum and aging step base in ticks
	 * @param minPriority minimum priority bound
	 * @param maxPriority maximum priority bound
	 */
	public AgingHPFScheduling(int timeSlice, int minPriority, int maxPriority) {
		super(Math.max(1, timeSlice));
		this.minPriority = minPriority;
		this.maxPriority = Math.max(minPriority, maxPriority);
		this.agingInterval = Math.max(2, getTimeSlice());
	}

	@Override
	public void setProcessDispatcherInterface(ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
	}

	private int now() {
		return (dispatcher != null) ? dispatcher.getCurrentTime() : 0;
	}

	/**
	 * Computes aged effective priority for {@code pcb} at the current simulation tick.
	 *
	 * @param pcb target process control block
	 * @return aged effective priority bounded by {@code [minPriority, maxPriority]}
	 */
	public int effectivePriority(PCB pcb) {
		int base = pcb.getSimulatedProcess().getInitialPriority();
		int active = pcb.getActivePriority();
		int effectiveBase = Math.max(base, active);
		Integer since = enqueueTick.get(pcb);
		int bonus = 0;
		if (since != null && now() > since.intValue()) {
			bonus = (now() - since.intValue()) / agingInterval;
		}
		return Math.max(minPriority, Math.min(maxPriority, effectiveBase + bonus));
	}

	/** Comparator favoring highest aged effective priority, tie-broken by oldest enqueue time. */
	private final Comparator<PCB> agingOrder = (a, b) -> {
		int cmp = Integer.compare(effectivePriority(b), effectivePriority(a));
		if (cmp != 0) {
			return cmp;
		}
		int ea = enqueueTick.getOrDefault(a, 0);
		int eb = enqueueTick.getOrDefault(b, 0);
		int cmpWait = Integer.compare(ea, eb);
		if (cmpWait != 0) {
			return cmpWait;
		}
		return Integer.compare(a.getSimulatedProcess().getId(), b.getSimulatedProcess().getId());
	};

	private void refreshReadyPriorities() {
		for (PCB p : readyQueue) {
			p.setActivePriority(effectivePriority(p));
		}
	}

	@Override
	public boolean shouldPreempt(PCB candidate, PCB running) {
		return effectivePriority(candidate) > effectivePriority(running);
	}

	@Override
	public void insert(PCB ready) {
		if (ready == null) {
			return;
		}
		enqueueTick.put(ready, now());
		PCB running = (dispatcher != null) ? dispatcher.getCurrentPcb() : null;
		if (running != null && shouldPreempt(ready, running) && dispatcher.canPreemptCurrent(ready)) {
			preemptedDuringExecute = true;
			dispatcher.preemptCurrentPcb();
			enqueueTick.put(running, now());
			readyQueue.add(running);
		}
		readyQueue.add(ready);
		readyQueue.sort(agingOrder);
	}

	@Override
	public PCB extract() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		refreshReadyPriorities();
		readyQueue.sort(agingOrder);
		PCB next = readyQueue.removeFirst();
		int eff = effectivePriority(next);
		int base = next.getSimulatedProcess().getInitialPriority();
		int waited = Math.max(0, now() - enqueueTick.getOrDefault(next, now()));
		enqueueTick.remove(next);
		next.setActivePriority(Math.max(base, eff));
		lastNote = "HPF-Aging effPrio=" + eff + " (base=" + base + ", waited=" + waited + "t)";
		return next;
	}

	@Override
	public PCB peekReady() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		refreshReadyPriorities();
		readyQueue.sort(agingOrder);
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
		int executionTime = Math.min(remainingSlice, Math.max(1, time));
		setTick(getTick() + executionTime);
		State state = dispatcher.increaseSchedulerTime(executionTime);

		if (running.getRemainingTime() != 0 && getTick() >= getTimeSlice()) {
			refreshReadyPriorities();
			// Reset running process back toward its base priority (unless boosted by ICPP/PI)
			PCB top = peekReady();
			if (top != null && effectivePriority(top) > running.getSimulatedProcess().getInitialPriority()) {
				dispatcher.removeCurrentPcb();
				if (!preemptedDuringExecute) {
					running.setActivePriority(running.getSimulatedProcess().getInitialPriority());
					enqueueTick.put(running, now());
					readyQueue.add(running);
					readyQueue.sort(agingOrder);
				}
				reset();
				return state;
			}
			reset();
		}
		lastRun = running;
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
		return "HPF with Aging (Starvation-Free)";
	}
}
