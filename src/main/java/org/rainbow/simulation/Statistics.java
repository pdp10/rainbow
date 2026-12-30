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

import java.io.File;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import org.rainbow.data.*;

/**
 * Computes aggregate simulation statistics (efficiency, fairness, tail latency, contention,
 * SMP balance, and real-time compliance) and per-process metrics.
 *
 * @author Stefano Bertolin
 * @author Piero Dalle Pezze
 */
public class Statistics {

	private double throughput = 0;
	private double cpuUtilizationPercent = 0;
	private double cpuIdlePercent = 0;
	private double coreLoadBalancePercent = 100.0;
	private double averageTurnAround = 0;
	private int p95TurnAround = -1;
	private double averageWaitingTime = 0;
	private int p95WaitingTime = 0;
	private double averageResponseTime = 0;
	private int p95ResponseTime = -1;
	private int maxWaitingTime = 0;
	private int maxResponseTime = -1;
	private double averageSlowdown = 0;
	private double maxSlowdown = 0;
	private double jainsFairnessIndex = 1.0;
	private int contextSwitches = 0;
	private int totalPreemptions = 0;
	private int totalMigrations = 0;
	private int totalReadyWaitTime = 0;
	private int totalBlockedWaitTime = 0;
	private double blockedWaitRatioPercent = 0;
	private int completedProcesses = 0;
	private int totalSimulatedTicks = 0;
	private int deadlinesMet = 0;
	private int deadlinesTotal = 0;
	private double deadlineHitRatePercent = 0;
	private int maxDeadlineTardiness = 0;
	private int priorityBoostTicks = 0;
	private final List<Double> perCoreUtilizationPercent = new ArrayList<Double>();
	private final ArrayList<ProcessStatistics> processStatistics;

	/**
	 * Computes aggregate and per-process metrics from a single-core execution timeline.
	 *
	 * @param currentState current simulation state snapshot, or {@code null}
	 * @param executed     tick-by-tick list of processes scheduled on the CPU
	 */
	public Statistics(State currentState, List<SimulatedProcess> executed) {
		this(currentState, executed, null);
	}

	/**
	 * Computes full single-core statistics including ready/blocked wait split, preemptions,
	 * context switches, fairness, slowdown, and real-time tardiness.
	 *
	 * @param currentState  current simulation state snapshot, or {@code null}
	 * @param executed      tick-by-tick list of processes scheduled on the CPU
	 * @param stateTimeline optional per-tick state snapshots aligned with {@code executed}
	 */
	public Statistics(State currentState, List<SimulatedProcess> executed, List<State> stateTimeline) {
		processStatistics = new ArrayList<ProcessStatistics>();
		List<SimulatedProcess> timeline = (executed != null)
				? executed
				: Collections.emptyList();
		for (SimulatedProcess proc : collectActiveAndCompletedProcesses(currentState)) {
			processStatistics.add(new ProcessStatistics(proc, timeline, stateTimeline));
		}
		int busy = 0;
		SimulatedProcess lastOwner = null;
		for (SimulatedProcess p : timeline) {
			if (p != null) {
				busy++;
				if (lastOwner != null && !lastOwner.equals(p)) {
					contextSwitches++;
				}
				lastOwner = p;
			}
		}
		double coreUtil = timeline.isEmpty() ? 0.0 : (100.0 * busy / timeline.size());
		perCoreUtilizationPercent.add(coreUtil);
		cpuUtilizationPercent = coreUtil;
		computeAggregates(timeline.size(), stateTimeline);
	}

