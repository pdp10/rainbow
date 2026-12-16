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
 */
package org.rainbow.simulation;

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

	public Statistics(State currentState, LinkedList<SimulatedProcess> executed) {
		processStatistics = new ArrayList<ProcessStatistics>();
		LinkedList<SimulatedProcess> timeline = (executed != null)
				? executed
				: new LinkedList<SimulatedProcess>();
		if (currentState != null) {
			SimulatedProcess running = currentState.getRunning();
			ArrayList<SimulatedProcess> ready = currentState.getReady();
			ArrayList<ResourceAttribution> blocked = currentState.getBlockedQueues();
			ArrayList<SimulatedProcess> terminated = currentState.getTerminated();

			if (running != null) {
				processStatistics.add(new ProcessStatistics(running, timeline));
			}
			if (ready != null) {
				for (SimulatedProcess process : ready) {
					if (process.getActivationTime() != -1) {
						processStatistics.add(new ProcessStatistics(process, timeline));
					}
				}
			}
			if (blocked != null) {
				for (ResourceAttribution ra : blocked) {
					ArrayList<SimulatedProcess> blockedQueue = ra.getProcessList();
					if (blockedQueue != null) {
						for (SimulatedProcess process : blockedQueue) {
							processStatistics.add(new ProcessStatistics(process, timeline));
						}
					}
				}
			}
			if (terminated != null) {
				for (SimulatedProcess process : terminated) {
					processStatistics.add(new ProcessStatistics(process, timeline));
				}
			}
		}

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
		throughput = timeline.isEmpty()
				? 0.0
				: (double) 100 * completed / timeline.size();
	}

	public double getAverageWaitingTime() {
		return averageWaitingTime;
	}

	public double getAverageResponseTime() {
		return averageResponseTime;
	}

	public double getAverageTurnAround() {
		return averageTurnAround;
	}

	public double getThroughput() {
		return throughput;
	}

	public ArrayList<ProcessStatistics> getProcessesStatistics() {
		return processStatistics;
	}
}
