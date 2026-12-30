/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */
package org.rainbow.simulation;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Random;
import org.rainbow.data.AccessMode;
import org.rainbow.data.ConcurrencyProtocol;
import org.rainbow.data.Configuration;
import org.rainbow.data.NoPreemptiveResource;
import org.rainbow.data.Resource;
import org.rainbow.data.SchedulingClass;
import org.rainbow.data.SimulatedProcess;

/**
 * Deterministic, seed-based synthetic workload generator for benchmarking, classroom labs,
 * and stress-testing CPU scheduling policies, lock protocols, and SMP core scaling.
 */
public final class WorkloadGenerator {

	private static final DecimalFormat FMT = new DecimalFormat("0.00");

	/** Curated synthetic workload archetypes. */
	public enum Preset {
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

		Preset(String displayName, String description) {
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

	private WorkloadGenerator() {
	}

	/**
	 * Generates a reproducible {@link Configuration} for the requested preset and parameters.
	 *
	 * @param preset            workload archetype (must not be {@code null})
	 * @param seed              random seed for deterministic generation
	 * @param processCount      desired number of processes (clamped to {@code [3, 24]})
	 * @param cpuCores          number of SMP cores (clamped to {@code [1, 16]})
	 * @param targetUtilization target real-time utilization {@code U} (used by {@link Preset#REALTIME_HARMONIC}, clamped to {@code [0.35, 1.35]})
	 * @return generated ready-to-simulate {@link Configuration}
	 * @throws IllegalArgumentException if {@code preset} is {@code null}
	 */
	public static Configuration generate(
			Preset preset, long seed, int processCount, int cpuCores, double targetUtilization) {
		if (preset == null) {
			throw new IllegalArgumentException("preset must not be null");
		}
		int n = Math.max(3, Math.min(24, processCount));
		int cores = Math.max(1, Math.min(16, cpuCores));
		double util = Math.max(0.35, Math.min(1.35, targetUtilization));
		Random rng = new Random(seed);

		return switch (preset) {
		case MIXED_INTERACTIVE_BATCH -> buildMixedInteractiveBatch(rng, seed, n, cores);
		case REALTIME_HARMONIC -> buildRealTimeSuite(rng, seed, n, cores, util);
		case PRIORITY_INVERSION -> buildPriorityInversion(rng, seed, n, cores);
		case DEADLOCK_CYCLE -> buildDeadlockCycle(seed, Math.min(n, 8), cores);
		case LOCK_CONTENTION -> buildLockContention(rng, seed, n, cores);
		case AI_PREFILL_DECODE -> buildAiPrefillDecode(rng, seed, n, cores);
		case GENERAL_RANDOM -> buildGeneralRandom(rng, seed, n, cores);
		};
	}

	private static Configuration buildGeneralRandom(Random rng, long seed, int n, int cores) {
		int resCount = Math.max(1, Math.min(3, n / 3));
		ArrayList<Resource> resources = new ArrayList<Resource>(resCount);
		for (int i = 0; i < resCount; i++) {
			resources.add(new NoPreemptiveResource("Res" + (i + 1), 1 + (i % 2), 15));
		}
		ArrayList<SimulatedProcess> procs = new ArrayList<SimulatedProcess>(n);
		for (int i = 0; i < n; i++) {
			int act = rng.nextInt(Math.max(4, n));
			int exec = 3 + rng.nextInt(9);
			int prio = 1 + rng.nextInt(15);
			SimulatedProcess p = new SimulatedProcess("Proc" + (i + 1), act, exec, prio);
			if (rng.nextBoolean()) {
				Resource r = resources.get(rng.nextInt(resCount));
				int reqT = rng.nextInt(Math.max(1, exec - 2));
				int reqD = 1 + rng.nextInt(Math.max(1, Math.min(4, exec - reqT)));
				p.addNewAccessRequest(r, reqT, reqD, rng.nextInt(3) == 0 ? AccessMode.SHARED : AccessMode.EXCLUSIVE);
			}
			procs.add(p);
		}
		Configuration cfg = new Configuration(
				"First In First Out", "Round Robin", procs, resources, 2);
		cfg.setCpuCores(cores);
		cfg.setTitle("Generated General Random Workload (seed=" + seed + ")");
		cfg.setCategory("Generated");
		cfg.setDescription("Seeded general-purpose random workload with mixed bursts, priorities, and shared lock accesses.");
		return cfg;
	}

	private static Configuration buildMixedInteractiveBatch(Random rng, long seed, int n, int cores) {
		ArrayList<SimulatedProcess> procs = new ArrayList<SimulatedProcess>(n);
		int batchCount = Math.max(1, n / 3);
		for (int i = 0; i < batchCount; i++) {
			int exec = 10 + rng.nextInt(9);
			SimulatedProcess p = new SimulatedProcess("Batch" + (i + 1), i, exec, 2 + rng.nextInt(3));
			p.setSchedulingClass(SchedulingClass.BATCH);
			procs.add(p);
		}
		for (int i = batchCount; i < n; i++) {
			int act = 1 + rng.nextInt(Math.max(4, batchCount * 4));
			int exec = 1 + rng.nextInt(3);
			SimulatedProcess p = new SimulatedProcess("UI_" + (i - batchCount + 1), act, exec, 6 + rng.nextInt(4));
			p.setSchedulingClass(SchedulingClass.OTHER);
			procs.add(p);
		}
		Configuration cfg = new Configuration(
				"First In First Out", "First Come First Served", procs, new ArrayList<Resource>(), 2);
		cfg.setCpuCores(cores);
		cfg.setTitle("Generated Mixed Batch + Interactive (seed=" + seed + ")");
		cfg.setCategory("Generated");
		cfg.setDescription("Long CPU batch jobs paired with short interactive bursts. Compare FCFS against Round Robin, SRTF, or Linux EEVDF.");
		return cfg;
	}

	private static Configuration buildRealTimeSuite(Random rng, long seed, int n, int cores, double targetU) {
		ArrayList<SimulatedProcess> procs = new ArrayList<SimulatedProcess>(n);
		double perTaskU = (targetU * cores) / n;
		int[] periods = { 8, 10, 12, 16, 20, 24, 30 };
		double actualU = 0.0;

		for (int i = 0; i < n; i++) {
			int period = periods[i % periods.length];
			int act = (i < 2) ? 0 : rng.nextInt(3);
			int wcet = Math.max(1, (int) Math.round(perTaskU * period));
			wcet = Math.min(wcet, Math.max(1, period - 1));
			// Higher priority for shorter period (Rate Monotonic priority assignment)
			int prio = Math.max(1, 35 - period);
			SimulatedProcess p = new SimulatedProcess("RT_" + (i + 1), act, wcet, prio);
			p.setRelativeDeadline(period);
			p.setSchedulingClass(SchedulingClass.DEADLINE);
			procs.add(p);
			actualU += (double) wcet / period;
		}
		Configuration cfg = new Configuration(
				"First In First Out", "Rate Monotonic (RMS)", procs, new ArrayList<Resource>(), 2);
		cfg.setCpuCores(cores);
		cfg.setTitle("Generated Real-Time Suite (U=" + FMT.format(actualU) + ", seed=" + seed + ")");
		cfg.setCategory("Real-Time");
		cfg.setDescription("Explicit-deadline task set calibrated near target utilization U=" + FMT.format(targetU)
				+ " on " + cores + " core(s). Compare RMS vs. EDF and inspect the Insights tab.");
		return cfg;
	}

	private static Configuration buildPriorityInversion(Random rng, long seed, int n, int cores) {
		ArrayList<Resource> resources = new ArrayList<Resource>();
		NoPreemptiveResource busLock = new NoPreemptiveResource("SharedBus", 1, 20);
		resources.add(busLock);

		ArrayList<SimulatedProcess> procs = new ArrayList<SimulatedProcess>(n);
		SimulatedProcess low = new SimulatedProcess("LowTask", 0, 7, 2);
		low.addNewAccessRequest(busLock, 0, 5);
		procs.add(low);

		SimulatedProcess high = new SimulatedProcess("HighTask", 2, 3, 20);
		high.addNewAccessRequest(busLock, 0, 2);
		high.setRelativeDeadline(10);
		high.setSchedulingClass(SchedulingClass.DEADLINE);
		procs.add(high);

		int medCount = Math.max(1, n - 2);
		for (int i = 0; i < medCount; i++) {
			int act = 1 + (i % 3);
			int exec = 3 + rng.nextInt(4);
			SimulatedProcess med = new SimulatedProcess("MedCPU_" + (i + 1), act, exec, 8 + (i % 4));
			procs.add(med);
		}
		Configuration cfg = new Configuration(
				"First In First Out", "Preemptive Highest Priority First", procs, resources, 2);
		cfg.setCpuCores(cores);
		cfg.setConcurrencyProtocol(ConcurrencyProtocol.NONE);
		cfg.setTitle("Generated Priority Inversion Stress (seed=" + seed + ")");
		cfg.setCategory("Concurrency");
		cfg.setDescription("LowTask holds SharedBus while MedCPU tasks preempt it and HighTask blocks. Switch Lock Protocol to ICPP or Priority Inheritance to eliminate inversion.");
		return cfg;
	}

	private static Configuration buildDeadlockCycle(long seed, int n, int cores) {
		int cycleLen = Math.max(2, Math.min(8, n));
		ArrayList<Resource> resources = new ArrayList<Resource>(cycleLen);
		for (int i = 0; i < cycleLen; i++) {
			resources.add(new NoPreemptiveResource("Lock" + (i + 1), 1, 10));
		}
		ArrayList<SimulatedProcess> procs = new ArrayList<SimulatedProcess>(cycleLen);
		for (int i = 0; i < cycleLen; i++) {
			Resource first = resources.get(i);
			Resource second = resources.get((i + 1) % cycleLen);
			SimulatedProcess p = new SimulatedProcess("Worker" + (i + 1), 0, 5, 5);
			p.addNewAccessRequest(first, 0, 5);
			p.addNewAccessRequest(second, 1, 3);
			procs.add(p);
		}
		Configuration cfg = new Configuration(
				"First In First Out", "Round Robin", procs, resources, 1);
		cfg.setCpuCores(cores);
		cfg.setConcurrencyProtocol(ConcurrencyProtocol.NONE);
		cfg.setTitle("Generated " + cycleLen + "-Way Deadlock Cycle (seed=" + seed + ")");
		cfg.setCategory("Deadlock");
		cfg.setDescription(cycleLen + " processes acquire Lock1..Lock" + cycleLen + " in circular order. Inspect the circular wait chain in Resource assignment and Statistics -> Insights.");
		return cfg;
	}

	private static Configuration buildLockContention(Random rng, long seed, int n, int cores) {
		int resCount = Math.max(1, Math.min(3, n / 3));
		ArrayList<Resource> resources = new ArrayList<Resource>(resCount);
		for (int i = 0; i < resCount; i++) {
			resources.add(new NoPreemptiveResource("DB_Shard" + (i + 1), 1, 12));
		}
		ArrayList<SimulatedProcess> procs = new ArrayList<SimulatedProcess>(n);
		for (int i = 0; i < n; i++) {
			int act = rng.nextInt(4);
			int exec = 5 + rng.nextInt(5);
			boolean isReader = (i % 3 != 0);
			String prefix = isReader ? "Reader" : "Writer";
			SimulatedProcess p = new SimulatedProcess(prefix + (i + 1), act, exec, 4 + rng.nextInt(6));
			Resource target = resources.get(i % resCount);
			int reqStart = 1;
			int reqDur = Math.max(2, exec - 2);
			p.addNewAccessRequest(target, reqStart, reqDur, isReader ? AccessMode.SHARED : AccessMode.EXCLUSIVE);
			procs.add(p);
		}
		Configuration cfg = new Configuration(
				"First In First Out", "Round Robin", procs, resources, 2);
		cfg.setCpuCores(cores);
		cfg.setTitle("Generated Lock Contention (seed=" + seed + ")");
		cfg.setCategory("Concurrency");
		cfg.setDescription("Mixed readers and writers hammering shared database locks. Compare FIFO assignment against Reader-Writer lock policies.");
		return cfg;
	}

	private static Configuration buildAiPrefillDecode(Random rng, long seed, int n, int cores) {
		ArrayList<SimulatedProcess> procs = new ArrayList<SimulatedProcess>(n);
		int prefillCount = Math.max(1, n / 3);
		for (int i = 0; i < prefillCount; i++) {
			int exec = 9 + rng.nextInt(6);
			SimulatedProcess p = new SimulatedProcess("Prefill_" + (i + 1), i, exec, 4);
			p.setSchedulingClass(SchedulingClass.AI_PREFILL);
			p.setRelativeDeadline(exec + 18);
			procs.add(p);
		}
		for (int i = prefillCount; i < n; i++) {
			int act = 1 + rng.nextInt(Math.max(5, prefillCount * 3));
			int exec = 1 + rng.nextInt(2);
			SimulatedProcess p = new SimulatedProcess("Decode_" + (i - prefillCount + 1), act, exec, 10);
			p.setSchedulingClass(SchedulingClass.AI_DECODE);
			p.setRelativeDeadline(act + exec + 5);
			procs.add(p);
		}
		Configuration cfg = new Configuration(
				"First In First Out", "AI Prefill-Decode", procs, new ArrayList<Resource>(), 2);
		cfg.setCpuCores(Math.max(2, cores));
		cfg.setTitle("Generated AI Prefill + Decode Serving (seed=" + seed + ")");
		cfg.setCategory("AI / GPU");
		cfg.setDescription("Compute-heavy LLM Prefill bursts competing with latency-sensitive Decode token steps. Compare FCFS vs. AI Prefill-Decode & AI Token-Quota.");
		return cfg;
	}
}
