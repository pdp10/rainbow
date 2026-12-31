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
 * Per-process execution, waiting, contention, preemption, migration, slowdown,
 * and real-time deadline statistics computed in a single linear pass over a simulation timeline.
 *
 * @author Stefano Bertolin
 * @author Dalle Pezze Piero
 */
public class ProcessStatistics {

	private final SimulatedProcess process;
	private int waitingTime;
	private int readyWaitTime;
	private int blockedWaitTime;
	private int cpuUsage = 0;
	private double cpuUsagePercent;
	private int responseTime = -1;
	private int turnAround = -1;
	private double normalizedTurnAround = -1.0;
	private int completionTick = -1;
	private int preemptions = 0;
	private int migrations = 0;
	private final int absoluteDeadline;
	private final boolean deadlineConfigured;
	private boolean deadlineMet = false;
	private int deadlineLateness = 0;

	/**
	 * Computes execution, waiting, response, and turnaround metrics for a single process
	 * in a single {@code O(n)} linear pass over a single-core timeline.
	 *
	 * @param process  the simulated process to analyze
	 * @param executed tick-ordered list of processes scheduled on the CPU
	 */
	public ProcessStatistics(SimulatedProcess process, List<SimulatedProcess> executed) {
		this(process, executed, null);
	}

	/**
	 * Computes full per-process metrics over a single-core timeline with optional per-tick
	 * {@link State} snapshots for ready-vs-blocked wait attribution and involuntary preemption counts.
	 *
	 * @param process       the simulated process to analyze
	 * @param executed      tick-ordered list of processes scheduled on the CPU
	 * @param stateTimeline optional per-tick state snapshots aligned with {@code executed}
	 */
	public ProcessStatistics(SimulatedProcess process, List<SimulatedProcess> executed,
			List<State> stateTimeline) {
		this.process = process;
		this.deadlineConfigured = this.process.hasExplicitDeadline();
		this.absoluteDeadline = this.process.getEffectiveAbsoluteDeadline();
		List<SimulatedProcess> timeline = (executed != null)
				? executed
				: Collections.emptyList();
		int firstTick = -1;
		int lastTick = -1;
		boolean ranPrev = false;
		int executedSoFar = 0;
		for (int tick = 0; tick < timeline.size(); tick++) {
			SimulatedProcess scheduled = timeline.get(tick);
			boolean ranNow = (scheduled != null && scheduled.equals(this.process));
			if (ranNow) {
				cpuUsage++;
				executedSoFar++;
				if (firstTick < 0) {
					firstTick = tick;
				}
				lastTick = tick;
			} else if (ranPrev && executedSoFar < this.process.getExecutionTime()) {
				if (!isBlockedAt(stateTimeline, tick, this.process.getId())) {
					preemptions++;
				}
			}
			ranPrev = ranNow;
		}
		finalizeMetrics(timeline.size(), firstTick, lastTick, stateTimeline);
	}

	/**
	 * Creates metrics for a single process across a multi-core SMP timeline where each
	 * tick holds the list of processes concurrently executing across CPU cores.
	 *
	 * @param process    simulated process to analyze
	 * @param perTickRun per-tick lists of running processes across cores
	 * @param smpMarker  marker flag distinguishing the multi-core overload
	 */
	public ProcessStatistics(SimulatedProcess process, List<List<SimulatedProcess>> perTickRun,
			boolean smpMarker) {
		this(process, perTickRun, null, smpMarker);
	}

	/**
	 * Creates full SMP per-process metrics including cross-core migrations, involuntary
	 * preemptions, and ready-vs-blocked wait breakdown.
	 *
	 * @param process       simulated process to analyze
	 * @param perTickRun    per-tick lists of running processes across cores
	 * @param stateTimeline optional per-tick state snapshots aligned with {@code perTickRun}
	 * @param smpMarker     marker flag distinguishing the multi-core overload
	 */
	public ProcessStatistics(SimulatedProcess process, List<List<SimulatedProcess>> perTickRun,
			List<State> stateTimeline, boolean smpMarker) {
		this.process = process;
		this.deadlineConfigured = this.process.hasExplicitDeadline();
		this.absoluteDeadline = this.process.getEffectiveAbsoluteDeadline();
		List<List<SimulatedProcess>> ticks = (perTickRun != null)
				? perTickRun
				: Collections.emptyList();
		int firstTick = -1;
		int lastTick = -1;
		int lastCore = -1;
		boolean ranPrev = false;
		int executedSoFar = 0;
		for (int tick = 0; tick < ticks.size(); tick++) {
			List<SimulatedProcess> runningOnCores = ticks.get(tick);
			int runningCore = -1;
			if (runningOnCores != null) {
				for (int c = 0; c < runningOnCores.size(); c++) {
					SimulatedProcess scheduled = runningOnCores.get(c);
					if (scheduled != null && scheduled.equals(this.process)) {
						runningCore = c;
						break;
					}
				}
			}
			if (runningCore >= 0) {
				if (lastCore >= 0 && lastCore != runningCore) {
					migrations++;
				}
				lastCore = runningCore;
				cpuUsage++;
				executedSoFar++;
				if (firstTick < 0) {
					firstTick = tick;
				}
				lastTick = tick;
			} else if (ranPrev && executedSoFar < this.process.getExecutionTime()) {
				if (!isBlockedAt(stateTimeline, tick, this.process.getId())) {
					preemptions++;
				}
			}
			ranPrev = (runningCore >= 0);
		}
		finalizeMetrics(ticks.size(), firstTick, lastTick, stateTimeline);
	}

