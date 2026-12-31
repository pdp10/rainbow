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
 * <b>Power of Two Random Choices (P2C)</b> scheduler (Mitzenmacher, 1996 — stochastic O(1) dispatch).
 * <p>
 * On each dispatch, samples two distinct ready processes uniformly at random and runs the
 * candidate with shorter remaining execution time (breaking ties by higher active priority).
 * Achieves dramatically lower average latency than uniform random selection with constant
 * per-dispatch overhead.
 */
public class PowerOfTwoChoicesScheduling extends TimeSharing implements Interactive {

	private final LinkedList<PCB> readyQueue = new LinkedList<>();
	private final Random rng;
	private ProcessDispatcherInterface dispatcher;
	private PCB lastRun;
	private String lastNote = "";

	/**
	 * Creates a Power of Two Choices scheduler with default deterministic seed.
	 *
	 * @param timeSlice dispatch quantum in ticks
	 */
	public PowerOfTwoChoicesScheduling(int timeSlice) {
		this(timeSlice, Configuration.DEFAULT_RANDOM_SEED);
	}

	/**
	 * Creates a Power of Two Choices scheduler with explicit PRNG seed.
	 *
	 * @param timeSlice dispatch quantum in ticks
	 * @param seed      deterministic PRNG seed
	 */
	public PowerOfTwoChoicesScheduling(int timeSlice, long seed) {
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
			lastNote = "P2C sole ready -> " + only.getSimulatedProcess().getName();
			return only;
		}
		int idxA = rng.nextInt(n);
		int idxB = rng.nextInt(n - 1);
		if (idxB >= idxA) {
			idxB++;
		}
		PCB a = readyQueue.get(idxA);
		PCB b = readyQueue.get(idxB);
		boolean pickA = isBetterCandidate(a, b);
		int chosenIdx = pickA ? idxA : idxB;
		PCB chosen = readyQueue.remove(chosenIdx);
		lastNote = "P2C sampled " + a.getSimulatedProcess().getName() + "(rem=" + a.getRemainingTime()
				+ ") vs " + b.getSimulatedProcess().getName() + "(rem=" + b.getRemainingTime()
				+ ") -> " + chosen.getSimulatedProcess().getName();
		return chosen;
	}

	private static boolean isBetterCandidate(PCB a, PCB b) {
		int remCmp = Integer.compare(a.getRemainingTime(), b.getRemainingTime());
		if (remCmp != 0) {
			return remCmp < 0;
		}
		return a.getActivePriority() >= b.getActivePriority();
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
		return "Power of Two Choices (P2C)";
	}
}
