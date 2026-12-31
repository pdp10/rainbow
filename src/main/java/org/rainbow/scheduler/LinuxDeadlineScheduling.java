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
 * Linux {@code SCHED_DEADLINE} (Earliest Deadline First) preemptive scheduler.
 * <p>
 * Orders runnable processes by earliest effective absolute deadline
 * ({@link SimulatedProcess#getEffectiveAbsoluteDeadline()}), breaking ties by active priority
 * descending and process identifier. Arriving or woken tasks with strictly earlier deadlines
 * immediately preempt the currently executing task.
 */
public class LinuxDeadlineScheduling implements Interactive, Preemptive {

	private static final Comparator<PCB> EDF_ORDER = (a, b) -> {
		int cmp = Integer.compare(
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

	/** Ordered EDF ready queue. */
	private final LinkedList<PCB> readyQueue = new LinkedList<>();
	/** Dispatcher callback interface. */
	private ProcessDispatcherInterface dispatcher;

	/**
	 * Creates a new Linux {@code SCHED_DEADLINE} EDF policy.
	 */
	public LinuxDeadlineScheduling() {
	}

	@Override
	public void setProcessDispatcherInterface(ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
	}

	@Override
	public boolean shouldPreempt(PCB candidate, PCB running) {
		return candidate.getSimulatedProcess().getEffectiveAbsoluteDeadline()
				< running.getSimulatedProcess().getEffectiveAbsoluteDeadline();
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
		readyQueue.sort(EDF_ORDER);
	}

	@Override
	public PCB extract() {
		return readyQueue.isEmpty() ? null : readyQueue.removeFirst();
	}

	@Override
	public PCB peekReady() {
		return readyQueue.isEmpty() ? null : readyQueue.getFirst();
	}

	@Override
	public void refreshPriority(PCB pcb, int oldPriority) {
		if (pcb != null && readyQueue.contains(pcb)) {
			readyQueue.sort(EDF_ORDER);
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
		return "Linux SCHED_DEADLINE (EDF)";
	}
}
