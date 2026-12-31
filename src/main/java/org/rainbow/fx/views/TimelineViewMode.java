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
package org.rainbow.fx.views;

/**
 * Display modes supported by {@link RunningGraphPane} for visualizing execution timelines.
 */
public enum TimelineViewMode {

	/** One horizontal lane per process showing execution blocks, waits, handoffs, and deadlines. */
	PROCESS_LANES,

	/** One horizontal lane per CPU core showing which process ran on each core per tick. */
	CORE_LANES,

	/** Time-bucketed density heatmap showing per-core CPU utilization, queue pressure, and alerts. */
	HEATMAP
}
