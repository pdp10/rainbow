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
 * <b>Least Laxity First (LLF / Least Slack Time First)</b> dynamic preemptive real-time scheduler.
 * <p>
 * At every simulation tick {@code t}, computes each task's instantaneous slack/laxity:
 * {@code laxity(p, t) = (effectiveAbsoluteDeadline(p) - t) - remainingTime(p)}.
 * Because waiting tasks lose {@code 1} tick of laxity per tick while the running task's laxity
 * stays constant, LLF re-evaluates slack tick-by-tick and preempts whenever a ready task
 * develops strictly smaller laxity than the currently running task.
 */
public class LeastLaxityFirstScheduling implements Interactive, Preemptive {

	private final LinkedList<PCB> readyQueue = new LinkedList<>();
	private ProcessDispatcherInterface dispatcher;
	private String statusNote = "";

	private final Comparator<PCB> llfOrder = (a, b) -> {
		int now = (dispatcher != null) ? dispatcher.getCurrentTime() : 0;
		int cmp = Integer.compare(laxity(a, now), laxity(b, now));
		if (cmp != 0) {
			return cmp;
		}
		cmp = Integer.compare(
				a.getSimulatedProcess().getEffectiveAbsoluteDeadline(),
				b.getSimulatedProcess().getEffectiveAbsoluteDeadline());
		if (cmp != 0) {
			return cmp;
		}
		cmp = Integer.compare(b.getActivePriority(), a.getActivePriority());
		if (cmp != 0) {
			return cmp;
		}
		return Integer.compare(a.getSimulatedProcess().getId(), b.getSimulatedProcess().getId());
	};

	/** Creates a Least Laxity First scheduling policy instance. */
	public LeastLaxityFirstScheduling() {
	}

	@Override
	public void setProcessDispatcherInterface(ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
	}

	/**
	 * Computes instantaneous laxity (slack) of {@code pcb} at tick {@code now}.
	 *
	 * @param pcb process control block
	 * @param now current simulation tick
	 * @return slack in ticks (negative if deadline is already unmeetable)
	 */
	public static int laxity(PCB pcb, int now) {
		return (pcb.getSimulatedProcess().getEffectiveAbsoluteDeadline() - now) - pcb.getRemainingTime();
	}

	@Override
	public boolean shouldPreempt(PCB candidate, PCB running) {
		int now = (dispatcher != null) ? dispatcher.getCurrentTime() : 0;
		return laxity(candidate, now) < laxity(running, now);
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
			readyQueue.add(running);
		}
		readyQueue.add(ready);
		readyQueue.sort(llfOrder);
	}

	@Override
	public PCB extract() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		readyQueue.sort(llfOrder);
		return readyQueue.removeFirst();
	}

	@Override
	public PCB peekReady() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		readyQueue.sort(llfOrder);
		return readyQueue.getFirst();
	}

	@Override
	public void refreshPriority(PCB pcb, int oldPriority) {
		if (pcb != null && readyQueue.contains(pcb)) {
			readyQueue.sort(llfOrder);
		}
	}

	@Override
	public State execute(int time) {
		PCB running = dispatcher.getCurrentPcb();
		int nowBefore = dispatcher.getCurrentTime();
		statusNote = "laxity=" + laxity(running, nowBefore);
		// Step 1 tick at a time so ready-task laxity decay triggers exact dynamic preemption.
		State state = dispatcher.increaseSchedulerTime(1);
		if (running.getRemainingTime() > 0 && !readyQueue.isEmpty()) {
			readyQueue.sort(llfOrder);
			PCB bestReady = readyQueue.getFirst();
			if (shouldPreempt(bestReady, running) && dispatcher.canPreemptCurrent(bestReady)) {
				dispatcher.preemptCurrentPcb();
				readyQueue.add(running);
				readyQueue.sort(llfOrder);
			}
		}
		return state;
	}

	@Override
	public String getStatusNote() {
		return statusNote;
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
	public int size() {
		return readyQueue.size();
	}

	@Override
	public ArrayList<SimulatedProcess> getReadyQueue() {
		readyQueue.sort(llfOrder);
		ArrayList<SimulatedProcess> ready = new ArrayList<>(readyQueue.size());
		for (PCB p : readyQueue) {
			ready.add(p.getSimulatedProcess());
		}
		return ready;
	}

	@Override
	public String toString() {
		return "Least Laxity First (LLF)";
	}
}
