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

	public Simulation(Configuration configuration, SimulationListener listener) {
		this.listener = listener;
		this.currentState = null;
		this.executingProcesses = new LinkedList<SimulatedProcess>();
		this.evolution = new Evolution(configuration);
	}

	public int getStepSize() {
		return stepSize;
	}

	public void setStepSize(int stepSize) {
		this.stepSize = Math.max(1, stepSize);
	}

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

	public void start() {
		evolution.start();
		executingProcesses.clear();
		currentState = null;
		if (listener != null) {
			listener.onSimulationReset();
		}
	}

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

	public int getDuration() {
		return evolution.getDuration();
	}

	public int getCurrentTick() {
		return executingProcesses.size();
	}

	public State getCurrentState() {
		return currentState;
	}
}
