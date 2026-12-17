/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */
package org.rainbow.data;

import java.util.Locale;

/**
 * Per-process Linux kernel scheduling class used by unified Linux schedulers and
 * configuration metadata.
 */
public enum SchedulingClass {

	/** Derives class automatically from policy or priority range. */
	AUTO("Auto"),
	/** Standard fair-sharing interactive task ({@code SCHED_OTHER} / CFS / EEVDF). */
	OTHER("SCHED_OTHER"),
	/** CPU-intensive throughput task ({@code SCHED_BATCH}). */
	BATCH("SCHED_BATCH"),
	/** Low-priority background task running only when nothing else is runnable ({@code SCHED_IDLE}). */
	IDLE("SCHED_IDLE"),
	/** Real-time FIFO fixed-priority task ({@code SCHED_FIFO}). */
	FIFO("SCHED_FIFO"),
	/** Real-time Round-Robin fixed-priority task ({@code SCHED_RR}). */
	RR("SCHED_RR"),
	/** Earliest-Deadline-First task ({@code SCHED_DEADLINE}). */
	DEADLINE("SCHED_DEADLINE");

	private final String displayName;

	SchedulingClass(String displayName) {
		this.displayName = displayName;
	}

	/**
	 * Returns the canonical Linux scheduling class label (for example {@code SCHED_OTHER}).
	 *
	 * @return display and YAML label
	 */
	public String getDisplayName() {
		return displayName;
	}

	/**
	 * Parses a scheduling class name or enum identifier, defaulting to {@link #AUTO}.
	 *
	 * @param value scheduling class string
	 * @return resolved {@link SchedulingClass}
	 */
	public static SchedulingClass fromName(String value) {
		if (value == null || value.isBlank()) {
			return AUTO;
		}
		String upper = value.trim().toUpperCase(Locale.ROOT);
		if (upper.startsWith("SCHED_")) {
			upper = upper.substring("SCHED_".length());
		}
		for (SchedulingClass sc : values()) {
			if (sc.name().equals(upper) || sc.displayName.equalsIgnoreCase(value.trim())) {
				return sc;
			}
		}
		return AUTO;
	}

	@Override
	public String toString() {
		return displayName;
	}
}
