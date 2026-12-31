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
 * Default tab selection strategy for the Statistics pane when a simulation finishes or loads.
 */
public enum StatsDefaultTab {

	/** Automatically opens Insights when Warning/Critical findings exist, otherwise Summary. */
	AUTO_ON_ALERTS("Auto (Insights on Alerts)"),

	/** Always opens the quantitative Summary KPI tab first. */
	SUMMARY("Always Summary"),

	/** Always opens the automated Diagnostics Insights tab first. */
	INSIGHTS("Always Insights");

	private final String displayName;

	StatsDefaultTab(String displayName) {
		this.displayName = displayName;
	}

	/**
	 * Returns the human-readable label for UI menus and Preferences.
	 *
	 * @return display label
	 */
	public String getDisplayName() {
		return displayName;
	}

	/**
	 * Parses a serialized strategy token case-insensitively, defaulting to {@link #AUTO_ON_ALERTS}.
	 *
	 * @param name serialized enum name (may be {@code null})
	 * @return matching {@link StatsDefaultTab}, or {@link #AUTO_ON_ALERTS} if unrecognized
	 */
	public static StatsDefaultTab fromName(String name) {
		if (name == null || name.isBlank()) {
			return AUTO_ON_ALERTS;
		}
		try {
			return valueOf(name.trim().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException ex) {
			return AUTO_ON_ALERTS;
		}
	}

	@Override
	public String toString() {
		return displayName;
	}
}
