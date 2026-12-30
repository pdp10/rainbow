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
import java.util.LinkedList;
import org.rainbow.data.PCB;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;

/**
 * <b>SLO-Aware ML Inference (Clockwork / EDF + Overload Deferral)</b> scheduler
 * for latency-critical AI serving pipelines under bursty load.
 * <p>
 * Classifies runnable inference requests at the current tick {@code t}:
 * <ol>
 * <li><b>Feasible SLO requests</b> ({@code hasExplicitDeadline && t + remainingTime <= deadline}):
 *     scheduled by Earliest SLO Deadline First (EDF) to maximize SLO attainment %.</li>
 * <li><b>Best-effort requests</b> (no explicit SLO deadline): executed once feasible SLO traffic clears.</li>
 * <li><b>Infeasible / overdue SLO requests</b> ({@code t + remainingTime > deadline}):
 *     deferred behind feasible SLO traffic to prevent cascading domino misses across healthy requests.</li>
 * </ol>
 */
public class SLOAwareInferenceScheduling implements Interactive, Preemptive {

	private static final long serialVersionUID = -5123L;

	private static final int GROUP_BOOSTED = 0;
	private static final int GROUP_FEASIBLE_SLO = 1;
	private static final int GROUP_BEST_EFFORT = 2;
	private static final int GROUP_INFEASIBLE_SLO = 3;

	private final LinkedList<PCB> readyQueue = new LinkedList<PCB>();
	private ProcessDispatcherInterface dispatcher;
	private String statusNote = "SLO-Aware Inference";

	private int nowTick() {
		return (dispatcher != null) ? dispatcher.getCurrentTime() : 0;
	}

	private int sloGroup(PCB pcb, int now) {
		if (pcb.getActivePriority() > pcb.getSimulatedProcess().getInitialPriority()) {
			return GROUP_BOOSTED;
		}
		SimulatedProcess sp = pcb.getSimulatedProcess();
		if (!sp.hasExplicitDeadline()) {
			return GROUP_BEST_EFFORT;
		}
		int deadline = sp.getEffectiveAbsoluteDeadline();
		return (now + pcb.getRemainingTime() <= deadline)
				? GROUP_FEASIBLE_SLO
				: GROUP_INFEASIBLE_SLO;
	}

	private Comparator<PCB> sloComparator(int now) {
		return (a, b) -> {
			int ga = sloGroup(a, now);
			int gb = sloGroup(b, now);
			if (ga != gb) {
				return Integer.compare(ga, gb);
			}
			if (ga == GROUP_FEASIBLE_SLO || ga == GROUP_INFEASIBLE_SLO) {
				int cmpDl = Integer.compare(
						a.getSimulatedProcess().getEffectiveAbsoluteDeadline(),
						b.getSimulatedProcess().getEffectiveAbsoluteDeadline());
				if (cmpDl != 0) {
					return cmpDl;
				}
			}
			int cmpPrio = Integer.compare(b.getActivePriority(), a.getActivePriority());
			if (cmpPrio != 0) {
				return cmpPrio;
			}
			return Integer.compare(a.getSimulatedProcess().getId(), b.getSimulatedProcess().getId());
		};
	}

	/** Creates an SLO-Aware ML Inference scheduler instance. */
	public SLOAwareInferenceScheduling() {
	}

	@Override
	public void setProcessDispatcherInterface(ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
	}

	@Override
	public boolean shouldPreempt(PCB candidate, PCB running) {
		if (candidate == null || running == null) {
			return false;
		}
		return sloComparator(nowTick()).compare(candidate, running) < 0;
	}

	@Override
	public boolean isHigherUrgency(PCB candidate, PCB running) {
		return shouldPreempt(candidate, running);
	}

	@Override
	public void insert(PCB ready) {
		if (ready == null) {
			return;
		}
		int now = nowTick();
		PCB running = (dispatcher != null) ? dispatcher.getCurrentPcb() : null;
		if (running != null && shouldPreempt(ready, running) && dispatcher.canPreemptCurrent(ready)) {
			dispatcher.preemptCurrentPcb();
			if (!readyQueue.contains(running)) {
				readyQueue.addFirst(running);
			}
		}
		if (!readyQueue.contains(ready)) {
			readyQueue.addLast(ready);
		}
		readyQueue.sort(sloComparator(now));
	}

	@Override
	public PCB extract() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		int now = nowTick();
		readyQueue.sort(sloComparator(now));
		PCB chosen = readyQueue.removeFirst();
		int deferred = 0;
		for (PCB p : readyQueue) {
			if (sloGroup(p, now) == GROUP_INFEASIBLE_SLO) {
				deferred++;
			}
		}
		if (deferred > 0) {
			statusNote = "SLO-Aware: protecting feasible SLO (" + chosen.getSimulatedProcess().getName()
					+ "), deferred " + deferred + " infeasible job(s)";
		} else {
			statusNote = "SLO-Aware EDF: " + chosen.getSimulatedProcess().getName();
		}
		return chosen;
	}

	@Override
	public PCB peekReady() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		readyQueue.sort(sloComparator(nowTick()));
		return readyQueue.getFirst();
	}

	@Override
	public void refreshPriority(PCB pcb, int oldPriority) {
		if (pcb != null && readyQueue.contains(pcb)) {
			readyQueue.sort(sloComparator(nowTick()));
		}
	}

	@Override
	public State execute(int time) {
		return dispatcher.increaseSchedulerTime(time);
	}

	@Override
	public String getStatusNote() {
		return statusNote;
	}

	@Override
	public int size() {
		return readyQueue.size();
	}

	@Override
	public ArrayList<SimulatedProcess> getReadyQueue() {
		readyQueue.sort(sloComparator(nowTick()));
		ArrayList<SimulatedProcess> ready = new ArrayList<SimulatedProcess>(readyQueue.size());
		for (PCB p : readyQueue) {
			ready.add(p.getSimulatedProcess());
		}
		return ready;
	}

	@Override
	public String toString() {
		return "AI SLO-Aware Inference (Clockwork)";
	}
}
