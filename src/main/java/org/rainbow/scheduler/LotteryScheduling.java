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
import java.util.LinkedList;
import java.util.Random;
import org.rainbow.data.PCB;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;

/**
 * <b>Lottery Scheduling</b> (Waldspurger &amp; Weihl, OSDI 1994 — probabilistic proportional-share).
 * <p>
 * Each runnable process holds tickets proportional to its active priority (or explicit
 * {@code runtimeBudget}). At each scheduling quantum, a winning ticket is drawn using a
 * deterministic seed so simulations remain reproducible while demonstrating probabilistic fairness
 * vs. deterministic {@link StrideScheduling}.
 */
public class LotteryScheduling extends TimeSharing implements Interactive {

	private static final long serialVersionUID = -5304L;
	private static final long DEFAULT_SEED = 20260418L;

	private final LinkedList<PCB> readyQueue = new LinkedList<PCB>();
	private final Random rng;
	private ProcessDispatcherInterface dispatcher;
	private PCB lastRun;
	private String lastNote = "";

	/**
	 * Creates a Lottery scheduler with quantum {@code timeSlice} and deterministic seed.
	 *
	 * @param timeSlice dispatch quantum in ticks
	 */
	public LotteryScheduling(int timeSlice) {
		this(timeSlice, DEFAULT_SEED);
	}

	/**
	 * Creates a Lottery scheduler with quantum {@code timeSlice} and explicit random seed.
	 *
	 * @param timeSlice dispatch quantum in ticks
	 * @param seed      deterministic PRNG seed
	 */
	public LotteryScheduling(int timeSlice, long seed) {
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
		if (readyQueue.isEmpty()) {
			return null;
		}
		int totalTickets = 0;
		for (PCB p : readyQueue) {
			totalTickets += StrideScheduling.ticketsFor(p);
		}
		int winning = rng.nextInt(Math.max(1, totalTickets));
		int acc = 0;
		for (int i = 0; i < readyQueue.size(); i++) {
			PCB p = readyQueue.get(i);
			int t = StrideScheduling.ticketsFor(p);
			acc += t;
			if (winning < acc) {
				readyQueue.remove(i);
				lastNote = "Lottery ticket " + winning + "/" + totalTickets + " (holds " + t + ")";
				return p;
			}
		}
		return readyQueue.removeFirst();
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
		ArrayList<SimulatedProcess> out = new ArrayList<SimulatedProcess>(readyQueue.size());
		for (PCB p : readyQueue) {
			out.add(p.getSimulatedProcess());
		}
		return out;
	}

	@Override
	public String toString() {
		return "Lottery Scheduling (Proportional Share)";
	}
}
