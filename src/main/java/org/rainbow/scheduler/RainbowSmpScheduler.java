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
import java.util.LinkedList;
import java.util.List;
import org.rainbow.config.RainbowConfig;
import org.rainbow.data.Configuration;
import org.rainbow.data.PCB;
import org.rainbow.data.Resource;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.SimulationTrace;
import org.rainbow.data.State;
import org.rainbow.data.StateBuilder;

/**
 * Multi-core Symmetric Multiprocessing (SMP) discrete-event scheduler supporting
 * {@code 2..16} concurrent CPU cores, parallel resource access ({@code READ}/{@code WRITE}),
 * ICPP priority ceiling elevation, and transitive dynamic Priority Inheritance ({@code rt_mutex}).
 */
public class RainbowSmpScheduler extends Scheduler {

	private final int coreCount;
	private final boolean anyCpuAffinity;
	private final PCB[] cores;
	private final PCB[] pendingCorePcb;
	private final int[] coreOverheadTicks;
	private final PCB[] lastCorePcb;
	private final boolean[] coreEverUsed;
	private final int[] coreSliceTicks;
	private final SmpProtocolController protocolController;
	private final List<String> stepNotes = new ArrayList<>();
	private int lastVictimCore = -1;

	State advanceSmpTime(int time) {
		currentTime += time;
		return computeSmpState(time);
	}

	PCB selectCurrentVictimPcb() {
		for (int c = 0; c < coreCount; c++) {
			if (cores[c] == null) {
				return null;
			}
		}
		int victim = selectVictimCore();
		lastVictimCore = victim;
		return (victim >= 0 && victim < cores.length) ? cores[victim] : null;
	}

	void preemptLastVictimCore() {
		int idx = lastVictimCore;
		if (idx >= 0 && idx < coreCount) {
			cores[idx] = null;
			coreSliceTicks[idx] = 0;
		}
	}

	boolean canPreemptLastVictimCore(PCB candidate) {
		int idx = lastVictimCore;
		if (idx < 0 || idx >= coreCount || cores[idx] == null) {
			return true;
		}
		return protocolController.isCorePreemptionPermitted(candidate, cores[idx]);
	}

