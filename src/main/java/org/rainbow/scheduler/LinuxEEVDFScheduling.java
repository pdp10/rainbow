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

import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Predicate;
import org.rainbow.data.PCB;
import org.rainbow.data.State;

/**
 * Linux EEVDF ({@code Earliest Eligible Virtual Deadline First}, Linux 6.6+) scheduler.
 * <p>
 * Tracks each process's weighted virtual runtime alongside the weighted average fair
 * clock {@code V_bar} in {@code O(1)} incremental time, backed by dual Red-Black trees
 * ordered by virtual deadline ({@link #eevdfQueue}) and virtual runtime ({@link #readyQueue}).
 * Only eligible tasks ({@code vruntime <= V_bar}, i.e., non-negative lag) compete on
 * earliest virtual deadline {@code vd = vruntime + slice / weight}.
 * Processes may specify a custom request slice via {@code runtimeBudget}.
 */
public class LinuxEEVDFScheduling extends LinuxCFSScheduling {

	private static final Comparator<PCB> EEVDF_ORDER = (a, b) -> {
		int cmp = Long.compare(a.getVirtualDeadline(), b.getVirtualDeadline());
		if (cmp != 0) {
			return cmp;
		}
		cmp = Long.compare(a.getVirtualRuntime(), b.getVirtualRuntime());
		if (cmp != 0) {
			return cmp;
		}
		return Integer.compare(a.getSimulatedProcess().getId(), b.getSimulatedProcess().getId());
	};

	private final TreeSet<PCB> eevdfQueue = new TreeSet<>(EEVDF_ORDER);
	private final Map<PCB, Double> queuedWeight = new IdentityHashMap<>();
	private final Map<PCB, Long> queuedVruntime = new IdentityHashMap<>();
	private double readyWeightedSum = 0.0;
	private double readyTotalWeight = 0.0;

	/**
	 * Creates a Linux EEVDF scheduler with {@code timeSlice} as the default request slice.
	 *
	 * @param timeSlice default request slice in ticks
	 */
	public LinuxEEVDFScheduling(int timeSlice) {
		super(timeSlice);
	}

	private int sliceFor(PCB pcb) {
		return sliceFor(pcb, getTimeSlice());
	}

	@Override
	public int sliceFor(PCB pcb, int defaultSlice) {
		if (pcb != null && pcb.getSimulatedProcess().getRuntimeBudget() > 0) {
			return pcb.getSimulatedProcess().getRuntimeBudget();
		}
		return Math.max(1, defaultSlice);
	}

	private long computeVirtualDeadline(PCB pcb) {
		return pcb.getVirtualRuntime() + scaledDelta(sliceFor(pcb), pcb.getActivePriority());
	}

	private void refreshVirtualDeadline(PCB pcb) {
		pcb.setVirtualDeadline(computeVirtualDeadline(pcb));
	}

	private void addToQueues(PCB pcb) {
		refreshVirtualDeadline(pcb);
		if (readyQueue.add(pcb)) {
			eevdfQueue.add(pcb);
			double w = weightForPriority(pcb.getActivePriority());
			long vr = pcb.getVirtualRuntime();
			queuedWeight.put(pcb, Double.valueOf(w));
			queuedVruntime.put(pcb, Long.valueOf(vr));
			readyWeightedSum += w * vr;
			readyTotalWeight += w;
		}
	}

	private void removeFromQueues(PCB pcb) {
		if (readyQueue.remove(pcb)) {
			eevdfQueue.remove(pcb);
			Double w = queuedWeight.remove(pcb);
			Long vr = queuedVruntime.remove(pcb);
			if (w != null && vr != null) {
				readyWeightedSum -= w.doubleValue() * vr.longValue();
				readyTotalWeight -= w.doubleValue();
				if (readyQueue.isEmpty()) {
					readyWeightedSum = 0.0;
					readyTotalWeight = 0.0;
				}
			}
		}
	}

