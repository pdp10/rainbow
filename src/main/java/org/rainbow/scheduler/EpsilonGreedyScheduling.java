/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 */
package org.rainbow.scheduler;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.Random;
import org.rainbow.data.Configuration;
import org.rainbow.data.PCB;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;

/**
 * <b>Epsilon-Greedy Adaptive (Stochastic)</b> scheduler.
 * <p>
 * Balances greedy exploitation (probability {@code 1 - epsilon = 0.85}: picks the ready task
 * with shortest remaining execution time, breaking ties by highest active priority) against
 * uniform random exploration (probability {@code epsilon = 0.15}) to prevent starvation of
 * long-running or low-priority workloads.
 */
public class EpsilonGreedyScheduling extends TimeSharing implements Interactive {

	private static final double EPSILON = 0.15;

	private final LinkedList<PCB> readyQueue = new LinkedList<>();
	private final Random rng;
	private ProcessDispatcherInterface dispatcher;
	private PCB lastRun;
	private String lastNote = "";

	/**
	 * Creates an Epsilon-Greedy scheduler with default deterministic seed.
	 *
	 * @param timeSlice dispatch quantum in ticks
	 */
	public EpsilonGreedyScheduling(int timeSlice) {
		this(timeSlice, Configuration.DEFAULT_RANDOM_SEED);
	}

	/**
	 * Creates an Epsilon-Greedy scheduler with explicit PRNG seed.
	 *
	 * @param timeSlice dispatch quantum in ticks
	 * @param seed      deterministic PRNG seed
	 */
	public EpsilonGreedyScheduling(int timeSlice, long seed) {
		super(Math.max(1, timeSlice));
		this.rng = new Random(seed);
	}

	@Override
	public void setProcessDispatcherInterface(ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
	}

	@Override
	public void insert(PCB ready) {
		if (ready != null) {
			readyQueue.addLast(ready);
		}
	}

	@Override
	public PCB extract() {
		int n = readyQueue.size();
		if (n == 0) {
			return null;
		}
		if (n == 1) {
			PCB only = readyQueue.removeFirst();
			lastNote = "Epsilon-Greedy sole ready -> " + only.getSimulatedProcess().getName();
			return only;
		}
		if (rng.nextDouble() < EPSILON) {
			int idx = rng.nextInt(n);
			PCB chosen = readyQueue.remove(idx);
			lastNote = "Epsilon-Greedy explore (eps=0.15) -> " + chosen.getSimulatedProcess().getName();
			return chosen;
		}
		int bestIdx = 0;
		PCB best = readyQueue.get(0);
		for (int i = 1; i < n; i++) {
			PCB cand = readyQueue.get(i);
			int remCmp = Integer.compare(cand.getRemainingTime(), best.getRemainingTime());
			if (remCmp < 0 || (remCmp == 0 && cand.getActivePriority() > best.getActivePriority())) {
				best = cand;
				bestIdx = i;
			}
		}
		PCB chosen = readyQueue.remove(bestIdx);
		lastNote = "Epsilon-Greedy exploit -> " + chosen.getSimulatedProcess().getName()
				+ " (rem=" + chosen.getRemainingTime() + ")";
		return chosen;
	}

	@Override
	public PCB peekReady() {
		return readyQueue.isEmpty() ? null : readyQueue.getFirst();
	}

	@Override
	public State execute(int time) {
		PCB running = dispatcher.getCurrentPcb();
		if (!running.equals(lastRun)) {
			reset();
		}
		int remainingSlice = getTimeSlice() - getTick();
		int executionTime = Math.min(remainingSlice, time);
		setTick(getTick() + executionTime);
		State state = dispatcher.increaseSchedulerTime(executionTime);

		if (getTick() == getTimeSlice() && running.getRemainingTime() != 0) {
			dispatcher.removeCurrentPcb();
			readyQueue.addLast(running);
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
		ArrayList<SimulatedProcess> out = new ArrayList<>(readyQueue.size());
		for (PCB p : readyQueue) {
			out.add(p.getSimulatedProcess());
		}
		return out;
	}

	@Override
	public String toString() {
		return "Epsilon-Greedy Adaptive (Stochastic)";
	}
}
