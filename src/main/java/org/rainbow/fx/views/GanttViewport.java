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
 * Immutable canvas viewport geometry passed from {@link RunningGraphPane} to
 * {@link GanttOverlayRenderer}.
 */
record GanttViewport(
		double leftMargin,
		double topMargin,
		double rowHeight,
		double tickWidth,
		double scrollX,
		double scrollY,
		double contentTop,
		double plotRight,
		double plotBottom,
		int rows,
		int firstTick,
		int lastTick,
		boolean darkMode) {
}
