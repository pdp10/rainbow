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
 * Row height density preset for the Gantt execution timeline.
 */
public enum RowDensity {
	/** Compact 20px rows fitting many processes cleanly. */
	COMPACT(20.0),
	/** Balanced 28px default rows. */
	NORMAL(28.0),
	/** Spacious 36px rows for presentations and small workloads. */
	SPACIOUS(36.0);

	private final double rowHeight;

	RowDensity(double rowHeight) {
		this.rowHeight = rowHeight;
	}

	/**
	 * Returns row height in logical pixels.
	 *
	 * @return row height in pixels
	 */
	public double rowHeight() {
		return rowHeight;
	}

	/**
	 * Parses a density token safely, defaulting to {@link #NORMAL}.
	 *
	 * @param raw string value
	 * @return parsed {@link RowDensity}
	 */
	public static RowDensity fromName(String raw) {
		if (raw == null || raw.isBlank()) {
			return NORMAL;
		}
		try {
			return RowDensity.valueOf(raw.trim().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException ignored) {
			return NORMAL;
		}
	}
}
