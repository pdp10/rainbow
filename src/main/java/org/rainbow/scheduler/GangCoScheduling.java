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
import java.util.Map;
import org.rainbow.data.PCB;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;

/**
 * <b>Gang Co-Scheduling (Distributed AI Training / Slurm / Volcano)</b> scheduler.
 * <p>
 * Groups distributed training workers sharing a gang prefix (the substring before {@code '_'}
 * or {@code '#'}, for example {@code DDP_Rank0..DDP_Rank3} belong to gang {@code "DDP"}).
 * During each scheduling epoch, the active gang's ready workers are co-scheduled together
 * across SMP cores so barrier collectives ({@code AllReduce}) proceed in lockstep without
 * partial-gang fragmentation, rotating fairly across competing gangs by lowest gang service.
 */
public class GangCoScheduling extends TimeSharing implements Interactive, Preemptive {

	private static final long serialVersionUID = -5124L;

	private final LinkedList<PCB> readyQueue = new LinkedList<PCB>();
	private final Map<String, Integer> gangService = new HashMap<String, Integer>();
	private ProcessDispatcherInterface dispatcher;
	private PCB lastRun;
	private boolean preemptedDuringExecute = false;
	private String activeGang = "";
	private String statusNote = "Gang Co-Scheduling";

	/**
	 * Creates a Gang Co-Scheduling policy with the given co-scheduling epoch quantum.
	 *
	 * @param timeSlice gang epoch quantum in ticks (at least {@code 1})
	 */
	public GangCoScheduling(int timeSlice) {
		super(Math.max(1, timeSlice));
	}

	/**
	 * Extracts the gang identifier from a process name (prefix before {@code '_'} or {@code '#'}).
	 *
	 * @param pcb process control block
	 * @return normalized gang key
	 */
	public static String gangKey(PCB pcb) {
		String name = pcb.getSimulatedProcess().getName();
		int idx = name.indexOf('_');
		int hash = name.indexOf('#');
		if (hash >= 0 && (idx < 0 || hash < idx)) {
			idx = hash;
		}
		return (idx > 0) ? name.substring(0, idx) : name;
	}

	private Comparator<PCB> gangOrder() {
		return (a, b) -> {
			boolean aBoost = a.getActivePriority() > a.getSimulatedProcess().getInitialPriority();
			boolean bBoost = b.getActivePriority() > b.getSimulatedProcess().getInitialPriority();
			if (aBoost != bBoost) {
				return aBoost ? -1 : 1;
			}
			String ga = gangKey(a);
			String gb = gangKey(b);
			boolean aActive = !activeGang.isEmpty() && activeGang.equals(ga);
			boolean bActive = !activeGang.isEmpty() && activeGang.equals(gb);
			if (aActive != bActive) {
				return aActive ? -1 : 1;
			}
			int sa = gangService.getOrDefault(ga, 0);
			int sb = gangService.getOrDefault(gb, 0);
			if (sa != sb) {
				return Integer.compare(sa, sb);
			}
			int cmpPrio = Integer.compare(b.getActivePriority(), a.getActivePriority());
			if (cmpPrio != 0) {
				return cmpPrio;
			}
			return Integer.compare(a.getSimulatedProcess().getId(), b.getSimulatedProcess().getId());
		};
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
		boolean cBoost = candidate.getActivePriority() > candidate.getSimulatedProcess().getInitialPriority();
		boolean rBoost = running.getActivePriority() > running.getSimulatedProcess().getInitialPriority();
		if (cBoost != rBoost) {
			return cBoost;
		}
		return !activeGang.isEmpty()
				&& activeGang.equals(gangKey(candidate))
				&& !activeGang.equals(gangKey(running));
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
		readyQueue.sort(gangOrder());
	}

	@Override
	public PCB extract() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		readyQueue.sort(gangOrder());
		PCB chosen = readyQueue.removeFirst();
		activeGang = gangKey(chosen);
		int siblingsReady = 0;
		for (PCB p : readyQueue) {
			if (activeGang.equals(gangKey(p))) {
				siblingsReady++;
			}
		}
		statusNote = "Gang co-scheduled: " + activeGang + " (" + (siblingsReady + 1) + " ready/active)";
		return chosen;
	}

	@Override
	public PCB peekReady() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		readyQueue.sort(gangOrder());
		return readyQueue.getFirst();
	}

	@Override
	public void refreshPriority(PCB pcb, int oldPriority) {
		if (pcb != null && readyQueue.contains(pcb)) {
			readyQueue.sort(gangOrder());
		}
	}

	@Override
	public void onCoreTick(PCB running, int currentTime) {
		if (running != null) {
			String g = gangKey(running);
			gangService.merge(g, 1, Integer::sum);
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
		gangService.merge(gangKey(running), executionTime, Integer::sum);

		if (getTick() >= quantum && running.getRemainingTime() != 0) {
			dispatcher.removeCurrentPcb();
			// Rotate active gang at epoch boundary when other gangs are waiting
			if (!readyQueue.isEmpty()) {
				activeGang = "";
			}
			if (!preemptedDuringExecute && !readyQueue.contains(running)) {
				readyQueue.addLast(running);
				readyQueue.sort(gangOrder());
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
		readyQueue.sort(gangOrder());
		ArrayList<SimulatedProcess> ready = new ArrayList<SimulatedProcess>(readyQueue.size());
		for (PCB p : readyQueue) {
			ready.add(p.getSimulatedProcess());
		}
		return ready;
	}

	@Override
	public String toString() {
		return "AI Gang Co-Scheduling (Distributed Training)";
	}
}
