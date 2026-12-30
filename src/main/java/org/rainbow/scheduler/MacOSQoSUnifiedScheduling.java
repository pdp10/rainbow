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
 * Apple macOS <b>QoS Unified (XNU Clutch / Grand Central Dispatch)</b> scheduler.
 * <p>
 * Models modern macOS (Apple Silicon / XNU Clutch) Quality-of-Service scheduling across six tiers:
 * <ol>
 * <li><b>Time-Constraint ({@code MAC_TIME_CONSTRAINT})</b>: Hard real-time Earliest Deadline First
 *     (Core Audio, display pipeline), strictly preempting all QoS buckets.</li>
 * <li><b>User-Interactive ({@code MAC_USER_INTERACTIVE})</b>: Weight {@code 16}, tightest Clutch
 *     bucket virtual deadline for UI animation and event latency.</li>
 * <li><b>User-Initiated ({@code MAC_USER_INITIATED})</b>: Weight {@code 8}.</li>
 * <li><b>Default ({@code OTHER} / {@code AUTO})</b>: Weight {@code 4}.</li>
 * <li><b>Utility ({@code MAC_UTILITY})</b>: Weight {@code 2}, {@code 2x} throughput slice.</li>
 * <li><b>Background ({@code MAC_BACKGROUND} / {@code IDLE})</b>: Weight {@code 1}, {@code 2x}
 *     slice (pairs with {@code cpuAffinity} for Apple Silicon E-core placement).</li>
 * </ol>
 * Using Clutch-style QoS-weighted virtual deadlines ensures User-Interactive and User-Initiated
 * tasks dominate responsiveness while Utility and Background buckets remain starvation-free.
 * Lock-protocol elevation (XNU Turnstile Priority Inheritance) dynamically overrides effective QoS.
 */
public class MacOSQoSUnifiedScheduling extends TimeSharing implements Interactive, Preemptive {

	private static final long serialVersionUID = -5113L;

	/** Time-Constraint real-time tier index. */
	public static final int TIER_TIME_CONSTRAINT = 0;
	/** User-Interactive QoS tier index. */
	public static final int TIER_USER_INTERACTIVE = 1;
	/** User-Initiated QoS tier index. */
	public static final int TIER_USER_INITIATED = 2;
	/** Default QoS tier index. */
	public static final int TIER_DEFAULT = 3;
	/** Utility QoS tier index. */
	public static final int TIER_UTILITY = 4;
	/** Background QoS tier index. */
	public static final int TIER_BACKGROUND = 5;

	private static final double[] TIER_WEIGHTS = { 32.0, 16.0, 8.0, 4.0, 2.0, 1.0 };
	private static final long[] TIER_DEADLINE_OFFSET = { 0L, 1024L, 2048L, 4096L, 8192L, 16384L };
	private static final long VRUNTIME_SCALE = 1024L;

	private final LinkedList<PCB> readyQueue = new LinkedList<PCB>();
	private final Map<PCB, Boolean> qosInitialized = new IdentityHashMap<PCB, Boolean>();
	private ProcessDispatcherInterface dispatcher;
	private PCB lastRun;
	private long minVruntime = 0L;
	private boolean preemptedDuringExecute = false;
	private String statusNote = "";

	private final Comparator<PCB> clutchOrder = (a, b) -> {
		boolean aRt = (effectiveTier(a) == TIER_TIME_CONSTRAINT);
		boolean bRt = (effectiveTier(b) == TIER_TIME_CONSTRAINT);
		if (aRt != bRt) {
			return aRt ? -1 : 1;
		}
		if (aRt) {
			int cmp = Integer.compare(
					a.getSimulatedProcess().getEffectiveAbsoluteDeadline(),
					b.getSimulatedProcess().getEffectiveAbsoluteDeadline());
			if (cmp != 0) {
				return cmp;
			}
			return Integer.compare(b.getActivePriority(), a.getActivePriority());
		}
		// XNU Clutch root-bucket virtual deadline ordering (lower virtual deadline wins)
		int cmp = Long.compare(a.getVirtualDeadline(), b.getVirtualDeadline());
		if (cmp != 0) {
			return cmp;
		}
		cmp = Integer.compare(effectiveTier(a), effectiveTier(b));
		if (cmp != 0) {
			return cmp;
		}
		return Integer.compare(b.getActivePriority(), a.getActivePriority());
	};

	/**
	 * Creates a macOS QoS Unified (XNU Clutch) scheduler.
	 *
	 * @param timeSlice base interactive quantum in ticks
	 */
	public MacOSQoSUnifiedScheduling(int timeSlice) {
		super(Math.max(1, timeSlice));
	}

