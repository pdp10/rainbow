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
import java.util.Locale;
import java.util.Map;
import org.rainbow.data.PCB;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;

/**
 * <b>Guaranteed Scheduling</b> (Andrew S. Tanenbaum, <i>Modern Operating Systems</i> Ch. 2).
 * <p>
 * Promises each of the {@code N} active runnable processes {@code 1/N} of the CPU.
 * Every tick, each active process accumulates {@code 1.0 / N} entitled CPU ticks;
 * the scheduler computes each process's fulfillment ratio
 * {@code R = actualCpuReceived / entitledCpu} and always dispatches the process with the
 * smallest ratio {@code R}, transparently converging toward {@code R = 1.0}.
 */
public class GuaranteedScheduling extends TimeSharing implements Interactive, Preemptive {

	private static final long serialVersionUID = -5403L;

	/** Ready processes awaiting CPU dispatch. */
	private final LinkedList<PCB> readyQueue = new LinkedList<PCB>();
	/** Actual CPU ticks received by each process. */
	private final Map<PCB, Double> actualCpu = new IdentityHashMap<PCB, Double>();
	/** Entitled CPU ticks accumulated while each process is active. */
	private final Map<PCB, Double> entitledCpu = new IdentityHashMap<PCB, Double>();
	/** Scheduler dispatcher bridge. */
	private ProcessDispatcherInterface dispatcher;
	/** Previously executed process control block. */
	private PCB lastRun;
	/** Flag tracking whether current execution was preempted mid-slice. */
	private boolean preemptedDuringExecute = false;
	/** Human-readable trace note for the latest dispatch decision. */
	private String lastNote = "";

	/**
	 * Creates a Guaranteed scheduler with dispatch quantum {@code timeSlice}.
	 *
	 * @param timeSlice dispatch quantum in ticks
	 */
	public GuaranteedScheduling(int timeSlice) {
		super(Math.max(1, timeSlice));
	}

	@Override
	public void setProcessDispatcherInterface(ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
	}

	/**
	 * Computes Tanenbaum's fulfillment ratio {@code actual / entitled} for {@code pcb}.
	 *
	 * @param pcb target process control block
	 * @return fulfillment ratio (lower = more under-served)
	 */
	public double ratioOf(PCB pcb) {
		double act = actualCpu.getOrDefault(pcb, 0.0);
		double ent = entitledCpu.getOrDefault(pcb, 0.0);
		if (ent <= 1e-9) {
			return (act <= 1e-9) ? 0.0 : act;
		}
		return act / ent;
	}

	private void accrueEntitlement(PCB running, int ticks) {
		int activeCount = readyQueue.size() + (running != null ? 1 : 0);
		if (activeCount <= 0 || ticks <= 0) {
			return;
		}
		double share = ((double) ticks) / activeCount;
		if (running != null) {
			entitledCpu.merge(running, share, Double::sum);
		}
		for (PCB p : readyQueue) {
			entitledCpu.merge(p, share, Double::sum);
		}
	}

	/** Comparator selecting the runnable process with the lowest actual-to-entitled CPU ratio. */
	private final Comparator<PCB> ratioOrder = (a, b) -> {
		int cmp = Double.compare(ratioOf(a), ratioOf(b));
		if (cmp != 0) {
			return cmp;
		}
		return Integer.compare(a.getSimulatedProcess().getId(), b.getSimulatedProcess().getId());
	};

	@Override
	public boolean shouldPreempt(PCB candidate, PCB running) {
		return ratioOf(candidate) + 1e-6 < ratioOf(running);
	}

	@Override
	public void insert(PCB ready) {
		if (ready == null) {
			return;
		}
		actualCpu.putIfAbsent(ready, 0.0);
		entitledCpu.putIfAbsent(ready, 0.0);
		PCB running = (dispatcher != null) ? dispatcher.getCurrentPcb() : null;
		if (running != null && shouldPreempt(ready, running) && dispatcher.canPreemptCurrent(ready)) {
			preemptedDuringExecute = true;
			dispatcher.preemptCurrentPcb();
			readyQueue.add(running);
		}
		readyQueue.add(ready);
		readyQueue.sort(ratioOrder);
	}

	@Override
	public PCB extract() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		readyQueue.sort(ratioOrder);
		PCB next = readyQueue.removeFirst();
		lastNote = String.format(Locale.US, "Guaranteed ratio=%.2f (act=%.0f / ent=%.1f)",
				ratioOf(next), actualCpu.getOrDefault(next, 0.0), entitledCpu.getOrDefault(next, 0.0));
		return next;
	}

	@Override
	public PCB peekReady() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		readyQueue.sort(ratioOrder);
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
		accrueEntitlement(running, executionTime);
		actualCpu.merge(running, (double) executionTime, Double::sum);
		setTick(getTick() + executionTime);
		State state = dispatcher.increaseSchedulerTime(executionTime);

		if (getTick() == getTimeSlice() && running.getRemainingTime() != 0) {
			dispatcher.removeCurrentPcb();
			if (!preemptedDuringExecute) {
				readyQueue.add(running);
				readyQueue.sort(ratioOrder);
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
		return "Guaranteed Scheduling (Entitled Ratio)";
	}
}
