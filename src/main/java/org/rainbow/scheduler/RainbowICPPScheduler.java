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

import java.util.LinkedList;
import org.rainbow.data.Configuration;
import org.rainbow.data.NoPreemptiveResource;
import org.rainbow.data.PCB;
import org.rainbow.data.Resource;
import org.rainbow.data.State;

/**
 * Discrete-event scheduler implementing the Immediate Ceiling Priority Protocol (ICPP).
 */
public class RainbowICPPScheduler extends RainbowScheduler {

	/** Indicates whether a process accessed a resource with priority above ceiling. */
	protected boolean icppViolated;
	/** Indicates whether ceiling elevation (priority inversion prevention) was applied. */
	protected boolean priorityInversion;

	/**
	 * Creates an ICPP scheduler configured for the given simulation setup.
	 *
	 * @param configuration validated simulation configuration
	 */
	public RainbowICPPScheduler(Configuration configuration) {
		super(configuration);
	}

	@Override
	protected boolean allocate(Resource resource) {
		if (!super.allocate(resource)) {
			return false;
		}
		if (resource instanceof NoPreemptiveResource npr) {
			int executionPriority = currentPcb.getActivePriority();
			int ceilingPriority = npr.getCeilingPriority();
			if (executionPriority <= ceilingPriority) {
				icppViolated = false;
				priorityInversion = true;
				currentPcb.setActivePriority(ceilingPriority);
			} else {
				icppViolated = true;
			}
		}
		return true;
	}

	@Override
	protected void enforceLockPriorityFloors() {
		for (PCB pcb : pcbTable.values()) {
			int maxCeiling = pcb.getSimulatedProcess().getInitialPriority();
			boolean violated = false;
			for (Resource held : pcb.getUsedResources()) {
				if (held instanceof NoPreemptiveResource npr) {
					int ceil = npr.getCeilingPriority();
					if (pcb.getSimulatedProcess().getInitialPriority() > ceil) {
						violated = true;
					} else if (ceil > maxCeiling) {
						maxCeiling = ceil;
					}
				}
			}
			if (!violated && pcb.getActivePriority() < maxCeiling) {
				int oldPrio = pcb.getActivePriority();
				pcb.setActivePriority(maxCeiling);
				schedulingPolicy.refreshPriority(pcb, oldPrio);
			}
		}
	}

	@Override
	protected State computeState(int duration) {
		State state = super.computeState(duration);
		State result = state;
		if (icppViolated) {
			result = state.toBuilder()
					.ceilingPriorityViolation(true)
					.decisionReason("ICPP violation: active priority exceeds resource ceiling")
					.build();
		} else if (priorityInversion) {
			String base = state.getDecisionReason();
			result = state.toBuilder()
					.priorityInversion(true)
					.decisionReason(base.isEmpty() ? "ICPP ceiling elevation active"
							: base + " | ICPP ceiling elevation")
					.build();
		}
		priorityInversion = false;
		icppViolated = false;
		return result;
	}

	@Override
	protected void releaseResource(PCB pcb) {
		if (pcb == null) {
			return;
		}
		Resource resource = pcb.getReleasedResource();
		if (resource == null) {
			return;
		}
		LinkedList<PCB> attributedList = currentAttribution.get(resource);
		if (attributedList != null) {
			attributedList.remove(pcb);
		}
		markHeldResourceDirty(resource);
		if (resource instanceof NoPreemptiveResource) {
			LinkedList<Resource> resourcesStack = pcb.getUsedResources();
			int maxPriority = pcb.getSimulatedProcess().getInitialPriority();
			for (Resource held : resourcesStack) {
				if (held instanceof NoPreemptiveResource npr) {
					int ceiling = npr.getCeilingPriority();
					if (maxPriority < ceiling) {
						maxPriority = ceiling;
					}
				}
			}
			pcb.setActivePriority(maxPriority);
			signalNextWaitingProcess(resource);
		}
	}
}