	@Override
	public void setProcessDispatcherInterface(ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
	}

	/**
	 * Resolves the effective macOS QoS tier ({@code 0..5}) for {@code pcb}, honoring XNU Turnstile
	 * QoS override when lock-protocol priority inheritance boosts {@code activePriority}.
	 *
	 * @param pcb process control block
	 * @return QoS tier index {@code 0..5}
	 */
	public static int effectiveTier(PCB pcb) {
		int baseTier = baseTierFor(pcb.getSchedulingClass(), pcb.getSimulatedProcess().getInitialPriority());
		if (pcb.getActivePriority() > pcb.getSimulatedProcess().getInitialPriority()) {
			int overrideTier = tierFromPriority(pcb.getActivePriority());
			return Math.min(baseTier, overrideTier);
		}
		return baseTier;
	}

	/**
	 * Maps a {@link SchedulingClass} and fallback priority to a macOS QoS tier ({@code 0..5}).
	 *
	 * @param cls      scheduling class metadata
	 * @param priority priority fallback when class is {@link SchedulingClass#AUTO}
	 * @return QoS tier index {@code 0..5}
	 */
	public static int baseTierFor(SchedulingClass cls, int priority) {
		if (cls == null) {
			return tierFromPriority(priority);
		}
		return switch (cls) {
		case MAC_TIME_CONSTRAINT, DEADLINE -> TIER_TIME_CONSTRAINT;
		case MAC_USER_INTERACTIVE, WIN_REALTIME, FIFO, RR -> TIER_USER_INTERACTIVE;
		case MAC_USER_INITIATED, WIN_FOREGROUND, AI_DECODE, AI_PREFILL -> TIER_USER_INITIATED;
		case MAC_UTILITY, BATCH, AI_TRAIN -> TIER_UTILITY;
		case MAC_BACKGROUND, IDLE, WIN_ECOQOS -> TIER_BACKGROUND;
		case OTHER, WIN_NORMAL, AUTO, RT_HI_CRIT, RT_LO_CRIT,
				RT_PARTITION_A, RT_PARTITION_B, RT_PARTITION_C -> tierFromPriority(priority);
		};
	}

	private static int tierFromPriority(int priority) {
		if (priority >= 30) {
			return TIER_TIME_CONSTRAINT;
		}
		if (priority >= 20) {
			return TIER_USER_INTERACTIVE;
		}
		if (priority >= 10) {
			return TIER_USER_INITIATED;
		}
		if (priority >= 0) {
			return TIER_DEFAULT;
		}
		if (priority >= -15) {
			return TIER_UTILITY;
		}
		return TIER_BACKGROUND;
	}

	private static long clutchDelta(int ticks, int tier) {
		double weight = TIER_WEIGHTS[Math.max(0, Math.min(TIER_WEIGHTS.length - 1, tier))];
		return Math.max(1L, Math.round((ticks * 4.0 * VRUNTIME_SCALE) / weight));
	}

	private void refreshClutchDeadline(PCB pcb) {
		int tier = effectiveTier(pcb);
		if (tier == TIER_TIME_CONSTRAINT) {
			pcb.setVirtualDeadline(0L);
			return;
		}
		long vd = pcb.getVirtualRuntime() + TIER_DEADLINE_OFFSET[tier];
		pcb.setVirtualDeadline(vd);
	}

	private void placeInClutchIfNeeded(PCB pcb) {
		if (effectiveTier(pcb) == TIER_TIME_CONSTRAINT) {
			return;
		}
		if (!Boolean.TRUE.equals(qosInitialized.get(pcb))) {
			qosInitialized.put(pcb, Boolean.TRUE);
			pcb.setVirtualRuntime(minVruntime);
		} else if (pcb.getVirtualRuntime() < minVruntime) {
			long floor = Math.max(0L, minVruntime - VRUNTIME_SCALE);
			if (pcb.getVirtualRuntime() < floor) {
				pcb.setVirtualRuntime(floor);
			}
		}
		refreshClutchDeadline(pcb);
	}

	private void updateMinVruntime(PCB running) {
		long min = Long.MAX_VALUE;
		if (running != null && running.getRemainingTime() > 0
				&& effectiveTier(running) != TIER_TIME_CONSTRAINT) {
			min = Math.min(min, running.getVirtualRuntime());
		}
		for (PCB p : readyQueue) {
			if (effectiveTier(p) != TIER_TIME_CONSTRAINT) {
				min = Math.min(min, p.getVirtualRuntime());
			}
		}
		if (min != Long.MAX_VALUE && min > minVruntime) {
			minVruntime = min;
		}
	}

