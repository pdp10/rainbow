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
package org.rainbow.io;

import java.io.File;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Locale;
import org.rainbow.data.ResourceAttribution;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.SimulationTrace;
import org.rainbow.data.State;
import org.rainbow.simulation.ProcessStatistics;
import org.rainbow.simulation.Statistics;

/**
 * Exports immutable {@link SimulationTrace} timelines and per-process KPI metrics as
 * RFC-4180 CSV tables ready for direct ingestion by {@code pandas}, R, Julia, or spreadsheet tools.
 * <p>
 * Timeline rows are emitted at run-length interval granularity ({@code start_tick},
 * {@code end_tick}, {@code duration}) so even 1,000,000-tick traces remain compact and fast to export.
 */
public final class SimulationCsvExporter {

	private static final String TIMELINE_HEADER =
			"start_tick,end_tick,duration,core,process,ready_count,blocked_count,terminated_count,"
					+ "priority_boosted,icpp_violation,deadline_missed,deadlock,decision_reason\n";

	private static final String PROCESS_METRICS_HEADER =
			"process,activation_time,execution_time,base_priority,scheduling_class,"
					+ "cpu_usage_ticks,cpu_usage_percent,waiting_time,ready_wait_time,blocked_wait_time,"
					+ "response_time,turnaround_time,normalized_turnaround,preemptions,migrations,"
					+ "deadline_configured,absolute_deadline,completion_tick,deadline_met,deadline_lateness\n";

	private SimulationCsvExporter() {
	}

	/**
	 * Writes the run-length-compressed execution timeline of {@code trace} as UTF-8 CSV to {@code destination}.
	 *
	 * @param trace       immutable simulation trace to export
	 * @param destination target CSV file
	 * @throws IOException              if writing fails
	 * @throws IllegalArgumentException if {@code trace} or {@code destination} is {@code null}
	 */
	public static void exportTimelineCsv(SimulationTrace trace, File destination) throws IOException {
		if (trace == null || destination == null) {
			throw new IllegalArgumentException("trace and destination must not be null");
		}
		String csv = toTimelineCsv(trace);
		try (Writer writer = Files.newBufferedWriter(destination.toPath(), StandardCharsets.UTF_8)) {
			writer.write(csv);
		}
	}

	/**
	 * Serializes the run-length-compressed execution timeline of {@code trace} into RFC-4180 CSV text.
	 * Multi-core SMP states emit one row per CPU core for each interval; single-core states emit one row
	 * with {@code core=0}.
	 *
	 * @param trace immutable simulation trace
	 * @return CSV document with header row
	 * @throws IllegalArgumentException if {@code trace} is {@code null}
	 */
	public static String toTimelineCsv(SimulationTrace trace) {
		if (trace == null) {
			throw new IllegalArgumentException("trace must not be null");
		}
		StringBuilder sb = new StringBuilder(Math.max(256, trace.getIntervalCount() * 96));
		sb.append(TIMELINE_HEADER);
		int intervalCount = trace.getIntervalCount();
		for (int i = 0; i < intervalCount; i++) {
			State st = trace.getInterval(i);
			int startTick = trace.getIntervalStartTick(i);
			int endTick = trace.getIntervalEndTick(i);
			int duration = st.getDuration();
			int readyCount = countRealReady(st.getReady());
			int blockedCount = countBlocked(st.getBlockedQueues());
			int terminatedCount = st.getTerminated().size();
			String reason = csvEscape(st.getDecisionReason());

			List<SimulatedProcess> cores = st.getRunningProcesses();
			if (cores.size() > 1) {
				for (int c = 0; c < cores.size(); c++) {
					SimulatedProcess proc = cores.get(c);
					appendTimelineRow(sb, startTick, endTick, duration, c,
							proc != null ? proc.getName() : "",
							readyCount, blockedCount, terminatedCount, st, reason);
				}
			} else {
				SimulatedProcess proc = st.getRunning();
				appendTimelineRow(sb, startTick, endTick, duration, 0,
						proc != null ? proc.getName() : "",
						readyCount, blockedCount, terminatedCount, st, reason);
			}
		}
		return sb.toString();
	}

