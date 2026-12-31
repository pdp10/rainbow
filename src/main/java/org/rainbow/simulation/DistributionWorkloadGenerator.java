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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import org.rainbow.config.RainbowConfig;
import org.rainbow.data.Access;
import org.rainbow.data.AccessMode;
import org.rainbow.data.Configuration;
import org.rainbow.data.NoPreemptiveResource;
import org.rainbow.data.Resource;
import org.rainbow.data.SchedulingClass;
import org.rainbow.data.SimulatedProcess;

/**
 * Deterministic, seed-based statistical workload generator that synthesizes validated Rainbow
 * configurations from queueing-theory arrival processes ({@link ArrivalDistribution}),
 * service-time distributions ({@link ServiceDistribution}), and Zipfian lock-contention models.
 */
public final class DistributionWorkloadGenerator {

	private static final double PARETO_SHAPE = 1.65;
	private static final double LOG_NORMAL_SIGMA = 0.85;

	private DistributionWorkloadGenerator() {
	}

	/**
	 * Generates a deterministic {@link Configuration} matching {@code spec} while clamping
	 * counts, times, priorities, and total accesses to active {@link RainbowConfig} bounds.
	 *
	 * @param spec statistical workload parameters (must not be {@code null})
	 * @return validated, ready-to-simulate {@link Configuration}
	 * @throws IllegalArgumentException if {@code spec} is {@code null}
	 */
	public static Configuration generate(DistributionWorkloadSpec spec) {
		if (spec == null) {
			throw new IllegalArgumentException("spec must not be null");
		}
		int maxProcs = Math.max(1, RainbowConfig.getMaxProcessesNumber());
		int maxRes = Math.max(0, RainbowConfig.getMaxResourcesNumber());
		int maxAccBudget = Math.max(0, RainbowConfig.getMaxAccessesNumber());
		int maxAct = Math.max(0, RainbowConfig.getMaxActivationTime());
		int maxExec = Math.max(1, RainbowConfig.getMaxExecutionTime());
		int minPrio = RainbowConfig.getMinPriority();
		int maxPrio = Math.max(minPrio, RainbowConfig.getMaxPriority());
		int minCeil = RainbowConfig.getMinCeilingPriority();
		int maxCeil = Math.max(minCeil, RainbowConfig.getMaxCeilingPriority());
		int maxQuantum = Math.max(1, RainbowConfig.getMaxQuantum());

		int n = Math.max(1, Math.min(maxProcs, spec.processCount()));
		int rCount = Math.max(0, Math.min(maxRes, spec.resourceCount()));
		int cores = Math.max(1, Math.min(16, spec.cpuCores()));
		int quantum = Math.max(1, Math.min(maxQuantum, spec.timeSlice()));

		Random rng = new Random(spec.seed());

		// 1. Create shared non-preemptive resources (ranked from hottest Zipf rank 1..rCount)
		ArrayList<Resource> resources = new ArrayList<>(rCount);
		int defaultCeil = Math.max(minCeil, Math.min(maxCeil, Math.max(minCeil, maxPrio)));
		for (int i = 0; i < rCount; i++) {
			resources.add(new NoPreemptiveResource("Lock_" + (i + 1), 1, defaultCeil));
		}
		double[] zipfCdf = buildZipfCdf(rCount, spec.zipfAlpha());

		// 2. Sample arrival times and sort ascending for readable process numbering
		int[] arrivals = sampleArrivals(rng, spec.arrivalDistribution(), n, spec.arrivalRate(), maxAct);
		Arrays.sort(arrivals);

		// 3. Sample execution times, priorities, classes, and optional Zipfian lock accesses
		ArrayList<SimulatedProcess> processes = new ArrayList<>(n);
		int remainingAccessBudget = maxAccBudget;
		int prioSpan = Math.max(1, maxPrio - minPrio + 1);
		int maxServiceCap = Math.min(maxExec, Math.max(8, (int) Math.round(spec.meanServiceTime() * 12.0)));

		for (int i = 0; i < n; i++) {
			int exec = sampleServiceTime(rng, spec.serviceDistribution(), spec.meanServiceTime(), maxServiceCap);
			// Mild inverse correlation: shorter bursts tend to receive slightly higher priority
			int prio = samplePriority(rng, exec, spec.meanServiceTime(), minPrio, maxPrio, prioSpan);
			SimulatedProcess proc = new SimulatedProcess("Task_" + (i + 1), arrivals[i], exec, prio);
			proc.setSchedulingClass(exec > spec.meanServiceTime() * 1.5
					? SchedulingClass.BATCH : SchedulingClass.OTHER);

			if (rCount > 0 && remainingAccessBudget > 0 && exec >= 2
					&& rng.nextDouble() < spec.lockAccessProbability()) {
				int added = attachLockAccesses(
						rng, proc, exec, resources, zipfCdf,
						spec.maxLocksPerProcess(), spec.readRatio(),
						spec.deadlockFreeLockOrder(), remainingAccessBudget);
				remainingAccessBudget -= added;
			}
			processes.add(proc);
		}

		Configuration cfg = new Configuration(
				spec.assignmentPolicy(),
				spec.schedulingPolicy(),
				processes,
				resources,
				quantum);
		cfg.setConcurrencyProtocol(spec.concurrencyProtocol());
		cfg.setCpuCores(cores);
		cfg.setRandomSeed(spec.seed());
		cfg.setTitle(String.format(Locale.ROOT,
				"Statistical Workload: %s / %s (N=%d, seed=%d)",
				shortArrivalTag(spec.arrivalDistribution()),
				shortServiceTag(spec.serviceDistribution()),
				n, spec.seed()));
		cfg.setCategory("Generated");
		double offeredLoad = (spec.arrivalRate() * spec.meanServiceTime()) / cores;
		cfg.setDescription(String.format(Locale.ROOT,
				"Generated from %s arrivals (\u03BB=%.2f/tick) and %s service (mean=%.1f ticks, \u03C1\u2248%.2f across %d core%s). "
						+ "Locks: %d resources, Zipf \u03B1=%.2f, read ratio=%.0f%%, %s lock order.",
				spec.arrivalDistribution().getDisplayName(),
				spec.arrivalRate(),
				spec.serviceDistribution().getDisplayName(),
				spec.meanServiceTime(),
				offeredLoad,
				cores,
				cores == 1 ? "" : "s",
				rCount,
				spec.zipfAlpha(),
				spec.readRatio() * 100.0,
				spec.deadlockFreeLockOrder() ? "deadlock-free ascending" : "unordered"));
		return cfg;
	}

