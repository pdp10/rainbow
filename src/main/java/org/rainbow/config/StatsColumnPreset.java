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
package org.rainbow.config;

import java.util.Locale;

/**
 * Column visibility preset for the Statistics per-process table.
 */
public enum StatsColumnPreset {
	/** All 9 analytics columns (Response, Ready/Blocked Wait, Turnaround, Slowdown, CPU %, Preemptions, Deadline). */
	FULL,
	/** Classic OS teaching columns (Name, Response, Ready Wait, Turnaround, CPU %). */
	BASIC,
	/** Real-Time / SLO focus (Name, Response, Blocked Wait, Preemptions, Deadline Margin). */
	REALTIME;

	/**
	 * Parses a preset token safely, defaulting to {@link #FULL}.
	 *
	 * @param raw string value
	 * @return parsed {@link StatsColumnPreset}
	 */
	public static StatsColumnPreset fromName(String raw) {
		if (raw == null || raw.isBlank()) {
			return FULL;
		}
		try {
			return StatsColumnPreset.valueOf(raw.trim().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException ignored) {
			return FULL;
		}
	}
}
