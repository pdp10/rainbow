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
 * <b>Tiresias Least-Attained Service (LAS)</b> GPU cluster scheduler for deep-learning
 * training workloads with unknown job durations (Gu et al., NSDI 2019).
 * <p>
 * Prioritizes the runnable job with the lowest attained compute service
 * ({@link PCB#getExecutedTime()}), ensuring short fine-tuning and evaluation jobs finish
 * quickly without being starved by multi-hour pretraining runs — without requiring prior
 * knowledge of remaining runtime. Priority boosts from lock protocols (ICPP/PI/AutoBoost)
 * are honored immediately ahead of attained-service ordering.
 */
public class TiresiasLASScheduling extends TimeSharing implements Interactive, Preemptive {

	private static final long serialVersionUID = -5121L;

	private final LinkedList<PCB> readyQueue = new LinkedList<PCB>();
	private ProcessDispatcherInterface dispatcher;
	private PCB lastRun;
	private boolean preemptedDuringExecute = false;
	private String statusNote = "Tiresias LAS";

	private static final Comparator<PCB> LAS_ORDER = (a, b) -> {
		boolean aBoost = a.getActivePriority() > a.getSimulatedProcess().getInitialPriority();
		boolean bBoost = b.getActivePriority() > b.getSimulatedProcess().getInitialPriority();
		if (aBoost != bBoost) {
			return aBoost ? -1 : 1;
		}
		if (aBoost) {
			int cmpP = Integer.compare(b.getActivePriority(), a.getActivePriority());
			if (cmpP != 0) {
				return cmpP;
			}
		}
		int cmpAttained = Integer.compare(a.getExecutedTime(), b.getExecutedTime());
		if (cmpAttained != 0) {
			return cmpAttained;
		}
		int cmpPrio = Integer.compare(b.getActivePriority(), a.getActivePriority());
		if (cmpPrio != 0) {
			return cmpPrio;
		}
		return Integer.compare(a.getSimulatedProcess().getId(), b.getSimulatedProcess().getId());
	};

	/**
	 * Creates a Tiresias Least-Attained Service scheduler with the given quantum.
	 *
	 * @param timeSlice preemption / re-evaluation quantum in ticks (at least {@code 1})
	 */
	public TiresiasLASScheduling(int timeSlice) {
		super(Math.max(1, timeSlice));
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
		return LAS_ORDER.compare(candidate, running) < 0;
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
			preemptedDuringExecute = true;
			dispatcher.preemptCurrentPcb();
			if (!readyQueue.contains(running)) {
				readyQueue.addFirst(running);
			}
		}
		if (!readyQueue.contains(ready)) {
			readyQueue.addLast(ready);
		}
		readyQueue.sort(LAS_ORDER);
	}

	@Override
	public PCB extract() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		readyQueue.sort(LAS_ORDER);
		PCB chosen = readyQueue.removeFirst();
		statusNote = "Tiresias LAS: " + chosen.getSimulatedProcess().getName()
				+ " (attained=" + chosen.getExecutedTime() + "t)";
		return chosen;
	}

	@Override
	public PCB peekReady() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		readyQueue.sort(LAS_ORDER);
		return readyQueue.getFirst();
	}

	@Override
	public void refreshPriority(PCB pcb, int oldPriority) {
		if (pcb != null && readyQueue.contains(pcb)) {
			readyQueue.sort(LAS_ORDER);
		}
	}

	@Override
	public State execute(int time) {
		preemptedDuringExecute = false;
		PCB running = dispatcher.getCurrentPcb();
		if (!running.equals(lastRun)) {
			reset();
		}
		int quantum = Math.max(1, getTimeSlice());
		int executionTime = Math.min(Math.max(1, quantum - getTick()), time);
		setTick(getTick() + executionTime);
		State state = dispatcher.increaseSchedulerTime(executionTime);

		if (getTick() >= quantum && running.getRemainingTime() != 0) {
			dispatcher.removeCurrentPcb();
			if (!preemptedDuringExecute && !readyQueue.contains(running)) {
				readyQueue.addLast(running);
				readyQueue.sort(LAS_ORDER);
			}
			reset();
		} else {
			lastRun = running;
		}
		return state;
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
		readyQueue.sort(LAS_ORDER);
		ArrayList<SimulatedProcess> ready = new ArrayList<SimulatedProcess>(readyQueue.size());
		for (PCB p : readyQueue) {
			ready.add(p.getSimulatedProcess());
		}
		return ready;
	}

	@Override
	public String toString() {
		return "AI Tiresias (Least-Attained Service)";
	}
}
