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
 * Discrete-event scheduler implementing Microsoft Windows 8.1/10/11 NT
 * <b>AutoBoost</b> dynamic lock-owner priority elevation.
 * <p>
 * When a higher-priority thread blocks on a non-preemptive lock (such as an
 * {@code ERESOURCE}, {@code EX_PUSH_LOCK}, or {@code KMUTANT}), AutoBoost dynamically
 * elevates variable-band lock holders (base priority {@code <= 15}) up to the highest
 * waiter's priority capped at the NT variable priority ceiling ({@code 15}), preventing
 * variable threads from crossing into the Real-Time band ({@code 16..31}). Upon lock
 * release, the boost is removed and any ready higher-priority contender preempts immediately.
 */
public class RainbowWindowsAutoBoostScheduler extends RainbowScheduler {

	/** Maximum priority reachable via Windows NT AutoBoost within the variable band. */
	public static final int NT_VARIABLE_CEILING = 15;

	private final Map<PCB, Resource> blockedOn = new HashMap<>();
	private boolean autoBoostEvent = false;

	/**
	 * Creates a discrete-event scheduler with Windows NT AutoBoost enabled.
	 *
	 * @param configuration validated simulation configuration
	 */
	public RainbowWindowsAutoBoostScheduler(Configuration configuration) {
		super(configuration);
	}

	@Override
	protected boolean allocate(Resource resource) {
		if (!super.allocate(resource)) {
			return false;
		}
		if (resource instanceof NoPreemptiveResource) {
			propagateAutoBoost(resource);
		}
		return true;
	}

	@Override
	protected void enforceLockPriorityFloors() {
		for (PCB pcb : pcbTable.values()) {
			if (pcb.getSimulatedProcess().getInitialPriority() > NT_VARIABLE_CEILING) {
				continue;
			}
			int oldPrio = pcb.getActivePriority();
			int floor = computeAutoBoostPriority(pcb);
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
		propagateAutoBoost(resource);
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
		int newPrio = computeAutoBoostPriority(pcb);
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

	private void propagateAutoBoost(Resource resource) {
		if (!(resource instanceof NoPreemptiveResource)) {
			return;
		}
		LinkedList<PCB> holders = currentAttribution.get(resource);
		if (holders == null) {
			return;
		}
		for (PCB holder : new LinkedList<PCB>(holders)) {
			if (holder.getSimulatedProcess().getInitialPriority() > NT_VARIABLE_CEILING) {
				continue;
			}
			int oldPrio = holder.getActivePriority();
			int targetPrio = computeAutoBoostPriority(holder);
			if (targetPrio > oldPrio) {
				holder.setActivePriority(targetPrio);
				schedulingPolicy.refreshPriority(holder, oldPrio);
				autoBoostEvent = true;
				Resource parentResource = blockedOn.get(holder);
				if (parentResource != null) {
					AssignmentPolicy parentPolicy = assignment.get(parentResource);
					if (parentPolicy != null) {
						parentPolicy.refreshPriority(holder.getSimulatedProcess().getId(), targetPrio);
						markBlockedResourceDirty(parentResource);
					}
					propagateAutoBoost(parentResource);
				}
			}
		}
	}

	private int computeAutoBoostPriority(PCB holder) {
		int basePrio = holder.getSimulatedProcess().getInitialPriority();
		if (basePrio > NT_VARIABLE_CEILING) {
			return basePrio;
		}
		int maxPrio = basePrio;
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
				int capped = Math.min(NT_VARIABLE_CEILING, waiterPrio);
				if (capped > maxPrio) {
					maxPrio = capped;
				}
			}
		}
		return maxPrio;
	}

	@Override
	protected State computeState(int duration) {
		State state = super.computeState(duration);
		boolean anyBoosted = autoBoostEvent;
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
					.decisionReason(base.isEmpty() ? "Windows AutoBoost priority elevation active"
							: base + " | Windows AutoBoost active")
					.build();
		}
		autoBoostEvent = false;
		return result;
	}
}
