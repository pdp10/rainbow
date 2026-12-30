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
 * <b>LLM Continuous Batching (Chunked Prefill / Decode-Priority)</b> scheduler
 * inspired by vLLM, Sarathi-Serve, and Orca inference engines.
 * <p>
 * Separates LLM serving workloads into three scheduling tiers:
 * <ol>
 * <li><b>Decode ({@code AI_DECODE})</b>: latency-sensitive token generation steps protecting
 *     Time-Per-Output-Token (TPOT) SLOs with strict preemptive dominance over prefill/training.</li>
 * <li><b>Chunked Prefill ({@code AI_PREFILL})</b>: compute-heavy prompt ingestion executed in
 *     bounded chunks ({@code timeSlice}) ordered by shortest remaining prompt to cut Time-To-First-Token
 *     (TTFT) without causing head-of-line blocking for incoming decode steps.</li>
 * <li><b>Background Training / Embeddings ({@code AI_TRAIN})</b>: throughput-oriented jobs running
 *     when no active decode or prefill requests are pending, using a {@code 2x} quantum.</li>
 * </ol>
 */
public class LLMContinuousBatchingScheduling extends TimeSharing implements Interactive, Preemptive {

	private static final long serialVersionUID = -5122L;

	private static final int TIER_DECODE = 0;
	private static final int TIER_PREFILL = 1;
	private static final int TIER_TRAIN = 2;

	private final LinkedList<PCB> readyQueue = new LinkedList<PCB>();
	private ProcessDispatcherInterface dispatcher;
	private PCB lastRun;
	private boolean preemptedDuringExecute = false;
	private String statusNote = "LLM Continuous Batching";

	private static final Comparator<PCB> LLM_ORDER = (a, b) -> {
		int cmpTier = Integer.compare(effectiveTier(a), effectiveTier(b));
		if (cmpTier != 0) {
			return cmpTier;
		}
		int tier = effectiveTier(a);
		if (tier == TIER_PREFILL) {
			// Shorter remaining prefill first reduces mean TTFT
			int cmpRem = Integer.compare(a.getRemainingTime(), b.getRemainingTime());
			if (cmpRem != 0) {
				return cmpRem;
			}
		}
		int cmpPrio = Integer.compare(b.getActivePriority(), a.getActivePriority());
		if (cmpPrio != 0) {
			return cmpPrio;
		}
		int cmpDl = Integer.compare(
				a.getSimulatedProcess().getEffectiveAbsoluteDeadline(),
				b.getSimulatedProcess().getEffectiveAbsoluteDeadline());
		if (cmpDl != 0) {
			return cmpDl;
		}
		return Integer.compare(a.getSimulatedProcess().getId(), b.getSimulatedProcess().getId());
	};

	/**
	 * Creates an LLM Continuous Batching scheduler with the given prefill chunk quantum.
	 *
	 * @param timeSlice prefill chunk size and decode step quantum in ticks (at least {@code 1})
	 */
	public LLMContinuousBatchingScheduling(int timeSlice) {
		super(Math.max(1, timeSlice));
	}

	@Override
	public void setProcessDispatcherInterface(ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
	}

	/**
	 * Resolves the effective LLM serving tier ({@code 0=DECODE, 1=PREFILL, 2=TRAIN}) for {@code pcb}.
	 *
	 * @param pcb process control block
	 * @return tier rank {@code 0..2}
	 */
	public static int effectiveTier(PCB pcb) {
		if (pcb.getActivePriority() > pcb.getSimulatedProcess().getInitialPriority()) {
			return TIER_DECODE;
		}
		SchedulingClass cls = pcb.getSchedulingClass();
		return switch (cls) {
		case AI_DECODE, DEADLINE, FIFO, RR, WIN_REALTIME, MAC_TIME_CONSTRAINT, RT_HI_CRIT -> TIER_DECODE;
		case AI_PREFILL, OTHER, WIN_FOREGROUND, WIN_NORMAL, MAC_USER_INTERACTIVE, MAC_USER_INITIATED -> TIER_PREFILL;
		case AI_TRAIN, BATCH, IDLE, WIN_ECOQOS, MAC_UTILITY, MAC_BACKGROUND, RT_LO_CRIT -> TIER_TRAIN;
		default -> {
			int prio = pcb.getSimulatedProcess().getInitialPriority();
			if (prio >= 15) {
				yield TIER_DECODE;
			}
			if (prio >= 5) {
				yield TIER_PREFILL;
			}
			yield TIER_TRAIN;
		}
		};
	}

	@Override
	public int sliceFor(PCB pcb, int defaultSlice) {
		int base = Math.max(1, defaultSlice);
		return (effectiveTier(pcb) == TIER_TRAIN) ? base * 2 : base;
	}

	@Override
	public boolean shouldPreempt(PCB candidate, PCB running) {
		if (candidate == null || running == null) {
			return false;
		}
		int cTier = effectiveTier(candidate);
		int rTier = effectiveTier(running);
		if (cTier != rTier) {
			return cTier < rTier;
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
		readyQueue.sort(LLM_ORDER);
	}

	@Override
	public PCB extract() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		readyQueue.sort(LLM_ORDER);
		PCB chosen = readyQueue.removeFirst();
		int tier = effectiveTier(chosen);
		statusNote = switch (tier) {
		case TIER_DECODE -> "LLM Decode step (TPOT priority): " + chosen.getSimulatedProcess().getName();
		case TIER_PREFILL -> "LLM Chunked Prefill (chunk=" + getTimeSlice() + "): " + chosen.getSimulatedProcess().getName();
		default -> "AI Background Training: " + chosen.getSimulatedProcess().getName();
		};
		return chosen;
	}

	@Override
	public PCB peekReady() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		readyQueue.sort(LLM_ORDER);
		return readyQueue.getFirst();
	}

	@Override
	public void refreshPriority(PCB pcb, int oldPriority) {
		if (pcb != null && readyQueue.contains(pcb)) {
			readyQueue.sort(LLM_ORDER);
		}
	}

	@Override
	public State execute(int time) {
		preemptedDuringExecute = false;
		PCB running = dispatcher.getCurrentPcb();
		if (!running.equals(lastRun)) {
			reset();
		}
		int quantum = sliceFor(running, getTimeSlice());
		int executionTime = Math.min(Math.max(1, quantum - getTick()), time);
		setTick(getTick() + executionTime);
		State state = dispatcher.increaseSchedulerTime(executionTime);

		if (getTick() >= quantum && running.getRemainingTime() != 0) {
			dispatcher.removeCurrentPcb();
			if (!preemptedDuringExecute && !readyQueue.contains(running)) {
				readyQueue.addLast(running);
				readyQueue.sort(LLM_ORDER);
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
		readyQueue.sort(LLM_ORDER);
		ArrayList<SimulatedProcess> ready = new ArrayList<SimulatedProcess>(readyQueue.size());
		for (PCB p : readyQueue) {
			ready.add(p.getSimulatedProcess());
		}
		return ready;
	}

	@Override
	public String toString() {
		return "AI LLM Continuous Batching (Chunked Prefill)";
	}
}
