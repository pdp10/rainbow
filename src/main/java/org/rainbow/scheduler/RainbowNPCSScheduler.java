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

import org.rainbow.data.Configuration;
import org.rainbow.data.NoPreemptiveResource;
import org.rainbow.data.PCB;
import org.rainbow.data.Resource;
import org.rainbow.data.State;

/**
 * Discrete-event scheduler implementing the <b>Non-Preemptive Critical Section (NPCS)</b>
 * protocol (equivalent to OSEK/AUTOSAR {@code RES_SCHEDULER} and SIL-4 PLC interrupt-masked
 * critical sections).
 * <p>
 * Whenever the executing process holds any non-preemptive resource, preemption is suppressed
 * until all held non-preemptive locks are released. Immediately upon releasing the last lock,
 * any waiting higher-priority or earlier-deadline task preempts the former lock holder.
 */
public class RainbowNPCSScheduler extends RainbowScheduler {

	private boolean deferredPreemption = false;

	/**
	 * Creates a discrete-event scheduler enforcing Non-Preemptive Critical Sections.
	 *
	 * @param configuration validated simulation configuration
	 */
	public RainbowNPCSScheduler(Configuration configuration) {
		super(configuration);
	}

	private static boolean holdsNonPreemptiveLock(PCB pcb) {
		if (pcb == null) {
			return false;
		}
		for (Resource held : pcb.getUsedResources()) {
			if (held instanceof NoPreemptiveResource) {
				return true;
			}
		}
		return false;
	}

	@Override
	protected boolean isPreemptionPermitted(PCB candidate) {
		if (holdsNonPreemptiveLock(currentPcb)) {
			deferredPreemption = true;
			return false;
		}
		return true;
	}

	@Override
	protected void releaseResource(PCB pcb) {
		super.releaseResource(pcb);
		if (!removingCurrentPcb && pcb == currentPcb && !holdsNonPreemptiveLock(pcb)
				&& schedulingPolicy instanceof Preemptive pre) {
			PCB candidate = schedulingPolicy.peekReady();
			if (candidate != null && pre.shouldPreempt(candidate, pcb)) {
				dispatcher.preemptCurrentPcb();
				schedulingPolicy.insert(pcb);
			}
		}
	}

	@Override
	protected State computeState(int duration) {
		State state = super.computeState(duration);
		boolean locked = holdsNonPreemptiveLock(currentPcb);
		State result = state;
		if (deferredPreemption || locked) {
			String base = state.getDecisionReason();
			String note = deferredPreemption
					? "NPCS critical section deferred preemption"
					: "NPCS non-preemptive lock held";
			result = state.toBuilder()
					.priorityInversion(true)
					.decisionReason(base.isEmpty() ? note : base + " | " + note)
					.build();
		}
		deferredPreemption = false;
		return result;
	}
}
