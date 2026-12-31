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
import java.util.Iterator;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Predicate;
import org.rainbow.data.PCB;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;

/**
 * Linux Completely Fair Scheduler ({@code SCHED_OTHER}) implementation.
 * <p>
 * Priorities map exponentially to kernel CPU weights ({@code 1024 * 1.25^nice}),
 * scaling each process's virtual runtime inversely with its weight. Newly arriving
 * tasks start at {@code min_vruntime}, woken blocked tasks receive bounded wakeup lag
 * credit, and runnable tasks with lower {@code vruntime} preempt the running task
 * on activation/wakeup or at minimum granularity boundaries.
 */
public class LinuxCFSScheduling extends TimeSharing implements Interactive, Preemptive {

	/** Scaled unit weight corresponding to nice 0 / priority 0. */
	protected static final double BASE_WEIGHT = 1024.0;

	/** Fixed-point scaling factor for deterministic integer virtual-runtime math. */
	protected static final double VRUNTIME_SCALE = 1024.0;

	private static final Comparator<PCB> CFS_ORDER = (a, b) -> {
		int cmp = Long.compare(a.getVirtualRuntime(), b.getVirtualRuntime());
		if (cmp != 0) {
			return cmp;
		}
		return Integer.compare(a.getSimulatedProcess().getId(), b.getSimulatedProcess().getId());
	};

	/** Ordered Red-Black tree ready queue awaiting CPU under CFS ({@code O(log P)} insert/extract). */
	protected final TreeSet<PCB> readyQueue = new TreeSet<>(CFS_ORDER);

	/** Tracks whether each PCB has already received initial {@code min_vruntime} placement. */
	protected final Map<PCB, Boolean> initialized = new IdentityHashMap<PCB, Boolean>();

	/** Dispatcher callback reference. */
	protected ProcessDispatcherInterface dispatcher;

	/** Last executed PCB for time-slice continuation tracking. */
	protected PCB lastRun;

	/** Monotonically non-decreasing minimum virtual runtime of the CFS runqueue. */
	protected long minVruntime = 0L;

	/** Guards against double re-enqueue when a wakeup during {@code removeCurrentPcb} preempts {@code lastRun}. */
	protected boolean preemptedDuringExecute = false;

	/**
	 * Creates a Linux CFS scheduler using {@code timeSlice} as minimum scheduling granularity.
	 *
	 * @param timeSlice minimum scheduling granularity in ticks
	 */
	public LinuxCFSScheduling(int timeSlice) {
		super(Math.max(1, timeSlice));
	}

	/**
	 * Computes Linux-style exponential weight for a Rainbow priority (clamped to {@code [-20, 20]}).
	 *
	 * @param priority active process priority (higher value = higher CPU share)
	 * @return positive weight value centered at {@code 1024.0} for priority {@code 0}
	 */
	public static double weightForPriority(int priority) {
		int clamped = Math.max(-20, Math.min(20, priority));
		return BASE_WEIGHT * Math.pow(1.25, clamped);
	}

	/**
	 * Computes scaled virtual runtime delta for {@code ticks} executed at {@code priority}.
	 *
	 * @param ticks    CPU ticks consumed
	 * @param priority effective priority during execution
	 * @return positive scaled virtual runtime delta
	 */
	public static long scaledDelta(int ticks, int priority) {
		if (ticks <= 0) {
			return 0L;
		}
		double delta = (ticks * BASE_WEIGHT * VRUNTIME_SCALE) / weightForPriority(priority);
		return Math.max(1L, Math.round(delta));
	}

	@Override
	public void setProcessDispatcherInterface(ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
	}

	/**
	 * Places an arriving or woken {@code pcb} fairly relative to {@link #minVruntime}.
	 *
	 * @param pcb process entering the ready queue (must not be a preempted runner)
	 */
	protected void placeFairly(PCB pcb) {
		if (!Boolean.TRUE.equals(initialized.get(pcb))) {
			initialized.put(pcb, Boolean.TRUE);
			pcb.setVirtualRuntime(minVruntime);
			return;
		}
		long halfSlice = scaledDelta(Math.max(1, getTimeSlice()), 0) / 2L;
		long floorVruntime = Math.max(0L, minVruntime - halfSlice);
		if (pcb.getVirtualRuntime() < floorVruntime) {
			pcb.setVirtualRuntime(floorVruntime);
		}
	}

	/**
	 * Updates {@link #minVruntime} monotonically from all currently runnable tasks in {@code O(1)}.
	 *
	 * @param running currently active PCB, or {@code null}
	 */
	protected void updateMinVruntime(PCB running) {
		long candidate = Long.MAX_VALUE;
		if (running != null && running.getRemainingTime() > 0) {
			candidate = Math.min(candidate, running.getVirtualRuntime());
		}
		if (!readyQueue.isEmpty()) {
			candidate = Math.min(candidate, readyQueue.first().getVirtualRuntime());
		}
		if (candidate != Long.MAX_VALUE && candidate > minVruntime) {
			minVruntime = candidate;
		}
	}

	/**
	 * Inserts {@code pcb} into the {@link #readyQueue} Red-Black tree in {@code O(log P)}.
	 *
	 * @param pcb ready process control block to enqueue
	 */
	protected void enqueueSorted(PCB pcb) {
		readyQueue.add(pcb);
	}

	@Override
	public boolean shouldPreempt(PCB candidate, PCB running) {
		return candidate.getVirtualRuntime() < running.getVirtualRuntime();
	}

	@Override
	public boolean isHigherUrgency(PCB candidate, PCB running) {
		return candidate.getVirtualRuntime() < running.getVirtualRuntime();
	}

	@Override
	public void onCoreTick(PCB running, int currentTime) {
		if (running != null) {
			running.addVirtualRuntime(scaledDelta(1, running.getActivePriority()));
		}
	}

	@Override
	public void insert(PCB ready) {
		if (ready == null) {
			return;
		}
		placeFairly(ready);
		PCB running = (dispatcher != null) ? dispatcher.getCurrentPcb() : null;
		if (running != null && shouldPreempt(ready, running) && dispatcher.canPreemptCurrent(ready)) {
			preemptedDuringExecute = true;
			dispatcher.preemptCurrentPcb();
			enqueueSorted(running);
		}
		enqueueSorted(ready);
	}

	@Override
	public PCB extract() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		PCB next = readyQueue.pollFirst();
		updateMinVruntime(next);
		return next;
	}

	@Override
	public PCB extractMatching(Predicate<PCB> predicate) {
		if (readyQueue.isEmpty()) {
			return null;
		}
		for (Iterator<PCB> it = readyQueue.iterator(); it.hasNext();) {
			PCB candidate = it.next();
			if (predicate.test(candidate)) {
				it.remove();
				updateMinVruntime(candidate);
				return candidate;
			}
		}
		return null;
	}

	@Override
	public PCB peekReady() {
		return readyQueue.isEmpty() ? null : readyQueue.first();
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

		running.addVirtualRuntime(scaledDelta(executionTime, running.getActivePriority()));
		setTick(getTick() + executionTime);
		State state = dispatcher.increaseSchedulerTime(executionTime);
		updateMinVruntime(running.getRemainingTime() > 0 ? running : null);

		if (getTick() == getTimeSlice() && running.getRemainingTime() != 0) {
			dispatcher.removeCurrentPcb();
			if (!preemptedDuringExecute) {
				enqueueSorted(running);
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
		for (PCB pcb : readyQueue) {
			ready.add(pcb.getSimulatedProcess());
		}
		return ready;
	}

	@Override
	public String toString() {
		return "Linux CFS (SCHED_OTHER)";
	}
}
