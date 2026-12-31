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
	private final List<Double> perCoreUtilizationPercent = new ArrayList<>();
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
		processStatistics = new ArrayList<>();
		List<SimulatedProcess> timeline = (executed != null)
				? executed
				: Collections.emptyList();
		List<SimulatedProcess> tracked = collectActiveAndCompletedProcesses(currentState);
		Map<Integer, ProcessStatsAccumulator> byId = new HashMap<>(tracked.size());
		List<ProcessStatsAccumulator> accs = new ArrayList<>(tracked.size());
		for (SimulatedProcess proc : tracked) {
			ProcessStatsAccumulator acc = new ProcessStatsAccumulator(proc);
			byId.put(proc.getId(), acc);
			accs.add(acc);
		}

		boolean hasStates = stateTimeline != null && !stateTimeline.isEmpty();
		int totalTicks = timeline.size();
		int stateLen = hasStates ? stateTimeline.size() : 0;
		int busy = 0;
		SimulatedProcess lastOwner = null;
		Integer prevRunningId = null;
		Set<Integer> blockedIds = new HashSet<>();
		Set<Integer> readyIds = new HashSet<>();

		int t = 0;
		while (t < totalTicks) {
			SimulatedProcess p = timeline.get(t);
			State st = (t < stateLen) ? stateTimeline.get(t) : null;
			int runEnd = t + 1;
			while (runEnd < totalTicks) {
				SimulatedProcess nextP = timeline.get(runEnd);
				State nextSt = (runEnd < stateLen) ? stateTimeline.get(runEnd) : null;
				if (Objects.equals(p, nextP) && nextSt == st) {
					runEnd++;
				} else {
					break;
				}
			}
			int span = runEnd - t;

			if (st != null && st.isPriorityInversion()) {
				priorityBoostTicks += span;
			}
			accumulateBlockedAndReady(st, t, runEnd, byId, blockedIds, readyIds);

			Integer runningId = (p != null) ? p.getId() : null;
			if (prevRunningId != null && !prevRunningId.equals(runningId)) {
				ProcessStatsAccumulator prevAcc = byId.get(prevRunningId);
				if (prevAcc != null && prevAcc.getCpuUsage() < prevAcc.getProcess().getExecutionTime()
						&& !blockedIds.contains(prevRunningId)) {
					prevAcc.recordPreemption();
				}
			}
			if (p != null) {
				busy += span;
				if (lastOwner != null && !lastOwner.equals(p)) {
					contextSwitches++;
				}
				lastOwner = p;
				ProcessStatsAccumulator acc = byId.get(runningId);
				if (acc != null) {
					acc.recordRun(t, runEnd, 0, false);
				}
			}
			prevRunningId = runningId;
			t = runEnd;
		}
		// Count any remaining stateTimeline priority boosts beyond timeline length if stateTimeline is longer
		if (stateLen > totalTicks) {
			int extra = totalTicks;
			while (extra < stateLen) {
				State st = stateTimeline.get(extra);
				int runEnd = extra + 1;
				while (runEnd < stateLen && stateTimeline.get(runEnd) == st) {
					runEnd++;
				}
				if (st != null && st.isPriorityInversion()) {
					priorityBoostTicks += (runEnd - extra);
				}
				extra = runEnd;
			}
		}

		for (ProcessStatsAccumulator acc : accs) {
			processStatistics.add(new ProcessStatistics(acc, totalTicks, hasStates));
		}
		double coreUtil = (totalTicks == 0) ? 0.0 : (100.0 * busy / totalTicks);
		perCoreUtilizationPercent.add(coreUtil);
		cpuUtilizationPercent = coreUtil;
		computeAggregates(totalTicks);
	}

	private Statistics(State currentState, List<List<SimulatedProcess>> perTickRunning,
			List<State> stateTimeline, boolean smp) {
		processStatistics = new ArrayList<>();
		List<List<SimulatedProcess>> timeline = (perTickRunning != null)
				? perTickRunning
				: Collections.emptyList();
		List<SimulatedProcess> tracked = collectActiveAndCompletedProcesses(currentState);
		Map<Integer, ProcessStatsAccumulator> byId = new HashMap<>(tracked.size());
		List<ProcessStatsAccumulator> accs = new ArrayList<>(tracked.size());
		for (SimulatedProcess proc : tracked) {
			ProcessStatsAccumulator acc = new ProcessStatsAccumulator(proc);
			byId.put(proc.getId(), acc);
			accs.add(acc);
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

		boolean hasStates = stateTimeline != null && !stateTimeline.isEmpty();
		int totalTicks = timeline.size();
		int stateLen = hasStates ? stateTimeline.size() : 0;
		Set<Integer> prevRunningIds = new HashSet<>();
		Set<Integer> currRunningIds = new HashSet<>();
		Set<Integer> blockedIds = new HashSet<>();
		Set<Integer> readyIds = new HashSet<>();

		int t = 0;
		while (t < totalTicks) {
			List<SimulatedProcess> tickCores = timeline.get(t);
			State st = (t < stateLen) ? stateTimeline.get(t) : null;
			int runEnd = t + 1;
			while (runEnd < totalTicks) {
				List<SimulatedProcess> nextCores = timeline.get(runEnd);
				State nextSt = (runEnd < stateLen) ? stateTimeline.get(runEnd) : null;
				if (nextSt == st && sameCoreSlotList(tickCores, nextCores)) {
					runEnd++;
				} else {
					break;
				}
			}
			int span = runEnd - t;

			if (st != null && st.isPriorityInversion()) {
				priorityBoostTicks += span;
			}
			accumulateBlockedAndReady(st, t, runEnd, byId, blockedIds, readyIds);

			currRunningIds.clear();
			if (tickCores != null) {
				int limit = Math.min(coreCount, tickCores.size());
				for (int c = 0; c < limit; c++) {
					SimulatedProcess p = tickCores.get(c);
					if (p != null) {
						busyPerCore[c] += span;
						totalBusy += span;
						if (lastOwners[c] != null && !lastOwners[c].equals(p)) {
							contextSwitches++;
						}
						lastOwners[c] = p;
						Integer pid = p.getId();
						if (currRunningIds.add(pid)) {
							ProcessStatsAccumulator acc = byId.get(pid);
							if (acc != null) {
								acc.recordRun(t, runEnd, c, true);
							}
						}
					}
				}
			}
			if (!prevRunningIds.isEmpty()) {
				for (Integer prevPid : prevRunningIds) {
					if (!currRunningIds.contains(prevPid)) {
						ProcessStatsAccumulator prevAcc = byId.get(prevPid);
						if (prevAcc != null && prevAcc.getCpuUsage() < prevAcc.getProcess().getExecutionTime()
								&& !blockedIds.contains(prevPid)) {
							prevAcc.recordPreemption();
						}
					}
				}
			}
			Set<Integer> swap = prevRunningIds;
			prevRunningIds = currRunningIds;
			currRunningIds = swap;
			t = runEnd;
		}
		if (stateLen > totalTicks) {
			int extra = totalTicks;
			while (extra < stateLen) {
				State st = stateTimeline.get(extra);
				int runEnd = extra + 1;
				while (runEnd < stateLen && stateTimeline.get(runEnd) == st) {
					runEnd++;
				}
				if (st != null && st.isPriorityInversion()) {
					priorityBoostTicks += (runEnd - extra);
				}
				extra = runEnd;
			}
		}

		for (ProcessStatsAccumulator acc : accs) {
			processStatistics.add(new ProcessStatistics(acc, totalTicks, hasStates));
		}
		for (int c = 0; c < coreCount; c++) {
			perCoreUtilizationPercent.add(totalTicks == 0 ? 0.0 : (100.0 * busyPerCore[c] / totalTicks));
		}
		cpuUtilizationPercent = (totalTicks == 0) ? 0.0 : (100.0 * totalBusy) / (totalTicks * coreCount);
		computeAggregates(totalTicks);
	}

	private Statistics(SimulationTrace trace, int activeTicks, State currentState) {
		processStatistics = new ArrayList<>();
		int clampedTicks = Math.max(0, Math.min(activeTicks, trace.getTotalDuration()));
		List<SimulatedProcess> tracked = collectActiveAndCompletedProcesses(currentState);
		Map<Integer, ProcessStatsAccumulator> byId = new HashMap<>(tracked.size());
		List<ProcessStatsAccumulator> accs = new ArrayList<>(tracked.size());
		for (SimulatedProcess proc : tracked) {
			ProcessStatsAccumulator acc = new ProcessStatsAccumulator(proc);
			byId.put(proc.getId(), acc);
			accs.add(acc);
		}

		boolean smp = trace.getEffectiveConfiguration().getCpuCores() > 1;
		int coreCount = 1;
		if (smp) {
			for (int i = 0; i < trace.getIntervalCount(); i++) {
				if (trace.getIntervalStartTick(i) >= clampedTicks) {
					break;
				}
				List<SimulatedProcess> cores = trace.getInterval(i).getRunningProcesses();
				if (cores != null && cores.size() > coreCount) {
					coreCount = cores.size();
				}
			}
		}
		int[] busyPerCore = new int[coreCount];
		SimulatedProcess[] lastOwners = new SimulatedProcess[coreCount];
		int totalBusy = 0;
		Set<Integer> prevRunningIds = new HashSet<>();
		Set<Integer> currRunningIds = new HashSet<>();
		Set<Integer> blockedIds = new HashSet<>();
		Set<Integer> readyIds = new HashSet<>();

		for (int i = 0; i < trace.getIntervalCount(); i++) {
			int start = trace.getIntervalStartTick(i);
			if (start >= clampedTicks) {
				break;
			}
			int end = Math.min(clampedTicks, trace.getIntervalEndTick(i));
			int span = end - start;
			if (span <= 0) {
				continue;
			}
			State st = trace.getInterval(i);
			if (st.isPriorityInversion()) {
				priorityBoostTicks += span;
			}
			accumulateBlockedAndReady(st, start, end, byId, blockedIds, readyIds);

			currRunningIds.clear();
			if (smp) {
				List<SimulatedProcess> tickCores = st.getRunningProcesses();
				int limit = Math.min(coreCount, tickCores.size());
				for (int c = 0; c < limit; c++) {
					SimulatedProcess p = tickCores.get(c);
					if (p != null) {
						busyPerCore[c] += span;
						totalBusy += span;
						if (lastOwners[c] != null && !lastOwners[c].equals(p)) {
							contextSwitches++;
						}
						lastOwners[c] = p;
						Integer pid = p.getId();
						if (currRunningIds.add(pid)) {
							ProcessStatsAccumulator acc = byId.get(pid);
							if (acc != null) {
								acc.recordRun(start, end, c, true);
							}
						}
					}
				}
			} else {
				SimulatedProcess p = st.getRunning();
				if (p != null) {
					busyPerCore[0] += span;
					totalBusy += span;
					if (lastOwners[0] != null && !lastOwners[0].equals(p)) {
						contextSwitches++;
					}
					lastOwners[0] = p;
					Integer pid = p.getId();
					currRunningIds.add(pid);
					ProcessStatsAccumulator acc = byId.get(pid);
					if (acc != null) {
						acc.recordRun(start, end, 0, false);
					}
				}
			}

			if (!prevRunningIds.isEmpty()) {
				for (Integer prevPid : prevRunningIds) {
					if (!currRunningIds.contains(prevPid)) {
						ProcessStatsAccumulator prevAcc = byId.get(prevPid);
						if (prevAcc != null && prevAcc.getCpuUsage() < prevAcc.getProcess().getExecutionTime()
								&& !blockedIds.contains(prevPid)) {
							prevAcc.recordPreemption();
						}
					}
				}
			}
			Set<Integer> swap = prevRunningIds;
			prevRunningIds = currRunningIds;
			currRunningIds = swap;
		}

		boolean hasStates = clampedTicks > 0;
		for (ProcessStatsAccumulator acc : accs) {
			processStatistics.add(new ProcessStatistics(acc, clampedTicks, hasStates));
		}
		for (int c = 0; c < coreCount; c++) {
			perCoreUtilizationPercent.add(clampedTicks == 0 ? 0.0 : (100.0 * busyPerCore[c] / clampedTicks));
		}
		cpuUtilizationPercent = (clampedTicks == 0) ? 0.0 : (100.0 * totalBusy) / (clampedTicks * coreCount);
		computeAggregates(clampedTicks);
	}

	private static boolean sameCoreSlotList(List<SimulatedProcess> a, List<SimulatedProcess> b) {
		if (a == b) {
			return true;
		}
		if (a == null || b == null || a.size() != b.size()) {
			return false;
		}
		for (int i = 0; i < a.size(); i++) {
			if (!Objects.equals(a.get(i), b.get(i))) {
				return false;
			}
		}
		return true;
	}

	private static void accumulateBlockedAndReady(
			State st,
			int intervalStart,
			int intervalEndExclusive,
			Map<Integer, ProcessStatsAccumulator> byId,
			Set<Integer> blockedIds,
			Set<Integer> readyIds) {
		blockedIds.clear();
		readyIds.clear();
		if (st == null) {
			return;
		}
		List<ResourceAttribution> blocked = st.getBlockedQueues();
		if (blocked != null) {
			for (ResourceAttribution ra : blocked) {
				if (ra == null || ra.getProcessList() == null) {
					continue;
				}
				for (SimulatedProcess bp : ra.getProcessList()) {
					if (bp != null) {
						Integer pid = bp.getId();
						if (blockedIds.add(pid)) {
							ProcessStatsAccumulator acc = byId.get(pid);
							if (acc != null) {
								acc.addBlockedWaitOverlap(intervalStart, intervalEndExclusive);
							}
						}
					}
				}
			}
		}
		List<SimulatedProcess> ready = st.getReady();
		if (ready != null) {
			for (SimulatedProcess rp : ready) {
				if (rp != null) {
					Integer pid = rp.getId();
					if (!blockedIds.contains(pid) && readyIds.add(pid)) {
						ProcessStatsAccumulator acc = byId.get(pid);
						if (acc != null) {
							acc.addReadyWaitOverlap(intervalStart, intervalEndExclusive);
						}
					}
				}
			}
		}
	}

	/**
	 * Computes aggregate and per-process statistics directly over the compressed intervals
	 * of {@code trace} up to {@code activeTicks} without expanding tick-by-tick arrays.
	 *
	 * @param trace        immutable simulation trace
	 * @param activeTicks  number of active ticks to analyze ({@code 0..trace.getTotalDuration()})
	 * @param currentState state snapshot at the analysis point (used to enumerate active/completed processes)
	 * @return computed {@link Statistics}
	 */
	public static Statistics fromTrace(SimulationTrace trace, int activeTicks, State currentState) {
		if (trace == null || activeTicks <= 0) {
			return new Statistics(currentState, Collections.emptyList());
		}
		return new Statistics(trace, activeTicks, currentState);
	}

	/**
	 * Computes complete end-of-run statistics directly over all active intervals of {@code trace}.
	 *
	 * @param trace immutable simulation trace
	 * @return computed {@link Statistics}
	 */
	public static Statistics fromTrace(SimulationTrace trace) {
		if (trace == null || trace.getTotalDuration() <= 1) {
			State last = (trace != null) ? trace.getFinalState() : null;
			return new Statistics(last, Collections.emptyList());
		}
		return new Statistics(trace, trace.getTotalDuration() - 1, trace.getFinalState());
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
		List<SimulatedProcess> ordered = new ArrayList<>();
		Set<Integer> seenIds = new HashSet<>();
		for (SimulatedProcess running : currentState.getRunningProcesses()) {
			if (running != null && seenIds.add(running.getId())) {
				ordered.add(running);
			}
		}
		List<SimulatedProcess> ready = currentState.getReady();
		if (ready != null) {
			for (SimulatedProcess process : ready) {
				if (process.getActivationTime() != -1 && seenIds.add(process.getId())) {
					ordered.add(process);
				}
			}
		}
		List<ResourceAttribution> blocked = currentState.getBlockedQueues();
		if (blocked != null) {
			for (ResourceAttribution ra : blocked) {
				List<SimulatedProcess> blockedQueue = ra.getProcessList();
				if (blockedQueue != null) {
					for (SimulatedProcess process : blockedQueue) {
						if (seenIds.add(process.getId())) {
							ordered.add(process);
						}
					}
				}
			}
		}
		List<SimulatedProcess> terminated = currentState.getTerminated();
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
		List<Integer> waitSamples = new ArrayList<>(processStatistics.size());
		List<Integer> respSamples = new ArrayList<>(processStatistics.size());
		List<Integer> turnSamples = new ArrayList<>(processStatistics.size());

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
}