	/**
	 * Creates an SMP discrete-event scheduler for configurations with {@code cpuCores >= 2}.
	 *
	 * @param configuration simulation configuration
	 */
	public RainbowSmpScheduler(Configuration configuration) {
		super(configuration);
		this.coreCount = Math.max(2, configuration.getCpuCores());
		boolean affinityPresent = false;
		if (configuration.getProcesses() != null) {
			for (SimulatedProcess sp : configuration.getProcesses()) {
				if (sp != null && !sp.getCpuAffinity().isEmpty()) {
					affinityPresent = true;
					break;
				}
			}
		}
		this.anyCpuAffinity = affinityPresent;
		this.cores = new PCB[coreCount];
		this.pendingCorePcb = new PCB[coreCount];
		this.coreOverheadTicks = new int[coreCount];
		this.lastCorePcb = new PCB[coreCount];
		this.coreEverUsed = new boolean[coreCount];
		this.coreSliceTicks = new int[coreCount];
		this.protocolController = new SmpProtocolController(
				configuration.getConcurrencyProtocol(),
				schedulingPolicy,
				availableResources,
				assignment,
				currentAttribution,
				pcbTable);
		setProcessDispatcherInterface(new SmpProcessDispatcher(this));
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
			if (running == null || running.getRemainingTime() <= 0) {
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
		State pendingState = null;
		int pendingDuration = 0;
		int maxTicks = Math.max(100, RainbowConfig.getMaxLengthSimulation());

		try (SchedulingPolicy _ = schedulingPolicy) {
			while (currentTime < maxTicks && (!createdProcesses.isEmpty()
					|| schedulingPolicy.size() > 0 || hasActiveOrSwitchingCore())) {
				if (!hasActiveOrSwitchingCore() && schedulingPolicy.size() == 0 && !createdProcesses.isEmpty()) {
					int nextAt = createdProcesses.getFirst().getActivationTime();
					if (nextAt > currentTime) {
						int idleDur = Math.min(nextAt - currentTime, maxTicks - currentTime);
						currentTime += idleDur;
						State idleState = computeSmpState(idleDur);
						if (pendingState == null) {
							pendingState = idleState;
							pendingDuration = idleState.getDuration();
						} else if (SmpStateHistory.statesEquivalent(pendingState, idleState)) {
							pendingDuration += idleState.getDuration();
						} else {
							history.add(finalizePendingState(pendingState, pendingDuration));
							pendingState = idleState;
							pendingDuration = idleState.getDuration();
						}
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
					State idleTick = computeSmpState(1);
					if (pendingState == null) {
						pendingState = idleTick;
						pendingDuration = 1;
					} else if (SmpStateHistory.statesEquivalent(pendingState, idleTick)) {
						pendingDuration++;
					} else {
						history.add(finalizePendingState(pendingState, pendingDuration));
						pendingState = idleTick;
						pendingDuration = 1;
					}
					continue;
				}

				State tickState = computeSmpState(1);
				if (pendingState == null) {
					pendingState = tickState;
					pendingDuration = 1;
				} else if (SmpStateHistory.statesEquivalent(pendingState, tickState)) {
					pendingDuration++;
				} else {
					history.add(finalizePendingState(pendingState, pendingDuration));
					pendingState = tickState;
					pendingDuration = 1;
				}
				advanceOneTickAcrossCores();
			}

			if (pendingState != null) {
				history.add(finalizePendingState(pendingState, pendingDuration));
			}

			boolean cappedWithPendingWork = currentTime >= maxTicks
					&& (!createdProcesses.isEmpty() || schedulingPolicy.size() > 0 || hasActiveOrSwitchingCore());
			StateBuilder finalBuilder = computeSmpStateBuilder(1);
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

	private static State finalizePendingState(State state, int duration) {
		return (state.getDuration() == duration) ? state : state.toBuilder(duration).build();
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
						trackBlockedResource(reqRes);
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
							trackBlockedResource(reqRes);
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
		coreEverUsed[coreIndex] = true;
		pcb.setLastCore(coreIndex);
		coreSliceTicks[coreIndex] = 0;
		attachPreemptiveHolds(pcb);
		return true;
	}

	private PCB extractEligibleForCore(int coreIndex, boolean requireWarmLastCore) {
		if (schedulingPolicy.size() <= 0) {
			return null;
		}
		if (requireWarmLastCore && !coreEverUsed[coreIndex]) {
			return null;
		}
		if (!anyCpuAffinity && !requireWarmLastCore) {
			return schedulingPolicy.extract();
		}
		return schedulingPolicy.extractMatching(item ->
				item.getSimulatedProcess().isCoreAllowed(coreIndex, coreCount)
						&& (!requireWarmLastCore || item.getLastCore() == coreIndex));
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
		PCB[] ranThisTick = new PCB[coreCount];

		// Phase 1: advance all concurrently running cores and overhead countdowns atomically
		// before any resource release can wake a higher-priority task and preempt another core.
		for (int c = 0; c < coreCount; c++) {
			if (coreOverheadTicks[c] > 0) {
				coreOverheadTicks[c]--;
				if (coreOverheadTicks[c] == 0 && pendingCorePcb[c] != null) {
					PCB promoted = pendingCorePcb[c];
					pendingCorePcb[c] = null;
					cores[c] = promoted;
					lastCorePcb[c] = promoted;
					coreEverUsed[c] = true;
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
			ranThisTick[c] = pcb;
		}

		// Phase 2: detach all completed cores first so lock wakeups cannot preempt a finished task,
		// then process resource releases, completions, and time-slice yields at the tick boundary.
		for (int c = 0; c < coreCount; c++) {
			PCB pcb = ranThisTick[c];
			if (pcb != null && pcb.getRemainingTime() <= 0 && cores[c] == pcb) {
				cores[c] = null;
				coreSliceTicks[c] = 0;
			}
		}

		List<PCB> sliceYielded = new ArrayList<>();
		for (int c = 0; c < coreCount; c++) {
			PCB pcb = ranThisTick[c];
			if (pcb == null) {
				continue;
			}
			releaseExpiredResources(pcb);

			if (pcb.getRemainingTime() <= 0) {
				releaseAllResources(pcb);
				pcbTable.remove(pcb.getSimulatedProcess().getId());
				recordTerminatedProcess(pcb.getSimulatedProcess());
			} else if (sliced && cores[c] == pcb
					&& coreSliceTicks[c] >= schedulingPolicy.sliceFor(pcb, defaultSlice)) {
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
			markHeldResourceDirty(released);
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
		return computeSmpStateBuilder(duration).build();
	}

	private StateBuilder computeSmpStateBuilder(int duration) {
		currentPcb = null;
		for (Resource reordered : protocolController.drainReorderedBlockedResources()) {
			markBlockedResourceDirty(reordered);
		}
		StateBuilder builder = super.createStateBuilder(duration);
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
		return builder
				.runningProcesses(perCore)
				.ceilingPriorityViolation(violationFlag)
				.priorityInversion(anyBoosted)
				.deadlineMissed(hasMissedExplicitDeadline(checkEndTick))
				.decisionReason(reason);
	}
}
