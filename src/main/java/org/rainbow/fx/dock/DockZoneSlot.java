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
package org.rainbow.fx.dock;

/**
 * Default quadrant slot where a {@link DockableView} is initially docked inside a {@link DockWorkspace}.
 */
public enum DockZoneSlot {
	/** Top-left dock quadrant. */
	TOP_LEFT,
	/** Top-right dock quadrant. */
	TOP_RIGHT,
	/** Bottom-left dock quadrant. */
	BOTTOM_LEFT,
	/** Bottom-right dock quadrant. */
	BOTTOM_RIGHT
}
