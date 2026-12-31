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

import org.rainbow.data.ConcurrencyProtocol;
import org.rainbow.scheduler.SchedulingPolicyType;
import org.rainbow.scheduler.assignment.AssignmentPolicyType;

/**
 * Immutable parameter specification for generating a statistical distribution-driven
 * workload via {@link DistributionWorkloadGenerator}.
 *
 * @param seed                  deterministic PRNG seed
 * @param processCount          number of processes to generate (clamped to system bounds)
 * @param resourceCount         number of shared resources ({@code 0} disables lock accesses)
 * @param cpuCores              SMP CPU core count (clamped to {@code [1, 16]})
 * @param schedulingPolicy      CPU scheduling policy display name
 * @param assignmentPolicy      resource assignment policy display name
 * @param concurrencyProtocol   lock concurrency protocol (e.g., NONE, PRIORITY_INHERITANCE, ICPP)
 * @param timeSlice             scheduler quantum in ticks ({@code >= 1})
 * @param arrivalDistribution   arrival-time statistical process
 * @param arrivalRate           mean arrival rate {@code lambda} in tasks/tick ({@code > 0})
 * @param serviceDistribution   execution-time statistical distribution
 * @param meanServiceTime       target mean CPU burst length in ticks ({@code >= 1.0})
 * @param zipfAlpha             Zipfian lock skew exponent ({@code 0.0} = uniform, {@code > 0} = hotspot skew)
 * @param lockAccessProbability probability {@code [0, 1]} that a task acquires shared locks
 * @param maxLocksPerProcess    maximum distinct lock acquisitions per locking task ({@code 1..4})
 * @param readRatio             probability {@code [0, 1]} that a lock acquisition is {@code SHARED} (read)
 * @param deadlockFreeLockOrder {@code true} to acquire locks in ascending ID order (prevents circular wait)
 */
public record DistributionWorkloadSpec(
		long seed,
		int processCount,
		int resourceCount,
		int cpuCores,
		String schedulingPolicy,
		String assignmentPolicy,
		ConcurrencyProtocol concurrencyProtocol,
		int timeSlice,
		ArrivalDistribution arrivalDistribution,
		double arrivalRate,
		ServiceDistribution serviceDistribution,
		double meanServiceTime,
		double zipfAlpha,
		double lockAccessProbability,
		int maxLocksPerProcess,
		double readRatio,
		boolean deadlockFreeLockOrder) {

	/**
	 * Validates required non-null references and finite numeric domains.
	 */
	public DistributionWorkloadSpec {
		if (schedulingPolicy == null || schedulingPolicy.isBlank()) {
			throw new IllegalArgumentException("schedulingPolicy must not be blank");
		}
		if (assignmentPolicy == null || assignmentPolicy.isBlank()) {
			throw new IllegalArgumentException("assignmentPolicy must not be blank");
		}
		if (concurrencyProtocol == null) {
			throw new IllegalArgumentException("concurrencyProtocol must not be null");
		}
		if (arrivalDistribution == null) {
			throw new IllegalArgumentException("arrivalDistribution must not be null");
		}
		if (serviceDistribution == null) {
			throw new IllegalArgumentException("serviceDistribution must not be null");
		}
		if (!Double.isFinite(arrivalRate) || arrivalRate <= 0.0) {
			throw new IllegalArgumentException("arrivalRate must be finite and > 0");
		}
		if (!Double.isFinite(meanServiceTime) || meanServiceTime < 1.0) {
			throw new IllegalArgumentException("meanServiceTime must be finite and >= 1.0");
		}
		if (!Double.isFinite(zipfAlpha) || zipfAlpha < 0.0) {
			throw new IllegalArgumentException("zipfAlpha must be finite and >= 0.0");
		}
		if (!Double.isFinite(lockAccessProbability)
				|| lockAccessProbability < 0.0 || lockAccessProbability > 1.0) {
			throw new IllegalArgumentException("lockAccessProbability must be in [0.0, 1.0]");
		}
		if (!Double.isFinite(readRatio) || readRatio < 0.0 || readRatio > 1.0) {
			throw new IllegalArgumentException("readRatio must be in [0.0, 1.0]");
		}
		if (maxLocksPerProcess < 1 || maxLocksPerProcess > 4) {
			throw new IllegalArgumentException("maxLocksPerProcess must be in [1, 4]");
		}
	}

	/**
	 * Returns a sensible default statistical workload specification (M/G/2 Pareto heavy-tail
	 * with Zipfian lock hotspots under Linux EEVDF).
	 *
	 * @return default specification
	 */
	public static DistributionWorkloadSpec defaults() {
		return new DistributionWorkloadSpec(
				42L,
				24,
				4,
				2,
				SchedulingPolicyType.LINUX_EEVDF.getDisplayName(),
				AssignmentPolicyType.FIFO.getDisplayName(),
				ConcurrencyProtocol.PRIORITY_INHERITANCE,
				4,
				ArrivalDistribution.POISSON,
				0.20,
				ServiceDistribution.PARETO_HEAVY_TAIL,
				10.0,
				1.10,
				0.60,
				2,
				0.35,
				true);
	}
}
