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

/**
 * Statistical CPU execution-time (service-time) distributions supported by
 * {@link DistributionWorkloadGenerator}.
 */
public enum ServiceDistribution {

	/** Exponential memoryless service times with mean {@code meanServiceTime}. */
	EXPONENTIAL(
			"Exponential (M/M/c Memoryless)",
			"Classic memoryless queueing service times with coefficient of variation CV = 1."),

	/** Right-skewed log-normal distribution modeling RPC/web service latencies. */
	LOG_NORMAL(
			"Log-Normal (Web / RPC Latency)",
			"Right-skewed service times with frequent moderate bursts and occasional long tail requests."),

	/** Heavy-tailed bounded Pareto (power-law) distribution creating head-of-line blocking. */
	PARETO_HEAVY_TAIL(
			"Pareto Heavy-Tail (Power Law)",
			"Power-law heavy tail where most jobs are short while a few elephants dominate CPU time."),

	/** Two-mode mixture pairing short interactive bursts (75%) with long CPU batch jobs (25%). */
	BIMODAL(
			"Bimodal (Short Interactive + Long Batch)",
			"75% short interactive tasks mixed with 25% long CPU-bound batch jobs (convoy stress test).");

	private final String displayName;
	private final String description;

	ServiceDistribution(String displayName, String description) {
		this.displayName = displayName;
		this.description = description;
	}

	/**
	 * Returns the human-readable display name.
	 *
	 * @return display name
	 */
	public String getDisplayName() {
		return displayName;
	}

	/**
	 * Returns a concise description of the service-time distribution.
	 *
	 * @return distribution description
	 */
	public String getDescription() {
		return description;
	}

	@Override
	public String toString() {
		return displayName;
	}
}
