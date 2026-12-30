/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */
package org.rainbow.scheduler;

import java.util.HashMap;
import java.util.LinkedList;
import java.util.Map;
import org.rainbow.data.Access;
import org.rainbow.data.Configuration;
import org.rainbow.data.NoPreemptiveResource;
import org.rainbow.data.PCB;
import org.rainbow.data.Resource;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;

/**
 * Discrete-event scheduler implementing Baker's <b>Stack Resource Policy (SRP)</b>
 * for hard real-time systems (EDF, RMS, DMS, LLF, and fixed-priority policies,
 * including multi-unit non-preemptive resources).
 * <p>
 * Each process receives a static preemption level (inversely proportional to relative
 * deadline under EDF/DMS/LLF, inversely proportional to period under RMS, or equal to
 * base priority under fixed-priority schedulers). Each non-preemptive resource has a
 * ceiling equal to the maximum preemption level of any process accessing it. When a
 * resource has no free units remaining, the system ceiling rises to its ceiling and
 * blocks preemption by any arriving process whose preemption level does not strictly
 * exceed the system ceiling—guaranteeing deadlock freedom and at most single blocking.
 */
public class RainbowSRPScheduler extends RainbowScheduler {

	private static final int DEADLINE_LEVEL_BASE = 100_000;

	private final Map<Resource, Integer> resourceCeilings = new HashMap<Resource, Integer>();
	private boolean srpBlockingActive = false;

	/**
	 * Creates a discrete-event scheduler enforcing Baker's Stack Resource Policy.
	 *
	 * @param configuration validated simulation configuration
	 */
	public RainbowSRPScheduler(Configuration configuration) {
		super(configuration);
		computeStaticResourceCeilings(configuration);
	}

	private void computeStaticResourceCeilings(Configuration configuration) {
		if (configuration.getResources() == null) {
			return;
		}
		for (Resource res : configuration.getResources()) {
			if (!(res instanceof NoPreemptiveResource npr)) {
				continue;
			}
			int maxLevel = Integer.MIN_VALUE;
			if (configuration.getProcesses() != null) {
				for (SimulatedProcess proc : configuration.getProcesses()) {
					for (Access acc : proc.getAccessesList()) {
						if (res.equals(acc.getResource())) {
							int level = preemptionLevelOf(proc);
							if (level > maxLevel) {
								maxLevel = level;
							}
						}
					}
				}
			}
			if (maxLevel == Integer.MIN_VALUE) {
				maxLevel = npr.getCeilingPriority();
			}
			resourceCeilings.put(res, Integer.valueOf(maxLevel));
		}
	}

	/**
	 * Computes the static SRP preemption level for {@code proc} matching the active
	 * scheduling policy family (EDF/DMS/LLF by inverse relative deadline, RMS by inverse
	 * period, or fixed-priority by base priority).
	 *
	 * @param proc simulated process
	 * @return static preemption level (larger value = higher preemption level)
	 */
	protected int preemptionLevelOf(SimulatedProcess proc) {
		if (proc == null) {
			return Integer.MIN_VALUE;
		}
		if (schedulingPolicy instanceof LinuxDeadlineScheduling
				|| schedulingPolicy instanceof DeadlineMonotonicScheduling
				|| schedulingPolicy instanceof LeastLaxityFirstScheduling) {
			if (proc.hasExplicitDeadline()) {
				return DEADLINE_LEVEL_BASE - proc.getRelativeDeadline();
			}
			return proc.getInitialPriority();
		}
		if (schedulingPolicy instanceof RateMonotonicScheduling) {
			if (proc.getPeriod() > 0) {
				return DEADLINE_LEVEL_BASE - proc.getPeriod();
			}
			return proc.getInitialPriority();
		}
		return proc.getInitialPriority();
	}

	/**
	 * Computes the current dynamic SRP system ceiling across all saturated non-preemptive resources.
	 *
	 * @return active system ceiling, or {@link Integer#MIN_VALUE} when no resource ceiling applies
	 */
	protected int currentSystemCeiling() {
		int systemCeiling = Integer.MIN_VALUE;
		if (availableResources == null) {
			return systemCeiling;
		}
		for (Resource res : availableResources) {
			if (!(res instanceof NoPreemptiveResource)) {
				continue;
			}
			LinkedList<PCB> holders = currentAttribution.get(res);
			int heldCount = (holders != null) ? holders.size() : 0;
			if (heldCount > 0 && heldCount >= res.getMultiplicity()) {
				int ceil = resourceCeilings.getOrDefault(res,
						Integer.valueOf(((NoPreemptiveResource) res).getCeilingPriority()));
				if (ceil > systemCeiling) {
					systemCeiling = ceil;
				}
			}
		}
		return systemCeiling;
	}

	@Override
	protected boolean isPreemptionPermitted(PCB candidate) {
		if (currentPcb == null || candidate == null) {
			return true;
		}
		int sysCeiling = currentSystemCeiling();
		if (sysCeiling == Integer.MIN_VALUE) {
			return true;
		}
		int candidateLevel = preemptionLevelOf(candidate.getSimulatedProcess());
		if (candidateLevel <= sysCeiling) {
			srpBlockingActive = true;
			return false;
		}
		return true;
	}

	@Override
	protected void releaseResource(PCB pcb) {
		super.releaseResource(pcb);
		if (!removingCurrentPcb && pcb == currentPcb && schedulingPolicy instanceof Preemptive pre) {
			PCB candidate = schedulingPolicy.peekReady();
			if (candidate != null && pre.shouldPreempt(candidate, pcb)
					&& isPreemptionPermitted(candidate)) {
				dispatcher.preemptCurrentPcb();
				schedulingPolicy.insert(pcb);
			}
		}
	}

	@Override
	protected State computeState(int duration) {
		State state = super.computeState(duration);
		boolean ceilingHeld = currentSystemCeiling() != Integer.MIN_VALUE;
		if (srpBlockingActive || ceilingHeld) {
			state.setPriorityInversion(true);
			String base = state.getDecisionReason();
			String note = srpBlockingActive
					? "SRP ceiling deferred preemption (level <= system ceiling)"
					: "SRP system ceiling active";
			state.setDecisionReason(base.isEmpty() ? note : base + " | " + note);
		}
		srpBlockingActive = false;
		return state;
	}
}
