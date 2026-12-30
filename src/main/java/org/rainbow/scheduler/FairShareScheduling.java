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
import java.util.IdentityHashMap;
import java.util.LinkedList;
import java.util.Map;
import org.rainbow.data.PCB;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;

/**
 * <b>Fair-Share Scheduling (Group / User-Fair)</b> (Tanenbaum Ch. 2 / Unix &amp; cgroup group fairness).
 * <p>
 * Divides CPU capacity equally across <b>user/tenant groups</b> rather than equally across individual
 * processes. Group ownership is derived from the process name prefix before {@code '_'}, {@code '-'},
 * {@code '#'}, or {@code ':'} (for example {@code UserA_1}, {@code UserA_2}, {@code UserA_3} all belong
 * to group {@code UserA}). At every dispatch, the scheduler picks the runnable group with the lowest
 * cumulative CPU ticks and round-robins within that group — preventing a single user from monopolizing
 * the CPU by spawning many processes.
 */
public class FairShareScheduling extends TimeSharing implements Interactive, Preemptive {

	private static final long serialVersionUID = -5402L;

	/** Runnable ready processes ordered by group CPU usage. */
	private final LinkedList<PCB> readyQueue = new LinkedList<PCB>();
	/** Cumulative CPU ticks consumed per user/tenant group. */
	private final Map<String, Integer> groupCpuTicks = new HashMap<String, Integer>();
	/** Cumulative CPU ticks consumed per individual process for intra-group fairness. */
	private final Map<PCB, Integer> procCpuTicks = new IdentityHashMap<PCB, Integer>();
	/** Scheduler dispatcher bridge. */
	private ProcessDispatcherInterface dispatcher;
	/** Previously executed process control block. */
	private PCB lastRun;
	/** Flag tracking whether current execution was preempted mid-slice. */
	private boolean preemptedDuringExecute = false;
	/** Human-readable trace note for the latest dispatch decision. */
	private String lastNote = "";

	/**
	 * Creates a Fair-Share group scheduler with quantum {@code timeSlice}.
	 *
	 * @param timeSlice dispatch quantum in ticks
	 */
	public FairShareScheduling(int timeSlice) {
		super(Math.max(1, timeSlice));
	}

	@Override
	public void setProcessDispatcherInterface(ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
	}

	/**
	 * Extracts the owning user/tenant group name from a process name.
	 *
	 * @param pcb target process control block
	 * @return normalized group identifier
	 */
	public static String groupOf(PCB pcb) {
		if (pcb == null || pcb.getSimulatedProcess() == null || pcb.getSimulatedProcess().getName() == null) {
			return "default";
		}
		String name = pcb.getSimulatedProcess().getName().trim();
		int split = -1;
		for (int i = 0; i < name.length(); i++) {
			char ch = name.charAt(i);
			if (ch == '_' || ch == '-' || ch == '#' || ch == ':') {
				split = i;
				break;
			}
		}
		return (split > 0) ? name.substring(0, split) : name;
	}

	private int groupUsage(PCB pcb) {
		return groupCpuTicks.getOrDefault(groupOf(pcb), 0);
	}

	/** Comparator favoring the group with minimum total CPU ticks, then least-run process within it. */
	private final Comparator<PCB> fairShareOrder = (a, b) -> {
		int cmpGroup = Integer.compare(groupUsage(a), groupUsage(b));
		if (cmpGroup != 0) {
			return cmpGroup;
		}
		int cmpProc = Integer.compare(procCpuTicks.getOrDefault(a, 0), procCpuTicks.getOrDefault(b, 0));
		if (cmpProc != 0) {
			return cmpProc;
		}
		return Integer.compare(a.getSimulatedProcess().getId(), b.getSimulatedProcess().getId());
	};

	@Override
	public boolean shouldPreempt(PCB candidate, PCB running) {
		return groupUsage(candidate) + getTimeSlice() <= groupUsage(running);
	}

	@Override
	public void insert(PCB ready) {
		if (ready == null) {
			return;
		}
		String g = groupOf(ready);
		groupCpuTicks.putIfAbsent(g, 0);
		PCB running = (dispatcher != null) ? dispatcher.getCurrentPcb() : null;
		if (running != null && shouldPreempt(ready, running) && dispatcher.canPreemptCurrent(ready)) {
			preemptedDuringExecute = true;
			dispatcher.preemptCurrentPcb();
			readyQueue.add(running);
		}
		readyQueue.add(ready);
		readyQueue.sort(fairShareOrder);
	}

	@Override
	public PCB extract() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		readyQueue.sort(fairShareOrder);
		PCB next = readyQueue.removeFirst();
		String g = groupOf(next);
		lastNote = "Fair-Share group=" + g + " (groupCPU=" + groupCpuTicks.getOrDefault(g, 0) + "t)";
		return next;
	}

	@Override
	public PCB peekReady() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		readyQueue.sort(fairShareOrder);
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
		String g = groupOf(running);
		groupCpuTicks.merge(g, executionTime, Integer::sum);
		procCpuTicks.merge(running, executionTime, Integer::sum);
		setTick(getTick() + executionTime);
		State state = dispatcher.increaseSchedulerTime(executionTime);

		if (getTick() == getTimeSlice() && running.getRemainingTime() != 0) {
			dispatcher.removeCurrentPcb();
			if (!preemptedDuringExecute) {
				readyQueue.add(running);
				readyQueue.sort(fairShareOrder);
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
		return "Fair-Share Scheduling (Group-Fair)";
	}
}
