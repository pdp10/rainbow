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
 *
 *
 * File: Simulation.java
 * Package: simulation
 * Author: Stefano Bertolin, Piero Dalle Pezze
 * Date: 28/01/2006
 * Version: 1.4
 */
package org.rainbow.simulation;

import java.util.*;
import org.rainbow.data.*;

/**
 * Executes a processes and resources simulation and notifies a
 * {@link SimulationListener} of state transitions and statistics.
 *
 * @author Stefano Bertolin
 * @author Dalle Pezze Piero
 * @version 1.4
 */
public class Simulation {

	/**
	 * For each tick, the running process (or null when CPU is idle).
	 */
	private LinkedList<SimulatedProcess> executingProcesses;

	/**
	 * The current simulation state.
	 */
	private State now;

	/**
	 * Listener notified of UI/state updates.
	 */
	private SimulationListener listener;

	/**
	 * The simulation state history.
	 */
	private Evolution evolution;

	/**
	 * The number of ticks per forward/backward step.
	 */
	private int delay = 1;

	/**
	 * Creates a simulation of processes.
	 *
	 * @param conf     the user configuration
	 * @param listener optional listener for simulation events
	 */
	public Simulation(Configuration conf, SimulationListener listener) {
		this.listener = listener;
		this.now = null;
		this.executingProcesses = new LinkedList<SimulatedProcess>();
		this.evolution = new Evolution(conf);
	}

	public int getDelay() {
		return delay;
	}

	public void setDelay(int delay) {
		this.delay = Math.max(1, delay);
	}

	/**
	 * Moves the simulation forward by up to {@code delay} ticks.
	 *
	 * @return true if the simulation has not yet reached the end, false otherwise
	 */
	public boolean forward() {
		boolean carryon = true;
		for (int i = 0; i < delay && carryon; i++) {
			State next = evolution.forward();
			if (next == null) {
				if (listener != null) {
					listener.onSimulationTerminated();
				}
				carryon = false;
			} else {
				executingProcesses.add(next.getRunning());
				if (listener != null) {
					listener.onRunningTimelineUpdated(executingProcesses);
				}
				if (now != next) {
					now = next;
					if (listener != null) {
						listener.onStateChanged(next);
					}
				}
				if (executingProcesses.size() == evolution.getDuration()) {
					if (listener != null) {
						listener.onSimulationTerminated();
					}
					carryon = false;
				}
			}
		}
		return carryon;
	}

	/**
	 * Moves the simulation backward by up to {@code delay} ticks.
	 *
	 * @return true if a previous state exists, false if the simulation is back at start
	 */
	public boolean backward() {
		boolean carryon = true;
		for (int i = 0; i < delay && carryon; i++) {
			State previous = evolution.backward();
			if (previous == null) {
				executingProcesses.clear();
				now = null;
				carryon = false;
			} else {
				executingProcesses.removeLast();
				if (listener != null) {
					listener.onRunningTimelineUpdated(executingProcesses);
				}
				if (now != previous) {
					now = previous;
					if (listener != null) {
						listener.onStateChanged(previous);
					}
				}
			}
		}
		return carryon;
	}

	/**
	 * Resets the simulation to its initial state.
	 */
	public void start() {
		evolution.start();
		executingProcesses.clear();
		now = null;
		if (listener != null) {
			listener.onSimulationReset();
		}
	}

	/**
	 * Advances the simulation to the final state.
	 */
	public void end() {
		State j = null, i = evolution.forward();
		while (i != null) {
			executingProcesses.add(i.getRunning());
			j = i;
			i = evolution.forward();
		}
		if (j != null) {
			now = j;
			if (listener != null) {
				listener.onStateChanged(j);
				listener.onRunningTimelineUpdated(executingProcesses);
			}
		}
		if (listener != null) {
			listener.onSimulationTerminated();
		}
	}

	/**
	 * Computes statistics up to the current simulation tick and notifies the listener.
	 */
	public void statistics() {
		if (listener == null) {
			return;
		}
		if (executingProcesses.size() == evolution.getDuration()
				&& !executingProcesses.isEmpty()) {
			LinkedList<SimulatedProcess> last = new LinkedList<SimulatedProcess>(
					executingProcesses);
			last.removeLast();
			listener.onStatisticsUpdated(new Statistics(now, last));
		} else if (!executingProcesses.isEmpty()) {
			listener.onStatisticsUpdated(new Statistics(now, executingProcesses));
		}
	}

	public int getDuration() {
		return evolution.getDuration();
	}

	public int getCurrentTick() {
		return executingProcesses.size();
	}

	public State getCurrentState() {
		return now;
	}
}
