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
 * <b>Deadline-Monotonic Scheduling (DMS)</b> static fixed-priority preemptive scheduler
 * (Leung &amp; Whitehead / Audsley), standard for constrained-deadline hard real-time
 * automotive ECUs (OSEK/VDX, AUTOSAR OS, ISO 26262) and certifiable avionics (DO-178C).
 * <p>
 * Assigns static priority inversely to each task's configured relative {@code deadline}
 * (shorter relative deadline = strictly higher static priority, falling back to {@code period}
 * then {@code initialPriority}). Unlike dynamic EDF, task priorities remain fixed across job
 * releases while still honoring ICPP / Priority Inheritance lock-protocol elevations.
 */
public class DeadlineMonotonicScheduling implements Interactive, Preemptive {

	private static final int DEADLINE_SCORE_BASE = 100_000;

	private final LinkedList<PCB> readyQueue = new LinkedList<>();
	private ProcessDispatcherInterface dispatcher;

	private final Comparator<PCB> dmsOrder = (a, b) -> {
		int cmp = Integer.compare(effectiveDmScore(b), effectiveDmScore(a));
		if (cmp != 0) {
			return cmp;
		}
		cmp = Integer.compare(b.getActivePriority(), a.getActivePriority());
		if (cmp != 0) {
			return cmp;
		}
		return Integer.compare(a.getSimulatedProcess().getId(), b.getSimulatedProcess().getId());
	};

	/** Creates a Deadline-Monotonic Scheduling policy instance. */
	public DeadlineMonotonicScheduling() {
	}

	@Override
	public void setProcessDispatcherInterface(ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
	}

	private static int baseDmScore(SimulatedProcess sp) {
		if (sp.hasExplicitDeadline()) {
			return DEADLINE_SCORE_BASE - sp.getRelativeDeadline();
		}
		if (sp.getPeriod() > 0) {
			return DEADLINE_SCORE_BASE - sp.getPeriod();
		}
		return sp.getInitialPriority();
	}

	private int effectiveDmScore(PCB pcb) {
		SimulatedProcess sp = pcb.getSimulatedProcess();
		int score = baseDmScore(sp);
		int activePrio = pcb.getActivePriority();
		if (activePrio > sp.getInitialPriority()) {
			int inheritedScore = score;
			HashMap<Integer, PCB> table = (dispatcher != null) ? dispatcher.getPcbTable() : null;
			boolean matchedHigher = false;
			if (table != null) {
				for (PCB other : table.values()) {
					if (other != pcb && other.getSimulatedProcess().getInitialPriority() <= activePrio) {
						int otherBase = baseDmScore(other.getSimulatedProcess());
						if (otherBase > inheritedScore) {
							inheritedScore = otherBase;
							matchedHigher = true;
						}
					}
				}
			}
			if (!matchedHigher && activePrio > 0) {
				inheritedScore = Math.max(inheritedScore, DEADLINE_SCORE_BASE + activePrio);
			}
			return inheritedScore;
		}
		return score;
	}

	@Override
	public boolean shouldPreempt(PCB candidate, PCB running) {
		int cScore = effectiveDmScore(candidate);
		int rScore = effectiveDmScore(running);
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
		readyQueue.sort(dmsOrder);
	}

	@Override
	public PCB extract() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		readyQueue.sort(dmsOrder);
		return readyQueue.removeFirst();
	}

	@Override
	public PCB peekReady() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		readyQueue.sort(dmsOrder);
		return readyQueue.getFirst();
	}

	@Override
	public void refreshPriority(PCB pcb, int oldPriority) {
		if (pcb != null && readyQueue.contains(pcb)) {
			readyQueue.sort(dmsOrder);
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
		return proc.hasExplicitDeadline()
				? (SRP_DEADLINE_LEVEL_BASE - proc.getRelativeDeadline())
				: proc.getInitialPriority();
	}

	@Override
	public String toString() {
		return "Deadline-Monotonic (DMS)";
	}
}
