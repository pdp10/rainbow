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
import java.util.Locale;
import java.util.Random;
import org.rainbow.data.Configuration;
import org.rainbow.data.PCB;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;

/**
 * <b>Softmax Probabilistic Priority (Boltzmann)</b> scheduler.
 * <p>
 * Draws the next process from a numerically stabilized Boltzmann distribution over active
 * priorities ({@code w_i = exp(beta * (prio_i - maxPrio))}, {@code beta = 0.25}), strongly
 * favoring high-priority tasks while guaranteeing strictly positive selection probability for
 * lower-priority work to eliminate deterministic priority starvation.
 */
public class SoftmaxPriorityScheduling extends TimeSharing implements Interactive {

	private static final double BETA = 0.25;

	private final LinkedList<PCB> readyQueue = new LinkedList<>();
	private final Random rng;
	private ProcessDispatcherInterface dispatcher;
	private PCB lastRun;
	private String lastNote = "";

	/**
	 * Creates a Softmax Probabilistic Priority scheduler with default deterministic seed.
	 *
	 * @param timeSlice dispatch quantum in ticks
	 */
	public SoftmaxPriorityScheduling(int timeSlice) {
		this(timeSlice, Configuration.DEFAULT_RANDOM_SEED);
	}

	/**
	 * Creates a Softmax Probabilistic Priority scheduler with explicit PRNG seed.
	 *
	 * @param timeSlice dispatch quantum in ticks
	 * @param seed      deterministic PRNG seed
	 */
	public SoftmaxPriorityScheduling(int timeSlice, long seed) {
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
			lastNote = "Softmax P(" + only.getSimulatedProcess().getName() + ")=1.00";
			return only;
		}
		int maxPrio = Integer.MIN_VALUE;
		for (PCB p : readyQueue) {
			if (p.getActivePriority() > maxPrio) {
				maxPrio = p.getActivePriority();
			}
		}
		double[] weights = new double[n];
		double sum = 0.0;
		for (int i = 0; i < n; i++) {
			double scaled = BETA * (readyQueue.get(i).getActivePriority() - maxPrio);
			weights[i] = Math.exp(Math.max(-40.0, scaled));
			sum += weights[i];
		}
		double draw = rng.nextDouble() * sum;
		double acc = 0.0;
		int chosenIdx = n - 1;
		for (int i = 0; i < n; i++) {
			acc += weights[i];
			if (draw < acc) {
				chosenIdx = i;
				break;
			}
		}
		PCB chosen = readyQueue.remove(chosenIdx);
		double prob = (sum > 0.0) ? (weights[chosenIdx] / sum) : (1.0 / n);
		lastNote = String.format(Locale.ROOT, "Softmax P(%s)=%.2f (prio=%d)",
				chosen.getSimulatedProcess().getName(), prob, chosen.getActivePriority());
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
		return "Softmax Probabilistic Priority (Boltzmann)";
	}
}
