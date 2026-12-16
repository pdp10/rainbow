/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006. E-mail: piero.dallepezze@gmail.com
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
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
 *
 *
 * File: ProcessStatistics.java
 * Package: org.rainbow.simulation
 * Author: Stefano Bertolin, Piero Dalle Pezze
 * Date: 28/01/2006
 * Version: 1.2
 * 
 * Modifies:
 *  v1.2 (01/02/2007): English translation. Java6 compatible. (Piero Dalle Pezze)
 *  v1.1 (30/01/2006): Codify.
 *  v1.0 (28/01/2006): Documentation.
 */
package org.rainbow.simulation;

import java.util.*;
import org.rainbow.data.*;

/**
 * This class contains all statistics of a process.
 * 
 * @author Stefano Bertolin
 * @author Dalle Pezze Piero
 * @version 1.2
 */
public class ProcessStatistics {

	/**
	 * The process reference.
	 */
	private SimulatedProcess process;

	/**
	 * The waiting time.
	 */
	private int waitingTime;

	/**
	 * The cpu usage time.
	 */
	private int cpuUsage = 0;

	/**
	 * The cpu usage (%).
	 */
	private double cpuUsagePercent;

	/**
	 * The response time.
	 */
	private int responseTime = -1;

	/**
	 * Turn around time.
	 */
	private int turnAround = -1;

	/** Tick index at which execution completed, or {@code -1} if still running/incomplete. */
	private int completionTick = -1;

	/** Effective absolute deadline tick for deadline-constrained processes. */
	private final int absoluteDeadline;

	/** Whether the process specifies an explicit deadline constraint. */
	private final boolean deadlineConfigured;

	/** Whether a completed process finished on or before its deadline. */
	private boolean deadlineMet = false;

	/**
	 * Computes execution, waiting, response, and turnaround metrics for a single process
	 * in a single {@code O(n)} linear pass over the timeline.
	 *
	 * @param process  the simulated process to analyze
	 * @param executed tick-ordered list of processes scheduled on the CPU
	 */
	public ProcessStatistics(SimulatedProcess process, List<SimulatedProcess> executed) {
		this.process = process;
		this.deadlineConfigured = this.process.hasExplicitDeadline();
		this.absoluteDeadline = this.process.getEffectiveAbsoluteDeadline();
		List<SimulatedProcess> timeline = (executed != null)
				? executed
				: Collections.emptyList();
		int firstTick = -1;
		int lastTick = -1;
		int tick = 0;
		for (SimulatedProcess scheduled : timeline) {
			if (scheduled != null && scheduled.equals(this.process)) {
				cpuUsage++;
				if (firstTick < 0) {
					firstTick = tick;
				}
				lastTick = tick;
			}
			tick++;
		}
		finalizeMetrics(timeline.size(), firstTick, lastTick);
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
		this.process = process;
		this.deadlineConfigured = this.process.hasExplicitDeadline();
		this.absoluteDeadline = this.process.getEffectiveAbsoluteDeadline();
		List<List<SimulatedProcess>> ticks = (perTickRun != null)
				? perTickRun
				: Collections.emptyList();
		int firstTick = -1;
		int lastTick = -1;
		int tick = 0;
		for (List<SimulatedProcess> runningOnCores : ticks) {
			if (runningOnCores != null) {
				for (SimulatedProcess scheduled : runningOnCores) {
					if (scheduled != null && scheduled.equals(this.process)) {
						cpuUsage++;
						if (firstTick < 0) {
							firstTick = tick;
						}
						lastTick = tick;
					}
				}
			}
			tick++;
		}
		finalizeMetrics(ticks.size(), firstTick, lastTick);
	}

	private void finalizeMetrics(int totalTicks, int firstTick, int lastTick) {
		cpuUsagePercent = totalTicks == 0
				? 0.0
				: (double) 100 * cpuUsage / totalTicks;
		if (cpuUsage == this.process.getExecutionTime() && lastTick >= 0) {
			int endExecution = lastTick + 1;
			completionTick = endExecution;
			waitingTime = Math.max(0, endExecution - this.process.getActivationTime() - cpuUsage);
			turnAround = endExecution - this.process.getActivationTime();
			deadlineMet = endExecution <= this.absoluteDeadline;
		} else {
			waitingTime = totalTicks - this.process.getActivationTime() - cpuUsage;
		}
		if (cpuUsage != 0 && firstTick >= 0) {
			responseTime = firstTick - this.process.getActivationTime();
		}
	}

	/**
	 * It returns the process reference.
	 * 
	 * @return the process reference.
	 */
	public SimulatedProcess getProcess() {
		return process;
	}

	/**
	 * It returns the waiting time.
	 * 
	 * @return the waiting time.
	 */
	public int getWaitingTime() {
		return waitingTime;
	}

	/**
	 * It returns the cpu usage time.
	 * 
	 * @return the cpu usage time.
	 */
	public int getCPUUsage() {
		return cpuUsage;
	}

	/**
	 * It returns the cpu usage percentage.
	 * 
	 * @return the cpu usage percentage.
	 */
	public double getCPUUsagePercent() {
		return cpuUsagePercent;
	}

	/**
	 * It returns the response time. If the process is not start yet, it returns
	 * -1.
	 * 
	 * @return the response time.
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
	 * It returns the turn around time. If the process is not terminated yet, it
	 * returns -1.
	 * 
	 * @return the turn around time.
	 */
	public int getTurnAround() {
		return turnAround;
	}

}
