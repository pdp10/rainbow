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

import org.rainbow.data.Configuration;
import org.rainbow.data.PeriodicWorkloadExpander;
import org.rainbow.data.SimulationTrace;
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
 * Stateless execution facade that selects the appropriate single-core or SMP discrete-event
 * {@link Scheduler} for a {@link Configuration}, expands periodic workloads when configured,
 * verifies runtime scheduler invariants, and produces an immutable {@link SimulationTrace}.
 */
public final class SimulationEngine {

	private SimulationEngine() {
	}

	/**
	 * Executes {@code configuration} to completion and returns its immutable, compressed
	 * {@link SimulationTrace}.
	 *
	 * @param configuration validated simulation configuration
	 * @return immutable {@link SimulationTrace}
	 * @throws IllegalArgumentException if {@code configuration} is {@code null}
	 */
	public static SimulationTrace execute(Configuration configuration) {
		if (configuration == null) {
			throw new IllegalArgumentException("configuration must not be null");
		}
		Configuration effectiveConfiguration = PeriodicWorkloadExpander.expandIfPeriodic(configuration);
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

		SimulationTrace rawTrace = scheduler.run();
		SimulationTrace trace = (configuration == effectiveConfiguration)
				? rawTrace
				: SimulationTrace.of(configuration, effectiveConfiguration, rawTrace.getIntervals());
		assert SchedulerInvariants.checkTrace(trace);
		return trace;
	}
}
