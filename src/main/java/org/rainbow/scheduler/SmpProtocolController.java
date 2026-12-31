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
 */
package org.rainbow.scheduler;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.rainbow.data.Access;
import org.rainbow.data.ConcurrencyProtocol;
import org.rainbow.data.NoPreemptiveResource;
import org.rainbow.data.PCB;
import org.rainbow.data.Request;
import org.rainbow.data.Resource;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.scheduler.assignment.AssignmentPolicy;

/**
 * Coordinates SMP concurrency-protocol semantics (ICPP ceiling elevation, transitive
 * Priority Inheritance, Windows NT AutoBoost, Baker's SRP ceiling gating, and NPCS
 * non-preemptive critical sections) on behalf of {@link RainbowSmpScheduler}.
 */
final class SmpProtocolController {

	private final ConcurrencyProtocol protocol;
	private final SchedulingPolicy schedulingPolicy;
	private final List<Resource> availableResources;
	private final Map<Resource, AssignmentPolicy> assignment;
	private final Map<Resource, LinkedList<PCB>> currentAttribution;
	private final Map<Integer, PCB> pcbTable;
	private final Map<PCB, Resource> blockedOn = new HashMap<>();
	private final Set<Resource> reorderedBlockedResources = new LinkedHashSet<>();
	private boolean icppViolated = false;
	private boolean elevationActive = false;

	SmpProtocolController(
			ConcurrencyProtocol protocol,
			SchedulingPolicy schedulingPolicy,
			List<Resource> availableResources,
			Map<Resource, AssignmentPolicy> assignment,
			Map<Resource, LinkedList<PCB>> currentAttribution,
			Map<Integer, PCB> pcbTable) {
		this.protocol = (protocol != null) ? protocol : ConcurrencyProtocol.NONE;
		this.schedulingPolicy = schedulingPolicy;
		this.availableResources = availableResources;
		this.assignment = assignment;
		this.currentAttribution = currentAttribution;
		this.pcbTable = pcbTable;
	}

	ConcurrencyProtocol getProtocol() {
		return protocol;
	}

	boolean isCorePreemptionPermitted(PCB candidate, PCB victimPcb) {
		if (victimPcb == null || candidate == null) {
			return true;
		}
		if (protocol == ConcurrencyProtocol.NPCS) {
			for (Resource held : victimPcb.getUsedResources()) {
				if (held instanceof NoPreemptiveResource) {
					elevationActive = true;
					return false;
				}
			}
		} else if (protocol == ConcurrencyProtocol.SRP) {
			int sysCeil = computeSmpSrpCeiling();
			if (sysCeil != Integer.MIN_VALUE) {
				int candLevel = schedulingPolicy.preemptionLevel(candidate.getSimulatedProcess());
				if (candLevel <= sysCeil) {
					elevationActive = true;
					return false;
				}
			}
		}
		return true;
	}

	int computeSmpSrpCeiling() {
		int ceiling = Integer.MIN_VALUE;
		if (availableResources == null) {
			return ceiling;
		}
		for (Resource res : availableResources) {
			if (!(res instanceof NoPreemptiveResource npr)) {
				continue;
			}
			LinkedList<PCB> holders = currentAttribution.get(res);
			int held = (holders != null) ? holders.size() : 0;
			if (held > 0 && held >= res.getMultiplicity()) {
				int c = npr.getCeilingPriority();
				for (PCB active : pcbTable.values()) {
					SimulatedProcess sp = active.getSimulatedProcess();
					for (Access acc : sp.getAccessesList()) {
						if (res.equals(acc.getResource())) {
							int lvl = schedulingPolicy.preemptionLevel(sp);
							if (lvl > c) {
								c = lvl;
							}
						}
					}
				}
				if (c > ceiling) {
					ceiling = c;
				}
			}
		}
		return ceiling;
	}

	void onResourceAllocated(PCB holder, Resource resource) {
		if (protocol == ConcurrencyProtocol.ICPP && resource instanceof NoPreemptiveResource npr) {
			int ceil = npr.getCeilingPriority();
			if (holder.getActivePriority() <= ceil) {
				elevationActive = true;
				holder.setActivePriority(ceil);
			} else {
				icppViolated = true;
			}
		} else if ((protocol == ConcurrencyProtocol.PRIORITY_INHERITANCE
				|| protocol == ConcurrencyProtocol.WINDOWS_AUTOBOOST)
				&& resource instanceof NoPreemptiveResource) {
			propagatePiBoost(resource);
		}
	}

