/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006. E-mail: piero.dallepezze@gmail.com
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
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

import java.util.*;
import org.rainbow.data.*;
import org.rainbow.scheduler.*;

/**
 * Stores all per-tick states of a simulation and supports forward, backward,
 * and reset navigation.
 *
 * @author Bertolin Stefano
 * @author Dalle Pezze Piero
 */
public class Evolution {

	private int currentTick = -1;
	private final int totalDuration;
	private final ArrayList<State> history;

	/**
	 * Precomputes the complete tick-by-tick simulation timeline for the supplied configuration.
	 *
	 * @param configuration validated simulation configuration
	 */
	public Evolution(Configuration configuration) {
		history = new ArrayList<State>();
		Scheduler scheduler = configuration.isICPP()
				? new RainbowICPPScheduler(configuration)
				: new RainbowScheduler(configuration);

		LinkedList<State> compressedHistory = scheduler.run();
		for (State state : compressedHistory) {
			for (int tick = 0; tick < state.getDuration(); tick++) {
				history.add(state);
			}
		}
		totalDuration = history.size();
	}

	/**
	 * Resets the cursor back to the initial state before tick 0.
	 */
	public synchronized void start() {
		currentTick = -1;
	}

	/**
	 * Advances the simulation cursor by one tick.
	 *
	 * @return the {@link State} at the new tick, or {@code null} if the simulation has ended
	 */
	public synchronized State forward() {
		if (currentTick < totalDuration - 1) {
			currentTick++;
			return history.get(currentTick);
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
			return null;
		}
		currentTick--;
		return history.get(currentTick);
	}

	/**
	 * Returns the total number of ticks in the precomputed simulation.
	 *
	 * @return simulation duration in ticks
	 */
	public synchronized int getDuration() {
		return totalDuration;
	}
}
