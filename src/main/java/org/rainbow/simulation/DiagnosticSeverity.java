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

/**
 * Severity level classifying an automated finding produced by {@link DiagnosticsAnalyzer}.
 */
public enum DiagnosticSeverity {
	/** Severe failure such as deadlock, overload, or missed real-time deadlines. */
	CRITICAL("CRITICAL"),
	/** Performance or predictability hazard such as priority inversion, convoy, or contention. */
	WARNING("WARNING"),
	/** Helpful informational observation (e.g., active priority inheritance mitigation). */
	INFO("INFO"),
	/** Positive confirmation when no hazards were detected. */
	OK("OK");

	private final String badge;

	DiagnosticSeverity(String badge) {
		this.badge = badge;
	}

	/**
	 * Returns the concise uppercase severity badge.
	 *
	 * @return badge string
	 */
	public String getBadge() {
		return badge;
	}
}
