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
import java.util.HashMap;
import java.util.LinkedList;
import org.rainbow.data.PCB;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;

/**
 * <b>Rate-Monotonic Scheduling (RMS / RMA)</b> fixed-priority preemptive hard real-time scheduler
 * (Liu &amp; Layland, 1973), widely used in NASA spacecraft (VxWorks / RTEMS), avionics, and
 * automotive control systems.
 * <p>
 * Periodic tasks ({@code period > 0}) receive static preemptive priorities strictly inversely
 * proportional to their activation period (shorter period = higher priority). Aperiodic tasks
 * without a period fall back below periodic tasks ordered by {@code activePriority}. Dynamic
 * lock-protocol elevations (ICPP / Priority Inheritance / AutoBoost) propagate cleanly into
 * effective RMS rank so boosted lock holders cannot be preempted by intermediate-rate tasks.
 */
public class RateMonotonicScheduling implements Interactive, Preemptive {

	private static final int PERIOD_SCORE_BASE = 100_000;

	private final LinkedList<PCB> readyQueue = new LinkedList<>();
	private ProcessDispatcherInterface dispatcher;

	private final Comparator<PCB> rmsOrder = (a, b) -> {
		int cmp = Integer.compare(effectiveRmScore(b), effectiveRmScore(a));
		if (cmp != 0) {
			return cmp;
		}
		cmp = Integer.compare(b.getActivePriority(), a.getActivePriority());
		if (cmp != 0) {
			return cmp;
		}
		return Integer.compare(a.getSimulatedProcess().getId(), b.getSimulatedProcess().getId());
	};

	/** Creates a Rate-Monotonic Scheduling policy instance. */
	public RateMonotonicScheduling() {
	}

	@Override
	public void setProcessDispatcherInterface(ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
	}

	private static int baseRmScore(SimulatedProcess sp) {
		if (sp.getPeriod() > 0) {
			return PERIOD_SCORE_BASE - sp.getPeriod();
		}
		return sp.getInitialPriority();
	}

	private int effectiveRmScore(PCB pcb) {
		SimulatedProcess sp = pcb.getSimulatedProcess();
		int score = baseRmScore(sp);
		int activePrio = pcb.getActivePriority();
		if (activePrio > sp.getInitialPriority()) {
			int inheritedScore = score;
			HashMap<Integer, PCB> table = (dispatcher != null) ? dispatcher.getPcbTable() : null;
			boolean matchedHigher = false;
			if (table != null) {
				for (PCB other : table.values()) {
					if (other != pcb && other.getSimulatedProcess().getInitialPriority() <= activePrio) {
						int otherBase = baseRmScore(other.getSimulatedProcess());
						if (otherBase > inheritedScore) {
							inheritedScore = otherBase;
							matchedHigher = true;
						}
					}
				}
			}
			if (!matchedHigher && activePrio > 0) {
				inheritedScore = Math.max(inheritedScore, PERIOD_SCORE_BASE + activePrio);
			}
			return inheritedScore;
		}
		return score;
	}

	@Override
	public boolean shouldPreempt(PCB candidate, PCB running) {
		int cScore = effectiveRmScore(candidate);
		int rScore = effectiveRmScore(running);
		if (cScore != rScore) {
			return cScore > rScore;
		}
		return candidate.getActivePriority() > running.getActivePriority();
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
		PCB running = (dispatcher != null) ? dispatcher.getCurrentPcb() : null;
		if (running != null && shouldPreempt(ready, running) && dispatcher.canPreemptCurrent(ready)) {
			dispatcher.preemptCurrentPcb();
			readyQueue.addFirst(running);
		}
		readyQueue.addLast(ready);
		readyQueue.sort(rmsOrder);
	}

	@Override
	public PCB extract() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		readyQueue.sort(rmsOrder);
		return readyQueue.removeFirst();
	}

	@Override
	public PCB peekReady() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		readyQueue.sort(rmsOrder);
		return readyQueue.getFirst();
	}

	@Override
	public void refreshPriority(PCB pcb, int oldPriority) {
		if (pcb != null && readyQueue.contains(pcb)) {
			readyQueue.sort(rmsOrder);
		}
	}

	@Override
	public State execute(int time) {
		return dispatcher.increaseSchedulerTime(time);
	}

	@Override
	public int size() {
		return readyQueue.size();
	}

	@Override
	public ArrayList<SimulatedProcess> getReadyQueue() {
		ArrayList<SimulatedProcess> ready = new ArrayList<>(readyQueue.size());
		for (PCB p : readyQueue) {
			ready.add(p.getSimulatedProcess());
		}
		return ready;
	}

	@Override
	public int preemptionLevel(SimulatedProcess proc) {
		if (proc == null) {
			return Integer.MIN_VALUE;
		}
		return (proc.getPeriod() > 0)
				? (SRP_DEADLINE_LEVEL_BASE - proc.getPeriod())
				: proc.getInitialPriority();
	}

	@Override
	public String toString() {
		return "Rate-Monotonic (RMS)";
	}
}
