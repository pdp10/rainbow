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

/**
 * Executes a processes and resources simulation and notifies a
 * {@link SimulationListener} of state transitions and statistics.
 *
 * @author Stefano Bertolin
 * @author Dalle Pezze Piero
 */
public class Simulation {

	private final LinkedList<SimulatedProcess> executingProcesses;
	private State currentState;
	private final SimulationListener listener;
	private final Evolution evolution;
	private int stepSize = 1;

	/**
	 * Creates a simulation controller for the given configuration and optional observer.
	 *
	 * @param configuration simulation configuration
	 * @param listener      observer notified on state, timeline, and statistics updates,
	 *                      or {@code null} for headless runs
	 */
	public Simulation(Configuration configuration, SimulationListener listener) {
		this.listener = listener;
		this.currentState = null;
		this.executingProcesses = new LinkedList<SimulatedProcess>();
		this.evolution = new Evolution(configuration);
	}

	/**
	 * Returns the number of ticks advanced or rewound per step.
	 *
	 * @return step size in ticks (at least {@code 1})
	 */
	public int getStepSize() {
		return stepSize;
	}

	/**
	 * Sets the number of ticks moved per {@link #forward()} or {@link #backward()} call.
	 *
	 * @param stepSize desired step size (clamped to a minimum of {@code 1})
	 */
	public void setStepSize(int stepSize) {
		this.stepSize = Math.max(1, stepSize);
	}

	/**
	 * Advances the simulation by up to {@link #getStepSize()} ticks.
	 *
	 * @return {@code true} if more ticks remain, or {@code false} if termination was reached
	 */
	public boolean forward() {
		boolean canContinue = true;
		for (int i = 0; i < stepSize && canContinue; i++) {
			State nextState = evolution.forward();
			if (nextState == null) {
				if (listener != null) {
					listener.onSimulationTerminated();
				}
				canContinue = false;
			} else {
				executingProcesses.add(nextState.getRunning());
				if (listener != null) {
					listener.onRunningTimelineUpdated(executingProcesses);
				}
				if (currentState != nextState) {
					currentState = nextState;
					if (listener != null) {
						listener.onStateChanged(nextState);
					}
				}
				if (executingProcesses.size() == evolution.getDuration()) {
					if (listener != null) {
						listener.onSimulationTerminated();
					}
					canContinue = false;
				}
			}
		}
		return canContinue;
	}

	/**
	 * Rewinds the simulation by up to {@link #getStepSize()} ticks.
	 *
	 * @return {@code true} if the simulation remains past the initial state, or
	 *         {@code false} if it returned to the initial state
	 */
	public boolean backward() {
		boolean canContinue = true;
		for (int i = 0; i < stepSize && canContinue; i++) {
			State previousState = evolution.backward();
			if (previousState == null) {
				executingProcesses.clear();
				currentState = null;
				canContinue = false;
			} else {
				executingProcesses.removeLast();
				if (listener != null) {
					listener.onRunningTimelineUpdated(executingProcesses);
				}
				if (currentState != previousState) {
					currentState = previousState;
					if (listener != null) {
						listener.onStateChanged(previousState);
					}
				}
			}
		}
		return canContinue;
	}

	/**
	 * Resets the simulation to its initial state at tick 0 and notifies the listener.
	 */
	public void start() {
		evolution.start();
		executingProcesses.clear();
		currentState = null;
		if (listener != null) {
			listener.onSimulationReset();
		}
	}

	/**
	 * Fast-forwards directly to the final state of the simulation.
	 */
	public void end() {
		State lastState = null;
		State nextState = evolution.forward();
		while (nextState != null) {
			executingProcesses.add(nextState.getRunning());
			lastState = nextState;
			nextState = evolution.forward();
		}
		if (lastState != null) {
			currentState = lastState;
			if (listener != null) {
				listener.onStateChanged(lastState);
				listener.onRunningTimelineUpdated(executingProcesses);
			}
		}
		if (listener != null) {
			listener.onSimulationTerminated();
		}
	}

	/**
	 * Computes statistics up to the current tick and notifies the registered listener.
	 */
	public void statistics() {
		if (listener == null) {
			return;
		}
		if (executingProcesses.size() == evolution.getDuration()
				&& !executingProcesses.isEmpty()) {
			LinkedList<SimulatedProcess> activeTimeline = new LinkedList<SimulatedProcess>(
					executingProcesses);
			activeTimeline.removeLast();
			listener.onStatisticsUpdated(new Statistics(currentState, activeTimeline));
		} else if (!executingProcesses.isEmpty()) {
			listener.onStatisticsUpdated(new Statistics(currentState, executingProcesses));
		}
	}

	/**
	 * Returns the total simulation duration in ticks.
	 *
	 * @return total ticks in the simulation
	 */
	public int getDuration() {
		return evolution.getDuration();
	}

	/**
	 * Returns the number of ticks executed so far.
	 *
	 * @return current simulation tick ({@code 0..getDuration()})
	 */
	public int getCurrentTick() {
		return executingProcesses.size();
	}

	/**
	 * Returns the most recently entered simulation state snapshot.
	 *
	 * @return current {@link State}, or {@code null} when at the initial state
	 */
	public State getCurrentState() {
		return currentState;
	}
}
