/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006. E-mail: piero.dallepezze@gmail.com
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */
package org.rainbow.simulation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.rainbow.data.Configuration;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.SimulationTrace;
import org.rainbow.data.State;

/**
 * Executes a processes and resources simulation and notifies a
 * {@link SimulationListener} of state transitions and statistics.
 *
 * @author Stefano Bertolin
 * @author Dalle Pezze Piero
 */
public class Simulation {

	private final ArrayList<SimulatedProcess> executingProcesses;
	private final ArrayList<List<SimulatedProcess>> multiCoreTimeline;
	private final ArrayList<State> stateTimeline;
	private State currentState;
	private final SimulationListener listener;
	private final Evolution evolution;
	private int stepSize = 1;

	/**
	 * Creates a simulation playback controller backed by a precomputed or replayed
	 * immutable {@link SimulationTrace} without invoking any scheduler.
	 *
	 * @param trace    immutable simulation trace
	 * @param listener observer notified on state, timeline, and statistics updates,
	 *                 or {@code null} for headless runs
	 * @throws IllegalArgumentException if {@code trace} is {@code null}
	 */
	public Simulation(SimulationTrace trace, SimulationListener listener) {
		this.listener = listener;
		this.currentState = null;
		this.executingProcesses = new ArrayList<>();
		this.multiCoreTimeline = new ArrayList<List<SimulatedProcess>>();
		this.stateTimeline = new ArrayList<>();
		this.evolution = new Evolution(trace);
	}

	/**
	 * Executes {@code configuration} via {@link SimulationEngine#execute(Configuration)} and
	 * creates a simulation controller for the resulting trace and optional observer.
	 *
	 * @param configuration simulation configuration
	 * @param listener      observer notified on state, timeline, and statistics updates,
	 *                      or {@code null} for headless runs
	 */
	public Simulation(Configuration configuration, SimulationListener listener) {
		this(SimulationEngine.execute(configuration), listener);
	}

	/**
	 * Returns the underlying immutable {@link SimulationTrace}.
	 *
	 * @return immutable simulation trace
	 */
	public SimulationTrace getTrace() {
		return evolution.getTrace();
	}

	/**
	 * Returns the original input configuration associated with this simulation.
	 *
	 * @return input configuration
	 */
	public Configuration getConfiguration() {
		return evolution.getConfiguration();
	}

	/**
	 * Returns whether this simulation is replaying a pre-recorded external trace rather
	 * than one generated live by a scheduler.
	 *
	 * @return {@code true} if backed by a replayed trace
	 */
	public boolean isReplayed() {
		return evolution.getTrace().isReplayed();
	}

	/**
	 * Returns the effective configuration simulated (with periodic job expansion applied when configured).
	 *
	 * @return effective simulation configuration
	 */
	public Configuration getEffectiveConfiguration() {
		return evolution.getEffectiveConfiguration();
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
				multiCoreTimeline.add(nextState.getRunningProcesses());
				stateTimeline.add(nextState);
				if (listener != null) {
					listener.onRunningTimelineUpdated(Collections.unmodifiableList(executingProcesses));
					listener.onMultiCoreTimelineUpdated(Collections.unmodifiableList(multiCoreTimeline));
					listener.onStateTimelineUpdated(Collections.unmodifiableList(stateTimeline));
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
				multiCoreTimeline.clear();
				stateTimeline.clear();
				currentState = null;
				canContinue = false;
			} else {
				executingProcesses.remove(executingProcesses.size() - 1);
				if (!multiCoreTimeline.isEmpty()) {
					multiCoreTimeline.remove(multiCoreTimeline.size() - 1);
				}
				if (!stateTimeline.isEmpty()) {
					stateTimeline.remove(stateTimeline.size() - 1);
				}
				if (listener != null) {
					listener.onRunningTimelineUpdated(Collections.unmodifiableList(executingProcesses));
					listener.onMultiCoreTimelineUpdated(Collections.unmodifiableList(multiCoreTimeline));
					listener.onStateTimelineUpdated(Collections.unmodifiableList(stateTimeline));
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
		multiCoreTimeline.clear();
		stateTimeline.clear();
		currentState = null;
		if (listener != null) {
			listener.onSimulationReset();
		}
	}

	/**
	 * Seeks deterministically to {@code targetTick} (clamped to {@code 0..getDuration()})
	 * and notifies listeners once with the resulting timeline and active state.
	 *
	 * @param targetTick desired tick index
	 */
	public void seekToTick(int targetTick) {
		int clamped = Math.max(0, Math.min(targetTick, evolution.getDuration()));
		evolution.start();
		executingProcesses.clear();
		multiCoreTimeline.clear();
		stateTimeline.clear();
		currentState = null;
		if (clamped == 0) {
			if (listener != null) {
				listener.onSimulationReset();
			}
			return;
		}
		State lastState = null;
		for (int i = 0; i < clamped; i++) {
			State nextState = evolution.forward();
			if (nextState == null) {
				break;
			}
			executingProcesses.add(nextState.getRunning());
			multiCoreTimeline.add(nextState.getRunningProcesses());
			stateTimeline.add(nextState);
			lastState = nextState;
		}
		currentState = lastState;
		if (listener != null) {
			if (lastState != null) {
				listener.onStateChanged(lastState);
			}
			listener.onRunningTimelineUpdated(Collections.unmodifiableList(executingProcesses));
			listener.onMultiCoreTimelineUpdated(Collections.unmodifiableList(multiCoreTimeline));
			listener.onStateTimelineUpdated(Collections.unmodifiableList(stateTimeline));
			if (executingProcesses.size() >= evolution.getDuration()) {
				listener.onSimulationTerminated();
			}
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
			multiCoreTimeline.add(nextState.getRunningProcesses());
			stateTimeline.add(nextState);
			lastState = nextState;
			nextState = evolution.forward();
		}
		if (lastState != null) {
			currentState = lastState;
			if (listener != null) {
				listener.onStateChanged(lastState);
				listener.onRunningTimelineUpdated(Collections.unmodifiableList(executingProcesses));
				listener.onMultiCoreTimelineUpdated(Collections.unmodifiableList(multiCoreTimeline));
				listener.onStateTimelineUpdated(Collections.unmodifiableList(stateTimeline));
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
		if (listener == null || executingProcesses.isEmpty()) {
			return;
		}
		listener.onStatisticsUpdated(computeStatistics());
	}

	/**
	 * Computes and returns statistics up to the current execution point without requiring a UI listener.
	 *
	 * @return computed {@link Statistics}, or an empty statistics snapshot before tick 0
	 */
	public Statistics computeStatistics() {
		boolean atEnd = executingProcesses.size() == evolution.getDuration() && !executingProcesses.isEmpty();
		int activeEnd = atEnd ? executingProcesses.size() - 1 : executingProcesses.size();
		if (activeEnd == 0) {
			return new Statistics(currentState, Collections.emptyList());
		}
		List<State> activeStates = stateTimeline.subList(0, Math.min(activeEnd, stateTimeline.size()));
		if (evolution.getEffectiveConfiguration().getCpuCores() > 1) {
			return Statistics.fromMultiCoreTimeline(currentState, multiCoreTimeline.subList(0, activeEnd), activeStates);
		}
		return new Statistics(currentState, executingProcesses.subList(0, activeEnd), activeStates);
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

	/**
	 * Returns the full precomputed tick-by-tick state trace for this exact simulation run.
	 *
	 * @return unmodifiable list of {@link State} snapshots covering ticks {@code 0..getDuration()-1}
	 */
	public List<State> getFullStateTrace() {
		return evolution.expandAllStates();
	}
}
