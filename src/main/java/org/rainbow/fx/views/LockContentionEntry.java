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

/**
 * Immutable per-resource lock contention metrics computed across a full simulation trace
 * by {@link LockContentionProfiler} for the {@code lockstat}-style Contention Profiler view.
 *
 * @param resourceName          resource identifier
 * @param multiplicity          configured unit multiplicity ({@code >= 1})
 * @param ceilingPriority       configured ceiling priority (or {@link Integer#MIN_VALUE} if preemptive)
 * @param totalBlockedWaitTicks cumulative waiter-ticks spent blocked on this resource
 * @param totalHeldTicks        cumulative holder-ticks during which this resource was held
 * @param peakWaiters           maximum concurrent blocked waiters observed on this resource
 * @param contentionTicks       number of discrete ticks with at least one blocked waiter
 * @param boostOverlapTicks     ticks where this resource was contended while a priority boost was active
 * @param firstContentionTick   earliest tick with a blocked waiter, or {@code -1} if never contended
 * @param inDeadlockCycle       {@code true} if this resource participates in a circular deadlock wait cycle
 */
public record LockContentionEntry(
		String resourceName,
		int multiplicity,
		int ceilingPriority,
		long totalBlockedWaitTicks,
		long totalHeldTicks,
		int peakWaiters,
		int contentionTicks,
		int boostOverlapTicks,
		int firstContentionTick,
		boolean inDeadlockCycle) {

	/**
	 * Validates non-blank resource name.
	 */
	public LockContentionEntry {
		if (resourceName == null || resourceName.isBlank()) {
			throw new IllegalArgumentException("resourceName must not be blank");
		}
	}

	/**
	 * Returns a concise status badge string ({@code DEADLOCK}, {@code HOTSPOT}, {@code CONTENDED}, or {@code OK}).
	 *
	 * @return status badge label
	 */
	public String statusLabel() {
		if (inDeadlockCycle) {
			return "DEADLOCK";
		}
		if (peakWaiters >= 2 || totalBlockedWaitTicks >= 20) {
			return "HOTSPOT";
		}
		if (totalBlockedWaitTicks > 0) {
			return "CONTENDED";
		}
		return "OK";
	}
}
