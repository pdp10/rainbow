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
 * Immutable table row model displaying a process and its runtime status inside {@link SimulationTables}.
 */
public final class ProcessTableRow {

	final String name;
	final String activationTime;
	final String executionTime;
	final String progress;
	final String priority;
	final String schedClass;
	final String state;

	ProcessTableRow(String name, String activationTime, String executionTime,
			String progress, String priority, String schedClass, String state) {
		this.name = name;
		this.activationTime = activationTime;
		this.executionTime = executionTime;
		this.progress = progress;
		this.priority = priority;
		this.schedClass = schedClass;
		this.state = state;
	}
}
