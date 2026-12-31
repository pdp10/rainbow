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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import org.rainbow.config.RainbowConfig;
import org.rainbow.data.ConcurrencyProtocol;
import org.rainbow.data.Configuration;
import org.rainbow.data.NoPreemptiveResource;
import org.rainbow.data.PCB;
import org.rainbow.data.Request;
import org.rainbow.data.Resource;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;
import org.rainbow.scheduler.assignment.AssignmentPolicy;

/**
 * Multi-core Symmetric Multiprocessing (SMP) discrete-event scheduler supporting
 * {@code 2..16} concurrent CPU cores, parallel resource access ({@code READ}/{@code WRITE}),
 * ICPP priority ceiling elevation, and transitive dynamic Priority Inheritance ({@code rt_mutex}).
 */
public class RainbowSmpScheduler extends Scheduler {

	private final int coreCount;
	private final PCB[] cores;
	private final PCB[] pendingCorePcb;
	private final int[] coreOverheadTicks;
	private final PCB[] lastCorePcb;
	private final int[] coreSliceTicks;
	private final ConcurrencyProtocol protocol;
	private final Map<PCB, Resource> blockedOn = new HashMap<>();
	private final List<String> stepNotes = new ArrayList<>();
	private int lastVictimCore = -1;
	private boolean icppViolated = false;
	private boolean elevationActive = false;

	private final class SmpDispatcher implements ProcessDispatcherInterface {
		@Override
		public State increaseSchedulerTime(int time) {
			currentTime += time;
			return computeSmpState(time);
		}

		@Override
		public PCB getCurrentPcb() {
			for (int c = 0; c < coreCount; c++) {
				if (cores[c] == null) {
					return null;
				}
			}
			int victim = selectVictimCore();
			lastVictimCore = victim;
			return (victim >= 0 && victim < cores.length) ? cores[victim] : null;
		}

		@Override
		public int getCurrentTime() {
			return currentTime;
		}

		@Override
		public HashMap<Integer, PCB> getPcbTable() {
			return pcbTable;
		}

		@Override
		public void preemptCurrentPcb() {
			int idx = lastVictimCore;
			if (idx >= 0 && idx < coreCount) {
				cores[idx] = null;
				coreSliceTicks[idx] = 0;
			}
		}

		@Override
		public void removeCurrentPcb() {
			preemptCurrentPcb();
		}

		@Override
		public boolean canPreemptCurrent(PCB candidate) {
			int idx = lastVictimCore;
			if (idx < 0 || idx >= coreCount || cores[idx] == null) {
				return true;
			}
			return isCorePreemptionPermitted(candidate, cores[idx]);
		}
	}

	/**
	 * Creates an SMP discrete-event scheduler for configurations with {@code cpuCores >= 2}.
	 *
	 * @param configuration simulation configuration
	 */
	public RainbowSmpScheduler(Configuration configuration) {
		super(configuration);
		this.coreCount = Math.max(2, configuration.getCpuCores());
		this.cores = new PCB[coreCount];
		this.pendingCorePcb = new PCB[coreCount];
		this.coreOverheadTicks = new int[coreCount];
		this.lastCorePcb = new PCB[coreCount];
		this.coreSliceTicks = new int[coreCount];
		this.protocol = configuration.getConcurrencyProtocol();
		setProcessDispatcherInterface(new SmpDispatcher());
	}

	private int selectVictimCoreFor(PCB candidate) {
		int victim = -1;
		for (int c = 0; c < coreCount; c++) {
			if (cores[c] == null && pendingCorePcb[c] == null) {
				return -1;
			}
		}
		for (int c = 0; c < coreCount; c++) {
			PCB running = cores[c];
			if (running == null) {
				continue;
			}
			if (candidate != null && !candidate.getSimulatedProcess().isCoreAllowed(c, coreCount)) {
				continue;
			}
			if (victim == -1 || isLowerPriority(running, cores[victim])) {
				victim = c;
			}
		}
		return victim;
	}

	private int selectVictimCore() {
		return selectVictimCoreFor(null);
	}

	private boolean isLowerPriority(PCB a, PCB b) {
		return schedulingPolicy.isHigherUrgency(b, a);
	}

