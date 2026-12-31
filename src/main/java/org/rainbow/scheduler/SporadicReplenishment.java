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
package org.rainbow.scheduler;

/**
 * Pending POSIX sporadic server capacity replenishment event scheduled for
 * {@link SporadicServerScheduling}.
 */
final class SporadicReplenishment {

	/** Simulation tick at which budget becomes available again. */
	final int releaseTick;

	/** Number of capacity ticks to restore. */
	final int amount;

	SporadicReplenishment(int releaseTick, int amount) {
		this.releaseTick = releaseTick;
		this.amount = amount;
	}
}
