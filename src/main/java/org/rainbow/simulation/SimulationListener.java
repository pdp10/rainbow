package org.rainbow.simulation;

import java.util.LinkedList;
import org.rainbow.data.SimulatedProcess;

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
	 * @param executed per-tick sequence of executing processes (null for idle ticks)
	 */
	void onRunningTimelineUpdated(LinkedList<SimulatedProcess> executed);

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