	/**
	 * Package-private fast constructor populated from a single-pass {@link ProcessStatsAccumulator}.
	 */
	ProcessStatistics(ProcessStatsAccumulator acc, int totalTicks, boolean hasStateTimeline) {
		this.process = acc.getProcess();
		this.deadlineConfigured = this.process.hasExplicitDeadline();
		this.absoluteDeadline = this.process.getEffectiveAbsoluteDeadline();
		this.cpuUsage = acc.getCpuUsage();
		this.preemptions = acc.getPreemptions();
		this.migrations = acc.getMigrations();
		finalizeFromCounts(totalTicks, acc.getFirstTick(), acc.getLastTick(),
				hasStateTimeline, acc.getBlockedTicks(), acc.getReadyTicks());
	}

	private void finalizeMetrics(int totalTicks, int firstTick, int lastTick, List<State> stateTimeline) {
		boolean hasStates = stateTimeline != null && !stateTimeline.isEmpty();
		int blockedTicks = 0;
		int readyTicks = 0;
		if (hasStates) {
			int activeLimit = (cpuUsage == this.process.getExecutionTime() && lastTick >= 0)
					? (lastTick + 1)
					: totalTicks;
			int pid = this.process.getId();
			int limit = Math.min(activeLimit, stateTimeline.size());
			int start = Math.max(0, this.process.getActivationTime());
			int t = start;
			while (t < limit) {
				State st = stateTimeline.get(t);
				int runEnd = t + 1;
				while (runEnd < limit && stateTimeline.get(runEnd) == st) {
					runEnd++;
				}
				if (st != null) {
					int span = runEnd - t;
					if (isBlockedInState(st, pid)) {
						blockedTicks += span;
					} else if (isReadyInState(st, pid)) {
						readyTicks += span;
					}
				}
				t = runEnd;
			}
		}
		finalizeFromCounts(totalTicks, firstTick, lastTick, hasStates, blockedTicks, readyTicks);
	}

	private void finalizeFromCounts(int totalTicks, int firstTick, int lastTick,
			boolean hasStates, int blockedTicks, int readyTicks) {
		cpuUsagePercent = totalTicks == 0
				? 0.0
				: (double) 100 * cpuUsage / totalTicks;
		if (cpuUsage == this.process.getExecutionTime() && lastTick >= 0) {
			int endExecution = lastTick + 1;
			completionTick = endExecution;
			waitingTime = Math.max(0, endExecution - this.process.getActivationTime() - cpuUsage);
			turnAround = endExecution - this.process.getActivationTime();
			normalizedTurnAround = (this.process.getExecutionTime() > 0)
					? (double) turnAround / this.process.getExecutionTime()
					: 1.0;
			deadlineMet = endExecution <= this.absoluteDeadline;
			if (deadlineConfigured) {
				deadlineLateness = endExecution - this.absoluteDeadline;
			}
		} else {
			waitingTime = Math.max(0, totalTicks - this.process.getActivationTime() - cpuUsage);
		}
		if (cpuUsage != 0 && firstTick >= 0) {
			responseTime = firstTick - this.process.getActivationTime();
		}

		if (hasStates) {
			this.blockedWaitTime = Math.min(waitingTime, blockedTicks);
			this.readyWaitTime = Math.max(0, waitingTime - this.blockedWaitTime);
			if (this.blockedWaitTime == 0 && readyTicks > 0) {
				this.readyWaitTime = Math.min(waitingTime, readyTicks);
			}
		} else {
			this.blockedWaitTime = 0;
			this.readyWaitTime = Math.max(0, waitingTime);
		}
	}

	private static boolean isBlockedAt(List<State> states, int tick, int pid) {
		if (states == null || tick < 0 || tick >= states.size()) {
			return false;
		}
		return isBlockedInState(states.get(tick), pid);
	}

