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
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.rainbow.data.ConcurrencyProtocol;
import org.rainbow.data.Configuration;
import org.rainbow.data.ResourceAttribution;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;

/**
 * Automated post-run and live diagnostics analyzer that detects classic operating-system
 * pathologies and explains root causes with exact tick ranges and actionable recommendations:
 * <ul>
 * <li><b>Deadlock cycles</b> (extracts the exact circular wait chain {@code P1 -> R1 -> P2 -> R2 -> P1}).</li>
 * <li><b>Unbounded priority inversion</b> (high-priority waiter blocked on a lower-priority holder
 * while a medium-priority task executes) and active PI/ICPP mitigation summaries.</li>
 * <li><b>Real-time schedulability &amp; deadline misses</b> (Liu–Layland RMS bound vs. EDF bound).</li>
 * <li><b>Starvation &amp; convoy effects</b> (extreme slowdown / ready-queue wait outliers).</li>
 * <li><b>Lock contention hotspots</b> (most contended shared resource and peak wait tick).</li>
 * <li><b>SMP load imbalance &amp; migration churn</b> on multi-core runs.</li>
 * </ul>
 */
public final class DiagnosticsAnalyzer {

	private static final DecimalFormat FMT = new DecimalFormat("0.00");

	/** Severity level for a diagnostic finding. */
	public enum Severity {
		/** Severe failure such as deadlock, overload, or missed real-time deadlines. */
		CRITICAL("CRITICAL"),
		/** Performance or predictability hazard such as priority inversion, convoy, or contention. */
		WARNING("WARNING"),
		/** Helpful informational observation (e.g., active priority inheritance mitigation). */
		INFO("INFO"),
		/** Positive confirmation when no hazards were detected. */
		OK("OK");

		private final String badge;

		Severity(String badge) {
			this.badge = badge;
		}

		/**
		 * Returns the concise uppercase severity badge.
		 *
		 * @return badge string
		 */
		public String getBadge() {
			return badge;
		}
	}

	/**
	 * Immutable diagnostic finding produced by {@link #analyze(Configuration, List, Statistics)}.
	 *
	 * @param severity       finding severity level
	 * @param category       short domain category (e.g., {@code Deadlock}, {@code Priority Inversion})
	 * @param title          concise finding summary
	 * @param explanation    detailed root-cause description with actors and tick intervals
	 * @param recommendation actionable next step (e.g., switching to ICPP or EDF)
	 * @param jumpTick       relevant simulation tick to jump to, or {@code -1} if aggregate
	 */
	public record DiagnosticFinding(
			Severity severity,
			String category,
			String title,
			String explanation,
			String recommendation,
			int jumpTick) {
	}

	private DiagnosticsAnalyzer() {
	}

	/**
	 * Runs all diagnostic checks against the supplied configuration, state trace, and statistics.
	 *
	 * @param config     effective simulation configuration (may be {@code null})
	 * @param stateTrace tick-ordered state snapshots (may be {@code null} or empty)
	 * @param stats      computed aggregate and per-process statistics (may be {@code null})
	 * @return ordered list of findings sorted from highest severity to lowest
	 */
	public static List<DiagnosticFinding> analyze(
			Configuration config, List<State> stateTrace, Statistics stats) {
		List<DiagnosticFinding> findings = new ArrayList<DiagnosticFinding>();
		List<State> states = (stateTrace != null) ? stateTrace : Collections.emptyList();

		if (config == null && states.isEmpty() && stats == null) {
			return findings;
		}

		detectDeadlock(states, findings);
		detectPriorityInversion(config, states, stats, findings);
		detectRealTimeIssues(config, states, stats, findings);
		detectStarvationAndConvoy(config, stats, findings);
		detectLockContention(states, stats, findings);
		detectSmpIssues(config, stats, findings);

		boolean hasAlert = false;
		for (DiagnosticFinding f : findings) {
			if (f.severity() == Severity.CRITICAL || f.severity() == Severity.WARNING) {
				hasAlert = true;
				break;
			}
		}
		if (!hasAlert && stats != null && stats.getTotalSimulatedTicks() > 0) {
			findings.add(new DiagnosticFinding(
					Severity.OK,
					"Health",
					"No scheduling or concurrency hazards detected",
					"0 deadlocks, 0 deadline misses, CPU utilization "
							+ FMT.format(stats.getCpuUtilizationPercent()) + "%, Jain's fairness "
							+ FMT.format(stats.getJainsFairnessIndex()) + ".",
					"Use Compare Policies to benchmark alternative algorithms on this workload.",
					-1));
		}

		findings.sort((a, b) -> Integer.compare(a.severity().ordinal(), b.severity().ordinal()));
		return findings;
	}