	/**
	 * Produces a concise statistical summary of a generated configuration for preview panels.
	 *
	 * @param cfg  generated configuration
	 * @param spec originating specification
	 * @return multi-line summary text
	 */
	public static String summarize(Configuration cfg, DistributionWorkloadSpec spec) {
		if (cfg == null || spec == null) {
			throw new IllegalArgumentException("cfg and spec must not be null");
		}
		List<SimulatedProcess> procs = cfg.getProcesses();
		int n = procs.size();
		int[] execs = new int[n];
		int minAct = Integer.MAX_VALUE;
		int maxAct = 0;
		long totalExec = 0;
		int totalLocks = 0;
		int sharedLocks = 0;
		int hotLockCount = 0;
		String hotLockName = cfg.getResources().isEmpty() ? null : cfg.getResources().get(0).getName();

		for (int i = 0; i < n; i++) {
			SimulatedProcess p = procs.get(i);
			execs[i] = p.getExecutionTime();
			totalExec += execs[i];
			if (p.getActivationTime() < minAct) {
				minAct = p.getActivationTime();
			}
			if (p.getActivationTime() > maxAct) {
				maxAct = p.getActivationTime();
			}
			for (Access req : p.getAccessesList()) {
				totalLocks++;
				if (req.getMode() == AccessMode.SHARED) {
					sharedLocks++;
				}
				if (hotLockName != null && hotLockName.equals(req.getResource().getName())) {
					hotLockCount++;
				}
			}
		}
		Arrays.sort(execs);
		int minE = n > 0 ? execs[0] : 0;
		int p50 = n > 0 ? execs[n / 2] : 0;
		int p95 = n > 0 ? execs[Math.min(n - 1, (int) Math.floor(0.95 * (n - 1)))] : 0;
		int maxE = n > 0 ? execs[n - 1] : 0;
		double empMean = n > 0 ? (double) totalExec / n : 0.0;
		double offeredLoad = (spec.arrivalRate() * spec.meanServiceTime()) / cfg.getCpuCores();

		StringBuilder sb = new StringBuilder(256);
		sb.append(String.format(Locale.ROOT,
				"Offered load \u03C1 \u2248 %.2f  |  Arrivals: t%d..t%d  |  Service ticks: min=%d, p50=%d, mean=%.1f, p95=%d, max=%d%n",
				offeredLoad, (n > 0 ? minAct : 0), maxAct, minE, p50, empMean, p95, maxE));
		if (totalLocks > 0) {
			double hotPct = (100.0 * hotLockCount) / totalLocks;
			double readPct = (100.0 * sharedLocks) / totalLocks;
			sb.append(String.format(Locale.ROOT,
					"Lock accesses: %d total (%.0f%% read / %.0f%% write)  |  Hottest resource %s share: %.1f%%%n",
					totalLocks, readPct, 100.0 - readPct, hotLockName, hotPct));
		} else {
			sb.append("Lock accesses: 0 (pure CPU scheduling workload)\n");
		}
		return sb.toString();
	}

