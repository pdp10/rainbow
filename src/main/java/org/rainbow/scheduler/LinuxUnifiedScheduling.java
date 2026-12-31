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
 * Unified Linux multi-class kernel scheduler combining the kernel's four scheduling bands:
 * <ol>
 * <li>{@code SCHED_DEADLINE} — Earliest Deadline First</li>
 * <li>Real-Time ({@code SCHED_FIFO}, {@code SCHED_RR}) — strictly fixed/inherited priority above normal tasks</li>
 * <li>Fair ({@code SCHED_OTHER}, {@code SCHED_BATCH}) — weighted CFS virtual runtime</li>
 * <li>Idle ({@code SCHED_IDLE}) — executes only when higher bands are empty</li>
 * </ol>
 * <p>
 * Tasks holding an elevated priority via Priority Inheritance or ICPP temporarily promote
 * into the Real-Time band so unrelated medium-priority RT tasks cannot starve a lock holder.
 */
public class LinuxUnifiedScheduling extends TimeSharing implements Interactive, Preemptive {

	private static final int BAND_DEADLINE = 0;
	private static final int BAND_RT = 1;
	private static final int BAND_FAIR = 2;
	private static final int BAND_IDLE = 3;

	private static final int AUTO_RT_THRESHOLD = 25;
	private static final int AUTO_BATCH_THRESHOLD = -20;
	private static final int AUTO_IDLE_THRESHOLD = -35;

	/** Ready processes sorted by band and band-local ordering. */
	private final LinkedList<PCB> readyQueue = new LinkedList<>();
	/** Tracks fair-band initial virtual-runtime placement per PCB. */
	private final Map<PCB, Boolean> fairInitialized = new IdentityHashMap<PCB, Boolean>();
	/** Dispatcher callback interface. */
	private ProcessDispatcherInterface dispatcher;
	/** Most recently executed PCB for time-slice continuation. */
	private PCB lastRun;
	/** Monotonic minimum virtual runtime for the fair band. */
	private long minVruntime = 0L;
	/** Guards against double re-enqueue when woken processes preempt during removal. */
	private boolean preemptedDuringExecute = false;

	/** Multi-band ready-queue comparator. */
	private final Comparator<PCB> unifiedOrder = (a, b) -> {
		int ba = effectiveBand(a);
		int bb = effectiveBand(b);
		if (ba != bb) {
			return Integer.compare(ba, bb);
		}
		if (ba == BAND_DEADLINE) {
			int cmp = Integer.compare(
					a.getSimulatedProcess().getEffectiveAbsoluteDeadline(),
					b.getSimulatedProcess().getEffectiveAbsoluteDeadline());
			if (cmp != 0) {
				return cmp;
			}
		}
		if (ba == BAND_RT || ba == BAND_DEADLINE) {
			int cmp = Integer.compare(b.getActivePriority(), a.getActivePriority());
			if (cmp != 0) {
				return cmp;
			}
		}
		if (ba == BAND_FAIR) {
			int cmp = Long.compare(a.getVirtualRuntime(), b.getVirtualRuntime());
			if (cmp != 0) {
				return cmp;
			}
		}
		return 0;
	};

	/**
	 * Creates a unified Linux multi-class scheduler using {@code timeSlice} for
	 * {@code SCHED_RR} and CFS fairness granularity.
	 *
	 * @param timeSlice base time slice in ticks
	 */
	public LinuxUnifiedScheduling(int timeSlice) {
		super(Math.max(1, timeSlice));
	}

	@Override
	public void setProcessDispatcherInterface(ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
	}

	/**
	 * Resolves the effective Linux {@link SchedulingClass} for a process.
	 *
	 * @param pcb process control block to inspect
	 * @return resolved {@link SchedulingClass}
	 */
	protected SchedulingClass effectiveClass(PCB pcb) {
		SchedulingClass configured = pcb.getSchedulingClass();
		if (configured != SchedulingClass.AUTO) {
			return configured;
		}
		int initPrio = pcb.getSimulatedProcess().getInitialPriority();
		if (initPrio >= AUTO_RT_THRESHOLD) {
			return SchedulingClass.RR;
		}
		if (initPrio <= AUTO_IDLE_THRESHOLD) {
			return SchedulingClass.IDLE;
		}
		if (initPrio <= AUTO_BATCH_THRESHOLD) {
			return SchedulingClass.BATCH;
		}
		return SchedulingClass.OTHER;
	}

	/**
	 * Returns the scheduling band ({@code 0=DEADLINE, 1=RT, 2=FAIR, 3=IDLE}), accounting for PI/ICPP boost.
	 *
	 * @param pcb process control block to classify
	 * @return band index {@code 0..3}
	 */
	protected int effectiveBand(PCB pcb) {
		SchedulingClass cls = effectiveClass(pcb);
		int baseBand = switch (cls) {
		case DEADLINE, MAC_TIME_CONSTRAINT -> BAND_DEADLINE;
		case FIFO, RR, WIN_REALTIME, RT_HI_CRIT, RT_PARTITION_A -> BAND_RT;
		case OTHER, BATCH, WIN_FOREGROUND, WIN_NORMAL, MAC_USER_INTERACTIVE,
				MAC_USER_INITIATED, MAC_UTILITY, RT_PARTITION_B, AI_DECODE, AI_PREFILL, AI_TRAIN, AUTO -> BAND_FAIR;
		case IDLE, WIN_ECOQOS, MAC_BACKGROUND, RT_LO_CRIT, RT_PARTITION_C -> BAND_IDLE;
		};
		if (baseBand > BAND_RT
				&& pcb.getActivePriority() > pcb.getSimulatedProcess().getInitialPriority()) {
			return BAND_RT;
		}
		return baseBand;
	}

