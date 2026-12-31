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
package org.rainbow.data;

import java.util.AbstractList;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.RandomAccess;

/**
 * Immutable, {@code O(1)}-memory random-access tick-ordered view over a compressed
 * {@link SimulationTrace}.
 */
final class ExpandedTickList extends AbstractList<State> implements RandomAccess {

	private final SimulationTrace trace;

	ExpandedTickList(SimulationTrace trace) {
		this.trace = trace;
	}

	@Override
	public State get(int index) {
		return trace.getStateAtTick(index);
	}

	@Override
	public int size() {
		return trace.getTotalDuration();
	}

	@Override
	public Iterator<State> iterator() {
		return new Iterator<State>() {
			private int tick = 0;
			private int intervalIdx = 0;
			private final int total = trace.getTotalDuration();
			private final int intervalCount = trace.getIntervalCount();

			@Override
			public boolean hasNext() {
				return tick < total;
			}

			@Override
			public State next() {
				if (tick >= total) {
					throw new NoSuchElementException();
				}
				while (intervalIdx < intervalCount - 1
						&& tick >= trace.getIntervalEndTick(intervalIdx)) {
					intervalIdx++;
				}
				tick++;
				return trace.getInterval(intervalIdx);
			}
		};
	}
}
