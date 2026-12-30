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
import org.rainbow.data.SchedulingClass;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;

/**
 * <b>ARINC 653 Partitioned Time-Triggered (TDMA + Priority)</b> scheduler modeling
 * safety-critical Integrated Modular Avionics (DO-178C / Airbus A350 / Boeing 787 / NASA Orion)
 * and nuclear reactor protection systems (IEC 61508 SIL-4).
 * <p>
 * Enforces strict <b>temporal isolation</b> across three fixed repeating partition windows
 * ({@code Part-A}, {@code Part-B}, {@code Part-C}), each lasting {@code timeSlice} ticks
 * inside a repeating major frame ({@code 3 * timeSlice} ticks). Within the active partition
 * window, tasks execute preemptively by active priority (and earliest deadline). Tasks from
 * inactive partitions cannot steal unused ticks from another partition's window—guaranteeing
 * fault containment and deterministic timing.
 */
public class Arinc653PartitionedScheduling extends TimeSharing implements Interactive, Preemptive {

	private static final long serialVersionUID = -5117L;

	/** Number of repeating partitions in the ARINC 653 major frame (A, B, C). */
	public static final int PARTITION_COUNT = 3;

	@SuppressWarnings("unchecked")
	private final LinkedList<PCB>[] partitionQueues = new LinkedList[PARTITION_COUNT];
	private ProcessDispatcherInterface dispatcher;
	private boolean preemptedDuringExecute = false;

	private final Comparator<PCB> intraPartitionOrder = (a, b) -> {
		int cmp = Integer.compare(b.getActivePriority(), a.getActivePriority());
		if (cmp != 0) {
			return cmp;
		}
		cmp = Integer.compare(
				a.getSimulatedProcess().getEffectiveAbsoluteDeadline(),
				b.getSimulatedProcess().getEffectiveAbsoluteDeadline());
		if (cmp != 0) {
			return cmp;
		}
		return Integer.compare(a.getSimulatedProcess().getId(), b.getSimulatedProcess().getId());
	};

	/**
	 * Creates an ARINC 653 Partitioned TDMA scheduler where each partition window lasts
	 * {@code timeSlice} ticks.
	 *
	 * @param timeSlice partition minor-frame window duration in ticks
	 */
	public Arinc653PartitionedScheduling(int timeSlice) {
		super(Math.max(1, timeSlice));
		for (int i = 0; i < PARTITION_COUNT; i++) {
			partitionQueues[i] = new LinkedList<PCB>();
		}
	}

	@Override
	public void setProcessDispatcherInterface(ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
	}

	/**
	 * Resolves the ARINC 653 partition index ({@code 0=Part-A, 1=Part-B, 2=Part-C}) for {@code pcb}.
	 *
	 * @param pcb process control block
	 * @return partition index {@code 0..2}
	 */
	public static int partitionOf(PCB pcb) {
		SchedulingClass cls = pcb.getSchedulingClass();
		return switch (cls) {
		case RT_PARTITION_A, RT_HI_CRIT, DEADLINE, MAC_TIME_CONSTRAINT, WIN_REALTIME, AI_DECODE -> 0;
		case RT_PARTITION_B, FIFO, RR, WIN_FOREGROUND, MAC_USER_INTERACTIVE, MAC_USER_INITIATED, AI_PREFILL -> 1;
		case RT_PARTITION_C, RT_LO_CRIT, BATCH, IDLE, WIN_ECOQOS, MAC_UTILITY, MAC_BACKGROUND, AI_TRAIN -> 2;
		case OTHER, WIN_NORMAL, AUTO -> {
			int prio = pcb.getSimulatedProcess().getInitialPriority();
			if (prio >= 15) {
				yield 0;
			}
			yield (prio >= 0) ? 1 : 2;
		}
		};
	}

	/**
	 * Returns the active partition index ({@code 0..2}) at simulation tick {@code currentTime}.
	 *
	 * @param currentTime simulation tick
	 * @return active partition index
	 */
	public int activePartitionAt(int currentTime) {
		int window = Math.max(1, getTimeSlice());
		return (Math.max(0, currentTime) / window) % PARTITION_COUNT;
	}

	private int remainingWindowTicks(int currentTime) {
		int window = Math.max(1, getTimeSlice());
		int offset = Math.max(0, currentTime) % window;
		return window - offset;
	}

	private static String partitionLabel(int idx) {
		return switch (idx) {
		case 0 -> "Part-A";
		case 1 -> "Part-B";
		default -> "Part-C";
		};
	}