	private static void detectDeadlock(List<State> states, List<DiagnosticFinding> out) {
		for (int t = 0; t < states.size(); t++) {
			State st = states.get(t);
			if (st != null && st.isDeadlock()) {
				List<String> trail = extractDeadlockCycle(st);
				String chain = trail.isEmpty()
						? "Circular resource wait detected among blocked processes."
						: "Circular wait chain: " + String.join(" \u2192 ", trail);
				out.add(new DiagnosticFinding(
						Severity.CRITICAL,
						"Deadlock",
						"Resource deadlock at tick " + t,
						chain,
						"Enforce a strict lock acquisition order, use ICPP (ceiling protocol), or reduce mutual exclusion overlap.",
						t));
				return;
			}
		}
	}

	/**
	 * Extracts a readable circular wait chain {@code P -> R -> P -> ... -> P} from a deadlocked state.
	 *
	 * @param st deadlocked state snapshot
	 * @return ordered cycle node labels, or empty list if no cycle found
	 */
	public static List<String> extractDeadlockCycle(State st) {
		if (st == null) {
			return Collections.emptyList();
		}
		Map<String, Set<String>> adj = new LinkedHashMap<String, Set<String>>();
		if (st.getAttributedResources() != null) {
			for (ResourceAttribution ra : st.getAttributedResources()) {
				if (ra == null || ra.getResource() == null || ra.getProcessList() == null) {
					continue;
				}
				String rKey = "R:" + ra.getResource().getName();
				for (SimulatedProcess p : ra.getProcessList()) {
					if (p != null) {
						adj.computeIfAbsent(rKey, k -> new LinkedHashSet<String>()).add("P:" + p.getName());
					}
				}
			}
		}
		if (st.getBlockedQueues() != null) {
			for (ResourceAttribution ra : st.getBlockedQueues()) {
				if (ra == null || ra.getResource() == null || ra.getProcessList() == null) {
					continue;
				}
				String rKey = "R:" + ra.getResource().getName();
				for (SimulatedProcess p : ra.getProcessList()) {
					if (p != null) {
						adj.computeIfAbsent("P:" + p.getName(), k -> new LinkedHashSet<String>()).add(rKey);
					}
				}
			}
		}

		Map<String, Integer> color = new HashMap<String, Integer>();
		List<String> stack = new ArrayList<String>();
		for (String node : adj.keySet()) {
			if (color.getOrDefault(node, 0) == 0) {
				List<String> found = dfsCycle(node, adj, color, stack);
				if (!found.isEmpty()) {
					List<String> clean = new ArrayList<String>(found.size());
					for (String k : found) {
						clean.add(k.length() > 2 ? k.substring(2) : k);
					}
					return clean;
				}
			}
		}
		return Collections.emptyList();
	}

	private static List<String> dfsCycle(String node, Map<String, Set<String>> adj,
			Map<String, Integer> color, List<String> stack) {
		color.put(node, 1);
		stack.add(node);
		for (String next : adj.getOrDefault(node, Collections.emptySet())) {
			int c = color.getOrDefault(next, 0);
			if (c == 1) {
				int idx = stack.indexOf(next);
				if (idx >= 0) {
					List<String> cycle = new ArrayList<String>(stack.subList(idx, stack.size()));
					cycle.add(next);
					return cycle;
				}
			} else if (c == 0) {
				List<String> sub = dfsCycle(next, adj, color, stack);
				if (!sub.isEmpty()) {
					return sub;
				}
			}
		}
		stack.remove(stack.size() - 1);
		color.put(node, 2);
		return Collections.emptyList();
	}

