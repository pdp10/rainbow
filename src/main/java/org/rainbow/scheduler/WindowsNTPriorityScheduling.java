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
import java.util.Map;
import org.rainbow.data.PCB;
import org.rainbow.data.SchedulingClass;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;

/**
 * Microsoft Windows NT 32-level preemptive priority scheduler (Windows 10 / 11 kernel).
 * <p>
 * Models the three NT scheduling bands:
 * <ul>
 * <li><b>Real-Time ({@code 16..31})</b>: Fixed priority, preemptive Round-Robin per level,
 *     no dynamic wakeup boost or decay.</li>
 * <li><b>Variable ({@code 1..15})</b>: Preemptive priority queues with dynamic wakeup boost
 *     ({@code +2} capped at {@code 15}) upon waking from resource waits, decaying by {@code 1}
 *     per expired quantum back toward {@code basePriority}.</li>
 * <li><b>Idle ({@code <= 0})</b>: Runs only when higher bands have no runnable threads.</li>
 * </ul>
 * Also implements the Windows <b>Balance Set Manager</b> anti-starvation monitor: variable-band
 * threads waiting in the ready queue beyond the starvation threshold are temporarily boosted to
 * priority {@code 15} with a {@code 2x} quantum, then restored to {@code basePriority} on expiry.
 */
public class WindowsNTPriorityScheduling extends TimeSharing implements Interactive, Preemptive {

	private static final long serialVersionUID = -5110L;

	/** Lowest priority level in the Windows NT Real-Time band. */
	public static final int NT_REALTIME_MIN = 16;

	/** Highest priority level in the Windows NT Variable band. */
	public static final int NT_VARIABLE_MAX = 15;

	/** Wakeup boost applied to variable-band threads unblocking from a wait. */
	protected static final int NT_WAKEUP_BOOST = 2;

	/** Ready queue ordered by effective priority descending, FIFO within equal priority. */
	protected final LinkedList<PCB> readyQueue = new LinkedList<PCB>();

	/** Tracks variable-band threads currently holding a Balance Set Manager anti-starvation boost. */
	protected final Map<PCB, Boolean> balanceSetBoosted = new IdentityHashMap<PCB, Boolean>();

	/** Dispatcher callback reference. */
	protected ProcessDispatcherInterface dispatcher;

	/** Last executed PCB for quantum continuation tracking. */
	protected PCB lastRun;

	/** Guards against double re-enqueue when a wakeup preempts during quantum expiry. */
	protected boolean preemptedDuringExecute = false;

	/** Most recent NT policy note for the Decision Explainer strip. */
	protected String statusNote = "";

	/** Comparator ordering ready threads by active priority descending (FIFO tie-break). */
	protected final Comparator<PCB> priorityOrder = (a, b) ->
			Integer.compare(b.getActivePriority(), a.getActivePriority());

	/**
	 * Creates a Windows NT 32-level priority scheduler with the specified base quantum.
	 *
	 * @param timeSlice base thread quantum in ticks
	 */
	public WindowsNTPriorityScheduling(int timeSlice) {
		super(Math.max(1, timeSlice));
	}

	@Override
	public void setProcessDispatcherInterface(ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
	}

	/**
	 * Returns whether {@code pcb} executes in the NT Real-Time band (fixed priority, no decay).
	 *
	 * @param pcb process control block
	 * @return {@code true} if real-time
	 */
	protected boolean isRealTime(PCB pcb) {
		SchedulingClass cls = pcb.getSchedulingClass();
		if (cls == SchedulingClass.WIN_REALTIME || cls == SchedulingClass.FIFO
				|| cls == SchedulingClass.RR || cls == SchedulingClass.DEADLINE) {
			return true;
		}
		return pcb.getSimulatedProcess().getInitialPriority() >= NT_REALTIME_MIN;
	}

	/**
	 * Returns whether {@code pcb} is eligible for variable-band dynamic boosting and Balance Set rescue.
	 *
	 * @param pcb process control block
	 * @return {@code true} if variable-band
	 */
	protected boolean isVariableBand(PCB pcb) {
		if (isRealTime(pcb)) {
			return false;
		}
		return pcb.getSimulatedProcess().getInitialPriority() > 0;
	}

	/**
	 * Returns the base priority target that dynamic decay returns toward.
	 *
	 * @param pcb process control block
	 * @return base priority floor
	 */
	protected int decayFloor(PCB pcb) {
		return pcb.getSimulatedProcess().getInitialPriority();
	}

	/**
	 * Computes the Balance Set Manager starvation threshold in ticks.
	 *
	 * @return starvation wait threshold in ticks
	 */
	protected int starvationThreshold() {
		return Math.max(4, getTimeSlice() * 3);
	}

	/**
	 * Scans ready variable-band threads and boosts any starved thread to priority {@code 15}
	 * with a {@code 2x} quantum per Windows Balance Set Manager semantics.
	 *
	 * @param now current simulation tick
	 */
	protected void runBalanceSetManager(int now) {
		int threshold = starvationThreshold();
		boolean changed = false;
		for (PCB p : readyQueue) {
			if (!isVariableBand(p) || Boolean.TRUE.equals(balanceSetBoosted.get(p))) {
				continue;
			}
			int since = p.getReadySinceTick();
			if (since >= 0 && (now - since) >= threshold && p.getActivePriority() < NT_VARIABLE_MAX) {
				p.setActivePriority(NT_VARIABLE_MAX);
				balanceSetBoosted.put(p, Boolean.TRUE);
				statusNote = "Balance Set Manager boosted " + p.getSimulatedProcess().getName() + " to prio 15";
				changed = true;
			}
		}
		if (changed) {
			readyQueue.sort(priorityOrder);
		}
	}

