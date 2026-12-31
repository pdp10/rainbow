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
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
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
		return buildTickProcessTooltip(proc, tick, executedTicks, stateDesc, st, stats, List.of());
	}

	/**
	 * Formats the hover tooltip for a process at a specific tick on the Gantt canvas,
	 * appending any contextual overlay descriptions (preemption triangles, lock-handoff
	 * arrows, or deadline markers) adjacent to {@code tick}.
	 *
	 * @param proc          target process
	 * @param tick          0-based simulation tick
	 * @param executedTicks cumulative executed ticks up to and including {@code tick}
	 * @param stateDesc     state description at {@code tick}
	 * @param st            optional state snapshot at {@code tick}
	 * @param stats         optional per-process statistics
	 * @param overlayNotes  optional overlay annotations for markers visible at or adjacent to {@code tick}
	 * @return formatted multi-line tooltip string
	 */
	public static String buildTickProcessTooltip(
			SimulatedProcess proc,
			int tick,
			int executedTicks,
			String stateDesc,
			State st,
			ProcessStatistics stats,
			List<String> overlayNotes) {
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
		if (overlayNotes != null) {
			for (String note : overlayNotes) {
				if (note != null && !note.isBlank()) {
					sb.append('\n').append(note);
				}
			}
		}
		appendStatsLines(sb, stats);
		return sb.toString();
	}

	/**
	 * Collects human-readable descriptions of any Gantt overlay glyphs (amber preemption
	 * triangles, curved teal lock-handoff arrows, or dashed deadline markers) attached to
	 * {@code proc} at {@code tick} or on its immediate right boundary ({@code tick + 1}).
	 *
	 * @param proc            hovered process
	 * @param row             0-based process lane index
	 * @param tick            hovered 0-based simulation tick
	 * @param configuredCores configured CPU core count
	 * @param timeline        single-core execution row array
	 * @param multiCoreRows   SMP multi-core execution row table
	 * @param stateTimeline   recorded state snapshots
	 * @param processNames    ordered process lane names
	 * @param idToRow         map from process ID to row index
	 * @param showPreemptions whether preemption markers are enabled
	 * @param showHandoffs    whether lock-handoff arrows are enabled
	 * @param showDeadlines   whether deadline markers are enabled
	 * @return ordered list of concise overlay explanation lines (possibly empty)
	 */
	public static List<String> describeOverlayEvents(
			SimulatedProcess proc,
			int row,
			int tick,
			int configuredCores,
			int[] timeline,
			List<int[]> multiCoreRows,
			List<State> stateTimeline,
			List<String> processNames,
			Map<Integer, Integer> idToRow,
			boolean showPreemptions,
			boolean showHandoffs,
			boolean showDeadlines) {
		if (proc == null || row < 0 || tick < 0 || stateTimeline == null || stateTimeline.isEmpty()) {
			return List.of();
		}
		List<String> notes = new ArrayList<>();
		Integer pid = proc.getId();

		// 1. Preemption triangle markers (amber downward arrowhead on the boundary between running and ready)
		if (showPreemptions) {
			if (tick > 0 && tick < stateTimeline.size()
					&& GanttTimelineModel.wasRowRunningAtTick(row, tick - 1, configuredCores, timeline, multiCoreRows)
					&& !GanttTimelineModel.wasRowRunningAtTick(row, tick, configuredCores, timeline, multiCoreRows)) {
				State curr = stateTimeline.get(tick);
				if (curr != null && GanttTimelineModel.collectIds(curr.getReady()).contains(pid)) {
					notes.add("\u25BC Preemption marker (amber \u25BC): involuntarily preempted at t="
							+ tick + " \u2192 Ready queue");
				}
			}
			int nextTick = tick + 1;
			if (nextTick < stateTimeline.size()
					&& GanttTimelineModel.wasRowRunningAtTick(row, tick, configuredCores, timeline, multiCoreRows)
					&& !GanttTimelineModel.wasRowRunningAtTick(row, nextTick, configuredCores, timeline, multiCoreRows)) {
				State next = stateTimeline.get(nextTick);
				if (next != null && GanttTimelineModel.collectIds(next.getReady()).contains(pid)) {
					notes.add("\u25BC Preemption marker (amber \u25BC): preempted at end of tick "
							+ tick + " (t=" + nextTick + ") \u2192 Ready queue");
				}
			}
		}

		// 2. Lock-handoff arrows (curved teal arrows connecting releasing holder -> acquiring waiter)
		if (showHandoffs) {
			Set<String> handoffLines = new LinkedHashSet<>();
			collectHandoffNotesAtBoundary(pid, tick, stateTimeline, processNames, idToRow, false, handoffLines);
			collectHandoffNotesAtBoundary(pid, tick + 1, stateTimeline, processNames, idToRow, true, handoffLines);
			notes.addAll(handoffLines);
		}

		// 3. Explicit deadline marker (dashed vertical 'D' line)
		if (showDeadlines && proc.hasExplicitDeadline()) {
			int dl = proc.getEffectiveAbsoluteDeadline();
			if (dl == tick || dl == tick + 1) {
				notes.add("| Deadline marker (dashed D): absolute deadline at t=" + dl);
			}
		}
		return notes;
	}

	private static void collectHandoffNotesAtBoundary(
			Integer pid,
			int boundaryTick,
			List<State> stateTimeline,
			List<String> processNames,
			Map<Integer, Integer> idToRow,
			boolean exitingHoveredTick,
			Set<String> out) {
		if (boundaryTick <= 0 || boundaryTick >= stateTimeline.size()) {
			return;
		}
		State prev = stateTimeline.get(boundaryTick - 1);
		State curr = stateTimeline.get(boundaryTick);
		if (prev == null || curr == null || prev == curr) {
			return;
		}
		Map<String, Set<Integer>> prevHolders = GanttTimelineModel.mapResourceProcessIds(prev.getAttributedResources());
		Map<String, Set<Integer>> currHolders = GanttTimelineModel.mapResourceProcessIds(curr.getAttributedResources());
		Map<String, Set<Integer>> prevBlocked = GanttTimelineModel.mapResourceProcessIds(prev.getBlockedQueues());

		for (Map.Entry<String, Set<Integer>> be : prevBlocked.entrySet()) {
			String resName = be.getKey();
			Set<Integer> nowHeld = currHolders.get(resName);
			Set<Integer> wasHeld = prevHolders.get(resName);
			if (nowHeld == null || wasHeld == null) {
				continue;
			}
			for (Integer waiterId : be.getValue()) {
				if (!nowHeld.contains(waiterId)) {
					continue;
				}
				for (Integer oldHolderId : wasHeld) {
					if (oldHolderId.equals(waiterId) || nowHeld.contains(oldHolderId)) {
						continue;
					}
					if (pid.equals(waiterId)) {
						String fromName = resolveProcessName(oldHolderId, processNames, idToRow);
						String verb = exitingHoveredTick ? "acquires" : "acquired";
						out.add("\u21B3 Lock handoff (teal arrow): " + verb + " " + resName
								+ " from " + fromName + " at t=" + boundaryTick);
					} else if (pid.equals(oldHolderId)) {
						String toName = resolveProcessName(waiterId, processNames, idToRow);
						String verb = exitingHoveredTick ? "releases" : "released";
						out.add("\u21B3 Lock handoff (teal arrow): " + verb + " " + resName
								+ " \u2192 " + toName + " at t=" + boundaryTick);
					}
				}
			}
		}
	}

	private static String resolveProcessName(
			Integer pid, List<String> processNames, Map<Integer, Integer> idToRow) {
		if (pid != null && idToRow != null && processNames != null) {
			Integer idx = idToRow.get(pid);
			if (idx != null && idx.intValue() >= 0 && idx.intValue() < processNames.size()) {
				return processNames.get(idx.intValue());
			}
		}
		return "P#" + pid;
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
