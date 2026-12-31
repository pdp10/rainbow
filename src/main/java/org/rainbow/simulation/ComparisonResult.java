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
package org.rainbow.simulation;

import java.text.DecimalFormat;

/**
 * Immutable benchmark summary record for one policy, lock protocol, or SMP variant
 * evaluated by {@link PolicyComparator}.
 *
 * @param variant             display label for the evaluated policy/protocol/core count
 * @param ticks               active simulation ticks executed
 * @param deadlock            {@code true} if the simulation ended in deadlock
 * @param throughputPercent   percentage of processes completing per tick
 * @param averageWaitingTime  mean waiting time across processes
 * @param averageResponseTime mean response time across started processes
 * @param averageTurnAround   mean turnaround time across completed processes
 * @param deadlinesMet        number of explicit-deadline processes meeting deadline
 * @param deadlinesTotal      total explicit-deadline processes configured
 */
public record ComparisonResult(
		String variant,
		int ticks,
		boolean deadlock,
		double throughputPercent,
		double averageWaitingTime,
		double averageResponseTime,
		double averageTurnAround,
		int deadlinesMet,
		int deadlinesTotal) {

	private static String formatDecimal(double value) {
		return new DecimalFormat("0.00").format(value);
	}

	/**
	 * Returns formatted throughput string (e.g. {@code "18.50%"}).
	 *
	 * @return formatted throughput
	 */
	public String formattedThroughput() {
		return formatDecimal(throughputPercent) + "%";
	}

	/**
	 * Returns formatted average waiting time.
	 *
	 * @return formatted average waiting time
	 */
	public String formattedAvgWait() {
		return formatDecimal(averageWaitingTime);
	}

	/**
	 * Returns formatted average response time.
	 *
	 * @return formatted average response time
	 */
	public String formattedAvgResponse() {
		return formatDecimal(averageResponseTime);
	}

	/**
	 * Returns formatted average turnaround time.
	 *
	 * @return formatted average turnaround time
	 */
	public String formattedAvgTurnAround() {
		return formatDecimal(averageTurnAround);
	}

	/**
	 * Returns deadline compliance summary ({@code "met / total Met"} or {@code "--"}).
	 *
	 * @return formatted deadline summary
	 */
	public String formattedDeadlines() {
		return (deadlinesTotal == 0) ? "--" : (deadlinesMet + " / " + deadlinesTotal + " Met");
	}
}