	private Statistics(State currentState, List<List<SimulatedProcess>> perTickRunning,
			List<State> stateTimeline, boolean smp) {
		processStatistics = new ArrayList<ProcessStatistics>();
		List<List<SimulatedProcess>> timeline = (perTickRunning != null)
				? perTickRunning
				: Collections.emptyList();
		for (SimulatedProcess proc : collectActiveAndCompletedProcesses(currentState)) {
			processStatistics.add(new ProcessStatistics(proc, timeline, stateTimeline, true));
		}
		int coreCount = 1;
		for (List<SimulatedProcess> tickCores : timeline) {
			if (tickCores != null && tickCores.size() > coreCount) {
				coreCount = tickCores.size();
			}
		}
		int[] busyPerCore = new int[coreCount];
		SimulatedProcess[] lastOwners = new SimulatedProcess[coreCount];
		int totalBusy = 0;
		for (List<SimulatedProcess> tickCores : timeline) {
			if (tickCores == null) {
				continue;
			}
			for (int c = 0; c < Math.min(coreCount, tickCores.size()); c++) {
				SimulatedProcess p = tickCores.get(c);
				if (p != null) {
					busyPerCore[c]++;
					totalBusy++;
					if (lastOwners[c] != null && !lastOwners[c].equals(p)) {
						contextSwitches++;
					}
					lastOwners[c] = p;
				}
			}
		}
		int totalTicks = timeline.size();
		for (int c = 0; c < coreCount; c++) {
			perCoreUtilizationPercent.add(totalTicks == 0 ? 0.0 : (100.0 * busyPerCore[c] / totalTicks));
		}
		cpuUtilizationPercent = (totalTicks == 0) ? 0.0 : (100.0 * totalBusy) / (totalTicks * coreCount);
		computeAggregates(totalTicks, stateTimeline);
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
		return new Statistics(currentState, perTickRunning, null, true);
	}

