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
package org.rainbow.fx.views;

import java.util.List;

/**
 * Immutable aggregated metrics for one horizontal time bucket {@code [startTick, endTick)}
 * in {@link RunningGraphPane}'s Heatmap mode.
 *
 * @param startTick         inclusive start tick of the bucket
 * @param endTick           exclusive end tick of the bucket ({@code > startTick})
 * @param coreUtilization   immutable per-core busy fraction in {@code [0.0, 1.0]}
 * @param avgReadyCount     average ready-queue depth across the bucket
 * @param maxReadyCount     peak ready-queue depth observed in the bucket
 * @param avgBlockedCount   average number of lock-blocked waiters across the bucket
 * @param maxBlockedCount   peak number of lock-blocked waiters observed in the bucket
 * @param boostFraction     fraction of ticks in {@code [0.0, 1.0]} with priority boost or ICPP violation
 * @param deadlineMissTicks number of ticks in this bucket where an explicit deadline was missed
 * @param deadlockPresent   {@code true} if any state in this bucket flagged deadlock
 */
public record GanttHeatmapBucket(
		int startTick,
		int endTick,
		List<Double> coreUtilization,
		double avgReadyCount,
		int maxReadyCount,
		double avgBlockedCount,
		int maxBlockedCount,
		double boostFraction,
		int deadlineMissTicks,
		boolean deadlockPresent) {

	/**
	 * Validates bucket tick range and defensively copies {@code coreUtilization}.
	 */
	public GanttHeatmapBucket {
		if (startTick < 0 || endTick <= startTick) {
			throw new IllegalArgumentException("Invalid bucket range [" + startTick + ", " + endTick + ")");
		}
		if (coreUtilization == null || coreUtilization.isEmpty()) {
			throw new IllegalArgumentException("coreUtilization must not be empty");
		}
		coreUtilization = List.copyOf(coreUtilization);
	}

	/**
	 * Returns the number of discrete ticks covered by this bucket.
	 *
	 * @return bucket width in ticks ({@code >= 1})
	 */
	public int spanTicks() {
		return endTick - startTick;
	}

	/**
	 * Returns average CPU utilization across all configured cores in {@code [0.0, 1.0]}.
	 *
	 * @return aggregate CPU utilization fraction
	 */
	public double averageCoreUtilization() {
		double sum = 0.0;
		for (Double u : coreUtilization) {
			sum += u.doubleValue();
		}
		return sum / coreUtilization.size();
	}
}