	private boolean isCorePreemptionPermitted(PCB candidate, PCB victimPcb) {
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
				int candLevel = smpPreemptionLevel(candidate.getSimulatedProcess());
				if (candLevel <= sysCeil) {
					elevationActive = true;
					return false;
				}
			}
		}
		return true;
	}

	private int smpPreemptionLevel(SimulatedProcess sp) {
		return schedulingPolicy.preemptionLevel(sp);
	}

	private int computeSmpSrpCeiling() {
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
					for (org.rainbow.data.Access acc : active.getSimulatedProcess().getAccessesList()) {
						if (res.equals(acc.getResource())) {
							int lvl = smpPreemptionLevel(active.getSimulatedProcess());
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

	@Override
	public LinkedList<State> run() {
		LinkedList<State> history = new LinkedList<>();
		int maxTicks = Math.max(100, RainbowConfig.getMaxLengthSimulation());

		try (SchedulingPolicy _ = schedulingPolicy) {
			while (currentTime < maxTicks && (!createdProcesses.isEmpty()
					|| schedulingPolicy.size() > 0 || hasActiveOrSwitchingCore())) {
				if (!hasActiveOrSwitchingCore() && schedulingPolicy.size() == 0 && !createdProcesses.isEmpty()) {
					int nextAt = createdProcesses.getFirst().getActivationTime();
					if (nextAt > currentTime) {
						int idleDur = nextAt - currentTime;
						currentTime = nextAt;
						appendMergedState(history, computeSmpState(idleDur));
					}
				}

				activateArrivals();
				dispatchAndAcquireResources();

				if (!hasActiveOrSwitchingCore() && createdProcesses.isEmpty() && schedulingPolicy.size() == 0) {
					break;
				}

				if (!hasActiveOrSwitchingCore()) {
					currentTime++;
					appendMergedState(history, computeSmpState(1));
					continue;
				}

				State tickState = computeSmpState(1);
				appendMergedState(history, tickState);
				advanceOneTickAcrossCores();
			}

			State finalState = computeSmpState(1);
			if (!pcbTable.isEmpty()) {
				finalState.setDeadlock(true);
				finalState.setDecisionReason("Deadlock: circular wait among blocked processes");
			} else {
				finalState.setDecisionReason("All processes terminated");
			}
			history.add(finalState);
			return history;
		}
	}

	private boolean hasActiveOrSwitchingCore() {
		for (int c = 0; c < coreCount; c++) {
			if (cores[c] != null || pendingCorePcb[c] != null) {
				return true;
			}
		}
		return false;
	}

	private void activateArrivals() {
		while (!createdProcesses.isEmpty()
				&& createdProcesses.getFirst().getActivationTime() <= currentTime) {
			SimulatedProcess p = createdProcesses.removeFirst();
			PCB pcb = new PCB(p);
			pcbTable.put(p.getId(), pcb);
			schedulingPolicy.insert(pcb);
		}
	}

	private void dispatchAndAcquireResources() {
		// When migration penalty is active, prefer matching idle cores to a process's lastCore first.
		if (migrationCost > 0 && schedulingPolicy.size() > 0) {
			for (int c = 0; c < coreCount; c++) {
				if (cores[c] == null && coreOverheadTicks[c] == 0) {
					PCB warm = extractEligibleForCore(c, true);
					if (warm != null) {
						assignProcessToCore(c, warm);
					}
				}
			}
		}

		for (int c = 0; c < coreCount; c++) {
			boolean progress = true;
			while (progress) {
				progress = false;
				if (coreOverheadTicks[c] > 0) {
					break;
				}
				if (cores[c] == null) {
					PCB extracted = extractEligibleForCore(c, false);
					if (extracted == null) {
						break;
					}
					if (!assignProcessToCore(c, extracted)) {
						break;
					}
				}
				while (cores[c] != null && cores[c].nextRequestTime() == 0) {
					Resource reqRes = cores[c].getResource();
					if (reqRes == null) {
						break;
					}
					if (!tryAllocate(cores[c], reqRes)) {
						PCB blocked = cores[c];
						AssignmentPolicy reqPolicy = assignment.get(reqRes);
						if (reqPolicy != null && reqPolicy.usesWaitDieRollback()) {
							recomputePriorityOnRelease(blocked);
						}
						blockedOn.put(blocked, reqRes);
						assignment.get(reqRes).insert(new Request(blocked));
						if (protocol == ConcurrencyProtocol.PRIORITY_INHERITANCE
								|| protocol == ConcurrencyProtocol.WINDOWS_AUTOBOOST) {
							propagatePiBoost(reqRes);
						}
						cores[c] = null;
						coreSliceTicks[c] = 0;
						progress = true;
						break;
					}
				}
			}
		}

		if (schedulingPolicy instanceof Preemptive pre && schedulingPolicy.size() > 0) {
			boolean keepPreempting = true;
			while (keepPreempting) {
				keepPreempting = false;
				PCB topCandidate = schedulingPolicy.peekReady();
				if (topCandidate == null) {
					break;
				}
				int victim = selectVictimCoreFor(topCandidate);
				if (victim >= 0 && pre.shouldPreempt(topCandidate, cores[victim])
						&& isCorePreemptionPermitted(topCandidate, cores[victim])) {
					PCB next = schedulingPolicy.extract();
					PCB displaced = cores[victim];
					cores[victim] = null;
					coreSliceTicks[victim] = 0;
					schedulingPolicy.insert(displaced);
					if (assignProcessToCore(victim, next)) {
						while (cores[victim] != null && cores[victim].nextRequestTime() == 0) {
							Resource reqRes = cores[victim].getResource();
							if (reqRes == null || tryAllocate(cores[victim], reqRes)) {
								continue;
							}
							PCB blocked = cores[victim];
							AssignmentPolicy reqPolicy = assignment.get(reqRes);
							if (reqPolicy != null && reqPolicy.usesWaitDieRollback()) {
								recomputePriorityOnRelease(blocked);
							}
							blockedOn.put(blocked, reqRes);
							assignment.get(reqRes).insert(new Request(blocked));
							if (protocol == ConcurrencyProtocol.PRIORITY_INHERITANCE
									|| protocol == ConcurrencyProtocol.WINDOWS_AUTOBOOST) {
								propagatePiBoost(reqRes);
							}
							cores[victim] = null;
							coreSliceTicks[victim] = 0;
							PCB replacement = extractEligibleForCore(victim, false);
							if (replacement != null) {
								assignProcessToCore(victim, replacement);
							}
						}
						keepPreempting = (schedulingPolicy.size() > 0 && cores[victim] != null);
					}
				}
			}
		}
		enforceSmpLockPriorityFloors();
	}

	private boolean assignProcessToCore(int coreIndex, PCB pcb) {
		int penalty = 0;
		boolean switched = (lastCorePcb[coreIndex] != null && lastCorePcb[coreIndex] != pcb);
		boolean migrated = (pcb.getLastCore() >= 0 && pcb.getLastCore() != coreIndex);
		if (switched) {
			penalty += contextSwitchCost;
		}
		if (migrated) {
			penalty += migrationCost;
		}
		if (penalty > 0) {
			pendingCorePcb[coreIndex] = pcb;
			coreOverheadTicks[coreIndex] = penalty;
			coreSliceTicks[coreIndex] = 0;
			StringBuilder note = new StringBuilder();
			note.append("Core ").append(coreIndex).append(": ");
			if (migrated && switched && contextSwitchCost > 0 && migrationCost > 0) {
				note.append("switch+migrate ");
			} else if (migrated && migrationCost > 0) {
				note.append("migrate C").append(pcb.getLastCore()).append("->C").append(coreIndex).append(' ');
			} else {
				note.append("switch ");
			}
			note.append(pcb.getSimulatedProcess().getName()).append(" (").append(penalty).append("t)");
			stepNotes.add(note.toString());
			return false;
		}
		cores[coreIndex] = pcb;
		lastCorePcb[coreIndex] = pcb;
		pcb.setLastCore(coreIndex);
		coreSliceTicks[coreIndex] = 0;
		attachPreemptiveHolds(pcb);
		return true;
	}

	private PCB extractEligibleForCore(int coreIndex, boolean requireWarmLastCore) {
		int count = schedulingPolicy.size();
		if (count <= 0) {
			return null;
		}
		List<PCB> drained = new ArrayList<>(count);
		PCB picked = null;
		for (int i = 0; i < count; i++) {
			PCB item = schedulingPolicy.extract();
			if (item == null) {
				break;
			}
			if (picked == null && item.getSimulatedProcess().isCoreAllowed(coreIndex, coreCount)
					&& (!requireWarmLastCore || item.getLastCore() == coreIndex)) {
				picked = item;
			} else {
				drained.add(item);
			}
		}
		for (PCB rem : drained) {
			schedulingPolicy.insert(rem);
		}
		return picked;
	}

	private void attachPreemptiveHolds(PCB pcb) {
		LinkedList<Resource> preList = pcb.getPreemptiveResources();
		if (preList != null) {
			while (!preList.isEmpty()) {
				PCB saved = currentPcb;
				currentPcb = pcb;
				attributePreemptiveResource(preList.pop());
				currentPcb = saved;
			}
		}
	}

	private boolean tryAllocate(PCB holder, Resource resource) {
		PCB saved = currentPcb;
		currentPcb = holder;
		try {
			if (!allocate(resource)) {
				return false;
			}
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
			return true;
		} finally {
			currentPcb = saved;
		}
	}

	private void advanceOneTickAcrossCores() {
		currentTime++;
		boolean sliced = schedulingPolicy instanceof TimeSharing;
		int defaultSlice = sliced ? ((TimeSharing) schedulingPolicy).getTimeSlice() : Integer.MAX_VALUE;
		List<PCB> sliceYielded = new ArrayList<>();

		for (int c = 0; c < coreCount; c++) {
			if (coreOverheadTicks[c] > 0) {
				coreOverheadTicks[c]--;
				if (coreOverheadTicks[c] == 0 && pendingCorePcb[c] != null) {
					PCB promoted = pendingCorePcb[c];
					pendingCorePcb[c] = null;
					cores[c] = promoted;
					lastCorePcb[c] = promoted;
					promoted.setLastCore(c);
					coreSliceTicks[c] = 0;
					attachPreemptiveHolds(promoted);
				}
				continue;
			}
			PCB pcb = cores[c];
			if (pcb == null) {
				continue;
			}
			pcb.increaseExecutedTime(1);
			schedulingPolicy.onCoreTick(pcb, currentTime);
			coreSliceTicks[c]++;

			releaseExpiredResources(pcb);

			if (pcb.getRemainingTime() <= 0) {
				cores[c] = null;
				coreSliceTicks[c] = 0;
				releaseAllResourcesWithProtocol(pcb);
				pcbTable.remove(pcb.getSimulatedProcess().getId());
				terminatedProcesses.add(pcb.getSimulatedProcess());
			} else if (sliced && coreSliceTicks[c] >= sliceFor(pcb, defaultSlice)) {
				coreSliceTicks[c] = 0;
				if (schedulingPolicy.size() > 0 || sliced) {
					cores[c] = null;
					sliceYielded.add(pcb);
				}
			}
		}

		for (PCB yielded : sliceYielded) {
			schedulingPolicy.insert(yielded);
		}
		enforceSmpLockPriorityFloors();
	}

	private void enforceSmpLockPriorityFloors() {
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

	private int sliceFor(PCB pcb, int defaultSlice) {
		return schedulingPolicy.sliceFor(pcb, defaultSlice);
	}

	private void releaseExpiredResources(PCB pcb) {
		Resource released = pcb.getReleasedResource();
		while (released != null) {
			LinkedList<PCB> holders = currentAttribution.get(released);
			if (holders != null) {
				holders.remove(pcb);
			}
			recomputePriorityOnRelease(pcb);
			signalNextWaitingProcess(released);
			released = pcb.getReleasedResource();
		}
	}

	private void releaseAllResourcesWithProtocol(PCB terminated) {
		releaseAllResources(terminated);
	}

	private void recomputePriorityOnRelease(PCB pcb) {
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

	@Override
	protected void onProcessWoken(PCB woken) {
		blockedOn.remove(woken);
	}

	private void propagatePiBoost(Resource resource) {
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
					}
					propagatePiBoost(parent);
				}
			}
		}
	}

	private int computeEffectivePiPriority(PCB holder) {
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

	private State computeSmpState(int duration) {
		currentPcb = null;
		State state = super.computeState(duration);
		List<SimulatedProcess> perCore = new ArrayList<>(coreCount);
		for (int c = 0; c < coreCount; c++) {
			perCore.add(cores[c] != null ? cores[c].getSimulatedProcess() : null);
		}
		state.setRunningProcesses(perCore);
		if (icppViolated) {
			state.setCeilingPriorityViolation(true);
		}
		boolean anyBoosted = elevationActive;
		if (!anyBoosted && protocol != ConcurrencyProtocol.NONE) {
			for (PCB p : pcbTable.values()) {
				if (p.getActivePriority() > p.getSimulatedProcess().getInitialPriority()) {
					anyBoosted = true;
					break;
				}
			}
		}
		if (anyBoosted) {
			state.setPriorityInversion(true);
		}
		boolean boostFlag = stateHasBoost(elevationActive, icppViolated);
		boolean violationFlag = icppViolated;
		icppViolated = false;
		elevationActive = false;
		int checkEndTick = currentTime + (hasActiveOrSwitchingCore() ? duration : 0);
		state.setDeadlineMissed(hasMissedExplicitDeadline(checkEndTick));
		state.setDecisionReason(buildSmpDecisionReason(boostFlag, violationFlag));
		stepNotes.clear();
		return state;
	}

	private String buildSmpDecisionReason(boolean boostFlag, boolean violationFlag) {
		StringBuilder sb = new StringBuilder();
		if (!stepNotes.isEmpty()) {
			sb.append(String.join("; ", stepNotes));
		}
		StringBuilder runningDesc = new StringBuilder();
		for (int c = 0; c < coreCount; c++) {
			if (cores[c] != null) {
				if (!runningDesc.isEmpty()) {
					runningDesc.append(", ");
				}
				runningDesc.append("C").append(c).append(':').append(cores[c].getSimulatedProcess().getName());
			} else if (coreOverheadTicks[c] > 0 && pendingCorePcb[c] != null) {
				if (!runningDesc.isEmpty()) {
					runningDesc.append(", ");
				}
				runningDesc.append("C").append(c).append(":overhead(").append(pendingCorePcb[c].getSimulatedProcess().getName()).append(')');
			}
		}
		if (!runningDesc.isEmpty()) {
			if (!sb.isEmpty()) {
				sb.append(" | ");
			}
			sb.append(schedulingPolicyName).append(" SMP -> ").append(runningDesc);
		} else if (sb.isEmpty()) {
			sb.append("SMP cores idle");
		}
		if (violationFlag) {
			sb.append(" | ICPP violation");
		} else if (boostFlag) {
			sb.append(" | Lock priority boost active");
		}
		String policyNote = schedulingPolicy.getStatusNote();
		if (policyNote != null && !policyNote.isEmpty()) {
			sb.append(" | ").append(policyNote);
		}
		return sb.toString();
	}

	private boolean stateHasBoost(boolean elevation, boolean violation) {
		if (violation || elevation) {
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

	private static void appendMergedState(LinkedList<State> history, State candidate) {
		if (history.isEmpty()) {
			history.add(candidate);
			return;
		}
		State last = history.getLast();
		if (statesEquivalent(last, candidate)) {
			State merged = new State(last.getDuration() + candidate.getDuration());
			merged.setRunningProcesses(last.getRunningProcesses());
			merged.setReady(last.getReady());
			merged.setAttributedResources(last.getAttributedResources());
			merged.setBlocked(last.getBlockedQueues());
			merged.setTerminated(last.getTerminated());
			merged.setActivePriorities(last.getActivePriorities());
			merged.setDeadlock(last.isDeadlock());
			merged.setCeilingPriorityViolation(last.isCeilingPriorityViolation());
			merged.setPriorityInversion(last.isPriorityInversion());
			merged.setDeadlineMissed(last.isDeadlineMissed());
			merged.setDecisionReason(last.getDecisionReason());
			history.set(history.size() - 1, merged);
		} else {
			history.add(candidate);
		}
	}

	private static boolean statesEquivalent(State a, State b) {
		return a.isDeadlock() == b.isDeadlock()
				&& a.isCeilingPriorityViolation() == b.isCeilingPriorityViolation()
				&& a.isPriorityInversion() == b.isPriorityInversion()
				&& a.isDeadlineMissed() == b.isDeadlineMissed()
				&& java.util.Objects.equals(a.getDecisionReason(), b.getDecisionReason())
				&& Arrays.equals(a.getRunningProcesses().toArray(), b.getRunningProcesses().toArray())
				&& java.util.Objects.equals(a.getReady(), b.getReady())
				&& java.util.Objects.equals(a.getTerminated(), b.getTerminated())
				&& java.util.Objects.equals(a.getActivePriorities(), b.getActivePriorities())
				&& attributionNamesEqual(a.getAttributedResources(), b.getAttributedResources())
				&& attributionNamesEqual(a.getBlockedQueues(), b.getBlockedQueues());
	}

	private static boolean attributionNamesEqual(
			List<org.rainbow.data.ResourceAttribution> l1,
			List<org.rainbow.data.ResourceAttribution> l2) {
		if (l1 == l2) {
			return true;
		}
		if (l1 == null || l2 == null || l1.size() != l2.size()) {
			return false;
		}
		for (int i = 0; i < l1.size(); i++) {
			if (!java.util.Objects.equals(l1.get(i).getResource(), l2.get(i).getResource())
					|| !java.util.Objects.equals(l1.get(i).getProcessList(), l2.get(i).getProcessList())) {
				return false;
			}
		}
		return true;
	}
}
