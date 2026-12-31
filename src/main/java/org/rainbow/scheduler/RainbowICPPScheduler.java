/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006. E-mail: piero.dallepezze@gmail.com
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
package org.rainbow.scheduler;

import java.util.*;
import org.rainbow.data.*;

/**
 * Discrete-event scheduler implementing the Immediate Ceiling Priority Protocol (ICPP).
 *
 * @author Piero Dalle Pezze
 */
public class RainbowICPPScheduler extends RainbowScheduler {

	/** Indicates whether a process accessed a resource with priority above ceiling. */
	protected boolean icppViolated = false;

	/** Indicates whether ceiling elevation (priority inversion prevention) was applied. */
	protected boolean priorityInversion = false;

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
		if (resource instanceof NoPreemptiveResource) {
			int executionPriority = currentPcb.getActivePriority();
			int ceilingPriority = ((NoPreemptiveResource) resource).getCeilingPriority();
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
				if (held instanceof NoPreemptiveResource) {
					int ceiling = ((NoPreemptiveResource) held).getCeilingPriority();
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
