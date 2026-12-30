/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */
package org.rainbow.data;

import java.util.ArrayList;
import java.util.List;

/**
 * Expands periodic process templates ({@code period > 0}) into concrete scheduled job
 * releases up to {@link Configuration#getPeriodicHorizon()} ticks without mutating
 * the caller's source configuration. Also provides exact LCM hyperperiod calculation.
 */
public final class PeriodicWorkloadExpander {

	/** Default upper bound (in ticks) when computing automatic LCM hyperperiods. */
	public static final int DEFAULT_MAX_HYPERPERIOD = 240;

	private PeriodicWorkloadExpander() {
	}

	/**
	 * Computes the exact least common multiple (LCM) hyperperiod across all periodic processes
	 * ({@code period > 0}), clamped to {@code maxCap} ticks to protect against exploding horizons
	 * on coprime periods. Returns {@code 0} when no periodic processes exist.
	 *
	 * @param processes list of configured processes (may be {@code null})
	 * @param maxCap    maximum hyperperiod ceiling in ticks (clamped to at least {@code 1})
	 * @return hyperperiod in ticks, or {@code 0} if no process defines {@code period > 0}
	 */
	public static int computeHyperperiod(List<SimulatedProcess> processes, int maxCap) {
		if (processes == null || processes.isEmpty()) {
			return 0;
		}
		int cap = Math.max(1, maxCap);
		long lcm = 0;
		int maxActivation = 0;
		for (SimulatedProcess p : processes) {
			if (p != null && p.getPeriod() > 0) {
				int period = p.getPeriod();
				maxActivation = Math.max(maxActivation, Math.max(0, p.getActivationTime()));
				lcm = (lcm == 0) ? period : lcmCapped(lcm, period, cap);
			}
		}
		if (lcm <= 0) {
			return 0;
		}
		long total = lcm + maxActivation;
		return (int) Math.min(cap, total);
	}

	/**
	 * Computes the LCM hyperperiod for {@code config} using {@link #DEFAULT_MAX_HYPERPERIOD}.
	 *
	 * @param config configuration whose processes are inspected
	 * @return hyperperiod in ticks, or {@code 0} if no periodic processes exist
	 */
	public static int computeHyperperiod(Configuration config) {
		return (config != null) ? computeHyperperiod(config.getProcesses(), DEFAULT_MAX_HYPERPERIOD) : 0;
	}

	private static long lcmCapped(long a, long b, long cap) {
		long g = gcd(a, b);
		long reduced = a / g;
		if (reduced > cap / b) {
			return cap;
		}
		return Math.min(cap, reduced * b);
	}

	private static long gcd(long a, long b) {
		long x = Math.abs(a);
		long y = Math.abs(b);
		while (y != 0) {
			long t = x % y;
			x = y;
			y = t;
		}
		return x == 0 ? 1 : x;
	}

	/**
	 * Returns an expanded copy of {@code source} when {@code periodicHorizon > 0} and at least
	 * one process specifies {@code period > 0}; otherwise returns {@code source} unchanged.
	 *
	 * @param source original configuration
	 * @return expanded configuration or {@code source} when no periodic expansion applies
	 */
	public static Configuration expandIfPeriodic(Configuration source) {
		if (source == null || source.getPeriodicHorizon() <= 0 || source.getProcesses() == null) {
			return source;
		}
		boolean hasPeriodic = false;
		for (SimulatedProcess p : source.getProcesses()) {
			if (p.getPeriod() > 0) {
				hasPeriodic = true;
				break;
			}
		}
		if (!hasPeriodic) {
			return source;
		}

		int horizon = source.getPeriodicHorizon();
		ArrayList<SimulatedProcess> expanded = new ArrayList<SimulatedProcess>();
		int nextId = 1;
		for (SimulatedProcess template : source.getProcesses()) {
			if (template.getPeriod() <= 0) {
				SimulatedProcess clone = cloneInstance(nextId++, template.getName(),
						template.getActivationTime(), template);
				expanded.add(clone);
				continue;
			}
			int releaseIndex = 1;
			for (int at = template.getActivationTime(); at < horizon; at += template.getPeriod()) {
				String jobName = (releaseIndex == 1 && at + template.getPeriod() >= horizon)
						? template.getName()
						: template.getName() + "#" + releaseIndex;
				expanded.add(cloneInstance(nextId++, jobName, at, template));
				releaseIndex++;
			}
		}

		Configuration copy = source.copyWith(
				source.getSchedulingPolicy(),
				source.getAssignmentPolicy(),
				source.getConcurrencyProtocol(),
				source.getCpuCores());
		copy.setProcesses(expanded);
		return copy;
	}

	private static SimulatedProcess cloneInstance(int id, String name, int activationTime,
			SimulatedProcess template) {
		int exec = template.getExecutionTime();
		if (template.getRuntimeBudget() > 0 && template.getPeriod() > 0
				&& template.getRuntimeBudget() < exec) {
			exec = template.getRuntimeBudget();
		}
		SimulatedProcess proc = new SimulatedProcess(
				id, name, activationTime, exec, template.getInitialPriority());
		proc.setSchedulingClass(template.getSchedulingClass());
		proc.setRelativeDeadline(template.getRelativeDeadline());
		proc.setPeriod(template.getPeriod());
		proc.setRuntimeBudget(template.getRuntimeBudget());
		proc.setCpuAffinity(template.getCpuAffinity());
		for (Access acc : template.getAccessesList()) {
			if (acc.getRequestTime() < exec) {
				int dur = Math.min(acc.getDuration(), exec - acc.getRequestTime());
				if (dur >= 1) {
					proc.addNewAccessRequest(acc.getResource(), acc.getRequestTime(), dur, acc.getMode());
				}
			}
		}
		return proc;
	}
}
