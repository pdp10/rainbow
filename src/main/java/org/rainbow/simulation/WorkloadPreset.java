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
 * Curated synthetic workload archetypes supported by {@link WorkloadGenerator}.
 */
public enum WorkloadPreset {
	/** Long CPU-bound batch jobs interleaved with short interactive arrivals (exposes FCFS convoy). */
	MIXED_INTERACTIVE_BATCH(
			"CPU-Bound vs. Interactive Mix",
			"Long compute batch jobs combined with short interactive bursts — exposes FCFS convoy effect vs. RR / EEVDF / MLFQ."),
	/** Real-time deadline task set calibrated to a target CPU utilization U. */
	REALTIME_HARMONIC(
			"Real-Time Deadline Suite (Target Utilization U)",
			"Explicit-deadline real-time task set scaled to target utilization U (test Liu-Layland RMS bound vs. EDF/LLF)."),
	/** Classic low/medium/high priority tasks competing over a shared non-preemptive mutex. */
	PRIORITY_INVERSION(
			"Priority Inversion Stress Test",
			"Low-priority lock holder preempted by medium-priority CPU jobs while high-priority tasks wait — compares None vs. ICPP / PI."),
	/** N processes acquiring N non-preemptive locks in a guaranteed circular wait cycle. */
	DEADLOCK_CYCLE(
			"Circular Resource Deadlock",
			"Cyclic lock acquisition across N processes and N exclusive resources — guaranteed deadlock for RAG & Diagnostics inspection."),
	/** Multiple concurrent workers contending heavily on shared locks (R/W &amp; Exclusive). */
	LOCK_CONTENTION(
			"Heavy Lock Contention (Reader-Writer / Mutex)",
			"High-contention shared resources with mixed read/write accesses — exposes lock bottlenecks and Reader-Writer benefits."),
	/** Heavy GPU Prefill jobs competing with latency-sensitive autoregressive Decode steps. */
	AI_PREFILL_DECODE(
			"AI Serving: Prefill + Decode Burst",
			"Long compute-heavy Prefill requests mixed with short deadline-sensitive Decode steps across GPU/SMP cores."),
	/** Seeded general-purpose random workload with mixed priorities, arrivals, and shared locks. */
	GENERAL_RANDOM(
			"General Random Workload (Seeded)",
			"Reproducible general-purpose scenario with randomized arrivals, bursts, priorities, and optional shared resources.");

	private final String displayName;
	private final String description;

	WorkloadPreset(String displayName, String description) {
		this.displayName = displayName;
		this.description = description;
	}

	/**
	 * Returns human-readable preset name.
	 *
	 * @return display name
	 */
	public String getDisplayName() {
		return displayName;
	}

	/**
	 * Returns concise explanation of what this preset benchmarks.
	 *
	 * @return description
	 */
	public String getDescription() {
		return description;
	}

	@Override
	public String toString() {
		return displayName;
	}
}
