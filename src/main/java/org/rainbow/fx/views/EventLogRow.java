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
 * Immutable trace row representing a single simulation tick in {@link EventLogPane}.
 *
 * @param tick          simulation time tick
 * @param running       running process label (or idle marker)
 * @param flags         formatted alert/event flag summary
 * @param reason        human-readable scheduler decision explanation
 * @param contextSwitch whether a context switch occurred on this tick
 * @param priorityBoost whether a priority inheritance/ceiling boost occurred
 * @param icppViolation whether an ICPP ceiling violation occurred
 * @param deadlineMiss  whether a real-time deadline miss occurred
 * @param deadlock      whether deadlock was detected on this tick
 */
public record EventLogRow(
		int tick,
		String running,
		String flags,
		String reason,
		boolean contextSwitch,
		boolean priorityBoost,
		boolean icppViolation,
		boolean deadlineMiss,
		boolean deadlock) {
}
