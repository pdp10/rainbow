/*
 * Rainbow - A simulator for process scheduling algorithms
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */
package org.rainbow.simulation;

import java.util.List;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;

/**
 * Observer notified of simulation progress and state changes without coupling
 * the simulation engine to a specific UI toolkit.
 */
public interface SimulationListener {

	/**
	 * Called when the simulation is reset to its initial state.
	 */
	void onSimulationReset();

	/**
	 * Called when the active scheduler state changes.
	 *
	 * @param state the current discrete state
	 */
	void onStateChanged(State state);

	/**
	 * Called when the running-process timeline advances or rewinds.
	 *
	 * @param executed per-tick sequence of executing processes (entries may be {@code null} for idle ticks)
	 */
	void onRunningTimelineUpdated(List<SimulatedProcess> executed);

	/**
	 * Optional multi-core callback delivering per-tick lists of processes executing across all cores.
	 *
	 * @param perTickRunning tick-ordered list of per-core running process lists
	 */
	default void onMultiCoreTimelineUpdated(List<List<SimulatedProcess>> perTickRunning) {
	}

	/**
	 * Optional callback delivering the discrete {@link State} snapshot entered at each executed tick.
	 *
	 * @param states tick-ordered list of simulation states
	 */
	default void onStateTimelineUpdated(List<State> states) {
	}

	/**
	 * Called when statistics are computed for the current point in the simulation.
	 *
	 * @param statistics computed simulation and per-process statistics
	 */
	void onStatisticsUpdated(Statistics statistics);

	/**
	 * Called when the simulation reaches its final state.
	 */
	void onSimulationTerminated();
}