	/**
	 * Computes full SMP statistics including per-core utilization, migrations, context switches,
	 * ready/blocked wait attribution, fairness, and real-time compliance.
	 *
	 * @param currentState   current simulation state snapshot, or {@code null}
	 * @param perTickRunning tick-by-tick list of per-core running processes
	 * @param stateTimeline  optional per-tick state snapshots aligned with {@code perTickRunning}
	 * @return computed {@link Statistics}
	 */
	public static Statistics fromMultiCoreTimeline(State currentState,
			List<List<SimulatedProcess>> perTickRunning, List<State> stateTimeline) {
		return new Statistics(currentState, perTickRunning, stateTimeline, true);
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

	private void computeAggregates(int totalTicks, List<State> stateTimeline) {
		this.totalSimulatedTicks = totalTicks;
		this.cpuIdlePercent = (totalTicks == 0) ? 0.0 : Math.max(0.0, 100.0 - cpuUtilizationPercent);
		if (perCoreUtilizationPercent.size() > 1) {
			double coreSum = 0.0;
			double coreSum2 = 0.0;
			for (double u : perCoreUtilizationPercent) {
				coreSum += u;
				coreSum2 += u * u;
			}
			coreLoadBalancePercent = (coreSum2 > 0.0)
					? Math.max(0.0, Math.min(100.0, 100.0 * (coreSum * coreSum) / (perCoreUtilizationPercent.size() * coreSum2)))
					: 100.0;
		} else {
			coreLoadBalancePercent = 100.0;
		}

		int completed = 0;
		int started = 0;
		int totalWaiting = 0;
		int totalResponse = 0;
		int totalTurnAround = 0;
		double totalSlowdown = 0.0;
		double sumX = 0.0;
		double sumX2 = 0.0;
		int fairnessN = 0;
		List<Integer> waitSamples = new ArrayList<Integer>(processStatistics.size());
		List<Integer> respSamples = new ArrayList<Integer>(processStatistics.size());
		List<Integer> turnSamples = new ArrayList<Integer>(processStatistics.size());

		for (ProcessStatistics stat : processStatistics) {
			totalWaiting += stat.getWaitingTime();
			maxWaitingTime = Math.max(maxWaitingTime, stat.getWaitingTime());
			waitSamples.add(stat.getWaitingTime());
			totalReadyWaitTime += stat.getReadyWaitTime();
			totalBlockedWaitTime += stat.getBlockedWaitTime();
			totalPreemptions += stat.getPreemptions();
			totalMigrations += stat.getMigrations();

			if (stat.getResponseTime() != -1) {
				totalResponse += stat.getResponseTime();
				maxResponseTime = Math.max(maxResponseTime, stat.getResponseTime());
				respSamples.add(stat.getResponseTime());
				started++;
			}
			if (stat.getTurnAround() != -1) {
				totalTurnAround += stat.getTurnAround();
				turnSamples.add(stat.getTurnAround());
				double sd = stat.getNormalizedTurnAround();
				if (sd > 0) {
					totalSlowdown += sd;
					maxSlowdown = Math.max(maxSlowdown, sd);
				}
				completed++;
			}
			if (stat.isDeadlineConfigured()) {
				deadlinesTotal++;
				if (stat.isDeadlineMet()) {
					deadlinesMet++;
				}
				maxDeadlineTardiness = Math.max(maxDeadlineTardiness, stat.getDeadlineTardiness());
			}

			// Jain's Fairness Index over effective CPU progress rate (1 / slowdown for completed jobs,
			// or cpuUsage / residency for in-flight jobs) in [0, 1].
			int residency = (stat.getTurnAround() > 0)
					? stat.getTurnAround()
					: Math.max(0, totalTicks - stat.getProcess().getActivationTime());
			if (residency > 0) {
				double x = (double) stat.getCPUUsage() / residency;
				sumX += x;
				sumX2 += x * x;
				fairnessN++;
			}
		}

		this.completedProcesses = completed;
		if (!waitSamples.isEmpty()) {
			p95WaitingTime = percentile95(waitSamples);
		}
		if (!respSamples.isEmpty()) {
			p95ResponseTime = percentile95(respSamples);
		}
		if (!turnSamples.isEmpty()) {
			p95TurnAround = percentile95(turnSamples);
		}
		int totalSplitWait = totalReadyWaitTime + totalBlockedWaitTime;
		blockedWaitRatioPercent = (totalSplitWait > 0) ? (100.0 * totalBlockedWaitTime / totalSplitWait) : 0.0;

		if (!processStatistics.isEmpty()) {
			averageWaitingTime = (double) totalWaiting / processStatistics.size();
		}
		if (completed != 0) {
			averageTurnAround = (double) totalTurnAround / completed;
			averageSlowdown = totalSlowdown / completed;
		}
		if (started != 0) {
			averageResponseTime = (double) totalResponse / started;
		}
		throughput = totalTicks == 0
				? 0.0
				: (double) 100 * completed / totalTicks;
		if (deadlinesTotal > 0) {
			deadlineHitRatePercent = (100.0 * deadlinesMet) / deadlinesTotal;
		}
		if (fairnessN > 0 && sumX2 > 0.0) {
			jainsFairnessIndex = Math.max(0.0, Math.min(1.0, (sumX * sumX) / (fairnessN * sumX2)));
		} else {
			jainsFairnessIndex = (fairnessN == 0) ? 1.0 : 0.0;
		}

		if (stateTimeline != null) {
			for (State st : stateTimeline) {
				if (st != null && st.isPriorityInversion()) {
					priorityBoostTicks++;
				}
			}
		}
	}

	private static int percentile95(List<Integer> values) {
		Collections.sort(values);
		int idx = (int) Math.ceil(0.95 * values.size()) - 1;
		return values.get(Math.max(0, Math.min(values.size() - 1, idx)));
	}

	/**
	 * Returns aggregate CPU idle percentage ({@code 100 - cpuUtilizationPercent}) across active ticks.
	 *
	 * @return CPU idle percentage ({@code 0..100})
	 */
	public double getCpuIdlePercent() {
		return cpuIdlePercent;
	}

	/**
	 * Returns SMP core load balance percentage ({@code 0..100}, Jain's fairness over per-core utilization;
	 * always {@code 100.0} on single-core runs).
	 *
	 * @return core load balance percentage
	 */
	public double getCoreLoadBalancePercent() {
		return coreLoadBalancePercent;
	}

	/**
	 * Returns 95th-percentile waiting time across active/completed processes.
	 *
	 * @return P95 waiting time in ticks
	 */
	public int getP95WaitingTime() {
		return p95WaitingTime;
	}

	/**
	 * Returns 95th-percentile response time across started processes, or {@code -1} if none started.
	 *
	 * @return P95 response time in ticks, or {@code -1}
	 */
	public int getP95ResponseTime() {
		return p95ResponseTime;
	}

	/**
	 * Returns 95th-percentile turnaround time across completed processes, or {@code -1} if none completed.
	 *
	 * @return P95 turnaround time in ticks, or {@code -1}
	 */
	public int getP95TurnAround() {
		return p95TurnAround;
	}

	/**
	 * Returns the percentage of total waiting time caused by shared-resource lock blocking ({@code 0..100}).
	 *
	 * @return blocked wait share percentage
	 */
	public double getBlockedWaitRatioPercent() {
		return blockedWaitRatioPercent;
	}

	/**
	 * Returns the count of processes that reached completion.
	 *
	 * @return completed process count
	 */
	public int getCompletedProcesses() {
		return completedProcesses;
	}

	/**
	 * Returns the total number of simulated ticks covered by this statistics snapshot.
	 *
	 * @return simulated tick count
	 */
	public int getTotalSimulatedTicks() {
		return totalSimulatedTicks;
	}

	/** Returns mean waiting time across active/completed processes.
	 * @return average waiting time in ticks */
	public double getAverageWaitingTime() {
		return averageWaitingTime;
	}

	/** Returns worst-case (maximum) waiting time across all processes.
	 * @return maximum waiting time in ticks */
	public int getMaxWaitingTime() {
		return maxWaitingTime;
	}

	/** Returns mean response time across started processes.
	 * @return average response time in ticks */
	public double getAverageResponseTime() {
		return averageResponseTime;
	}

	/** Returns worst-case (maximum) response time across started processes, or {@code -1} if none started.
	 * @return maximum response time in ticks, or {@code -1} */
	public int getMaxResponseTime() {
		return maxResponseTime;
	}

	/** Returns mean turnaround time across completed processes.
	 * @return average turnaround time in ticks */
	public double getAverageTurnAround() {
		return averageTurnAround;
	}

	/** Returns mean normalized turnaround (slowdown = {@code turnAround / executionTime}) across completed processes.
	 * @return average slowdown ratio ({@code 0.0} when none completed) */
	public double getAverageSlowdown() {
		return averageSlowdown;
	}

	/** Returns worst-case normalized turnaround (maximum slowdown) across completed processes.
	 * @return maximum slowdown ratio ({@code 0.0} when none completed) */
	public double getMaxSlowdown() {
		return maxSlowdown;
	}

	/** Returns system throughput as completed processes per 100 ticks.
	 * @return throughput percentage */
	public double getThroughput() {
		return throughput;
	}

	/** Returns aggregate CPU utilization percentage across all configured cores.
	 * @return CPU utilization percentage ({@code 0..100}) */
	public double getCpuUtilizationPercent() {
		return cpuUtilizationPercent;
	}

	/** Returns per-core CPU utilization percentages ({@code 0..100}).
	 * @return unmodifiable list of per-core utilizations */
	public List<Double> getPerCoreUtilizationPercent() {
		return Collections.unmodifiableList(perCoreUtilizationPercent);
	}

	/** Returns Jain's Fairness Index ({@code 0.0..1.0}, where {@code 1.0} indicates perfectly fair CPU share).
	 * @return Jain's Fairness Index */
	public double getJainsFairnessIndex() {
		return jainsFairnessIndex;
	}

	/** Returns total CPU context switches observed across all cores.
	 * @return context switch count */
	public int getContextSwitches() {
		return contextSwitches;
	}

	/** Returns total involuntary CPU preemptions across all processes.
	 * @return total preemption count */
	public int getTotalPreemptions() {
		return totalPreemptions;
	}

	/** Returns total cross-core process migrations across SMP runs.
	 * @return total migration count */
	public int getTotalMigrations() {
		return totalMigrations;
	}

	/** Returns aggregate ticks spent waiting in the CPU ready queue across all processes.
	 * @return total ready-queue wait ticks */
	public int getTotalReadyWaitTime() {
		return totalReadyWaitTime;
	}

	/** Returns aggregate ticks spent blocked on shared resource locks across all processes.
	 * @return total blocked wait ticks */
	public int getTotalBlockedWaitTime() {
		return totalBlockedWaitTime;
	}

	/** Returns count of deadline-constrained processes that met their deadlines.
	 * @return deadlines met count */
	public int getDeadlinesMet() {
		return deadlinesMet;
	}

	/** Returns total count of deadline-constrained processes.
	 * @return deadlines configured count */
	public int getDeadlinesTotal() {
		return deadlinesTotal;
	}

	/** Returns percentage of deadline-constrained processes meeting their deadlines ({@code 0..100}).
	 * @return deadline hit rate percentage */
	public double getDeadlineHitRatePercent() {
		return deadlineHitRatePercent;
	}

	/** Returns worst-case deadline tardiness (overrun beyond deadline) in ticks ({@code 0} when all met).
	 * @return maximum deadline tardiness in ticks */
	public int getMaxDeadlineTardiness() {
		return maxDeadlineTardiness;
	}

	/** Returns total ticks during which priority boost / inversion mitigation was active.
	 * @return priority boost tick count */
	public int getPriorityBoostTicks() {
		return priorityBoostTicks;
	}

	/** Returns individual statistics records for every process in the state.
	 * @return list of {@link ProcessStatistics} entries */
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
		sb.append("Process,ResponseTime,WaitingTime,ReadyWait,BlockedWait,TurnAround,Slowdown,CpuTicks,CpuPercent,Preemptions,Migrations,DeadlineMet,AbsoluteDeadline,CompletionTick,DeadlineLateness\n");
		for (ProcessStatistics ps : processStatistics) {
			String name = ps.getProcess().getName().replace("\"", "\"\"");
			String dlMet = ps.isDeadlineConfigured() ? String.valueOf(ps.isDeadlineMet()) : "N/A";
			String absDl = ps.isDeadlineConfigured() ? String.valueOf(ps.getAbsoluteDeadline()) : "";
			String comp = ps.getCompletionTick() >= 0 ? String.valueOf(ps.getCompletionTick()) : "";
			String late = (ps.isDeadlineConfigured() && ps.getCompletionTick() >= 0)
					? String.valueOf(ps.getDeadlineLateness()) : "";
			String sd = ps.getNormalizedTurnAround() >= 0
					? String.format(Locale.ROOT, "%.2f", ps.getNormalizedTurnAround()) : "";
			sb.append('"').append(name).append('"').append(',')
					.append(ps.getResponseTime()).append(',')
					.append(ps.getWaitingTime()).append(',')
					.append(ps.getReadyWaitTime()).append(',')
					.append(ps.getBlockedWaitTime()).append(',')
					.append(ps.getTurnAround()).append(',')
					.append(sd).append(',')
					.append(ps.getCPUUsage()).append(',')
					.append(String.format(Locale.ROOT, "%.2f", ps.getCPUUsagePercent())).append(',')
					.append(ps.getPreemptions()).append(',')
					.append(ps.getMigrations()).append(',')
					.append(dlMet).append(',')
					.append(absDl).append(',')
					.append(comp).append(',')
					.append(late).append('\n');
		}
		sb.append(String.format(Locale.ROOT,
				"%nMetric,Value%n"
						+ "CpuUtilizationPercent,%.2f%n"
						+ "ThroughputPercent,%.2f%n"
						+ "JainsFairnessIndex,%.4f%n"
						+ "ContextSwitches,%d%n"
						+ "TotalPreemptions,%d%n"
						+ "TotalMigrations,%d%n"
						+ "AvgWaitingTime,%.2f%n"
						+ "MaxWaitingTime,%d%n"
						+ "TotalReadyWaitTime,%d%n"
						+ "TotalBlockedWaitTime,%d%n"
						+ "AvgResponseTime,%.2f%n"
						+ "MaxResponseTime,%d%n"
						+ "AvgTurnAround,%.2f%n"
						+ "AvgSlowdown,%.2f%n"
						+ "MaxSlowdown,%.2f%n"
						+ "DeadlinesMet,%d%n"
						+ "DeadlinesTotal,%d%n"
						+ "DeadlineHitRatePercent,%.2f%n"
						+ "MaxDeadlineTardiness,%d%n",
				cpuUtilizationPercent, throughput, jainsFairnessIndex,
				contextSwitches, totalPreemptions, totalMigrations,
				averageWaitingTime, maxWaitingTime, totalReadyWaitTime, totalBlockedWaitTime,
				averageResponseTime, maxResponseTime,
				averageTurnAround, averageSlowdown, maxSlowdown,
				deadlinesMet, deadlinesTotal, deadlineHitRatePercent, maxDeadlineTardiness));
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
		try (Writer out = Files.newBufferedWriter(file.toPath(), StandardCharsets.UTF_8)) {
			out.write(toCsv());
		}
	}
}