	@Override
	public int sliceFor(PCB pcb, int defaultSlice) {
		int base = Math.max(1, defaultSlice);
		int tier = effectiveTier(pcb);
		if (tier == TIER_UTILITY || tier == TIER_BACKGROUND) {
			return base * 2;
		}
		return base;
	}

	@Override
	public boolean shouldPreempt(PCB candidate, PCB running) {
		int ct = effectiveTier(candidate);
		int rt = effectiveTier(running);
		if (ct == TIER_TIME_CONSTRAINT || rt == TIER_TIME_CONSTRAINT) {
			if (ct != rt) {
				return ct == TIER_TIME_CONSTRAINT;
			}
			return candidate.getSimulatedProcess().getEffectiveAbsoluteDeadline()
					< running.getSimulatedProcess().getEffectiveAbsoluteDeadline();
		}
		refreshClutchDeadline(candidate);
		refreshClutchDeadline(running);
		return candidate.getVirtualDeadline() < running.getVirtualDeadline();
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
		placeInClutchIfNeeded(ready);
		PCB running = (dispatcher != null) ? dispatcher.getCurrentPcb() : null;
		if (running != null && shouldPreempt(ready, running) && dispatcher.canPreemptCurrent(ready)) {
			preemptedDuringExecute = true;
			dispatcher.preemptCurrentPcb();
			refreshClutchDeadline(running);
			readyQueue.addFirst(running);
		}
		readyQueue.addLast(ready);
		readyQueue.sort(clutchOrder);
	}

	@Override
	public PCB extract() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		for (PCB p : readyQueue) {
			refreshClutchDeadline(p);
		}
		readyQueue.sort(clutchOrder);
		PCB next = readyQueue.removeFirst();
		updateMinVruntime(next);
		statusNote = "QoS tier: " + tierLabel(effectiveTier(next));
		return next;
	}

	private static String tierLabel(int tier) {
		return switch (tier) {
		case TIER_TIME_CONSTRAINT -> "Time-Constraint";
		case TIER_USER_INTERACTIVE -> "User-Interactive";
		case TIER_USER_INITIATED -> "User-Initiated";
		case TIER_DEFAULT -> "Default";
		case TIER_UTILITY -> "Utility";
		default -> "Background";
		};
	}

	@Override
	public PCB peekReady() {
		return readyQueue.isEmpty() ? null : readyQueue.getFirst();
	}

	@Override
	public void refreshPriority(PCB pcb, int oldPriority) {
		if (pcb != null) {
			refreshClutchDeadline(pcb);
			if (readyQueue.contains(pcb)) {
				readyQueue.sort(clutchOrder);
			}
		}
	}

	@Override
	public void onCoreTick(PCB running, int currentTime) {
		if (running != null && effectiveTier(running) != TIER_TIME_CONSTRAINT) {
			running.addVirtualRuntime(clutchDelta(1, effectiveTier(running)));
			refreshClutchDeadline(running);
			updateMinVruntime(running);
		}
	}

	@Override
	public State execute(int time) {
		preemptedDuringExecute = false;
		PCB running = dispatcher.getCurrentPcb();
		if (!running.equals(lastRun)) {
			reset();
		}
		int tier = effectiveTier(running);
		boolean sliced = (tier != TIER_TIME_CONSTRAINT);
		int quantum = sliceFor(running, getTimeSlice());
		int remainingSlice = Math.max(1, quantum - getTick());
		int executionTime = sliced ? Math.min(remainingSlice, time) : time;

		if (sliced) {
			running.addVirtualRuntime(clutchDelta(executionTime, tier));
			refreshClutchDeadline(running);
		}
		statusNote = "QoS tier: " + tierLabel(tier);
		setTick(getTick() + executionTime);
		State state = dispatcher.increaseSchedulerTime(executionTime);
		updateMinVruntime(running.getRemainingTime() > 0 ? running : null);

		if (sliced && getTick() >= quantum && running.getRemainingTime() != 0) {
			dispatcher.removeCurrentPcb();
			if (!preemptedDuringExecute && !readyQueue.contains(running)) {
				refreshClutchDeadline(running);
				readyQueue.addLast(running);
				readyQueue.sort(clutchOrder);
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
		return "macOS QoS Unified (XNU Clutch)";
	}
}
