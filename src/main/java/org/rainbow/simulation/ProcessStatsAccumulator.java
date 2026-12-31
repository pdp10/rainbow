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
package org.rainbow.simulation;

import org.rainbow.data.SimulatedProcess;

/**
 * Package-private single-pass metric accumulator used by {@link Statistics} to compute
 * exact per-process execution, preemption, migration, and ready/blocked wait counters
 * in one linear pass over either compressed {@link org.rainbow.data.SimulationTrace}
 * intervals or tick-by-tick timelines.
 */
final class ProcessStatsAccumulator {

	private final SimulatedProcess process;
	private int cpuUsage;
	private int firstTick = -1;
	private int lastTick = -1;
	private int lastCore = -1;
	private int preemptions;
	private int migrations;
	private int blockedTicks;
	private int readyTicks;

	ProcessStatsAccumulator(SimulatedProcess process) {
		this.process = process;
	}

	SimulatedProcess getProcess() {
		return process;
	}

	int getCpuUsage() {
		return cpuUsage;
	}

	int getFirstTick() {
		return firstTick;
	}

	int getLastTick() {
		return lastTick;
	}

	int getPreemptions() {
		return preemptions;
	}

	int getMigrations() {
		return migrations;
	}

	int getBlockedTicks() {
		return blockedTicks;
	}

	int getReadyTicks() {
		return readyTicks;
	}

	void recordRun(int startTick, int endTickExclusive, int coreIndex, boolean trackMigrations) {
		int span = endTickExclusive - startTick;
		if (span <= 0) {
			return;
		}
		if (trackMigrations && lastCore >= 0 && lastCore != coreIndex) {
			migrations++;
		}
		if (trackMigrations) {
			lastCore = coreIndex;
		}
		cpuUsage += span;
		if (firstTick < 0) {
			firstTick = startTick;
		}
		lastTick = endTickExclusive - 1;
	}

	void recordPreemption() {
		preemptions++;
	}

	void addBlockedWaitOverlap(int intervalStart, int intervalEndExclusive) {
		if (cpuUsage >= process.getExecutionTime()) {
			return;
		}
		int effStart = Math.max(intervalStart, Math.max(0, process.getActivationTime()));
		int overlap = intervalEndExclusive - effStart;
		if (overlap > 0) {
			blockedTicks += overlap;
		}
	}

	void addReadyWaitOverlap(int intervalStart, int intervalEndExclusive) {
		if (cpuUsage >= process.getExecutionTime()) {
			return;
		}
		int effStart = Math.max(intervalStart, Math.max(0, process.getActivationTime()));
		int overlap = intervalEndExclusive - effStart;
		if (overlap > 0) {
			readyTicks += overlap;
		}
	}
}
