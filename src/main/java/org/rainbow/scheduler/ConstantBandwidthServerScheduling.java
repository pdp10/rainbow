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
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;

/**
 * <b>Constant Bandwidth Server (EDF-CBS)</b> (Abeni &amp; Buttazzo, RTSS 1998 — foundation of Linux {@code SCHED_DEADLINE}).
 * <p>
 * Assigns each task a dedicated reservation server {@code (Q_i, T_i)} with bandwidth {@code U_i = Q_i / T_i}
 * (derived from {@code runtimeBudget} and {@code period}, or defaults from {@code timeSlice}).
 * Tasks are dispatched by Earliest Server Deadline First ({@code d_i}). Whenever a task overruns its
 * reservation budget {@code Q_i}, CBS automatically postpones its server deadline {@code d_i = d_i + T_i}
 * and refills {@code c_i = Q_i}, enforcing strict temporal isolation so a misbehaving job cannot trigger
 * a domino effect of deadline misses across other tasks.
 */
public class ConstantBandwidthServerScheduling extends TimeSharing implements Interactive, Preemptive {

	private static final long serialVersionUID = -5407L;

	/** Ready queue sorted by CBS server deadline. */
	private final LinkedList<PCB> readyQueue = new LinkedList<PCB>();
	/** Remaining server budget c_i for each process. */
	private final Map<PCB, Integer> budgetRemaining = new IdentityHashMap<PCB, Integer>();
	/** Current dynamic server deadline d_i for each process. */
	private final Map<PCB, Integer> serverDeadline = new IdentityHashMap<PCB, Integer>();
	/** Number of budget overrun deadline postponements observed per process. */
	private final Map<PCB, Integer> postponements = new IdentityHashMap<PCB, Integer>();
	/** Scheduler dispatcher bridge. */
	private ProcessDispatcherInterface dispatcher;
	/** Previously executed process control block. */
	private PCB lastRun;
	/** Flag tracking whether current execution was preempted mid-slice. */
	private boolean preemptedDuringExecute = false;
	/** Human-readable trace note for the latest dispatch decision. */
	private String lastNote = "";

	/**
	 * Creates an EDF-CBS scheduler with default server budget derived from {@code timeSlice}.
	 *
	 * @param timeSlice default per-task CBS budget Q in ticks when {@code runtimeBudget} is unset
	 */
	public ConstantBandwidthServerScheduling(int timeSlice) {
		super(Math.max(1, timeSlice));
	}

	@Override
	public void setProcessDispatcherInterface(ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
	}

	private int now() {
		return (dispatcher != null) ? dispatcher.getCurrentTime() : 0;
	}

	private int maxBudgetFor(PCB pcb) {
		int explicit = pcb.getSimulatedProcess().getRuntimeBudget();
		if (explicit > 0) {
			return explicit;
		}
		return Math.max(2, getTimeSlice());
	}

	private int periodFor(PCB pcb) {
		SimulatedProcess sp = pcb.getSimulatedProcess();
		if (sp.getPeriod() > 0) {
			return sp.getPeriod();
		}
		if (sp.hasExplicitDeadline()) {
			return Math.max(maxBudgetFor(pcb), sp.getEffectiveAbsoluteDeadline() - sp.getActivationTime());
		}
		return Math.max(6, maxBudgetFor(pcb) * 3);
	}

	private void ensureServerInitialized(PCB pcb) {
		int q = maxBudgetFor(pcb);
		int t = periodFor(pcb);
		int curTime = now();
		Integer curD = serverDeadline.get(pcb);
		Integer curC = budgetRemaining.get(pcb);
		if (curD == null || curC == null) {
			serverDeadline.put(pcb, curTime + t);
			budgetRemaining.put(pcb, q);
			postponements.putIfAbsent(pcb, 0);
			return;
		}
		// CBS wakeup rule: if c / (d - now) > Q / T (or d <= now), reset deadline to now + T and refill Q
		int remWindow = curD.intValue() - curTime;
		if (remWindow <= 0 || ((long) curC.intValue() * t) > ((long) q * remWindow)) {
			serverDeadline.put(pcb, curTime + t);
			budgetRemaining.put(pcb, q);
		}
	}

