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

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import org.rainbow.data.PCB;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;

/**
 * <b>Real-Time Sporadic Server (POSIX {@code SCHED_SPORADIC})</b> (Sprunt, Sha &amp; Lehoczky, 1989).
 * <p>
 * Improves upon the {@link DeferrableServerScheduling Deferrable Server} by avoiding back-to-back
 * replenishment bursts at period boundaries: whenever an aperiodic task consumes {@code c} ticks of
 * server capacity starting at time {@code t_a}, those exact {@code c} ticks are scheduled for
 * replenishment at {@code t_a + T_s}. Consequently, the Sporadic Server imposes no extra jitter
 * penalty on hard real-time periodic tasks and preserves the full Liu-Layland RMS schedulability bound.
 */
public class SporadicServerScheduling extends TimeSharing implements Interactive, Preemptive {

	private static final long serialVersionUID = -5406L;

	/** Pending POSIX sporadic replenishment event. */
	private static final class Replenishment implements Serializable {
		private static final long serialVersionUID = 1L;
		/** Simulation tick at which budget becomes available again. */
		final int releaseTick;
		/** Number of capacity ticks to restore. */
		final int amount;

		Replenishment(int releaseTick, int amount) {
			this.releaseTick = releaseTick;
			this.amount = amount;
		}
	}

	/** Ready queue containing both hard real-time and aperiodic tasks. */
	private final LinkedList<PCB> readyQueue = new LinkedList<PCB>();
	/** Queue of future per-consumption replenishment events. */
	private final List<Replenishment> pendingReplenishments = new ArrayList<Replenishment>();
	/** Maximum Sporadic Server capacity C_s. */
	private final int serverCapacity;
	/** Sporadic Server replenishment period T_s. */
	private final int serverPeriod;
	/** Currently available Sporadic Server capacity. */
	private int serverRemaining;
	/** Scheduler dispatcher bridge. */
	private ProcessDispatcherInterface dispatcher;
	/** Previously executed process control block. */
	private PCB lastRun;
	/** Flag tracking whether current execution was preempted mid-slice. */
	private boolean preemptedDuringExecute = false;
	/** Human-readable trace note for the latest dispatch decision. */
	private String lastNote = "";

	/**
	 * Creates a POSIX Sporadic Server with capacity {@code max(2, timeSlice)} and
	 * replenishment delay {@code T_s = max(6, C_s * 3)}.
	 *
	 * @param timeSlice base server capacity in ticks
	 */
	public SporadicServerScheduling(int timeSlice) {
		super(Math.max(1, timeSlice));
		this.serverCapacity = Math.max(2, getTimeSlice());
		this.serverPeriod = Math.max(6, this.serverCapacity * 3);
		this.serverRemaining = this.serverCapacity;
	}

	@Override
	public void setProcessDispatcherInterface(ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
	}

	private int now() {
		return (dispatcher != null) ? dispatcher.getCurrentTime() : 0;
	}

	private void applyDueReplenishments() {
		int t = now();
		Iterator<Replenishment> it = pendingReplenishments.iterator();
		while (it.hasNext()) {
			Replenishment r = it.next();
			if (r.releaseTick <= t) {
				serverRemaining = Math.min(serverCapacity, serverRemaining + r.amount);
				it.remove();
			}
		}
	}

	private int nextReplenishmentTick() {
		int best = Integer.MAX_VALUE;
		for (Replenishment r : pendingReplenishments) {
			if (r.releaseTick < best) {
				best = r.releaseTick;
			}
		}
		return best;
	}

	private static boolean isAperiodic(PCB pcb) {
		SimulatedProcess sp = pcb.getSimulatedProcess();
		return !sp.hasExplicitDeadline() && sp.getPeriod() <= 0;
	}

	private int bandOf(PCB pcb) {
		if (isAperiodic(pcb)) {
			return (serverRemaining > 0) ? 2 : 0;
		}
		return 1;
	}

	/** Comparator favoring budgeted aperiodic tasks, then RMS/EDF periodic tasks, then background aperiodic. */
	private final Comparator<PCB> sporadicOrder = (a, b) -> {
		int cmpBand = Integer.compare(bandOf(b), bandOf(a));
		if (cmpBand != 0) {
			return cmpBand;
		}
		if (!isAperiodic(a) && !isAperiodic(b)) {
			int pa = a.getSimulatedProcess().getPeriod();
			int pb = b.getSimulatedProcess().getPeriod();
			if (pa > 0 && pb > 0 && pa != pb) {
				return Integer.compare(pa, pb);
			}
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

	@Override
	public boolean shouldPreempt(PCB candidate, PCB running) {
		applyDueReplenishments();
		return sporadicOrder.compare(candidate, running) < 0;
	}

	@Override
	public void insert(PCB ready) {
		if (ready == null) {
			return;
		}
		applyDueReplenishments();
		PCB running = (dispatcher != null) ? dispatcher.getCurrentPcb() : null;
		if (running != null && shouldPreempt(ready, running) && dispatcher.canPreemptCurrent(ready)) {
			preemptedDuringExecute = true;
			dispatcher.preemptCurrentPcb();
			readyQueue.add(running);
		}
		readyQueue.add(ready);
		readyQueue.sort(sporadicOrder);
	}

	@Override
	public PCB extract() {
		applyDueReplenishments();
		if (readyQueue.isEmpty()) {
			return null;
		}
		readyQueue.sort(sporadicOrder);
		PCB next = readyQueue.removeFirst();
		lastNote = (isAperiodic(next) ? "Sporadic Aperiodic" : "Hard RT")
				+ " | C_s=" + serverRemaining + "/" + serverCapacity
				+ " (pending replen=" + pendingReplenishments.size() + ")";
		return next;
	}

	@Override
	public PCB peekReady() {
		applyDueReplenishments();
		if (readyQueue.isEmpty()) {
			return null;
		}
		readyQueue.sort(sporadicOrder);
		return readyQueue.getFirst();
	}

	@Override
	public State execute(int time) {
		preemptedDuringExecute = false;
		applyDueReplenishments();
		PCB running = dispatcher.getCurrentPcb();
		if (!running.equals(lastRun)) {
			reset();
		}
		boolean aperiodic = isAperiodic(running);
		int startTick = now();
		int capLimit;
		if (aperiodic && serverRemaining > 0) {
			capLimit = serverRemaining;
		} else {
			int nextRep = nextReplenishmentTick();
			capLimit = (nextRep != Integer.MAX_VALUE && nextRep > startTick) ? (nextRep - startTick) : Math.max(1, time);
		}
		int executionTime = Math.min(Math.max(1, time), Math.max(1, capLimit));
		if (aperiodic && serverRemaining > 0) {
			int consumed = Math.min(serverRemaining, executionTime);
			serverRemaining -= consumed;
			pendingReplenishments.add(new Replenishment(startTick + serverPeriod, consumed));
		}
		State state = dispatcher.increaseSchedulerTime(executionTime);
		applyDueReplenishments();

		if (running.getRemainingTime() != 0) {
			boolean mustYield = (aperiodic && serverRemaining == 0 && hasReadyRealTime())
					|| (!aperiodic && serverRemaining > 0 && hasReadyAperiodic());
			if (mustYield) {
				dispatcher.removeCurrentPcb();
				if (!preemptedDuringExecute) {
					readyQueue.add(running);
					readyQueue.sort(sporadicOrder);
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
		return "Real-Time Sporadic Server (POSIX)";
	}
}
