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
 * Immutable diagnostic finding produced by {@link DiagnosticsAnalyzer#analyze(org.rainbow.data.Configuration, java.util.List, Statistics)}.
 *
 * @param severity       finding severity level
 * @param category       short domain category (e.g., {@code Deadlock}, {@code Priority Inversion})
 * @param title          concise finding summary
 * @param explanation    detailed root-cause description with actors and tick intervals
 * @param recommendation actionable next step (e.g., switching to ICPP or EDF)
 * @param jumpTick       relevant simulation tick to jump to, or {@code -1} if aggregate
 */
public record DiagnosticFinding(
		DiagnosticSeverity severity,
		String category,
		String title,
		String explanation,
		String recommendation,
		int jumpTick) {
}