	void onProcessBlocked(PCB blocked, Resource resource) {
		AssignmentPolicy reqPolicy = assignment.get(resource);
		if (reqPolicy != null && reqPolicy.usesWaitDieRollback()) {
			recomputePriorityOnRelease(blocked);
		}
		blockedOn.put(blocked, resource);
		if (reqPolicy != null) {
			reqPolicy.insert(new Request(blocked));
		}
		if (protocol == ConcurrencyProtocol.PRIORITY_INHERITANCE
				|| protocol == ConcurrencyProtocol.WINDOWS_AUTOBOOST) {
			propagatePiBoost(resource);
		}
	}

	void onProcessWoken(PCB woken) {
		blockedOn.remove(woken);
	}

	void recomputePriorityOnRelease(PCB pcb) {
		if (protocol == ConcurrencyProtocol.NONE) {
			return;
		}
		int oldPrio = pcb.getActivePriority();
		int target = pcb.getSimulatedProcess().getInitialPriority();
		if (protocol == ConcurrencyProtocol.ICPP) {
			for (Resource held : pcb.getUsedResources()) {
				if (held instanceof NoPreemptiveResource npr && npr.getCeilingPriority() > target) {
					target = npr.getCeilingPriority();
				}
			}
		} else if (protocol == ConcurrencyProtocol.PRIORITY_INHERITANCE
				|| protocol == ConcurrencyProtocol.WINDOWS_AUTOBOOST) {
			target = computeEffectivePiPriority(pcb);
		}
		if (oldPrio != target) {
			pcb.setActivePriority(target);
			schedulingPolicy.refreshPriority(pcb, oldPrio);
		}
	}

	void enforceLockPriorityFloors() {
		if (protocol == ConcurrencyProtocol.PRIORITY_INHERITANCE
				|| protocol == ConcurrencyProtocol.WINDOWS_AUTOBOOST) {
			for (PCB pcb : pcbTable.values()) {
				int oldPrio = pcb.getActivePriority();
				int floor = computeEffectivePiPriority(pcb);
				if (oldPrio < floor) {
					pcb.setActivePriority(floor);
					schedulingPolicy.refreshPriority(pcb, oldPrio);
				}
			}
		} else if (protocol == ConcurrencyProtocol.ICPP) {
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
	}

	void propagatePiBoost(Resource resource) {
		if (!(resource instanceof NoPreemptiveResource)) {
			return;
		}
		LinkedList<PCB> holders = currentAttribution.get(resource);
		if (holders == null) {
			return;
		}
		for (PCB holder : new LinkedList<PCB>(holders)) {
			int oldPrio = holder.getActivePriority();
			int target = computeEffectivePiPriority(holder);
			if (target > oldPrio) {
				holder.setActivePriority(target);
				schedulingPolicy.refreshPriority(holder, oldPrio);
				elevationActive = true;
				Resource parent = blockedOn.get(holder);
				if (parent != null) {
					AssignmentPolicy parentPol = assignment.get(parent);
					if (parentPol != null) {
						parentPol.refreshPriority(holder.getSimulatedProcess().getId(), target);
						reorderedBlockedResources.add(parent);
					}
					propagatePiBoost(parent);
				}
			}
		}
	}

	int computeEffectivePiPriority(PCB holder) {
		int basePrio = holder.getSimulatedProcess().getInitialPriority();
		boolean autoBoost = (protocol == ConcurrencyProtocol.WINDOWS_AUTOBOOST);
		if (autoBoost && basePrio > RainbowWindowsAutoBoostScheduler.NT_VARIABLE_CEILING) {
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
				int prio = (waiter != null) ? waiter.getActivePriority() : req.getPriority();
				if (autoBoost) {
					prio = Math.min(RainbowWindowsAutoBoostScheduler.NT_VARIABLE_CEILING, prio);
				}
				if (prio > maxPrio) {
					maxPrio = prio;
				}
			}
		}
		return maxPrio;
	}

	boolean isIcppViolated() {
		return icppViolated;
	}

	boolean isElevationActive() {
		return elevationActive;
	}

	boolean hasAnyActiveBoost() {
		if (elevationActive) {
			return true;
		}
		if (protocol != ConcurrencyProtocol.NONE) {
			for (PCB p : pcbTable.values()) {
				if (p.getActivePriority() > p.getSimulatedProcess().getInitialPriority()) {
					return true;
				}
			}
		}
		return false;
	}

	Set<Resource> drainReorderedBlockedResources() {
		if (reorderedBlockedResources.isEmpty()) {
			return Set.of();
		}
		Set<Resource> copy = new HashSet<>(reorderedBlockedResources);
		reorderedBlockedResources.clear();
		return copy;
	}

	void resetTickFlags() {
		icppViolated = false;
		elevationActive = false;
	}
}
