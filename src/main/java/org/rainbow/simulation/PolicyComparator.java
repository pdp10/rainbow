/*
 * Rainbow - A simulator for process scheduling algorithms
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
import java.util.List;
import org.rainbow.data.ConcurrencyProtocol;
import org.rainbow.data.Configuration;
import org.rainbow.data.State;
import org.rainbow.scheduler.SchedulingPolicyType;
import org.rainbow.scheduler.assignment.AssignmentPolicyType;

/**
 * Headless benchmark engine evaluating a {@link Configuration} across CPU scheduling
 * policies, blocked-queue assignment policies, lock protocols, or SMP core counts.
 */
public final class PolicyComparator {

	private static final DecimalFormat FMT = new DecimalFormat("0.00");

	/** Comparison dimension selector. */
	public enum ComparisonMode {
		/** Compares all user-selectable CPU scheduling policies using current assignment and cores. */
		CPU_POLICIES("Compare CPU Scheduling Policies"),
		/** Compares all resource assignment policies using current CPU scheduler and protocol. */
		ASSIGNMENT_POLICIES("Compare Resource Assignment Policies"),
		/** Compares None, ICPP, PI, Windows AutoBoost, SRP, and NPCS lock protocols. */
		LOCK_PROTOCOLS("Compare Lock Protocols (ICPP / PI / AutoBoost / SRP / NPCS)"),
		/** Compares SMP scaling across 1, 2, 4, and 8 CPU cores. */
		SMP_SCALING("Compare Multi-Core Scaling (1, 2, 4, 8 Cores)");

		private final String label;

		ComparisonMode(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return label;
		}
	}

	/**
	 * Immutable benchmark summary record for one policy or SMP variant.
	 *
	 * @param variant             display label for the evaluated policy/protocol/core count
	 * @param ticks               active simulation ticks executed
	 * @param deadlock            {@code true} if the simulation ended in deadlock
	 * @param throughputPercent   percentage of processes completing per tick
	 * @param averageWaitingTime  mean waiting time across processes
	 * @param averageResponseTime mean response time across started processes
	 * @param averageTurnAround   mean turnaround time across completed processes
	 * @param deadlinesMet        number of explicit-deadline processes meeting deadline
	 * @param deadlinesTotal      total explicit-deadline processes configured
	 */
	public record ComparisonResult(
			String variant,
			int ticks,
			boolean deadlock,
			double throughputPercent,
			double averageWaitingTime,
			double averageResponseTime,
			double averageTurnAround,
			int deadlinesMet,
			int deadlinesTotal) {

		/** Returns formatted throughput string (e.g. {@code "18.50%"}).
		 * @return formatted throughput */
		public String formattedThroughput() {
			return FMT.format(throughputPercent) + "%";
		}

		/** Returns formatted average waiting time.
		 * @return formatted average waiting time */
		public String formattedAvgWait() {
			return FMT.format(averageWaitingTime);
		}

		/** Returns formatted average response time.
		 * @return formatted average response time */
		public String formattedAvgResponse() {
			return FMT.format(averageResponseTime);
		}

		/** Returns formatted average turnaround time.
		 * @return formatted average turnaround time */
		public String formattedAvgTurnAround() {
			return FMT.format(averageTurnAround);
		}

		/** Returns deadline compliance summary ({@code "met / total Met"} or {@code "--"}).
		 * @return formatted deadline summary */
		public String formattedDeadlines() {
			return (deadlinesTotal == 0) ? "--" : (deadlinesMet + " / " + deadlinesTotal + " Met");
		}
	}

	private PolicyComparator() {
	}

