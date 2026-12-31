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
 * Presentation mode for the Resource Allocation Graph view.
 */
public enum RagViewMode {
	/** Adaptive auto-fit bipartite Resource-Process diagram with Bézier arrows. */
	GRAPH,
	/** Compact lock-centric contention cards showing holders and ordered wait queues. */
	CARDS,
	/** Lockstat-style Top-K contention profiler with on-demand hotspot and deadlock subgraph extraction. */
	PROFILER;

	/**
	 * Parses a mode token safely, defaulting to {@link #CARDS}.
	 *
	 * @param raw string value
	 * @return parsed {@link RagViewMode}
	 */
	public static RagViewMode fromName(String raw) {
		if (raw == null || raw.isBlank()) {
			return CARDS;
		}
		try {
			return RagViewMode.valueOf(raw.trim().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException ignored) {
			return CARDS;
		}
	}
}
