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
 * Apple macOS XNU / Mach Timeshare scheduler with exponential CPU-usage priority decay.
 * <p>
 * Models XNU's classic Mach scheduling bands:
 * <ol>
 * <li><b>Time-Constraint ({@code MAC_TIME_CONSTRAINT} / {@code DEADLINE})</b>: Hard real-time
 *     Earliest Deadline First (Core Audio, display compositor), strictly above fixed/timeshare.</li>
 * <li><b>Fixed Priority ({@code FIFO} / {@code RR} / prio {@code >= 32})</b>: Fixed priority
 *     with no CPU usage decay.</li>
 * <li><b>Mach Timeshare (default)</b>: Consuming CPU increments {@link PCB#getCpuUsage()},
 *     depressing effective active priority ({@code basePriority - cpuUsage / decayStep}), while
 *     waiting or waking from resource waits halves accumulated usage so interactive tasks stay
 *     responsive ahead of sustained CPU-bound workloads.</li>
 * </ol>
 */
public class MacOSXnuTimeshareScheduling extends TimeSharing implements Interactive, Preemptive {

	private static final long serialVersionUID = -5112L;

	private static final int BAND_TIME_CONSTRAINT = 0;
	private static final int BAND_FIXED = 1;
	private static final int BAND_TIMESHARE = 2;
	private static final int FIXED_PRIORITY_THRESHOLD = 32;

	private final int minPriority;
	private final LinkedList<PCB> readyQueue = new LinkedList<PCB>();
	private ProcessDispatcherInterface dispatcher;
	private PCB lastRun;
	private boolean preemptedDuringExecute = false;
	private String statusNote = "";

	private final Comparator<PCB> machOrder = (a, b) -> {
		int ba = effectiveBand(a);
		int bb = effectiveBand(b);
		if (ba != bb) {
			return Integer.compare(ba, bb);
		}
		if (ba == BAND_TIME_CONSTRAINT) {
			int cmp = Integer.compare(
					a.getSimulatedProcess().getEffectiveAbsoluteDeadline(),
					b.getSimulatedProcess().getEffectiveAbsoluteDeadline());
			if (cmp != 0) {
				return cmp;
			}
		}
		return Integer.compare(b.getActivePriority(), a.getActivePriority());
	};

	/**
	 * Creates a macOS XNU Mach timeshare scheduler.
	 *
	 * @param timeSlice   Mach quantum and CPU-usage decay step in ticks
	 * @param minPriority minimum allowed decayed priority
	 */
	public MacOSXnuTimeshareScheduling(int timeSlice, int minPriority) {
		super(Math.max(1, timeSlice));
		this.minPriority = minPriority;
	}

	@Override
	public void setProcessDispatcherInterface(ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
	}

	private int effectiveBand(PCB pcb) {
		SchedulingClass cls = pcb.getSchedulingClass();
		if (cls == SchedulingClass.MAC_TIME_CONSTRAINT || cls == SchedulingClass.DEADLINE) {
			return BAND_TIME_CONSTRAINT;
		}
		if (cls == SchedulingClass.FIFO || cls == SchedulingClass.RR
				|| cls == SchedulingClass.WIN_REALTIME
				|| pcb.getSimulatedProcess().getInitialPriority() >= FIXED_PRIORITY_THRESHOLD) {
			return BAND_FIXED;
		}
		return BAND_TIMESHARE;
	}

	private void recomputeMachPriority(PCB pcb) {
		if (effectiveBand(pcb) != BAND_TIMESHARE) {
			return;
		}
		int base = pcb.getSimulatedProcess().getInitialPriority();
		// Preserve external Priority Inheritance / ICPP lock-protocol elevation.
		if (pcb.getActivePriority() > base) {
			return;
		}
		int penalty = pcb.getCpuUsage() / Math.max(1, getTimeSlice());
		int depressed = Math.max(minPriority, base - penalty);
		pcb.setActivePriority(depressed);
	}

	private void decayWaitingTasks(int now) {
		boolean changed = false;
		int step = Math.max(1, getTimeSlice());
		for (PCB p : readyQueue) {
			if (effectiveBand(p) != BAND_TIMESHARE || p.getCpuUsage() <= 0) {
				continue;
			}
			int since = p.getReadySinceTick();
			if (since >= 0 && (now - since) >= step) {
				p.setCpuUsage(p.getCpuUsage() / 2);
				p.setReadySinceTick(now);
				recomputeMachPriority(p);
				changed = true;
			}
		}
		if (changed) {
			readyQueue.sort(machOrder);
		}
	}

	@Override
	public boolean shouldPreempt(PCB candidate, PCB running) {
		int cb = effectiveBand(candidate);
		int rb = effectiveBand(running);
		if (cb != rb) {
			return cb < rb;
		}
		if (cb == BAND_TIME_CONSTRAINT) {
			return candidate.getSimulatedProcess().getEffectiveAbsoluteDeadline()
					< running.getSimulatedProcess().getEffectiveAbsoluteDeadline();
		}
		return candidate.getActivePriority() > running.getActivePriority();
	}

	@Override
	public boolean isHigherUrgency(PCB candidate, PCB running) {
		return shouldPreempt(candidate, running);
	}

	@Override
	public void onWakeup(PCB pcb) {
		if (pcb == null) {
			return;
		}
		if (effectiveBand(pcb) == BAND_TIMESHARE && pcb.getCpuUsage() > 0) {
			pcb.setCpuUsage(pcb.getCpuUsage() / 2);
			recomputeMachPriority(pcb);
			statusNote = "Mach wait decay -> " + pcb.getSimulatedProcess().getName()
					+ " (prio " + pcb.getActivePriority() + ")";
		}
		insert(pcb);
	}

	@Override
	public void insert(PCB ready) {
		if (ready == null) {
			return;
		}
		recomputeMachPriority(ready);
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
		readyQueue.sort(machOrder);
	}

	@Override
	public PCB extract() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		int now = (dispatcher != null) ? dispatcher.getCurrentTime() : 0;
		decayWaitingTasks(now);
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
			readyQueue.sort(machOrder);
		}
	}

	@Override
	public void onCoreTick(PCB running, int currentTime) {
		if (running != null && effectiveBand(running) == BAND_TIMESHARE) {
			running.setCpuUsage(running.getCpuUsage() + 1);
			recomputeMachPriority(running);
		}
		decayWaitingTasks(currentTime);
	}

	@Override
	public State execute(int time) {
		preemptedDuringExecute = false;
		PCB running = dispatcher.getCurrentPcb();
		if (!running.equals(lastRun)) {
			reset();
		}
		boolean sliced = (effectiveBand(running) != BAND_TIME_CONSTRAINT);
		int remainingSlice = Math.max(1, getTimeSlice() - getTick());
		int executionTime = sliced ? Math.min(remainingSlice, time) : time;

		setTick(getTick() + executionTime);
		State state = dispatcher.increaseSchedulerTime(executionTime);
		statusNote = "";

		if (effectiveBand(running) == BAND_TIMESHARE && running.getRemainingTime() > 0) {
			int before = running.getActivePriority();
			running.setCpuUsage(running.getCpuUsage() + executionTime);
			recomputeMachPriority(running);
			if (running.getActivePriority() < before) {
				statusNote = "Mach CPU decay -> " + running.getSimulatedProcess().getName()
						+ " (prio " + running.getActivePriority() + ")";
			}
		}

		int now = dispatcher.getCurrentTime();
		decayWaitingTasks(now);

		if (sliced && getTick() >= getTimeSlice() && running.getRemainingTime() != 0) {
			dispatcher.removeCurrentPcb();
			if (!preemptedDuringExecute && !readyQueue.contains(running)) {
				running.setReadySinceTick(now);
				readyQueue.addLast(running);
				readyQueue.sort(machOrder);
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
		ArrayList<SimulatedProcess> ready = new ArrayList<SimulatedProcess>(readyQueue.size());
		for (PCB p : readyQueue) {
			ready.add(p.getSimulatedProcess());
		}
		return ready;
	}

	@Override
	public String toString() {
		return "macOS XNU Mach Timeshare";
	}
}