	private long computeWeightedFairClock(PCB extraCandidate) {
		double weightedSum = readyWeightedSum;
		double totalWeight = readyTotalWeight;
		PCB running = (dispatcher != null) ? dispatcher.getCurrentPcb() : null;
		if (running != null && running.getRemainingTime() > 0) {
			double w = weightForPriority(running.getActivePriority());
			weightedSum += w * running.getVirtualRuntime();
			totalWeight += w;
		}
		if (extraCandidate != null) {
			double w = weightForPriority(extraCandidate.getActivePriority());
			weightedSum += w * extraCandidate.getVirtualRuntime();
			totalWeight += w;
		}
		if (totalWeight <= 0.0) {
			return minVruntime;
		}
		return Math.round(weightedSum / totalWeight);
	}

	private boolean isEligible(PCB pcb, long fairClock) {
		return pcb.getVirtualRuntime() <= fairClock + 1L;
	}

	@Override
	public boolean shouldPreempt(PCB candidate, PCB running) {
		long candVd = computeVirtualDeadline(candidate);
		long runVd = computeVirtualDeadline(running);
		long fairClock = computeWeightedFairClock(queuedWeight.containsKey(candidate) ? null : candidate);
		if (!isEligible(candidate, fairClock)) {
			return false;
		}
		return candVd < runVd;
	}

	@Override
	public void insert(PCB ready) {
		if (ready == null) {
			return;
		}
		placeFairly(ready);
		refreshVirtualDeadline(ready);
		PCB running = (dispatcher != null) ? dispatcher.getCurrentPcb() : null;
		if (running != null && shouldPreempt(ready, running) && dispatcher.canPreemptCurrent(ready)) {
			preemptedDuringExecute = true;
			dispatcher.preemptCurrentPcb();
			addToQueues(running);
		}
		addToQueues(ready);
	}

	@Override
	public void refreshPriority(PCB pcb, int oldPriority) {
		if (pcb == null || !queuedWeight.containsKey(pcb)) {
			return;
		}
		removeFromQueues(pcb);
		addToQueues(pcb);
	}

	private PCB selectBestCandidate(Predicate<PCB> filter) {
		long fairClock = computeWeightedFairClock(null);
		for (PCB p : eevdfQueue) {
			if (filter != null && !filter.test(p)) {
				continue;
			}
			if (isEligible(p, fairClock)) {
				return p;
			}
		}
		// Fallback to lowest vruntime among matching tasks (only reachable when filter excludes all eligible)
		if (filter == null) {
			return readyQueue.isEmpty() ? null : readyQueue.first();
		}
		for (PCB p : readyQueue) {
			if (filter.test(p)) {
				return p;
			}
		}
		return null;
	}

	@Override
	public PCB extract() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		PCB chosen = selectBestCandidate(null);
		if (chosen == null) {
			return null;
		}
		removeFromQueues(chosen);
		updateMinVruntime(chosen);
		return chosen;
	}

	@Override
	public PCB extractMatching(Predicate<PCB> predicate) {
		if (readyQueue.isEmpty()) {
			return null;
		}
		PCB chosen = selectBestCandidate(predicate);
		if (chosen == null) {
			return null;
		}
		removeFromQueues(chosen);
		updateMinVruntime(chosen);
		return chosen;
	}

	@Override
	public PCB peekReady() {
		return readyQueue.isEmpty() ? null : selectBestCandidate(null);
	}

	@Override
	public State execute(int time) {
		preemptedDuringExecute = false;
		PCB running = dispatcher.getCurrentPcb();
		if (!running.equals(lastRun)) {
			reset();
		}
		int remainingSlice = sliceFor(running) - getTick();
		if (remainingSlice <= 0) {
			remainingSlice = sliceFor(running);
			reset();
		}
		int executionTime = Math.min(remainingSlice, time);

		running.addVirtualRuntime(scaledDelta(executionTime, running.getActivePriority()));
		refreshVirtualDeadline(running);
		setTick(getTick() + executionTime);
		State state = dispatcher.increaseSchedulerTime(executionTime);
		updateMinVruntime(running.getRemainingTime() > 0 ? running : null);

		if (getTick() >= sliceFor(running) && running.getRemainingTime() != 0) {
			dispatcher.removeCurrentPcb();
			if (!preemptedDuringExecute) {
				addToQueues(running);
			}
			reset();
		} else {
			lastRun = running;
		}
		return state;
	}

	@Override
	public String toString() {
		return "Linux EEVDF (SCHED_OTHER 6.6+)";
	}
}
