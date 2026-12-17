/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006. E-mail: piero.dallepezze@gmail.com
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
 *
 * You should have received a copy of the GNU General Public License along
 * with this program; if not, write to the Free Software Foundation, Inc.,
 * 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301 USA.
 */
package org.rainbow.simulation;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.rainbow.data.*;

/**
 * Computes aggregate simulation statistics and per-process metrics.
 *
 * @author Stefano Bertolin
 * @author Piero Dalle Pezze
 */
public class Statistics {

	private double throughput = 0;
	private double averageTurnAround = 0;
	private double averageWaitingTime = 0;
	private double averageResponseTime = 0;
	private final ArrayList<ProcessStatistics> processStatistics;

	/**
	 * Computes aggregate and per-process metrics from the given state and execution timeline.
	 *
	 * @param currentState current simulation state snapshot, or {@code null}
	 * @param executed     tick-by-tick list of processes scheduled on the CPU
	 */
	public Statistics(State currentState, List<SimulatedProcess> executed) {
		processStatistics = new ArrayList<ProcessStatistics>();
		List<SimulatedProcess> timeline = (executed != null)
				? executed
				: Collections.emptyList();
		for (SimulatedProcess proc : collectActiveAndCompletedProcesses(currentState)) {
			processStatistics.add(new ProcessStatistics(proc, timeline));
		}
		computeAggregates(timeline.size());
	}

	private Statistics(State currentState, List<List<SimulatedProcess>> perTickRunning, boolean smp) {
		processStatistics = new ArrayList<ProcessStatistics>();
		List<List<SimulatedProcess>> timeline = (perTickRunning != null)
				? perTickRunning
				: Collections.emptyList();
		for (SimulatedProcess proc : collectActiveAndCompletedProcesses(currentState)) {
			processStatistics.add(new ProcessStatistics(proc, timeline, true));
		}
		computeAggregates(timeline.size());
	}

	/**
	 * Computes aggregate and per-process statistics from a multi-core SMP timeline.
	 *
	 * @param currentState   current simulation state snapshot, or {@code null}
	 * @param perTickRunning tick-by-tick list of per-core running processes
	 * @return computed {@link Statistics}
	 */
	public static Statistics fromMultiCoreTimeline(State currentState,
			List<List<SimulatedProcess>> perTickRunning) {
		return new Statistics(currentState, perTickRunning, true);
	}

	private static List<SimulatedProcess> collectActiveAndCompletedProcesses(State currentState) {
		if (currentState == null) {
			return Collections.emptyList();
		}
		List<SimulatedProcess> ordered = new ArrayList<SimulatedProcess>();
		Set<Integer> seenIds = new HashSet<Integer>();
		for (SimulatedProcess running : currentState.getRunningProcesses()) {
			if (running != null && seenIds.add(running.getId())) {
				ordered.add(running);
			}
		}
		ArrayList<SimulatedProcess> ready = currentState.getReady();
		if (ready != null) {
			for (SimulatedProcess process : ready) {
				if (process.getActivationTime() != -1 && seenIds.add(process.getId())) {
					ordered.add(process);
				}
			}
		}
		ArrayList<ResourceAttribution> blocked = currentState.getBlockedQueues();
		if (blocked != null) {
			for (ResourceAttribution ra : blocked) {
				ArrayList<SimulatedProcess> blockedQueue = ra.getProcessList();
				if (blockedQueue != null) {
					for (SimulatedProcess process : blockedQueue) {
						if (seenIds.add(process.getId())) {
							ordered.add(process);
						}
					}
				}
			}
		}
		ArrayList<SimulatedProcess> terminated = currentState.getTerminated();
		if (terminated != null) {
			for (SimulatedProcess process : terminated) {
				if (seenIds.add(process.getId())) {
					ordered.add(process);
				}
			}
		}
		return ordered;
	}

