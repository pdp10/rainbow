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

import java.util.List;
import java.util.Set;

/**
 * Deadlock cycle analysis result used by {@link ResourcesGraphPane} to highlight circular-wait
 * nodes, edges, and trail banners.
 */
record ResourceCycleAnalysis(Set<String> cycleNodes, Set<String> cycleEdges, List<String> cycleTrail) {

	static final ResourceCycleAnalysis EMPTY = new ResourceCycleAnalysis(Set.of(), Set.of(), List.of());
}