	/**
	 * Writes per-process KPI metrics computed from {@code trace} as UTF-8 CSV to {@code destination}.
	 *
	 * @param trace       immutable simulation trace to export
	 * @param destination target CSV file
	 * @throws IOException              if writing fails
	 * @throws IllegalArgumentException if {@code trace} or {@code destination} is {@code null}
	 */
	public static void exportProcessMetricsCsv(SimulationTrace trace, File destination) throws IOException {
		if (trace == null || destination == null) {
			throw new IllegalArgumentException("trace and destination must not be null");
		}
		String csv = toProcessMetricsCsv(trace);
		try (Writer writer = Files.newBufferedWriter(destination.toPath(), StandardCharsets.UTF_8)) {
			writer.write(csv);
		}
	}

	/**
	 * Serializes per-process KPI metrics from {@code trace} into RFC-4180 CSV text.
	 *
	 * @param trace immutable simulation trace
	 * @return CSV document with header row
	 * @throws IllegalArgumentException if {@code trace} is {@code null}
	 */
	public static String toProcessMetricsCsv(SimulationTrace trace) {
		if (trace == null) {
			throw new IllegalArgumentException("trace must not be null");
		}
		Statistics stats = Statistics.fromTrace(trace);
		List<ProcessStatistics> rows = stats.getProcessesStatistics();
		StringBuilder sb = new StringBuilder(Math.max(256, rows.size() * 128));
		sb.append(PROCESS_METRICS_HEADER);
		for (ProcessStatistics ps : rows) {
			SimulatedProcess p = ps.getProcess();
			sb.append(csvEscape(p.getName())).append(',')
					.append(p.getActivationTime()).append(',')
					.append(p.getExecutionTime()).append(',')
					.append(p.getInitialPriority()).append(',')
					.append(csvEscape(p.getSchedulingClass().name())).append(',')
					.append(ps.getCPUUsage()).append(',')
					.append(String.format(Locale.ROOT, "%.4f", ps.getCPUUsagePercent())).append(',')
					.append(ps.getWaitingTime()).append(',')
					.append(ps.getReadyWaitTime()).append(',')
					.append(ps.getBlockedWaitTime()).append(',')
					.append(ps.getResponseTime()).append(',')
					.append(ps.getTurnAround()).append(',')
					.append(String.format(Locale.ROOT, "%.4f", ps.getNormalizedTurnAround())).append(',')
					.append(ps.getPreemptions()).append(',')
					.append(ps.getMigrations()).append(',')
					.append(ps.isDeadlineConfigured()).append(',')
					.append(ps.isDeadlineConfigured() ? ps.getAbsoluteDeadline() : "").append(',')
					.append(ps.getCompletionTick()).append(',')
					.append(ps.isDeadlineConfigured() ? ps.isDeadlineMet() : "").append(',')
					.append(ps.isDeadlineConfigured() ? ps.getDeadlineLateness() : "")
					.append('\n');
		}
		return sb.toString();
	}

	private static void appendTimelineRow(
			StringBuilder sb,
			int startTick,
			int endTick,
			int duration,
			int core,
			String processName,
			int readyCount,
			int blockedCount,
			int terminatedCount,
			State st,
			String escapedReason) {
		sb.append(startTick).append(',')
				.append(endTick).append(',')
				.append(duration).append(',')
				.append(core).append(',')
				.append(csvEscape(processName)).append(',')
				.append(readyCount).append(',')
				.append(blockedCount).append(',')
				.append(terminatedCount).append(',')
				.append(st.isPriorityInversion()).append(',')
				.append(st.isCeilingPriorityViolation()).append(',')
				.append(st.isDeadlineMissed()).append(',')
				.append(st.isDeadlock()).append(',')
				.append(escapedReason)
				.append('\n');
	}

	private static int countRealReady(List<SimulatedProcess> ready) {
		int count = 0;
		for (SimulatedProcess p : ready) {
			if (p != null && p.getActivationTime() != -1) {
				count++;
			}
		}
		return count;
	}

	private static int countBlocked(List<ResourceAttribution> blockedQueues) {
		int count = 0;
		for (ResourceAttribution ra : blockedQueues) {
			if (ra != null && ra.getProcessList() != null) {
				count += ra.getProcessList().size();
			}
		}
		return count;
	}

	private static String csvEscape(String value) {
		if (value == null || value.isEmpty()) {
			return "";
		}
		if (value.indexOf(',') < 0 && value.indexOf('"') < 0
				&& value.indexOf('\n') < 0 && value.indexOf('\r') < 0) {
			return value;
		}
		return '"' + value.replace("\"", "\"\"") + '"';
	}
}