	private boolean isSliceGoverned(PCB pcb) {
		int band = effectiveBand(pcb);
		if (band == BAND_FAIR) {
			return true;
		}
		if (band == BAND_RT) {
			SchedulingClass cls = effectiveClass(pcb);
			return cls == SchedulingClass.RR
					|| (cls != SchedulingClass.FIFO && pcb.getActivePriority() >= AUTO_RT_THRESHOLD);
		}
		return false;
	}

	private void placeFairlyIfNeeded(PCB pcb) {
		if (effectiveBand(pcb) != BAND_FAIR) {
			return;
		}
		if (!Boolean.TRUE.equals(fairInitialized.get(pcb))) {
			fairInitialized.put(pcb, Boolean.TRUE);
			pcb.setVirtualRuntime(minVruntime);
			return;
		}
		long halfSlice = LinuxCFSScheduling.scaledDelta(Math.max(1, getTimeSlice()), 0) / 2L;
		long floor = Math.max(0L, minVruntime - halfSlice);
		if (pcb.getVirtualRuntime() < floor) {
			pcb.setVirtualRuntime(floor);
		}
	}

	private void updateMinVruntime(PCB running) {
		long min = Long.MAX_VALUE;
		if (running != null && running.getRemainingTime() > 0 && effectiveBand(running) == BAND_FAIR) {
			min = Math.min(min, running.getVirtualRuntime());
		}
		for (PCB p : readyQueue) {
			if (effectiveBand(p) == BAND_FAIR) {
				min = Math.min(min, p.getVirtualRuntime());
			}
		}
		if (min != Long.MAX_VALUE && min > minVruntime) {
			minVruntime = min;
		}
	}

	@Override
	public boolean shouldPreempt(PCB candidate, PCB running) {
		int candBand = effectiveBand(candidate);
		int runBand = effectiveBand(running);
		if (candBand != runBand) {
			return candBand < runBand;
		}
		return switch (candBand) {
		case BAND_DEADLINE -> candidate.getSimulatedProcess().getEffectiveAbsoluteDeadline()
				< running.getSimulatedProcess().getEffectiveAbsoluteDeadline();
		case BAND_RT -> candidate.getActivePriority() > running.getActivePriority();
		case BAND_FAIR -> effectiveClass(candidate) != SchedulingClass.BATCH
				&& candidate.getVirtualRuntime() < running.getVirtualRuntime();
		default -> false;
		};
	}

	@Override
	public void insert(PCB ready) {
		if (ready == null) {
			return;
		}
		placeFairlyIfNeeded(ready);
		PCB running = (dispatcher != null) ? dispatcher.getCurrentPcb() : null;
		if (running != null && shouldPreempt(ready, running) && dispatcher.canPreemptCurrent(ready)) {
			preemptedDuringExecute = true;
			dispatcher.preemptCurrentPcb();
			readyQueue.addFirst(running);
		}
		readyQueue.addLast(ready);
		readyQueue.sort(unifiedOrder);
	}

	@Override
	public PCB extract() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		PCB next = readyQueue.removeFirst();
		updateMinVruntime(next);
		return next;
	}

	@Override
	public PCB peekReady() {
		return readyQueue.isEmpty() ? null : readyQueue.getFirst();
	}

	@Override
	public void onCoreTick(PCB running, int currentTime) {
		if (running != null) {
			running.addVirtualRuntime(LinuxCFSScheduling.scaledDelta(1, running.getActivePriority()));
		}
	}

	@Override
	public void refreshPriority(PCB pcb, int oldPriority) {
		if (pcb != null && readyQueue.contains(pcb)) {
			readyQueue.sort(unifiedOrder);
		}
	}

	@Override
	public State execute(int time) {
		preemptedDuringExecute = false;
		PCB running = dispatcher.getCurrentPcb();
		if (!running.equals(lastRun)) {
			reset();
		}
		boolean sliced = isSliceGoverned(running);
		int executionTime = sliced ? Math.min(getTimeSlice() - getTick(), time) : time;

		if (effectiveBand(running) == BAND_FAIR) {
			running.addVirtualRuntime(
					LinuxCFSScheduling.scaledDelta(executionTime, running.getActivePriority()));
		}
		setTick(getTick() + executionTime);
		State state = dispatcher.increaseSchedulerTime(executionTime);
		updateMinVruntime(running.getRemainingTime() > 0 ? running : null);

		if (sliced && getTick() >= getTimeSlice() && running.getRemainingTime() != 0) {
			dispatcher.removeCurrentPcb();
			if (!preemptedDuringExecute) {
				readyQueue.addLast(running);
				readyQueue.sort(unifiedOrder);
			}
			reset();
		} else {
			lastRun = running;
		}
		return state;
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
	public String toString() {
		return "Linux Unified (RT + CFS)";
	}
}
