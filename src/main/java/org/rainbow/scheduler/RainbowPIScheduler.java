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
import org.rainbow.data.Configuration;
import org.rainbow.data.NoPreemptiveResource;
import org.rainbow.data.PCB;
import org.rainbow.data.Request;
import org.rainbow.data.Resource;
import org.rainbow.data.State;
import org.rainbow.scheduler.assignment.AssignmentPolicy;

/**
 * Discrete-event scheduler implementing Linux {@code rt_mutex} / {@code FUTEX_LOCK_PI}
 * dynamic transitive Priority Inheritance.
 * <p>
 * Unlike ICPP (which raises a holder's priority eagerly on lock acquisition), this protocol
 * boosts a holder's {@code activePriority} only while higher-priority processes are
 * blocked waiting on resources it holds—and propagates boosts transitively along nested
 * lock chains—then restores the holder's base/remaining inherited priority upon release.
 */
public class RainbowPIScheduler extends RainbowScheduler {

	private final Map<PCB, Resource> blockedOn = new HashMap<>();
	private boolean piEvent = false;

	/**
	 * Creates a discrete-event scheduler with dynamic Priority Inheritance enabled.
	 *
	 * @param configuration validated simulation configuration
	 */
	public RainbowPIScheduler(Configuration configuration) {
		super(configuration);
	}

	@Override
	protected boolean allocate(Resource resource) {
		if (!super.allocate(resource)) {
			return false;
		}
		if (resource instanceof NoPreemptiveResource) {
			propagateBoost(resource);
		}
		return true;
	}

	@Override
	protected void enforceLockPriorityFloors() {
		for (PCB pcb : pcbTable.values()) {
			int oldPrio = pcb.getActivePriority();
			int floor = computeEffectivePriority(pcb);
			if (oldPrio < floor) {
				pcb.setActivePriority(floor);
				schedulingPolicy.refreshPriority(pcb, oldPrio);
			}
		}
	}

	@Override
	protected void blockCurrentPcb(Resource resource) {
		PCB blocked = currentPcb;
		blockedOn.put(blocked, resource);
		super.blockCurrentPcb(resource);
		propagateBoost(resource);
	}

	@Override
	protected void onProcessWoken(PCB woken) {
		blockedOn.remove(woken);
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
		int oldPrio = pcb.getActivePriority();
		int newPrio = computeEffectivePriority(pcb);
		if (oldPrio != newPrio) {
			pcb.setActivePriority(newPrio);
			schedulingPolicy.refreshPriority(pcb, oldPrio);
		}
		signalNextWaitingProcess(resource);
		if (!removingCurrentPcb && pcb == currentPcb && newPrio < oldPrio && schedulingPolicy instanceof Preemptive pre) {
			PCB candidate = schedulingPolicy.peekReady();
			if (candidate != null && pre.shouldPreempt(candidate, pcb)) {
				dispatcher.preemptCurrentPcb();
				schedulingPolicy.insert(pcb);
			}
		}
	}

	private void propagateBoost(Resource resource) {
		if (!(resource instanceof NoPreemptiveResource)) {
			return;
		}
		LinkedList<PCB> holders = currentAttribution.get(resource);
		if (holders == null) {
			return;
		}
		for (PCB holder : new LinkedList<PCB>(holders)) {
			int oldPrio = holder.getActivePriority();
			int targetPrio = computeEffectivePriority(holder);
			if (targetPrio > oldPrio) {
				holder.setActivePriority(targetPrio);
				schedulingPolicy.refreshPriority(holder, oldPrio);
				piEvent = true;
				Resource parentResource = blockedOn.get(holder);
				if (parentResource != null) {
					AssignmentPolicy parentPolicy = assignment.get(parentResource);
					if (parentPolicy != null) {
						parentPolicy.refreshPriority(holder.getSimulatedProcess().getId(), targetPrio);
						markBlockedResourceDirty(parentResource);
					}
					propagateBoost(parentResource);
				}
			}
		}
	}

	private int computeEffectivePriority(PCB holder) {
		int maxPrio = holder.getSimulatedProcess().getInitialPriority();
		for (Resource held : holder.getUsedResources()) {
			if (!(held instanceof NoPreemptiveResource)) {
				continue;
			}
			AssignmentPolicy policy = assignment.get(held);
			if (policy == null) {
				continue;
			}
			for (Request req : policy.getRequestsQueue()) {
				PCB waiter = pcbTable.get(req.getId());
				int waiterPrio = (waiter != null) ? waiter.getActivePriority() : req.getPriority();
				if (waiterPrio > maxPrio) {
					maxPrio = waiterPrio;
				}
			}
		}
		return maxPrio;
	}

	@Override
	protected State computeState(int duration) {
		State state = super.computeState(duration);
		boolean anyBoosted = piEvent;
		if (!anyBoosted) {
			for (PCB p : pcbTable.values()) {
				if (p.getActivePriority() > p.getSimulatedProcess().getInitialPriority()) {
					anyBoosted = true;
					break;
				}
			}
		}
		State result = state;
		if (anyBoosted) {
			String base = state.getDecisionReason();
			result = state.toBuilder()
					.priorityInversion(true)
					.decisionReason(base.isEmpty() ? "Linux rt_mutex Priority Inheritance boost active"
							: base + " | PI priority boost active")
					.build();
		}
		piEvent = false;
		return result;
	}
}
