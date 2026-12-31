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
 * Comparison dimension selector for {@link PolicyComparator}.
 */
public enum ComparisonMode {
	/** Compares all user-selectable CPU scheduling policies using current assignment and cores. */
	CPU_POLICIES("Compare CPU Scheduling Policies"),
	/** Compares all resource assignment policies using current CPU scheduler and protocol. */
	ASSIGNMENT_POLICIES("Compare Resource Assignment Policies"),
	/** Compares None, ICPP, PI, Windows AutoBoost, SRP, and NPCS lock protocols. */
	LOCK_PROTOCOLS("Compare Lock Protocols (ICPP / PI / AutoBoost / SRP / NPCS)"),
	/** Compares SMP scaling across 1, 2, 4, and 8 CPU cores. */
	SMP_SCALING("Compare Multi-Core Scaling (1, 2, 4, 8 Cores)");

	private final String label;

	ComparisonMode(String label) {
		this.label = label;
	}

	@Override
	public String toString() {
		return label;
	}
}