	/**
	 * Evaluates every variant defined by {@code mode} against {@code base} without mutating {@code base}.
	 *
	 * @param base baseline configuration
	 * @param mode benchmark dimension
	 * @return ordered list of benchmark results
	 */
	public static List<ComparisonResult> evaluateVariants(Configuration base, ComparisonMode mode) {
		List<ComparisonResult> results = new ArrayList<>();
		if (base == null || mode == null) {
			return results;
		}
		switch (mode) {
		case CPU_POLICIES -> {
			for (SchedulingPolicyType type : SchedulingPolicyType.values()) {
				if (!type.isUserSelectable()) {
					continue;
				}
				ConcurrencyProtocol proto = base.getConcurrencyProtocol();
				if (proto == ConcurrencyProtocol.ICPP && !type.isIcppSupported()) {
					proto = ConcurrencyProtocol.NONE;
				}
				Configuration candidate = base.copyWith(
						type.getDisplayName(), base.getAssignmentPolicy(), proto, base.getCpuCores());
				results.add(runVariant(type.getDisplayName(), candidate));
			}
			if (base.hasPythonPolicy()) {
				String pyLabel = base.getPythonPolicyLabel().isEmpty()
						? SchedulingPolicyType.CUSTOM_PYTHON.getDisplayName()
						: "Python: " + base.getPythonPolicyLabel();
				Configuration pyCandidate = base.copyWith(
						SchedulingPolicyType.CUSTOM_PYTHON.getDisplayName(),
						base.getAssignmentPolicy(),
						base.getConcurrencyProtocol(),
						base.getCpuCores());
				results.add(runVariant(pyLabel, pyCandidate));
			}
		}
		case ASSIGNMENT_POLICIES -> {
			for (AssignmentPolicyType type : AssignmentPolicyType.values()) {
				Configuration candidate = base.copyWith(
						base.getSchedulingPolicy(), type.getDisplayName(),
						base.getConcurrencyProtocol(), base.getCpuCores());
				results.add(runVariant(type.getDisplayName(), candidate));
			}
		}
		case LOCK_PROTOCOLS -> {
			SchedulingPolicyType schedType = SchedulingPolicyType.fromName(base.getSchedulingPolicy());
			for (ConcurrencyProtocol proto : ConcurrencyProtocol.values()) {
				if (proto == ConcurrencyProtocol.ICPP && !schedType.isIcppSupported()) {
					continue;
				}
				Configuration candidate = base.copyWith(
						base.getSchedulingPolicy(), base.getAssignmentPolicy(), proto, base.getCpuCores());
				results.add(runVariant(proto.getDisplayName(), candidate));
			}
		}
		case SMP_SCALING -> {
			for (int cores : new int[] { 1, 2, 4, 8 }) {
				Configuration candidate = base.copyWith(
						base.getSchedulingPolicy(), base.getAssignmentPolicy(),
						base.getConcurrencyProtocol(), cores);
				results.add(runVariant(cores + (cores == 1 ? " Core" : " Cores"), candidate));
			}
		}
		}
		return results;
	}

	/**
	 * Reconstructs the {@link Configuration} corresponding to a benchmark {@code variantLabel}
	 * produced by {@link #evaluateVariants(Configuration, ComparisonMode)}.
	 *
	 * @param base         baseline configuration
	 * @param mode         benchmark dimension
	 * @param variantLabel variant display label from {@link ComparisonResult#variant()}
	 * @return cloned configuration representing that variant, or {@code null} if unrecognized
	 */
	public static Configuration buildVariantConfiguration(
			Configuration base, ComparisonMode mode, String variantLabel) {
		if (base == null || mode == null || variantLabel == null || variantLabel.isBlank()) {
			return null;
		}
		return switch (mode) {
		case CPU_POLICIES -> {
			if (base.hasPythonPolicy()) {
				String pyLabel = base.getPythonPolicyLabel().isEmpty()
						? SchedulingPolicyType.CUSTOM_PYTHON.getDisplayName()
						: "Python: " + base.getPythonPolicyLabel();
				if (pyLabel.equals(variantLabel)) {
					yield base.copyWith(
							SchedulingPolicyType.CUSTOM_PYTHON.getDisplayName(),
							base.getAssignmentPolicy(),
							base.getConcurrencyProtocol(),
							base.getCpuCores());
				}
			}
			for (SchedulingPolicyType type : SchedulingPolicyType.values()) {
				if (type.isUserSelectable() && type.getDisplayName().equals(variantLabel)) {
					ConcurrencyProtocol proto = base.getConcurrencyProtocol();
					if (proto == ConcurrencyProtocol.ICPP && !type.isIcppSupported()) {
						proto = ConcurrencyProtocol.NONE;
					}
					yield base.copyWith(
							type.getDisplayName(), base.getAssignmentPolicy(), proto, base.getCpuCores());
				}
			}
			yield null;
		}
		case ASSIGNMENT_POLICIES -> {
			for (AssignmentPolicyType type : AssignmentPolicyType.values()) {
				if (type.getDisplayName().equals(variantLabel)) {
					yield base.copyWith(
							base.getSchedulingPolicy(), type.getDisplayName(),
							base.getConcurrencyProtocol(), base.getCpuCores());
				}
			}
			yield null;
		}
		case LOCK_PROTOCOLS -> {
			for (ConcurrencyProtocol proto : ConcurrencyProtocol.values()) {
				if (proto.getDisplayName().equals(variantLabel)) {
					yield base.copyWith(
							base.getSchedulingPolicy(), base.getAssignmentPolicy(), proto, base.getCpuCores());
				}
			}
			yield null;
		}
		case SMP_SCALING -> {
			for (int cores : new int[] { 1, 2, 4, 8 }) {
				String label = cores + (cores == 1 ? " Core" : " Cores");
				if (label.equals(variantLabel)) {
					yield base.copyWith(
							base.getSchedulingPolicy(), base.getAssignmentPolicy(),
							base.getConcurrencyProtocol(), cores);
				}
			}
			yield null;
		}
		};
	}

