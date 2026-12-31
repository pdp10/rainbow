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

import java.util.LinkedList;
import org.rainbow.data.Configuration;
import org.rainbow.data.PeriodicWorkloadExpander;
import org.rainbow.data.State;
import org.rainbow.scheduler.RainbowICPPScheduler;
import org.rainbow.scheduler.RainbowNPCSScheduler;
import org.rainbow.scheduler.RainbowPIScheduler;
import org.rainbow.scheduler.RainbowSRPScheduler;
import org.rainbow.scheduler.RainbowScheduler;
import org.rainbow.scheduler.RainbowSmpScheduler;
import org.rainbow.scheduler.RainbowWindowsAutoBoostScheduler;
import org.rainbow.scheduler.Scheduler;
import org.rainbow.scheduler.SchedulerInvariants;

/**
 * Stores compressed simulation intervals supporting constant-time forward,
 * backward, and reset navigation without replicating state references per tick.
 *
 * @author Bertolin Stefano
 * @author Dalle Pezze Piero
 */
public class Evolution {

	private int currentTick = -1;
	private int intervalIndex = 0;
	private final int totalDuration;
	private final int[] intervalEndTicks;
	private final State[] intervalStates;
	private final Configuration effectiveConfiguration;

	/**
	 * Precomputes the complete simulation intervals for the supplied configuration,
	 * expanding periodic job templates when configured and selecting single-core or SMP execution.
	 *
	 * @param configuration validated simulation configuration
	 */
	public Evolution(Configuration configuration) {
		this.effectiveConfiguration = PeriodicWorkloadExpander.expandIfPeriodic(configuration);
		Scheduler scheduler = (effectiveConfiguration.getCpuCores() > 1)
				? new RainbowSmpScheduler(effectiveConfiguration)
				: switch (effectiveConfiguration.getConcurrencyProtocol()) {
					case ICPP -> new RainbowICPPScheduler(effectiveConfiguration);
					case PRIORITY_INHERITANCE -> new RainbowPIScheduler(effectiveConfiguration);
					case WINDOWS_AUTOBOOST -> new RainbowWindowsAutoBoostScheduler(effectiveConfiguration);
					case SRP -> new RainbowSRPScheduler(effectiveConfiguration);
					case NPCS -> new RainbowNPCSScheduler(effectiveConfiguration);
					case NONE -> new RainbowScheduler(effectiveConfiguration);
				};

		LinkedList<State> compressedHistory = scheduler.run();
		assert SchedulerInvariants.checkTrace(
				compressedHistory, effectiveConfiguration.getConcurrencyProtocol());
		int count = compressedHistory.size();
		this.intervalEndTicks = new int[count];
		this.intervalStates = new State[count];

		int cumulative = 0;
		int idx = 0;
		for (State state : compressedHistory) {
			cumulative += state.getDuration();
			intervalEndTicks[idx] = cumulative;
			intervalStates[idx] = state;
			idx++;
		}
		this.totalDuration = cumulative;
	}

	/**
	 * Returns the effective configuration simulated (with periodic expansion applied if enabled).
	 *
	 * @return effective simulation configuration
	 */
	public Configuration getEffectiveConfiguration() {
		return effectiveConfiguration;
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
		if (currentTick < totalDuration - 1) {
			currentTick++;
			while (intervalIndex < intervalStates.length - 1
					&& currentTick >= intervalEndTicks[intervalIndex]) {
				intervalIndex++;
			}
			return intervalStates[intervalIndex];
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
		while (intervalIndex > 0 && currentTick < intervalEndTicks[intervalIndex - 1]) {
			intervalIndex--;
		}
		return intervalStates[intervalIndex];
	}

	/**
	 * Returns the total number of ticks in the precomputed simulation.
	 *
	 * @return simulation duration in ticks
	 */
	public synchronized int getDuration() {
		return totalDuration;
	}

	/**
	 * Expands the precomputed compressed intervals into a tick-ordered list of states
	 * matching this exact simulation run without re-running the scheduler.
	 *
	 * @return list of {@link State} snapshots of length {@link #getDuration()}
	 */
	public synchronized java.util.List<State> expandAllStates() {
		java.util.ArrayList<State> all = new java.util.ArrayList<State>(totalDuration);
		int prevEnd = 0;
		for (int i = 0; i < intervalStates.length; i++) {
			State st = intervalStates[i];
			int end = intervalEndTicks[i];
			for (int t = prevEnd; t < end; t++) {
				all.add(st);
			}
			prevEnd = end;
		}
		return all;
	}
}
