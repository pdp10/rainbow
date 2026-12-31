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
 * Immutable table row model displaying a resource and its allocations/blocked waiters inside
 * {@link SimulationTables}.
 */
public final class ResourceTableRow {

	final String name;
	final String preemptive;
	final String multiplicity;
	final String ceiling;
	final String attributed;
	final String blocked;

	ResourceTableRow(String name, String preemptive, String multiplicity, String ceiling,
			String attributed, String blocked) {
		this.name = name;
		this.preemptive = preemptive;
		this.multiplicity = multiplicity;
		this.ceiling = ceiling;
		this.attributed = attributed;
		this.blocked = blocked;
	}
}
