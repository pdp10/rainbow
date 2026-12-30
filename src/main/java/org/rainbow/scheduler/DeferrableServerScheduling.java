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
 * <b>Real-Time Deferrable Server</b> (Strosnider, Lehoczky &amp; Sha — VxWorks / QNX / FreeRTOS).
 * <p>
 * Preserves a bounded periodic server capacity ({@code C_s = max(2, timeSlice)} every
 * {@code T_s = max(6, timeSlice * 3)} ticks) at highest priority to deliver crisp response times
 * for urgent aperiodic events (processes without explicit deadlines) without jeopardizing hard
 * real-time periodic tasks (scheduled by EDF/RMS when server capacity is depleted).
 */
public class DeferrableServerScheduling extends TimeSharing implements Interactive, Preemptive {

	private static final long serialVersionUID = -5306L;

	private final LinkedList<PCB> readyQueue = new LinkedList<PCB>();
	private final int serverCapacity;
	private final int serverPeriod;
	private int serverRemaining;
	private int lastReplenishCycle = 0;
	private ProcessDispatcherInterface dispatcher;
	private PCB lastRun;
	private boolean preemptedDuringExecute = false;
	private String lastNote = "";

	/**
	 * Creates a Deferrable Server scheduler with server capacity {@code max(2, timeSlice)}
	 * replenished every {@code max(6, timeSlice * 3)} ticks.
	 *
	 * @param timeSlice base server capacity parameter in ticks
	 */
	public DeferrableServerScheduling(int timeSlice) {
		super(Math.max(1, timeSlice));
		this.serverCapacity = Math.max(2, getTimeSlice());
		this.serverPeriod = Math.max(6, this.serverCapacity * 3);
		this.serverRemaining = this.serverCapacity;
	}

	@Override
	public void setProcessDispatcherInterface(ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
	}

	private void maybeReplenish() {
		int now = (dispatcher != null) ? dispatcher.getCurrentTime() : 0;
		int cycle = now / serverPeriod;
		if (cycle > lastReplenishCycle) {
			lastReplenishCycle = cycle;
			serverRemaining = serverCapacity;
		}
	}

	private static boolean isAperiodic(PCB pcb) {
		SimulatedProcess sp = pcb.getSimulatedProcess();
		return !sp.hasExplicitDeadline() && sp.getPeriod() <= 0;
	}

	private int rankFor(PCB pcb) {
		boolean aperiodic = isAperiodic(pcb);
		if (aperiodic) {
			return (serverRemaining > 0) ? 2 : 0; // High band when budget available, background when depleted
		}
		return 1; // Hard real-time band
	}

	private final Comparator<PCB> dsOrder = (a, b) -> {
		int cmpBand = Integer.compare(rankFor(b), rankFor(a));
		if (cmpBand != 0) {
			return cmpBand;
		}
		if (!isAperiodic(a) && !isAperiodic(b)) {
			int da = a.getSimulatedProcess().getEffectiveAbsoluteDeadline();
			int db = b.getSimulatedProcess().getEffectiveAbsoluteDeadline();
			int cmpDl = Integer.compare(da, db);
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

	@Override
	public boolean shouldPreempt(PCB candidate, PCB running) {
		maybeReplenish();
		return dsOrder.compare(candidate, running) < 0;
	}

	@Override
	public void insert(PCB ready) {
		if (ready == null) {
			return;
		}
		maybeReplenish();
		PCB running = (dispatcher != null) ? dispatcher.getCurrentPcb() : null;
		if (running != null && shouldPreempt(ready, running) && dispatcher.canPreemptCurrent(ready)) {
			preemptedDuringExecute = true;
			dispatcher.preemptCurrentPcb();
			readyQueue.add(running);
		}
		readyQueue.add(ready);
		readyQueue.sort(dsOrder);
	}

	@Override
	public PCB extract() {
		maybeReplenish();
		if (readyQueue.isEmpty()) {
			return null;
		}
		readyQueue.sort(dsOrder);
		PCB next = readyQueue.removeFirst();
		lastNote = (isAperiodic(next) ? "Aperiodic" : "Real-Time")
				+ " | Server budget " + serverRemaining + "/" + serverCapacity + " (T=" + serverPeriod + ")";
		return next;
	}

	@Override
	public PCB peekReady() {
		maybeReplenish();
		if (readyQueue.isEmpty()) {
			return null;
		}
		readyQueue.sort(dsOrder);
		return readyQueue.getFirst();
	}

	@Override
	public State execute(int time) {
		preemptedDuringExecute = false;
		maybeReplenish();
		PCB running = dispatcher.getCurrentPcb();
		if (!running.equals(lastRun)) {
			reset();
		}
		boolean aperiodic = isAperiodic(running);
		int capLimit;
		if (aperiodic && serverRemaining > 0) {
			capLimit = serverRemaining;
		} else {
			int now = dispatcher.getCurrentTime();
			int untilReplenish = serverPeriod - (now % serverPeriod);
			capLimit = Math.max(1, untilReplenish);
		}
		int executionTime = Math.min(Math.max(1, time), capLimit);
		if (aperiodic && serverRemaining > 0) {
			serverRemaining = Math.max(0, serverRemaining - executionTime);
		}
		State state = dispatcher.increaseSchedulerTime(executionTime);
		maybeReplenish();

		if (running.getRemainingTime() != 0) {
			boolean mustYield = (aperiodic && serverRemaining == 0 && hasReadyRealTime())
					|| (!aperiodic && serverRemaining > 0 && hasReadyAperiodic());
			if (mustYield) {
				dispatcher.removeCurrentPcb();
				if (!preemptedDuringExecute) {
					readyQueue.add(running);
					readyQueue.sort(dsOrder);
				}
				reset();
				return state;
			}
		}
		lastRun = running;
		return state;
	}

	private boolean hasReadyRealTime() {
		for (PCB p : readyQueue) {
			if (!isAperiodic(p)) {
				return true;
			}
		}
		return false;
	}

	private boolean hasReadyAperiodic() {
		for (PCB p : readyQueue) {
			if (isAperiodic(p)) {
				return true;
			}
		}
		return false;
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
		return "Real-Time Deferrable Server";
	}
}