	private void computeAggregates(int totalTicks) {
		int completed = 0;
		int started = 0;
		int totalWaiting = 0;
		int totalResponse = 0;
		int totalTurnAround = 0;
		for (ProcessStatistics stat : processStatistics) {
			totalWaiting += stat.getWaitingTime();
			if (stat.getResponseTime() != -1) {
				totalResponse += stat.getResponseTime();
				started++;
			}
			if (stat.getTurnAround() != -1) {
				totalTurnAround += stat.getTurnAround();
				completed++;
			}
		}
		if (!processStatistics.isEmpty()) {
			averageWaitingTime = (double) totalWaiting / processStatistics.size();
		}
		if (completed != 0) {
			averageTurnAround = (double) totalTurnAround / completed;
		}
		if (started != 0) {
			averageResponseTime = (double) totalResponse / started;
		}
		throughput = totalTicks == 0
				? 0.0
				: (double) 100 * completed / totalTicks;
	}

	/**
	 * Returns the mean waiting time across all active/completed processes.
	 *
	 * @return average waiting time in ticks
	 */
	public double getAverageWaitingTime() {
		return averageWaitingTime;
	}

	/**
	 * Returns the mean response time across processes that have begun execution.
	 *
	 * @return average response time in ticks
	 */
	public double getAverageResponseTime() {
		return averageResponseTime;
	}

	/**
	 * Returns the mean turnaround time across completed processes.
	 *
	 * @return average turnaround time in ticks
	 */
	public double getAverageTurnAround() {
		return averageTurnAround;
	}

	/**
	 * Returns system throughput as completed processes per 100 CPU ticks.
	 *
	 * @return throughput percentage
	 */
	public double getThroughput() {
		return throughput;
	}

	/**
	 * Returns individual statistics records for every process in the state.
	 *
	 * @return list of {@link ProcessStatistics} entries
	 */
	public ArrayList<ProcessStatistics> getProcessesStatistics() {
		return processStatistics;
	}

	/**
	 * Formats per-process and aggregate metrics as RFC 4180 CSV text.
	 *
	 * @return formatted CSV report
	 */
	public String toCsv() {
		StringBuilder sb = new StringBuilder();
		sb.append("Process,ResponseTime,WaitingTime,TurnAround,CpuTicks,CpuPercent,DeadlineMet,AbsoluteDeadline,CompletionTick\n");
		for (ProcessStatistics ps : processStatistics) {
			String name = ps.getProcess().getName().replace("\"", "\"\"");
			String dlMet = ps.isDeadlineConfigured() ? String.valueOf(ps.isDeadlineMet()) : "N/A";
			String absDl = ps.isDeadlineConfigured() ? String.valueOf(ps.getAbsoluteDeadline()) : "";
			String comp = ps.getCompletionTick() >= 0 ? String.valueOf(ps.getCompletionTick()) : "";
			sb.append('"').append(name).append('"').append(',')
					.append(ps.getResponseTime()).append(',')
					.append(ps.getWaitingTime()).append(',')
					.append(ps.getTurnAround()).append(',')
					.append(ps.getCPUUsage()).append(',')
					.append(String.format(Locale.ROOT, "%.2f", ps.getCPUUsagePercent())).append(',')
					.append(dlMet).append(',')
					.append(absDl).append(',')
					.append(comp).append('\n');
		}
		sb.append(String.format(Locale.ROOT,
				"%nMetric,Value%nThroughputPercent,%.2f%nAvgWaitingTime,%.2f%nAvgResponseTime,%.2f%nAvgTurnAround,%.2f%n",
				throughput, averageWaitingTime, averageResponseTime, averageTurnAround));
		return sb.toString();
	}

	/**
	 * Writes per-process and aggregate simulation statistics to a UTF-8 CSV file.
	 *
	 * @param file destination {@code .csv} file
	 * @throws IOException              if writing fails
	 * @throws IllegalArgumentException if {@code file} is {@code null}
	 */
	public void exportCsv(File file) throws IOException {
		if (file == null) {
			throw new IllegalArgumentException("file must not be null");
		}
		try (Writer out = new BufferedWriter(new OutputStreamWriter(
				new FileOutputStream(file), StandardCharsets.UTF_8))) {
			out.write(toCsv());
		}
	}
}