	@Override
	public int sliceFor(PCB pcb, int defaultSlice) {
		int now = (dispatcher != null) ? dispatcher.getCurrentTime() : 0;
		return Math.max(1, remainingWindowTicks(now));
	}

	@Override
	public boolean shouldPreempt(PCB candidate, PCB running) {
		int now = (dispatcher != null) ? dispatcher.getCurrentTime() : 0;
		int activePart = activePartitionAt(now);
		int cPart = partitionOf(candidate);
		int rPart = partitionOf(running);
		if (cPart != activePart) {
			return false;
		}
		if (rPart != activePart) {
			return true;
		}
		return candidate.getActivePriority() > running.getActivePriority();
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
		int part = partitionOf(ready);
		PCB running = (dispatcher != null) ? dispatcher.getCurrentPcb() : null;
		if (running != null && shouldPreempt(ready, running) && dispatcher.canPreemptCurrent(ready)) {
			preemptedDuringExecute = true;
			dispatcher.preemptCurrentPcb();
			int rPart = partitionOf(running);
			partitionQueues[rPart].addFirst(running);
			partitionQueues[rPart].sort(intraPartitionOrder);
		}
		partitionQueues[part].addLast(ready);
		partitionQueues[part].sort(intraPartitionOrder);
	}

	@Override
	public PCB extract() {
		int now = (dispatcher != null) ? dispatcher.getCurrentTime() : 0;
		int activePart = activePartitionAt(now);
		LinkedList<PCB> q = partitionQueues[activePart];
		if (q.isEmpty()) {
			return null;
		}
		q.sort(intraPartitionOrder);
		return q.removeFirst();
	}

	@Override
	public PCB peekReady() {
		int now = (dispatcher != null) ? dispatcher.getCurrentTime() : 0;
		int activePart = activePartitionAt(now);
		LinkedList<PCB> q = partitionQueues[activePart];
		if (q.isEmpty()) {
			return null;
		}
		q.sort(intraPartitionOrder);
		return q.getFirst();
	}

	@Override
	public void refreshPriority(PCB pcb, int oldPriority) {
		if (pcb == null) {
			return;
		}
		int part = partitionOf(pcb);
		if (partitionQueues[part].contains(pcb)) {
			partitionQueues[part].sort(intraPartitionOrder);
		}
	}

	@Override
	public State execute(int time) {
		preemptedDuringExecute = false;
		PCB running = dispatcher.getCurrentPcb();
		int now = dispatcher.getCurrentTime();
		int remainingWin = remainingWindowTicks(now);
		int executionTime = Math.min(time, remainingWin);

		State state = dispatcher.increaseSchedulerTime(executionTime);

		if (executionTime >= remainingWin && running.getRemainingTime() != 0) {
			dispatcher.removeCurrentPcb();
			int rPart = partitionOf(running);
			if (!preemptedDuringExecute && !partitionQueues[rPart].contains(running)) {
				partitionQueues[rPart].addLast(running);
				partitionQueues[rPart].sort(intraPartitionOrder);
			}
		}
		return state;
	}

	@Override
	public String getStatusNote() {
		int now = (dispatcher != null) ? dispatcher.getCurrentTime() : 0;
		int active = activePartitionAt(now);
		boolean hasActiveWork = (dispatcher != null && dispatcher.getCurrentPcb() != null)
				|| !partitionQueues[active].isEmpty();
		return "ARINC 653 " + partitionLabel(active) + " window"
				+ (hasActiveWork ? "" : " (idle - temporal isolation)");
	}

	@Override
	public int size() {
		int total = 0;
		for (LinkedList<PCB> q : partitionQueues) {
			total += q.size();
		}
		return total;
	}

	@Override
	public ArrayList<SimulatedProcess> getReadyQueue() {
		ArrayList<SimulatedProcess> ready = new ArrayList<SimulatedProcess>(size());
		int now = (dispatcher != null) ? dispatcher.getCurrentTime() : 0;
		int active = activePartitionAt(now);
		for (int offset = 0; offset < PARTITION_COUNT; offset++) {
			int idx = (active + offset) % PARTITION_COUNT;
			for (PCB p : partitionQueues[idx]) {
				ready.add(p.getSimulatedProcess());
			}
		}
		return ready;
	}

	@Override
	public String toString() {
		return "ARINC 653 Partitioned (TDMA)";
	}
}
