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
 * Summary metrics computed over a selected Gantt timeline window {@code [startTick..endTick)}.
 *
 * @param startTick       inclusive start tick of the selection
 * @param endTick         exclusive end tick of the selection
 * @param duration        span in ticks ({@code endTick - startTick})
 * @param cpuBusyPercent  average CPU utilization percentage across configured cores in the window
 * @param contextSwitches number of per-core process switches observed within the window
 */
public record GanttSelectionSummary(
		int startTick,
		int endTick,
		int duration,
		double cpuBusyPercent,
		int contextSwitches) {
}