	private static int[] sampleArrivals(
			Random rng, ArrivalDistribution dist, int n, double lambda, int maxAct) {
		int[] arrivals = new int[n];
		if (n == 0) {
			return arrivals;
		}
		double meanInter = 1.0 / lambda;
		switch (dist) {
		case POISSON -> {
			double t = 0.0;
			arrivals[0] = 0;
			for (int i = 1; i < n; i++) {
				double u = Math.max(1e-12, 1.0 - rng.nextDouble());
				t += -Math.log(u) * meanInter;
				arrivals[i] = clampInt((long) Math.floor(t), 0, maxAct);
			}
		}
		case UNIFORM -> {
			double horizon = Math.max(1.0, (n - 1) * meanInter);
			arrivals[0] = 0;
			for (int i = 1; i < n; i++) {
				arrivals[i] = clampInt((long) Math.floor(rng.nextDouble() * horizon), 0, maxAct);
			}
		}
		case PERIODIC_JITTER -> {
			double jitterStd = Math.max(0.25, meanInter * 0.20);
			for (int i = 0; i < n; i++) {
				double nominal = i * meanInter;
				double jitter = (i == 0) ? 0.0 : rng.nextGaussian() * jitterStd;
				arrivals[i] = clampInt(Math.round(Math.max(0.0, nominal + jitter)), 0, maxAct);
			}
		}
		case BURSTY_ON_OFF -> {
			double t = 0.0;
			int burstSize = Math.max(2, Math.min(8, (int) Math.round(Math.sqrt(n))));
			double quietGap = Math.max(2.0, burstSize * meanInter * 0.90);
			double intraBurst = Math.max(0.15, meanInter * 0.15);
			arrivals[0] = 0;
			for (int i = 1; i < n; i++) {
				double u = Math.max(1e-12, 1.0 - rng.nextDouble());
				if (i % burstSize == 0) {
					t += quietGap * (0.6 + 0.8 * rng.nextDouble());
				} else {
					t += -Math.log(u) * intraBurst;
				}
				arrivals[i] = clampInt((long) Math.floor(t), 0, maxAct);
			}
		}
		}
		return arrivals;
	}

	private static int sampleServiceTime(
			Random rng, ServiceDistribution dist, double mean, int maxExec) {
		double raw;
		switch (dist) {
		case EXPONENTIAL -> {
			double u = Math.max(1e-12, 1.0 - rng.nextDouble());
			raw = -Math.log(u) * mean;
		}
		case LOG_NORMAL -> {
			double mu = Math.log(mean) - 0.5 * LOG_NORMAL_SIGMA * LOG_NORMAL_SIGMA;
			raw = Math.exp(mu + LOG_NORMAL_SIGMA * rng.nextGaussian());
		}
		case PARETO_HEAVY_TAIL -> {
			// Scale x_m so E[X] = alpha * x_m / (alpha - 1) = mean
			double xm = Math.max(1.0, mean * (PARETO_SHAPE - 1.0) / PARETO_SHAPE);
			double u = Math.max(1e-9, 1.0 - rng.nextDouble());
			raw = xm / Math.pow(u, 1.0 / PARETO_SHAPE);
		}
		case BIMODAL -> {
			// 75% short interactive (~0.35 * mean), 25% long batch (~2.95 * mean) => E[X] = mean
			if (rng.nextDouble() < 0.75) {
				double shortMean = Math.max(1.0, mean * 0.35);
				raw = shortMean * (0.5 + rng.nextDouble());
			} else {
				double longMean = Math.max(2.0, mean * 2.95);
				raw = longMean * (0.7 + 0.6 * rng.nextDouble());
			}
		}
		default -> raw = mean;
		}
		return clampInt(Math.round(raw), 1, maxExec);
	}

