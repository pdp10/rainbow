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

import java.text.DecimalFormat;
import java.util.Objects;
import org.rainbow.data.ResourceAttribution;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;
import org.rainbow.language.Language;
import org.rainbow.simulation.ProcessStatistics;

/**
 * JavaFX-free tooltip and state-label formatter for {@link RunningGraphPane}.
 */
public final class GanttTooltipFormatter {

	private static final DecimalFormat FMT = new DecimalFormat("0.0");

	private GanttTooltipFormatter() {
	}

	/**
	 * Describes the non-running state of {@code proc} at snapshot {@code st}
	 * (blocked on a resource, ready, terminated, or not yet activated).
	 *
	 * @param proc target process
	 * @param st   state snapshot (may be {@code null})
	 * @return localized state description
	 */
	public static String describeNonRunningState(SimulatedProcess proc, State st) {
		if (proc != null && st != null) {
			for (ResourceAttribution ra : st.getBlockedQueues()) {
				if (ra != null && ra.getResource() != null && ra.getProcessList() != null) {
					for (SimulatedProcess p : ra.getProcessList()) {
						if (p != null && Objects.equals(p.getId(), proc.getId())) {
							return Language.getBlockedState() + " on " + ra.getResource().getName();
						}
					}
				}
			}
			for (SimulatedProcess p : st.getReady()) {
				if (p != null && Objects.equals(p.getId(), proc.getId())) {
					return Language.getReadyState();
				}
			}
			for (SimulatedProcess p : st.getTerminated()) {
				if (p != null && Objects.equals(p.getId(), proc.getId())) {
					return Language.getTerminatedState();
				}
			}
		}
		return Language.getToActivateState();
	}

	/**
	 * Formats the hover tooltip for a process at a specific tick on the Gantt canvas.
	 *
	 * @param proc          target process
	 * @param tick          0-based simulation tick
	 * @param executedTicks cumulative executed ticks up to and including {@code tick}
	 * @param stateDesc     state description at {@code tick}
	 * @param st            optional state snapshot at {@code tick}
	 * @param stats         optional per-process statistics
	 * @return formatted multi-line tooltip string
	 */
	public static String buildTickProcessTooltip(
			SimulatedProcess proc,
			int tick,
			int executedTicks,
			String stateDesc,
			State st,
			ProcessStatistics stats) {
		if (proc == null) {
			return "";
		}
		StringBuilder sb = new StringBuilder();
		sb.append(proc.getName()).append("  \u2022  ").append(Language.getTickWord()).append(' ').append(tick)
				.append("  \u2022  ").append(stateDesc);
		int total = Math.max(0, proc.getExecutionTime());
		int rem = Math.max(0, total - executedTicks);
		sb.append('\n').append(Language.getActivationTime()).append(": ").append(proc.getActivationTime())
				.append("  |  ").append(Language.getExecutionTime()).append(": ").append(executedTicks).append('/')
				.append(total).append(" (").append(rem).append(" rem)");
		int basePrio = proc.getInitialPriority();
		Integer activePrio = (st != null) ? st.getActivePriorities().get(proc.getId()) : null;
		sb.append("\nClass: ").append(proc.getSchedulingClass().getDisplayName())
				.append("  |  Priority: ");
		if (activePrio != null && activePrio.intValue() != basePrio) {
			sb.append(basePrio).append(" \u2192 ").append(activePrio).append(" \u2191");
		} else {
			sb.append(basePrio);
		}
		if (proc.hasExplicitDeadline()) {
			sb.append("  |  Deadline: t=").append(proc.getEffectiveAbsoluteDeadline());
		}
		if (st != null && !st.getDecisionReason().isBlank()) {
			sb.append('\n').append(st.getDecisionReason());
		}
		appendStatsLines(sb, stats);
		return sb.toString();
	}

	/**
	 * Formats the process summary tooltip shown when hovering over the left process gutter.
	 *
	 * @param proc          target process
	 * @param executedTicks cumulative executed ticks across the trace
	 * @param stats         optional per-process statistics
	 * @return formatted multi-line summary tooltip
	 */
	public static String buildProcessSummaryTooltip(
			SimulatedProcess proc,
			int executedTicks,
			ProcessStatistics stats) {
		if (proc == null) {
			return "";
		}
		StringBuilder sb = new StringBuilder();
		sb.append(proc.getName()).append("  (").append(proc.getSchedulingClass().getDisplayName()).append(')');
		int total = Math.max(0, proc.getExecutionTime());
		int rem = Math.max(0, total - executedTicks);
		sb.append('\n').append(Language.getActivationTime()).append(": ").append(proc.getActivationTime())
				.append("  |  ").append(Language.getExecutionTime()).append(": ").append(executedTicks).append('/')
				.append(total).append(" (").append(rem).append(" rem)")
				.append("  |  ").append(Language.getBasePriority()).append(": ").append(proc.getInitialPriority());
		if (proc.hasExplicitDeadline()) {
			sb.append("  |  Deadline: t=").append(proc.getEffectiveAbsoluteDeadline());
		}
		appendStatsLines(sb, stats);
		return sb.toString();
	}

	private static void appendStatsLines(StringBuilder sb, ProcessStatistics ps) {
		if (ps == null) {
			return;
		}
		String resp = ps.getResponseTime() >= 0 ? ps.getResponseTime() + "t" : "--";
		String turn = ps.getTurnAround() >= 0
				? ps.getTurnAround() + "t (" + FMT.format(ps.getNormalizedTurnAround()) + "x)"
				: "--";
		sb.append("\nResp: ").append(resp)
				.append("  |  Wait: ").append(ps.getWaitingTime()).append("t (R:")
				.append(ps.getReadyWaitTime()).append(" B:").append(ps.getBlockedWaitTime()).append(')')
				.append("  |  Turn: ").append(turn);
		sb.append("\nCPU: ").append(ps.getCPUUsage()).append("t (")
				.append(FMT.format(ps.getCPUUsagePercent())).append("%)")
				.append("  |  Preemptions: ").append(ps.getPreemptions());
		if (ps.getMigrations() > 0) {
			sb.append("  |  Migrations: ").append(ps.getMigrations());
		}
		if (ps.isDeadlineConfigured()) {
			if (ps.getCompletionTick() >= 0) {
				int lat = ps.getDeadlineLateness();
				sb.append("  |  DL: ")
						.append(ps.isDeadlineMet() ? Language.getDeadlineMet() : Language.getDeadlineMissed())
						.append(" (").append(lat <= 0 ? "" : "+").append(lat).append("t)");
			} else {
				sb.append("  |  DL: t=").append(ps.getAbsoluteDeadline());
			}
		}
	}

	/**
	 * Truncates {@code s} to at most {@code max} characters with a {@code ".."} suffix.
	 *
	 * @param s   input string (may be {@code null})
	 * @param max maximum length (clamped to at least 2)
	 * @return truncated string (never {@code null})
	 */
	public static String truncate(String s, int max) {
		if (s == null) {
			return "";
		}
		int limit = Math.max(2, max);
		if (s.length() <= limit) {
			return s;
		}
		return s.substring(0, limit - 2) + "..";
	}
}
