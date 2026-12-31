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

import org.rainbow.data.PCB;
import org.rainbow.data.State;

/**
 * Linux EEVDF ({@code Earliest Eligible Virtual Deadline First}, Linux 6.6+) scheduler.
 * <p>
 * Tracks each process's weighted virtual runtime alongside the weighted average fair
 * clock {@code V_bar}. Only eligible tasks ({@code vruntime <= V_bar}, i.e., non-negative
 * lag) compete on earliest virtual deadline {@code vd = vruntime + slice / weight}.
 * Processes may specify a custom request slice via {@code runtimeBudget}.
 */
public class LinuxEEVDFScheduling extends LinuxCFSScheduling {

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

	private void refreshVirtualDeadline(PCB pcb) {
		long vd = pcb.getVirtualRuntime() + scaledDelta(sliceFor(pcb), pcb.getActivePriority());
		pcb.setVirtualDeadline(vd);
	}

	private long computeWeightedFairClock(PCB extraCandidate) {
		double weightedSum = 0.0;
		double totalWeight = 0.0;
		PCB running = (dispatcher != null) ? dispatcher.getCurrentPcb() : null;
		if (running != null && running.getRemainingTime() > 0) {
			double w = weightForPriority(running.getActivePriority());
			weightedSum += w * running.getVirtualRuntime();
			totalWeight += w;
		}
		for (PCB p : readyQueue) {
			double w = weightForPriority(p.getActivePriority());
			weightedSum += w * p.getVirtualRuntime();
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
		refreshVirtualDeadline(candidate);
		refreshVirtualDeadline(running);
		long fairClock = computeWeightedFairClock(candidate);
		if (!isEligible(candidate, fairClock)) {
			return false;
		}
		return candidate.getVirtualDeadline() < running.getVirtualDeadline();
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
			refreshVirtualDeadline(running);
			readyQueue.add(running);
		}
		readyQueue.add(ready);
	}

	private PCB selectBestCandidate() {
		long fairClock = computeWeightedFairClock(null);
		PCB bestEligible = null;
		PCB lowestVruntime = null;
		for (PCB p : readyQueue) {
			refreshVirtualDeadline(p);
			if (lowestVruntime == null || p.getVirtualRuntime() < lowestVruntime.getVirtualRuntime()) {
				lowestVruntime = p;
			}
			if (isEligible(p, fairClock)) {
				if (bestEligible == null
						|| p.getVirtualDeadline() < bestEligible.getVirtualDeadline()
						|| (p.getVirtualDeadline() == bestEligible.getVirtualDeadline()
								&& p.getVirtualRuntime() < bestEligible.getVirtualRuntime())) {
					bestEligible = p;
				}
			}
		}
		return (bestEligible != null) ? bestEligible : lowestVruntime;
	}

	@Override
	public PCB extract() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		PCB chosen = selectBestCandidate();
		readyQueue.remove(chosen);
		updateMinVruntime(chosen);
		return chosen;
	}

	@Override
	public PCB peekReady() {
		return readyQueue.isEmpty() ? null : selectBestCandidate();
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
				refreshVirtualDeadline(running);
				readyQueue.add(running);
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