	private static boolean isBlockedInState(State st, int pid) {
		if (st == null || st.getBlockedQueues() == null) {
			return false;
		}
		for (ResourceAttribution ra : st.getBlockedQueues()) {
			if (ra != null && ra.getProcessList() != null) {
				for (SimulatedProcess p : ra.getProcessList()) {
					if (p != null && p.getId() == pid) {
						return true;
					}
				}
			}
		}
		return false;
	}

	private static boolean isReadyInState(State st, int pid) {
		if (st == null || st.getReady() == null) {
			return false;
		}
		for (SimulatedProcess p : st.getReady()) {
			if (p != null && p.getId() == pid) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Returns the process reference.
	 *
	 * @return the process reference
	 */
	public SimulatedProcess getProcess() {
		return process;
	}

	/**
	 * Returns the total waiting time (ready wait + blocked wait) in ticks.
	 *
	 * @return waiting time in ticks
	 */
	public int getWaitingTime() {
		return waitingTime;
	}

	/**
	 * Returns ticks spent waiting in the CPU ready queue (excluding shared-resource lock stalls).
	 *
	 * @return ready-queue wait ticks
	 */
	public int getReadyWaitTime() {
		return readyWaitTime;
	}

	/**
	 * Returns ticks spent blocked waiting on a contended shared resource lock.
	 *
	 * @return blocked wait ticks
	 */
	public int getBlockedWaitTime() {
		return blockedWaitTime;
	}

	/**
	 * Returns the CPU usage time in ticks.
	 *
	 * @return CPU usage ticks
	 */
	public int getCPUUsage() {
		return cpuUsage;
	}

	/**
	 * Returns the CPU usage percentage relative to total elapsed ticks.
	 *
	 * @return CPU usage percentage
	 */
	public double getCPUUsagePercent() {
		return cpuUsagePercent;
	}

	/**
	 * Returns the response time, or {@code -1} if the process has not started yet.
	 *
	 * @return response time in ticks, or {@code -1}
	 */
	public int getResponseTime() {
		return responseTime;
	}

	/**
	 * Returns completion tick ({@code lastTick + 1}) or {@code -1} if not yet terminated.
	 *
	 * @return completion tick or {@code -1}
	 */
	public int getCompletionTick() {
		return completionTick;
	}

	/**
	 * Returns whether an explicit deadline constraint was configured on this process.
	 *
	 * @return {@code true} if an explicit relative deadline is set
	 */
	public boolean isDeadlineConfigured() {
		return deadlineConfigured;
	}

	/**
	 * Returns the effective absolute deadline tick ({@code activationTime + relativeDeadline}).
	 *
	 * @return effective absolute deadline tick
	 */
	public int getAbsoluteDeadline() {
		return absoluteDeadline;
	}

	/**
	 * Returns {@code true} when the process completed on or before {@link #getAbsoluteDeadline()}.
	 *
	 * @return {@code true} if completed within deadline
	 */
	public boolean isDeadlineMet() {
		return deadlineMet;
	}

	/**
	 * Returns signed deadline lateness ({@code completionTick - absoluteDeadline}) for completed
	 * deadline-constrained processes. Negative values indicate safety margin (early completion);
	 * positive values indicate tardiness (deadline overrun). Returns {@code 0} when no explicit
	 * deadline is set or the process has not completed.
	 *
	 * @return signed lateness in ticks
	 */
	public int getDeadlineLateness() {
		return deadlineLateness;
	}

	/**
	 * Returns non-negative deadline tardiness ({@code max(0, deadlineLateness)}) in ticks.
	 *
	 * @return tardiness in ticks ({@code 0} when met or unconfigured)
	 */
	public int getDeadlineTardiness() {
		return (deadlineConfigured && completionTick >= 0) ? Math.max(0, deadlineLateness) : 0;
	}

	/**
	 * Returns the turnaround time, or {@code -1} if the process has not terminated yet.
	 *
	 * @return turnaround time in ticks, or {@code -1}
	 */
	public int getTurnAround() {
		return turnAround;
	}

	/**
	 * Returns normalized turnaround (slowdown / stretch = {@code turnAround / executionTime})
	 * for completed processes ({@code >= 1.0}), or {@code -1.0} if not yet terminated.
	 *
	 * @return normalized turnaround ratio, or {@code -1.0}
	 */
	public double getNormalizedTurnAround() {
		return normalizedTurnAround;
	}

	/**
	 * Returns the number of involuntary CPU preemptions experienced by this process.
	 *
	 * @return preemption count
	 */
	public int getPreemptions() {
		return preemptions;
	}

	/**
	 * Returns the number of cross-core CPU migrations experienced on SMP configurations.
	 *
	 * @return cross-core migration count ({@code 0} on single-core runs)
	 */
	public int getMigrations() {
		return migrations;
	}
}
