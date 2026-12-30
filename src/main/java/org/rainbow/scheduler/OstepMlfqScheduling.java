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
 * <b>OSTEP Multilevel Feedback Queue with Periodic Boost</b> (Arpaci-Dusseau, <i>OSTEP</i> Ch. 8).
 * <p>
 * Implements all five canonical OSTEP MLFQ rules:
 * <ol>
 * <li>Strict priority ordering across queues ({@code Q0} highest through {@code Q(L-1)} lowest).</li>
 * <li>Round-robin scheduling within the same queue level.</li>
 * <li>New arrivals enter the topmost queue {@code Q0}.</li>
 * <li><b>Rule 4 (Anti-Gaming Allotment)</b>: cumulative CPU spent at a level is tracked across
 *     voluntary yields/blocks; once the level allotment expires, the job demotes one level.</li>
 * <li><b>Rule 5 (Periodic Priority Boost)</b>: every {@code S = max(10, timeSlice * 5)} ticks,
 *     all runnable jobs are boosted back to {@code Q0} with fresh allotment, preventing starvation.</li>
 * </ol>
 */
public class OstepMlfqScheduling extends TimeSharing implements Interactive, Preemptive {

	private static final long serialVersionUID = -5404L;

	/** Number of priority feedback levels (0 = highest). */
	private final int numLevels;
	/** Priority boost interval S in ticks (OSTEP Rule 5). */
	private final int boostInterval;
	/** Next simulation tick at which a global Rule 5 priority boost occurs. */
	private int nextBoostTick;
	/** Per-level FIFO ready queues. */
	@SuppressWarnings("unchecked")
	private final LinkedList<PCB>[] queues;
	/** Current MLFQ level for each tracked process. */
	private final Map<PCB, Integer> levelMap = new IdentityHashMap<PCB, Integer>();
	/** Cumulative CPU ticks spent by each process at its current level (OSTEP Rule 4). */
	private final Map<PCB, Integer> allotmentUsed = new IdentityHashMap<PCB, Integer>();
	/** Scheduler dispatcher bridge. */
	private ProcessDispatcherInterface dispatcher;
	/** Previously executed process control block. */
	private PCB lastRun;
	/** Flag tracking whether current execution was preempted mid-slice. */
	private boolean preemptedDuringExecute = false;
	/** Human-readable trace note for the latest dispatch decision. */
	private String lastNote = "";

	/**
	 * Creates an OSTEP MLFQ scheduler with base quantum {@code timeSlice} and {@code levels} tiers.
	 *
	 * @param timeSlice base quantum for {@code Q0} in ticks
	 * @param levels    number of feedback priority levels (at least 3)
	 */
	@SuppressWarnings("unchecked")
	public OstepMlfqScheduling(int timeSlice, int levels) {
		super(Math.max(1, timeSlice));
		this.numLevels = Math.max(3, Math.min(8, levels));
		this.queues = new LinkedList[this.numLevels];
		for (int i = 0; i < this.numLevels; i++) {
			this.queues[i] = new LinkedList<PCB>();
		}
		this.boostInterval = Math.max(10, getTimeSlice() * 5);
		this.nextBoostTick = this.boostInterval;
	}

	@Override
	public void setProcessDispatcherInterface(ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
	}

	private int levelOf(PCB pcb) {
		Integer lvl = levelMap.get(pcb);
		if (lvl == null) {
			levelMap.put(pcb, 0);
			allotmentUsed.put(pcb, 0);
			syncPriority(pcb, 0);
			return 0;
		}
		return lvl.intValue();
	}

	private int allotmentForLevel(int level) {
		return getTimeSlice() * (1 << Math.min(level, 3));
	}

	private void syncPriority(PCB pcb, int level) {
		pcb.setActivePriority((numLevels - 1) - level);
	}

	private void maybeBoostAll() {
		int now = (dispatcher != null) ? dispatcher.getCurrentTime() : 0;
		if (now < nextBoostTick) {
			return;
		}
		nextBoostTick = now + boostInterval;
		for (int q = 1; q < numLevels; q++) {
			while (!queues[q].isEmpty()) {
				PCB p = queues[q].removeFirst();
				levelMap.put(p, 0);
				allotmentUsed.put(p, 0);
				syncPriority(p, 0);
				queues[0].addLast(p);
			}
		}
		for (PCB p : queues[0]) {
			allotmentUsed.put(p, 0);
		}
		lastNote = "OSTEP Rule 5 Priority Boost -> all ready jobs moved to Q0 (t=" + now + ")";
	}

	@Override
	public boolean shouldPreempt(PCB candidate, PCB running) {
		return levelOf(candidate) < levelOf(running);
	}

	@Override
	public void insert(PCB ready) {
		if (ready == null) {
			return;
		}
		maybeBoostAll();
		int lvl = levelOf(ready);
		PCB running = (dispatcher != null) ? dispatcher.getCurrentPcb() : null;
		if (running != null && shouldPreempt(ready, running) && dispatcher.canPreemptCurrent(ready)) {
			preemptedDuringExecute = true;
			dispatcher.preemptCurrentPcb();
			queues[levelOf(running)].addLast(running);
		}
		queues[lvl].addLast(ready);
	}

	@Override
	public PCB extract() {
		maybeBoostAll();
		for (int q = 0; q < numLevels; q++) {
			if (!queues[q].isEmpty()) {
				PCB next = queues[q].removeFirst();
				lastNote = "OSTEP MLFQ Q" + q + "/" + (numLevels - 1)
						+ " (allotment=" + allotmentUsed.getOrDefault(next, 0) + "/" + allotmentForLevel(q) + "t)";
				return next;
			}
		}
		return null;
	}

	@Override
	public PCB peekReady() {
		for (int q = 0; q < numLevels; q++) {
			if (!queues[q].isEmpty()) {
				return queues[q].getFirst();
			}
		}
		return null;
	}

	@Override
	public State execute(int time) {
		preemptedDuringExecute = false;
		maybeBoostAll();
		PCB running = dispatcher.getCurrentPcb();
		if (!running.equals(lastRun)) {
			reset();
		}
		int lvl = levelOf(running);
		int allot = allotmentForLevel(lvl);
		int used = allotmentUsed.getOrDefault(running, 0);
		int remainingAllot = Math.max(1, allot - used);
		int executionTime = Math.min(remainingAllot, Math.max(1, time));

		allotmentUsed.put(running, used + executionTime);
		setTick(getTick() + executionTime);
		State state = dispatcher.increaseSchedulerTime(executionTime);

		if (running.getRemainingTime() != 0 && allotmentUsed.getOrDefault(running, 0) >= allot) {
			dispatcher.removeCurrentPcb();
			if (!preemptedDuringExecute) {
				int nextLvl = Math.min(numLevels - 1, lvl + 1);
				levelMap.put(running, nextLvl);
				allotmentUsed.put(running, 0);
				syncPriority(running, nextLvl);
				queues[nextLvl].addLast(running);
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
		for (int q = 0; q < numLevels; q++) {
			total += queues[q].size();
		}
		return total;
	}

	@Override
	public ArrayList<SimulatedProcess> getReadyQueue() {
		ArrayList<SimulatedProcess> out = new ArrayList<SimulatedProcess>();
		for (int q = 0; q < numLevels; q++) {
			for (PCB p : queues[q]) {
				out.add(p.getSimulatedProcess());
			}
		}
		return out;
	}

	@Override
	public String toString() {
		return "MLFQ with Periodic Boost (OSTEP)";
	}
}