	private static void detectPriorityInversion(
			Configuration config, List<State> states, Statistics stats, List<DiagnosticFinding> out) {
		int firstUnboundedTick = -1;
		int lastUnboundedTick = -1;
		int unboundedTicks = 0;
		String sampleActors = null;

		for (int t = 0; t < states.size(); t++) {
			State st = states.get(t);
			if (st == null || st.getBlockedQueues() == null || st.getAttributedResources() == null) {
				continue;
			}
			List<SimulatedProcess> running = st.getRunningProcesses();
			if (running.isEmpty()) {
				continue;
			}
			// Index resource holders
			Map<String, List<SimulatedProcess>> holdersByRes = new HashMap<String, List<SimulatedProcess>>();
			for (ResourceAttribution ra : st.getAttributedResources()) {
				if (ra != null && ra.getResource() != null && ra.getProcessList() != null) {
					holdersByRes.put(ra.getResource().getName(), ra.getProcessList());
				}
			}

			boolean invertedThisTick = false;
			for (ResourceAttribution blocked : st.getBlockedQueues()) {
				if (blocked == null || blocked.getResource() == null || blocked.getProcessList() == null) {
					continue;
				}
				List<SimulatedProcess> holders = holdersByRes.get(blocked.getResource().getName());
				if (holders == null || holders.isEmpty()) {
					continue;
				}
				for (SimulatedProcess high : blocked.getProcessList()) {
					if (high == null) {
						continue;
					}
					for (SimulatedProcess low : holders) {
						if (low == null || low.getInitialPriority() >= high.getInitialPriority()) {
							continue;
						}
						// Check if a medium-priority task is preempting the low-priority holder
						for (SimulatedProcess med : running) {
							if (med == null || med.getId() == low.getId() || med.getId() == high.getId()) {
								continue;
							}
							if (med.getInitialPriority() > low.getInitialPriority()
									&& med.getInitialPriority() < high.getInitialPriority()) {
								invertedThisTick = true;
								if (sampleActors == null) {
									sampleActors = high.getName() + " (prio " + high.getInitialPriority()
											+ ") blocked on " + blocked.getResource().getName()
											+ " held by " + low.getName() + " (prio " + low.getInitialPriority()
											+ ") while " + med.getName() + " (prio " + med.getInitialPriority()
											+ ") executed";
								}
								break;
							}
						}
						if (invertedThisTick) {
							break;
						}
					}
					if (invertedThisTick) {
						break;
					}
				}
				if (invertedThisTick) {
					break;
				}
			}
			if (invertedThisTick) {
				if (firstUnboundedTick < 0) {
					firstUnboundedTick = t;
				}
				lastUnboundedTick = t;
				unboundedTicks++;
			}
		}

		if (unboundedTicks > 0) {
			String window = (firstUnboundedTick == lastUnboundedTick)
					? "tick " + firstUnboundedTick
					: "ticks " + firstUnboundedTick + "\u2013" + lastUnboundedTick;
			out.add(new DiagnosticFinding(
					Severity.WARNING,
					"Priority Inversion",
					"Unbounded priority inversion (" + unboundedTicks + " ticks, " + window + ")",
					sampleActors + ".",
					"Enable Immediate Ceiling Priority Protocol (ICPP) or Priority Inheritance in the Lock Protocol dropdown.",
					firstUnboundedTick));
		} else if (stats != null && stats.getPriorityBoostTicks() > 0) {
			String proto = (config != null && config.getConcurrencyProtocol() != null)
					? config.getConcurrencyProtocol().getDisplayName()
					: "Priority elevation";
			int firstBoostTick = -1;
			for (int t = 0; t < states.size(); t++) {
				if (states.get(t) != null && states.get(t).isPriorityInversion()) {
					firstBoostTick = t;
					break;
				}
			}
			out.add(new DiagnosticFinding(
					Severity.INFO,
					"Priority Inversion",
					"Priority inversion mitigated (" + stats.getPriorityBoostTicks() + " boosted ticks)",
					proto + " temporarily elevated lock holders to prevent medium-priority preemption.",
					"Inspect the Active Priority tab to verify ceiling/inheritance boost intervals.",
					firstBoostTick));
		}
	}

