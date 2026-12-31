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
 *
 * You should have received a copy of the GNU General Public License along
 * with this program; if not, write to the Free Software Foundation, Inc.,
 * 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301 USA.
 */
package org.rainbow.simulation;

import java.util.List;
import org.rainbow.data.Configuration;
import org.rainbow.data.SimulationTrace;
import org.rainbow.data.State;

/**
 * Stateful playback cursor over an immutable {@link SimulationTrace}, supporting constant-time
 * forward, backward, and reset navigation without replicating state references per tick or
 * coupling navigation directly to scheduler implementations.
 *
 * @author Bertolin Stefano
 * @author Dalle Pezze Piero
 */
public class Evolution {

	private final SimulationTrace trace;
	private int currentTick = -1;
	private int intervalIndex = 0;

	/**
	 * Creates a playback cursor over a precomputed or replayed immutable {@link SimulationTrace}.
	 *
	 * @param trace immutable simulation trace
	 * @throws IllegalArgumentException if {@code trace} is {@code null}
	 */
	public Evolution(SimulationTrace trace) {
		if (trace == null) {
			throw new IllegalArgumentException("trace must not be null");
		}
		this.trace = trace;
	}

	/**
	 * Executes {@code configuration} via {@link SimulationEngine#execute(Configuration)} and
	 * wraps the resulting immutable {@link SimulationTrace}.
	 *
	 * @param configuration validated simulation configuration
	 */
	public Evolution(Configuration configuration) {
		this(SimulationEngine.execute(configuration));
	}

	/**
	 * Returns the underlying immutable {@link SimulationTrace}.
	 *
	 * @return immutable simulation trace
	 */
	public SimulationTrace getTrace() {
		return trace;
	}

	/**
	 * Returns the original input configuration associated with the trace.
	 *
	 * @return input configuration
	 */
	public Configuration getConfiguration() {
		return trace.getConfiguration();
	}

	/**
	 * Returns the effective configuration simulated (with periodic expansion applied if enabled).
	 *
	 * @return effective simulation configuration
	 */
	public Configuration getEffectiveConfiguration() {
		return trace.getEffectiveConfiguration();
	}

	/**
	 * Resets the cursor back to the initial state before tick 0.
	 */
	public synchronized void start() {
		currentTick = -1;
		intervalIndex = 0;
	}

	/**
	 * Advances the simulation cursor by one tick.
	 *
	 * @return the {@link State} at the new tick, or {@code null} if the simulation has ended
	 */
	public synchronized State forward() {
		if (currentTick < trace.getTotalDuration() - 1) {
			currentTick++;
			while (intervalIndex < trace.getIntervalCount() - 1
					&& currentTick >= trace.getIntervalEndTick(intervalIndex)) {
				intervalIndex++;
			}
			return trace.getInterval(intervalIndex);
		}
		return null;
	}

	/**
	 * Steps the simulation cursor backward by one tick.
	 *
	 * @return the {@link State} at the preceding tick, or {@code null} if at the initial state
	 */
	public synchronized State backward() {
		if (currentTick <= 0) {
			currentTick = -1;
			intervalIndex = 0;
			return null;
		}
		currentTick--;
		while (intervalIndex > 0 && currentTick < trace.getIntervalEndTick(intervalIndex - 1)) {
			intervalIndex--;
		}
		return trace.getInterval(intervalIndex);
	}

	/**
	 * Returns the total number of ticks in the trace.
	 *
	 * @return simulation duration in ticks
	 */
	public synchronized int getDuration() {
		return trace.getTotalDuration();
	}

	/**
	 * Returns an immutable, {@code O(1)}-memory tick-ordered list of states matching this exact
	 * simulation run without re-running the scheduler.
	 *
	 * @return unmodifiable list of {@link State} snapshots of length {@link #getDuration()}
	 */
	public synchronized List<State> expandAllStates() {
		return trace.expandAllTicks();
	}
}
