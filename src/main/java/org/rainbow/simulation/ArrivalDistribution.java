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
 * Statistical arrival-time models supported by {@link DistributionWorkloadGenerator}.
 */
public enum ArrivalDistribution {

	/** Memoryless Poisson arrival process with exponential inter-arrival times (rate {@code lambda}). */
	POISSON(
			"Poisson Process (Exponential Inter-Arrivals)",
			"Classic M/G/c queueing arrivals with memoryless exponential inter-arrival spacing at rate \u03BB."),

	/** Uniformly distributed arrival times spanning the nominal horizon. */
	UNIFORM(
			"Uniform Spread",
			"Independent uniform arrivals spread evenly across the workload arrival horizon."),

	/** Periodic task releases perturbed by bounded Gaussian clock jitter. */
	PERIODIC_JITTER(
			"Periodic with Gaussian Jitter",
			"Regularly spaced task releases (period 1/\u03BB) perturbed by small Gaussian jitter."),

	/** Alternating idle gaps and concentrated microbursts (Markov On/Off). */
	BURSTY_ON_OFF(
			"Bursty On/Off (Microbursts)",
			"Alternating quiet intervals and dense arrival microbursts that stress ready queues and preemption.");

	private final String displayName;
	private final String description;

	ArrivalDistribution(String displayName, String description) {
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
	 * Returns a concise description of the arrival distribution.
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