	private static ComparisonResult runVariant(String label, Configuration cfg) {
		Simulation sim = new Simulation(cfg, null);
		sim.end();
		State last = sim.getCurrentState();
		boolean deadlock = (last != null && last.isDeadlock());
		Statistics stats = sim.computeStatistics();

		int dlTotal = 0;
		int dlMet = 0;
		for (ProcessStatistics ps : stats.getProcessesStatistics()) {
			if (ps.isDeadlineConfigured()) {
				dlTotal++;
				if (ps.isDeadlineMet()) {
					dlMet++;
				}
			}
		}
		int ticks = Math.max(0, sim.getDuration() - 1);
		return new ComparisonResult(
				label,
				ticks,
				deadlock,
				stats.getThroughput(),
				stats.getAverageWaitingTime(),
				stats.getAverageResponseTime(),
				stats.getAverageTurnAround(),
				dlMet,
				dlTotal);
	}

	/**
	 * Formats policy comparison benchmark results as RFC 4180 CSV.
	 *
	 * @param mode    benchmark dimension evaluated
	 * @param results ordered list of benchmark results
	 * @return CSV table string
	 */
	public static String toCsv(ComparisonMode mode, List<ComparisonResult> results) {
		StringBuilder sb = new StringBuilder();
		sb.append("# Benchmark: ").append(mode != null ? mode.toString() : "Comparison").append('\n');
		sb.append("Variant,Ticks,Deadlock,Throughput (%),Avg Waiting,Avg Response,Avg Turnaround,Deadlines Met\n");
		if (results != null) {
			for (ComparisonResult r : results) {
				sb.append('"').append(r.variant().replace("\"", "\"\"")).append('"').append(',')
						.append(r.ticks()).append(',')
						.append(r.deadlock() ? "Deadlock" : "OK").append(',')
						.append(FMT.format(r.throughputPercent())).append(',')
						.append(FMT.format(r.averageWaitingTime())).append(',')
						.append(FMT.format(r.averageResponseTime())).append(',')
						.append(FMT.format(r.averageTurnAround())).append(',')
						.append('"').append(r.formattedDeadlines()).append('"').append('\n');
			}
		}
		return sb.toString();
	}

	/**
	 * Formats policy comparison benchmark results as a GitHub-flavored Markdown report table.
	 *
	 * @param mode    benchmark dimension evaluated
	 * @param results ordered list of benchmark results
	 * @return Markdown table string
	 */
	public static String toMarkdown(ComparisonMode mode, List<ComparisonResult> results) {
		StringBuilder sb = new StringBuilder();
		sb.append("# Policy Comparison Benchmark\n\n");
		if (mode != null) {
			sb.append("**Dimension:** ").append(mode.toString()).append("\n\n");
		}
		sb.append("| Variant | Ticks | State | Throughput | Avg Wait | Avg Response | Avg Turnaround | Deadlines |\n");
		sb.append("|---|---:|---|---:|---:|---:|---:|---:|\n");
		if (results != null) {
			for (ComparisonResult r : results) {
				sb.append("| ").append(r.variant())
						.append(" | ").append(r.ticks())
						.append(" | ").append(r.deadlock() ? "Deadlock" : "OK")
						.append(" | ").append(r.formattedThroughput())
						.append(" | ").append(r.formattedAvgWait())
						.append(" | ").append(r.formattedAvgResponse())
						.append(" | ").append(r.formattedAvgTurnAround())
						.append(" | ").append(r.formattedDeadlines())
						.append(" |\n");
			}
		}
		return sb.toString();
	}
}