	private static void detectRealTimeIssues(
			Configuration config, List<State> states, Statistics stats, List<DiagnosticFinding> out) {
		if (stats != null && stats.getDeadlinesTotal() > 0 && stats.getDeadlinesMet() < stats.getDeadlinesTotal()) {
			int missed = stats.getDeadlinesTotal() - stats.getDeadlinesMet();
			int firstMissTick = -1;
			for (int t = 0; t < states.size(); t++) {
				if (states.get(t) != null && states.get(t).isDeadlineMissed()) {
					firstMissTick = t;
					break;
				}
			}
			out.add(new DiagnosticFinding(
					Severity.CRITICAL,
					"Real-Time SLO",
					missed + " of " + stats.getDeadlinesTotal() + " deadlines missed",
					"Deadline hit rate: " + FMT.format(stats.getDeadlineHitRatePercent())
							+ "%, maximum tardiness: +" + stats.getMaxDeadlineTardiness() + " ticks.",
					"Try Earliest Deadline First (EDF), Least Laxity First (LLF), or add CPU cores.",
					firstMissTick));
		}

		if (config == null || config.getProcesses() == null) {
			return;
		}
		int rtCount = 0;
		double utilization = 0.0;
		for (SimulatedProcess p : config.getProcesses()) {
			if (p != null && p.hasExplicitDeadline()) {
				int window = p.getEffectiveAbsoluteDeadline() - p.getActivationTime();
				if (window > 0) {
					utilization += (double) p.getExecutionTime() / window;
					rtCount++;
				}
			}
		}
		if (rtCount >= 2) {
			int cores = Math.max(1, config.getCpuCores());
			double rmsBound = cores * rtCount * (Math.pow(2.0, 1.0 / rtCount) - 1.0);
			if (utilization > cores + 1e-6) {
				out.add(new DiagnosticFinding(
						Severity.CRITICAL,
						"Schedulability",
						"Real-time task set overloaded (U = " + FMT.format(utilization) + " > " + cores + ".00)",
						"Total demand across " + rtCount + " deadline-constrained tasks exceeds " + cores
								+ " CPU core(s) capacity (EDF schedulability bound = " + cores + ".00).",
						"Increase CPU cores, relax deadlines, or switch to Mixed-Criticality (AMC-rtb) to protect HI-crit tasks.",
						-1));
			} else if (utilization > rmsBound + 1e-6 && isStaticRealTimePolicy(config.getSchedulingPolicy())) {
				out.add(new DiagnosticFinding(
						Severity.WARNING,
						"Schedulability",
						"Utilization exceeds Liu\u2013Layland RMS bound (U = " + FMT.format(utilization)
								+ " > " + FMT.format(rmsBound) + ")",
						"Static-priority RMS/DMS cannot guarantee schedulability above "
								+ FMT.format(rmsBound) + " for " + rtCount + " tasks on " + cores + " core(s).",
						"Switch to dynamic-priority EDF or LLF (guaranteed up to U = " + cores + ".00).",
						-1));
			}
		}
	}

	private static boolean isStaticRealTimePolicy(String policy) {
		if (policy == null) {
			return false;
		}
		String p = policy.toLowerCase(java.util.Locale.ROOT);
		return p.contains("rate-monotonic") || p.contains("rate monotonic")
				|| p.contains("deadline-monotonic") || p.contains("deadline monotonic")
				|| p.contains("static priority") || p.equals("priority");
	}

	private static void detectStarvationAndConvoy(
			Configuration config, Statistics stats, List<DiagnosticFinding> out) {
		if (stats == null || stats.getProcessesStatistics().isEmpty()) {
			return;
		}
		ProcessStatistics worstSlowdown = null;
		ProcessStatistics worstReadyStarve = null;
		for (ProcessStatistics ps : stats.getProcessesStatistics()) {
			if (ps == null || ps.getProcess() == null) {
				continue;
			}
			if (ps.getNormalizedTurnAround() >= 5.0 && ps.getWaitingTime() >= 8) {
				if (worstSlowdown == null || ps.getNormalizedTurnAround() > worstSlowdown.getNormalizedTurnAround()) {
					worstSlowdown = ps;
				}
			}
			int exec = Math.max(1, ps.getProcess().getExecutionTime());
			if (ps.getReadyWaitTime() >= 10 && ps.getReadyWaitTime() >= 3 * exec) {
				if (worstReadyStarve == null || ps.getReadyWaitTime() > worstReadyStarve.getReadyWaitTime()) {
					worstReadyStarve = ps;
				}
			}
		}

		if (worstSlowdown != null) {
			String policy = (config != null) ? config.getSchedulingPolicy() : "";
			String pLower = (policy != null) ? policy.toLowerCase(java.util.Locale.ROOT) : "";
			boolean isFcfs = pLower.contains("fcfs") || pLower.contains("first in first out") || pLower.contains("fifo");
			String title = isFcfs
					? "Convoy effect on " + worstSlowdown.getProcess().getName()
							+ " (" + FMT.format(worstSlowdown.getNormalizedTurnAround()) + "x stretch)"
					: "High latency stretch on " + worstSlowdown.getProcess().getName()
							+ " (" + FMT.format(worstSlowdown.getNormalizedTurnAround()) + "x)";
			out.add(new DiagnosticFinding(
					Severity.WARNING,
					isFcfs ? "Convoy Effect" : "Starvation",
					title,
					worstSlowdown.getProcess().getName() + " executed for "
							+ worstSlowdown.getCPUUsage() + "t but waited "
							+ worstSlowdown.getWaitingTime() + "t (Ready: "
							+ worstSlowdown.getReadyWaitTime() + "t, Blocked: "
							+ worstSlowdown.getBlockedWaitTime() + "t).",
					"Try a preemptive or fair scheduler such as SRTF, Round Robin, HRRN, or Linux EEVDF.",
					worstSlowdown.getProcess().getActivationTime()));
		} else if (worstReadyStarve != null) {
			out.add(new DiagnosticFinding(
					Severity.WARNING,
					"Starvation",
					"Ready-queue starvation on " + worstReadyStarve.getProcess().getName()
							+ " (" + worstReadyStarve.getReadyWaitTime() + "t waiting)",
					worstReadyStarve.getProcess().getName() + " spent "
							+ worstReadyStarve.getReadyWaitTime() + " ticks in the ready queue for "
							+ worstReadyStarve.getProcess().getExecutionTime() + " ticks of CPU work.",
					"Consider an aging or fair-share policy (Priority Aging, HRRN, Linux CFS/EEVDF, or Lottery).",
					worstReadyStarve.getProcess().getActivationTime()));
		}
	}

