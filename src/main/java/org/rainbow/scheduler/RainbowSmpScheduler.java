/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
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
import org.rainbow.data.AccessMode;
import org.rainbow.data.ConcurrencyProtocol;
import org.rainbow.data.Configuration;
import org.rainbow.data.NoPreemptiveResource;
import org.rainbow.data.PCB;
import org.rainbow.data.PreemptiveResource;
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
	private final int[] coreSliceTicks;
	private final ConcurrencyProtocol protocol;
	private final Map<PCB, Resource> blockedOn = new HashMap<PCB, Resource>();
	private int activeCore = -1;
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
			if (activeCore >= 0 && activeCore < coreCount) {
				return cores[activeCore];
			}
			for (int c = 0; c < coreCount; c++) {
				if (cores[c] == null) {
					return null;
				}
			}
			lastVictimCore = selectVictimCore();
			return (lastVictimCore >= 0) ? cores[lastVictimCore] : null;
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
			int idx = (activeCore >= 0) ? activeCore : lastVictimCore;
			if (idx >= 0 && idx < coreCount) {
				cores[idx] = null;
				coreSliceTicks[idx] = 0;
			}
		}

		@Override
		public void removeCurrentPcb() {
			preemptCurrentPcb();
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
		this.coreSliceTicks = new int[coreCount];
		this.protocol = configuration.getConcurrencyProtocol();
		setProcessDispatcherInterface(new SmpDispatcher());
	}

	private int selectVictimCore() {
		int victim = -1;
		for (int c = 0; c < coreCount; c++) {
			PCB candidate = cores[c];
			if (candidate == null) {
				return -1;
			}
			if (victim == -1 || isLowerPriority(candidate, cores[victim])) {
				victim = c;
			}
		}
		return victim;
	}

	private boolean isLowerPriority(PCB a, PCB b) {
		if (schedulingPolicy instanceof LinuxDeadlineScheduling) {
			return a.getSimulatedProcess().getEffectiveAbsoluteDeadline()
					> b.getSimulatedProcess().getEffectiveAbsoluteDeadline();
		}
		if (schedulingPolicy instanceof LinuxCFSScheduling) {
			return a.getVirtualRuntime() > b.getVirtualRuntime();
		}
		if (schedulingPolicy instanceof SRTF) {
			return a.getRemainingTime() > b.getRemainingTime();
		}
		return a.getActivePriority() < b.getActivePriority();
	}

	@Override
	public LinkedList<State> run() {
		LinkedList<State> history = new LinkedList<State>();
		int maxTicks = Math.max(100, RainbowConfig.getMaxLengthSimulation());

		while (currentTime < maxTicks && (!createdProcesses.isEmpty()
				|| schedulingPolicy.size() > 0 || hasActiveCore())) {
			if (!hasActiveCore() && schedulingPolicy.size() == 0 && !createdProcesses.isEmpty()) {
				int nextAt = createdProcesses.getFirst().getActivationTime();
				if (nextAt > currentTime) {
					int idleDur = nextAt - currentTime;
					currentTime = nextAt;
					appendMergedState(history, computeSmpState(idleDur));
				}
			}

			activateArrivals();
			dispatchAndAcquireResources();

			if (!hasActiveCore() && createdProcesses.isEmpty() && schedulingPolicy.size() == 0) {
				break;
			}

			if (!hasActiveCore()) {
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
		}
		history.add(finalState);
		return history;
	}

	private boolean hasActiveCore() {
		for (PCB c : cores) {
			if (c != null) {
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
		activeCore = -1;
		for (int c = 0; c < coreCount; c++) {
			boolean progress = true;
			while (progress) {
				progress = false;
				if (cores[c] == null) {
					PCB extracted = schedulingPolicy.extract();
					if (extracted == null) {
						break;
					}
					cores[c] = extracted;
					coreSliceTicks[c] = 0;
					attachPreemptiveHolds(extracted);
				}
				while (cores[c] != null && cores[c].nextRequestTime() == 0) {
					Resource reqRes = cores[c].getResource();
					if (reqRes == null) {
						break;
					}
					if (!tryAllocate(cores[c], reqRes)) {
						PCB blocked = cores[c];
						blockedOn.put(blocked, reqRes);
						assignment.get(reqRes).insert(new Request(blocked));
						if (protocol == ConcurrencyProtocol.PRIORITY_INHERITANCE) {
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
				int victim = selectVictimCore();
				PCB candidate = schedulingPolicy.peekReady();
				if (victim >= 0 && candidate != null && pre.shouldPreempt(candidate, cores[victim])) {
					PCB next = schedulingPolicy.extract();
					PCB displaced = cores[victim];
					cores[victim] = next;
					coreSliceTicks[victim] = 0;
					attachPreemptiveHolds(next);
					schedulingPolicy.insert(displaced);
					while (cores[victim] != null && cores[victim].nextRequestTime() == 0) {
						Resource reqRes = cores[victim].getResource();
						if (reqRes == null || tryAllocate(cores[victim], reqRes)) {
							continue;
						}
						PCB blocked = cores[victim];
						blockedOn.put(blocked, reqRes);
						assignment.get(reqRes).insert(new Request(blocked));
						if (protocol == ConcurrencyProtocol.PRIORITY_INHERITANCE) {
							propagatePiBoost(reqRes);
						}
						cores[victim] = null;
						coreSliceTicks[victim] = 0;
						PCB replacement = schedulingPolicy.extract();
						if (replacement != null) {
							cores[victim] = replacement;
							attachPreemptiveHolds(replacement);
						}
					}
					keepPreempting = (schedulingPolicy.size() > 0 && victim >= 0 && cores[victim] != null);
				}
			}
		}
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
		List<PCB> sliceYielded = new ArrayList<PCB>();

		for (int c = 0; c < coreCount; c++) {
			PCB pcb = cores[c];
			if (pcb == null) {
				continue;
			}
			pcb.increaseExecutedTime(1);
			if (schedulingPolicy instanceof LinuxCFSScheduling || schedulingPolicy instanceof LinuxUnifiedScheduling) {
				pcb.addVirtualRuntime(LinuxCFSScheduling.scaledDelta(1, pcb.getActivePriority()));
			}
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
	}

	private int sliceFor(PCB pcb, int defaultSlice) {
		if (schedulingPolicy instanceof LinuxEEVDFScheduling && pcb.getSimulatedProcess().getRuntimeBudget() > 0) {
			return pcb.getSimulatedProcess().getRuntimeBudget();
		}
		return Math.max(1, defaultSlice);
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
		} else if (protocol == ConcurrencyProtocol.PRIORITY_INHERITANCE) {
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
				int prio = (waiter != null) ? waiter.getActivePriority() : req.getPriority();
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
		List<SimulatedProcess> perCore = new ArrayList<SimulatedProcess>(coreCount);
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
		icppViolated = false;
		elevationActive = false;
		return state;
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
			history.set(history.size() - 1, merged);
		} else {
			history.add(candidate);
		}
	}

	private static boolean statesEquivalent(State a, State b) {
		return a.isDeadlock() == b.isDeadlock()
				&& a.isCeilingPriorityViolation() == b.isCeilingPriorityViolation()
				&& a.isPriorityInversion() == b.isPriorityInversion()
				&& Arrays.equals(a.getRunningProcesses().toArray(), b.getRunningProcesses().toArray())
				&& java.util.Objects.equals(a.getReady(), b.getReady())
				&& java.util.Objects.equals(a.getTerminated(), b.getTerminated())
				&& java.util.Objects.equals(a.getActivePriorities(), b.getActivePriorities())
				&& attributionNamesEqual(a.getAttributedResources(), b.getAttributedResources())
				&& attributionNamesEqual(a.getBlockedQueues(), b.getBlockedQueues());
	}

	private static boolean attributionNamesEqual(
			ArrayList<org.rainbow.data.ResourceAttribution> l1,
			ArrayList<org.rainbow.data.ResourceAttribution> l2) {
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