	/**
	 * Returns the current dynamic CBS server deadline {@code d_i} for {@code pcb}.
	 *
	 * @param pcb target process control block
	 * @return server deadline tick
	 */
	public int serverDeadlineOf(PCB pcb) {
		ensureServerInitialized(pcb);
		return serverDeadline.get(pcb).intValue();
	}

	/**
	 * Returns how many times {@code pcb} exhausted its CBS budget and had its server deadline postponed.
	 *
	 * @param pcb target process control block
	 * @return postponement count
	 */
	public int postponementCountOf(PCB pcb) {
		return postponements.getOrDefault(pcb, 0);
	}

	/** Comparator implementing Earliest Server Deadline First. */
	private final Comparator<PCB> cbsOrder = (a, b) -> {
		int cmpD = Integer.compare(serverDeadlineOf(a), serverDeadlineOf(b));
		if (cmpD != 0) {
			return cmpD;
		}
		int cmpPrio = Integer.compare(b.getActivePriority(), a.getActivePriority());
		if (cmpPrio != 0) {
			return cmpPrio;
		}
		return Integer.compare(a.getSimulatedProcess().getId(), b.getSimulatedProcess().getId());
	};

	@Override
	public boolean shouldPreempt(PCB candidate, PCB running) {
		return serverDeadlineOf(candidate) < serverDeadlineOf(running);
	}

	@Override
	public void insert(PCB ready) {
		if (ready == null) {
			return;
		}
		ensureServerInitialized(ready);
		PCB running = (dispatcher != null) ? dispatcher.getCurrentPcb() : null;
		if (running != null && shouldPreempt(ready, running) && dispatcher.canPreemptCurrent(ready)) {
			preemptedDuringExecute = true;
			dispatcher.preemptCurrentPcb();
			readyQueue.add(running);
		}
		readyQueue.add(ready);
		readyQueue.sort(cbsOrder);
	}

	@Override
	public PCB extract() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		readyQueue.sort(cbsOrder);
		PCB next = readyQueue.removeFirst();
		int c = budgetRemaining.getOrDefault(next, maxBudgetFor(next));
		int d = serverDeadlineOf(next);
		int post = postponements.getOrDefault(next, 0);
		lastNote = "CBS d=" + d + " (c=" + c + "/" + maxBudgetFor(next)
				+ ", T=" + periodFor(next) + ", postpones=" + post + ")";
		return next;
	}

	@Override
	public PCB peekReady() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		readyQueue.sort(cbsOrder);
		return readyQueue.getFirst();
	}

	@Override
	public State execute(int time) {
		preemptedDuringExecute = false;
		PCB running = dispatcher.getCurrentPcb();
		if (!running.equals(lastRun)) {
			reset();
		}
		ensureServerInitialized(running);
		int remBudget = Math.max(1, budgetRemaining.getOrDefault(running, maxBudgetFor(running)));
		int executionTime = Math.min(remBudget, Math.max(1, time));
		int newBudget = Math.max(0, remBudget - executionTime);
		budgetRemaining.put(running, newBudget);
		State state = dispatcher.increaseSchedulerTime(executionTime);

		if (running.getRemainingTime() != 0 && newBudget == 0) {
			// CBS Rule: budget exhausted -> postpone deadline d = d + T and refill c = Q
			int q = maxBudgetFor(running);
			int t = periodFor(running);
			int newD = serverDeadlineOf(running) + t;
			serverDeadline.put(running, newD);
			budgetRemaining.put(running, q);
			postponements.merge(running, 1, Integer::sum);
			dispatcher.removeCurrentPcb();
			if (!preemptedDuringExecute) {
				readyQueue.add(running);
				readyQueue.sort(cbsOrder);
			}
			reset();
			return state;
		}
		lastRun = running;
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
		return "Constant Bandwidth Server (EDF-CBS)";
	}
}