	private static void detectLockContention(List<State> states, Statistics stats, List<DiagnosticFinding> out) {
		if (stats == null || stats.getTotalBlockedWaitTime() < 6 || stats.getBlockedWaitRatioPercent() < 40.0) {
			return;
		}
		Map<String, Integer> waitTicksByResource = new HashMap<String, Integer>();
		Map<String, Integer> peakTickByResource = new HashMap<String, Integer>();
		Map<String, Integer> peakCountByResource = new HashMap<String, Integer>();

		for (int t = 0; t < states.size(); t++) {
			State st = states.get(t);
			if (st == null || st.getBlockedQueues() == null) {
				continue;
			}
			for (ResourceAttribution ra : st.getBlockedQueues()) {
				if (ra == null || ra.getResource() == null || ra.getProcessList() == null || ra.getProcessList().isEmpty()) {
					continue;
				}
				String name = ra.getResource().getName();
				int count = ra.getProcessList().size();
				waitTicksByResource.merge(name, count, Integer::sum);
				if (count > peakCountByResource.getOrDefault(name, 0)) {
					peakCountByResource.put(name, count);
					peakTickByResource.put(name, t);
				}
			}
		}

		String hotspot = null;
		int hotspotTicks = 0;
		for (Map.Entry<String, Integer> e : waitTicksByResource.entrySet()) {
			if (e.getValue() > hotspotTicks) {
				hotspotTicks = e.getValue();
				hotspot = e.getKey();
			}
		}
		if (hotspot != null) {
			int peakTick = peakTickByResource.getOrDefault(hotspot, -1);
			int peakWaiters = peakCountByResource.getOrDefault(hotspot, 1);
			out.add(new DiagnosticFinding(
					Severity.WARNING,
					"Lock Contention",
					"Lock bottleneck on " + hotspot + " (" + FMT.format(stats.getBlockedWaitRatioPercent()) + "% of wait)",
					hotspot + " accumulated " + hotspotTicks + " blocked process-ticks (peak "
							+ peakWaiters + " concurrent waiter(s) at tick " + peakTick + ").",
					"Test a Reader-Writer policy (if reads dominate), shorten critical sections, or increase resource multiplicity.",
					peakTick));
		}
	}

	private static void detectSmpIssues(Configuration config, Statistics stats, List<DiagnosticFinding> out) {
		if (stats == null || stats.getPerCoreUtilizationPercent().size() <= 1) {
			return;
		}
		int cores = stats.getPerCoreUtilizationPercent().size();
		if (stats.getCoreLoadBalancePercent() < 75.0 && stats.getCpuUtilizationPercent() > 10.0) {
			out.add(new DiagnosticFinding(
					Severity.WARNING,
					"SMP Balance",
					"Uneven multi-core load balance (" + FMT.format(stats.getCoreLoadBalancePercent()) + "%)",
					"Work was unevenly distributed across " + cores + " cores (aggregate CPU utilization "
							+ FMT.format(stats.getCpuUtilizationPercent()) + "%).",
					"Switch to Core Lanes in the Execution timeline to inspect per-core stalls or serialized lock bottlenecks.",
					-1));
		}
		int procCount = (config != null && config.getProcesses() != null)
				? Math.max(1, config.getProcesses().size())
				: Math.max(1, stats.getProcessesStatistics().size());
		if (stats.getTotalMigrations() >= procCount * 3 && stats.getTotalMigrations() >= 6) {
			out.add(new DiagnosticFinding(
					Severity.INFO,
					"SMP Migrations",
					"Frequent cross-core migrations (" + stats.getTotalMigrations() + " migrations)",
					"Processes frequently migrated between CPU cores, which can hurt L1/L2 cache locality in real kernels.",
					"Compare with an affinity-aware policy or inspect Core Lanes on the Execution timeline.",
					-1));
		}
	}
}