	@Override
	public int sliceFor(PCB pcb, int defaultSlice) {
		int base = Math.max(1, defaultSlice);
		if (Boolean.TRUE.equals(balanceSetBoosted.get(pcb))) {
			return base * 2;
		}
		return base;
	}

	@Override
	public boolean shouldPreempt(PCB candidate, PCB running) {
		return candidate.getActivePriority() > running.getActivePriority();
	}

	@Override
	public boolean isHigherUrgency(PCB candidate, PCB running) {
		return candidate.getActivePriority() > running.getActivePriority();
	}

	@Override
	public void onWakeup(PCB pcb) {
		if (pcb == null) {
			return;
		}
		if (isVariableBand(pcb)) {
			int boosted = Math.min(NT_VARIABLE_MAX, decayFloor(pcb) + NT_WAKEUP_BOOST);
			if (boosted > pcb.getActivePriority()) {
				pcb.setActivePriority(boosted);
				statusNote = "NT wakeup boost -> " + pcb.getSimulatedProcess().getName() + " (prio " + boosted + ")";
			}
		}
		insert(pcb);
	}

	@Override
	public void insert(PCB ready) {
		if (ready == null) {
			return;
		}
		int now = (dispatcher != null) ? dispatcher.getCurrentTime() : 0;
		ready.setReadySinceTick(now);
		PCB running = (dispatcher != null) ? dispatcher.getCurrentPcb() : null;
		if (running != null && shouldPreempt(ready, running) && dispatcher.canPreemptCurrent(ready)) {
			preemptedDuringExecute = true;
			dispatcher.preemptCurrentPcb();
			running.setReadySinceTick(now);
			readyQueue.addFirst(running);
		}
		readyQueue.addLast(ready);
		readyQueue.sort(priorityOrder);
	}

	@Override
	public PCB extract() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		int now = (dispatcher != null) ? dispatcher.getCurrentTime() : 0;
		runBalanceSetManager(now);
		PCB next = readyQueue.removeFirst();
		next.setReadySinceTick(-1);
		return next;
	}

	@Override
	public PCB peekReady() {
		return readyQueue.isEmpty() ? null : readyQueue.getFirst();
	}

	@Override
	public void refreshPriority(PCB pcb, int oldPriority) {
		if (pcb != null && readyQueue.contains(pcb)) {
			readyQueue.sort(priorityOrder);
		}
	}

	/**
	 * Applies NT quantum-expiry decay for variable-band or Balance-Set-boosted threads.
	 *
	 * @param pcb thread whose quantum just expired
	 */
	protected void applyQuantumExpiryDecay(PCB pcb) {
		if (Boolean.TRUE.equals(balanceSetBoosted.remove(pcb))) {
			int floor = decayFloor(pcb);
			if (pcb.getActivePriority() > floor) {
				pcb.setActivePriority(floor);
			}
			return;
		}
		if (isVariableBand(pcb)) {
			int floor = decayFloor(pcb);
			if (pcb.getActivePriority() > floor) {
				pcb.setActivePriority(pcb.getActivePriority() - 1);
				statusNote = "NT quantum decay -> " + pcb.getSimulatedProcess().getName()
						+ " (prio " + pcb.getActivePriority() + ")";
			}
		}
	}

	@Override
	public void onCoreTick(PCB running, int currentTime) {
		runBalanceSetManager(currentTime);
	}

	@Override
	public State execute(int time) {
		preemptedDuringExecute = false;
		PCB running = dispatcher.getCurrentPcb();
		if (!running.equals(lastRun)) {
			reset();
		}
		int quantum = sliceFor(running, getTimeSlice());
		int remainingSlice = Math.max(1, quantum - getTick());
		int executionTime = Math.min(remainingSlice, time);

		setTick(getTick() + executionTime);
		State state = dispatcher.increaseSchedulerTime(executionTime);
		statusNote = "";

		int now = dispatcher.getCurrentTime();
		runBalanceSetManager(now);

		if (getTick() >= quantum && running.getRemainingTime() != 0) {
			applyQuantumExpiryDecay(running);
			dispatcher.removeCurrentPcb();
			if (!preemptedDuringExecute && !readyQueue.contains(running)) {
				running.setReadySinceTick(now);
				readyQueue.addLast(running);
				readyQueue.sort(priorityOrder);
			}
			reset();
		} else {
			lastRun = running;
			if (!readyQueue.isEmpty() && shouldPreempt(readyQueue.getFirst(), running)
					&& dispatcher.canPreemptCurrent(readyQueue.getFirst())) {
				dispatcher.preemptCurrentPcb();
				running.setReadySinceTick(now);
				readyQueue.addFirst(running);
				readyQueue.sort(priorityOrder);
				reset();
			}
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
		ArrayList<SimulatedProcess> ready = new ArrayList<SimulatedProcess>(readyQueue.size());
		for (PCB p : readyQueue) {
			ready.add(p.getSimulatedProcess());
		}
		return ready;
	}

	@Override
	public String toString() {
		return "Windows NT Priority (32-Level)";
	}
}
