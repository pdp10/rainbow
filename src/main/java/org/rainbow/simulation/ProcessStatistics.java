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

	/**
	 * Computes execution, waiting, response, and turnaround metrics for a single process
	 * in a single {@code O(n)} linear pass over the timeline.
	 *
	 * @param process  the simulated process to analyze
	 * @param executed tick-ordered list of processes scheduled on the CPU
	 */
	public ProcessStatistics(SimulatedProcess process, List<SimulatedProcess> executed) {
		this.process = process;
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
		int totalTicks = timeline.size();
		cpuUsagePercent = totalTicks == 0
				? 0.0
				: (double) 100 * cpuUsage / totalTicks;
		if (cpuUsage == this.process.getExecutionTime() && lastTick >= 0) {
			int endExecution = lastTick + 1;
			waitingTime = endExecution - this.process.getActivationTime() - cpuUsage;
			turnAround = endExecution - this.process.getActivationTime();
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
	 * It returns the turn around time. If the process is not terminated yet, it
	 * returns -1.
	 * 
	 * @return the turn around time.
	 */
	public int getTurnAround() {
		return turnAround;
	}

}