	private static int samplePriority(
			Random rng, int exec, double meanService, int minPrio, int maxPrio, int prioSpan) {
		if (prioSpan <= 1) {
			return minPrio;
		}
		// Base priority centered near middle of range, biased slightly higher for short tasks
		int mid = minPrio + prioSpan / 2;
		int spread = Math.max(1, Math.min(10, prioSpan / 4));
		int bias = (exec <= meanService * 0.6) ? Math.max(1, spread / 2)
				: (exec >= meanService * 1.8 ? -Math.max(1, spread / 2) : 0);
		int jitter = rng.nextInt(spread * 2 + 1) - spread;
		return Math.max(minPrio, Math.min(maxPrio, mid + bias + jitter));
	}

	private static double[] buildZipfCdf(int rCount, double alpha) {
		if (rCount <= 0) {
			return new double[0];
		}
		double[] cdf = new double[rCount];
		double sum = 0.0;
		for (int i = 0; i < rCount; i++) {
			sum += (alpha == 0.0) ? 1.0 : (1.0 / Math.pow(i + 1.0, alpha));
			cdf[i] = sum;
		}
		for (int i = 0; i < rCount; i++) {
			cdf[i] /= sum;
		}
		cdf[rCount - 1] = 1.0;
		return cdf;
	}

	private static int sampleZipfIndex(Random rng, double[] cdf) {
		if (cdf.length <= 1) {
			return 0;
		}
		double u = rng.nextDouble();
		int idx = Arrays.binarySearch(cdf, u);
		if (idx < 0) {
			idx = -(idx + 1);
		}
		return Math.max(0, Math.min(cdf.length - 1, idx));
	}

	private static int attachLockAccesses(
			Random rng,
			SimulatedProcess proc,
			int exec,
			List<Resource> resources,
			double[] zipfCdf,
			int maxLocksPerProcess,
			double readRatio,
			boolean deadlockFreeOrder,
			int remainingBudget) {
		int maxK = Math.min(maxLocksPerProcess, Math.min(resources.size(), Math.min(remainingBudget, exec - 1)));
		if (maxK <= 0) {
			return 0;
		}
		int k = 1 + rng.nextInt(maxK);
		int[] picked = new int[k];
		int count = 0;
		int attempts = 0;
		while (count < k && attempts < k * 8) {
			attempts++;
			int candidate = sampleZipfIndex(rng, zipfCdf);
			boolean dup = false;
			for (int j = 0; j < count; j++) {
				if (picked[j] == candidate) {
					dup = true;
					break;
				}
			}
			if (!dup) {
				picked[count++] = candidate;
			}
		}
		if (count == 0) {
			return 0;
		}
		if (deadlockFreeOrder) {
			Arrays.sort(picked, 0, count);
		}
		// Nest locks cleanly inside [reqTime, reqTime + duration) within [0, exec)
		int outerStart = rng.nextInt(Math.max(1, exec - count));
		int maxOuterDur = Math.max(count, exec - outerStart);
		int outerDur = Math.max(count, Math.min(maxOuterDur, 1 + rng.nextInt(Math.max(1, Math.min(maxOuterDur, 6)))));
		for (int i = 0; i < count; i++) {
			int reqTime = outerStart + i;
			int dur = Math.max(1, outerDur - i);
			if (reqTime + dur > exec) {
				dur = Math.max(1, exec - reqTime);
			}
			if (reqTime >= exec) {
				break;
			}
			AccessMode mode = rng.nextDouble() < readRatio ? AccessMode.SHARED : AccessMode.EXCLUSIVE;
			proc.addNewAccessRequest(resources.get(picked[i]), reqTime, dur, mode);
		}
		return proc.getAccessesList().size();
	}

	private static String shortArrivalTag(ArrivalDistribution d) {
		return switch (d) {
		case POISSON -> "Poisson";
		case UNIFORM -> "Uniform";
		case PERIODIC_JITTER -> "Periodic";
		case BURSTY_ON_OFF -> "Bursty";
		};
	}

	private static String shortServiceTag(ServiceDistribution d) {
		return switch (d) {
		case EXPONENTIAL -> "Exp";
		case LOG_NORMAL -> "LogNorm";
		case PARETO_HEAVY_TAIL -> "Pareto";
		case BIMODAL -> "Bimodal";
		};
	}

	private static int clampInt(long value, int min, int max) {
		if (value < min) {
			return min;
		}
		if (value > max) {
			return max;
		}
		return (int) value;
	}
}
