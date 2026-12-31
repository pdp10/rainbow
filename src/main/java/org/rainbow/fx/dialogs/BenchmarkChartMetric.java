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
package org.rainbow.fx.dialogs;

/**
 * Chart metric selector options displayed in {@link ComparePoliciesDialog}.
 */
enum BenchmarkChartMetric {
	AVG_WAIT("Average Waiting Time (ticks)", "Ticks"),
	AVG_RESPONSE("Average Response Time (ticks)", "Ticks"),
	AVG_TURNAROUND("Average Turnaround Time (ticks)", "Ticks"),
	THROUGHPUT("Throughput (%)", "Throughput (%)"),
	ALL_LATENCY("All 3 Latency Metrics (Wait / Resp / Turn)", "Ticks");

	final String label;
	final String axisUnit;

	BenchmarkChartMetric(String label, String axisUnit) {
		this.label = label;
		this.axisUnit = axisUnit;
	}

	@Override
	public String toString() {
		return label;
	}
}
