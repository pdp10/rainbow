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
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import org.rainbow.config.RainbowConfig;
import org.rainbow.data.Configuration;
import org.rainbow.data.PCB;
import org.rainbow.data.Resource;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.SimulationTrace;
import org.rainbow.data.State;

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
	private final SmpProtocolController protocolController;
	private final List<String> stepNotes = new ArrayList<>();
	private int lastVictimCore = -1;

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
			return protocolController.isCorePreemptionPermitted(candidate, cores[idx]);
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
		this.protocolController = new SmpProtocolController(
				configuration.getConcurrencyProtocol(),
				schedulingPolicy,
				availableResources,
				assignment,
				currentAttribution,
				pcbTable);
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
			if (victim == -1 || schedulingPolicy.isHigherUrgency(cores[victim], running)) {
				victim = c;
			}
		}
		return victim;
	}

	private int selectVictimCore() {
		return selectVictimCoreFor(null);
	}

	@Override
	public SimulationTrace run() {
		List<State> history = new ArrayList<>();
		int maxTicks = Math.max(100, RainbowConfig.getMaxLengthSimulation());

		try (SchedulingPolicy _ = schedulingPolicy) {
			while (currentTime < maxTicks && (!createdProcesses.isEmpty()
					|| schedulingPolicy.size() > 0 || hasActiveOrSwitchingCore())) {
				if (!hasActiveOrSwitchingCore() && schedulingPolicy.size() == 0 && !createdProcesses.isEmpty()) {
					int nextAt = createdProcesses.getFirst().getActivationTime();
					if (nextAt > currentTime) {
						int idleDur = Math.min(nextAt - currentTime, maxTicks - currentTime);
						currentTime += idleDur;
						SmpStateHistory.appendMergedState(history, computeSmpState(idleDur));
						if (currentTime >= maxTicks) {
							break;
						}
					}
				}

				activateArrivals();
				dispatchAndAcquireResources();

				if (!hasActiveOrSwitchingCore() && createdProcesses.isEmpty() && schedulingPolicy.size() == 0) {
					break;
				}

				if (!hasActiveOrSwitchingCore()) {
					currentTime++;
					SmpStateHistory.appendMergedState(history, computeSmpState(1));
					continue;
				}

				State tickState = computeSmpState(1);
				SmpStateHistory.appendMergedState(history, tickState);
				advanceOneTickAcrossCores();
			}

			boolean cappedWithPendingWork = currentTime >= maxTicks
					&& (!createdProcesses.isEmpty() || schedulingPolicy.size() > 0 || hasActiveOrSwitchingCore());
			State.Builder finalBuilder = computeSmpState(1).toBuilder();
			if (cappedWithPendingWork) {
				finalBuilder.decisionReason("Simulation tick cap reached (" + maxTicks + " ticks)");
			} else if (!pcbTable.isEmpty()) {
				finalBuilder.deadlock(true)
						.decisionReason("Deadlock: circular wait among blocked processes");
			} else {
				finalBuilder.decisionReason("All processes terminated");
			}
			history.add(finalBuilder.build());
			return SimulationTrace.of(configuration, history);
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
						protocolController.onProcessBlocked(cores[c], reqRes);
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
						&& protocolController.isCorePreemptionPermitted(topCandidate, cores[victim])) {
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
							protocolController.onProcessBlocked(cores[victim], reqRes);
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
		protocolController.enforceLockPriorityFloors();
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
			protocolController.onResourceAllocated(holder, resource);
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
				releaseAllResources(pcb);
				pcbTable.remove(pcb.getSimulatedProcess().getId());
				terminatedProcesses.add(pcb.getSimulatedProcess());
			} else if (sliced && coreSliceTicks[c] >= schedulingPolicy.sliceFor(pcb, defaultSlice)) {
				coreSliceTicks[c] = 0;
				cores[c] = null;
				sliceYielded.add(pcb);
			}
		}

		for (PCB yielded : sliceYielded) {
			schedulingPolicy.insert(yielded);
		}
		protocolController.enforceLockPriorityFloors();
	}

	private void releaseExpiredResources(PCB pcb) {
		Resource released = pcb.getReleasedResource();
		while (released != null) {
			LinkedList<PCB> holders = currentAttribution.get(released);
			if (holders != null) {
				holders.remove(pcb);
			}
			protocolController.recomputePriorityOnRelease(pcb);
			signalNextWaitingProcess(released);
			released = pcb.getReleasedResource();
		}
	}

	@Override
	protected void onProcessWoken(PCB woken) {
		protocolController.onProcessWoken(woken);
	}

	private State computeSmpState(int duration) {
		currentPcb = null;
		State baseState = super.computeState(duration);
		List<SimulatedProcess> perCore = new ArrayList<>(coreCount);
		for (int c = 0; c < coreCount; c++) {
			perCore.add(cores[c] != null ? cores[c].getSimulatedProcess() : null);
		}
		boolean violationFlag = protocolController.isIcppViolated();
		boolean anyBoosted = protocolController.hasAnyActiveBoost();
		boolean boostFlag = violationFlag || anyBoosted;
		protocolController.resetTickFlags();
		int checkEndTick = currentTime + (hasActiveOrSwitchingCore() ? duration : 0);
		String reason = SmpStateHistory.buildDecisionReason(
				schedulingPolicyName,
				cores,
				pendingCorePcb,
				coreOverheadTicks,
				stepNotes,
				boostFlag,
				violationFlag,
				schedulingPolicy.getStatusNote());
		stepNotes.clear();
		return baseState.toBuilder()
				.runningProcesses(perCore)
				.ceilingPriorityViolation(violationFlag)
				.priorityInversion(anyBoosted)
				.deadlineMissed(hasMissedExplicitDeadline(checkEndTick))
				.decisionReason(reason)
				.build();
	}
}
