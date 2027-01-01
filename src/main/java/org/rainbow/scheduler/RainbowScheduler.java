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
import org.rainbow.config.SystemBounds;
import org.rainbow.data.Configuration;
import org.rainbow.data.PCB;
import org.rainbow.data.Request;
import org.rainbow.data.Resource;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.SimulationTrace;
import org.rainbow.data.State;
import org.rainbow.data.StateBuilder;

/**
 * Discrete-event scheduler managing process activation, resource requests,
 * resource releases, and process termination.
 */
public class RainbowScheduler extends Scheduler {

	/** Remaining ticks until each discrete event category ({@code -1} when inactive). */
	protected int[] eventTable = new int[4];

	/** Event slot index for next process activation. */
	protected static final int EVENT_ACTIVATE_PROCESS = 0;

	/** Event slot index for next resource acquisition request. */
	protected static final int EVENT_REQUEST_RESOURCE = 1;

	/** Event slot index for next resource release. */
	protected static final int EVENT_RELEASE_RESOURCE = 2;

	/** Event slot index for completion of the running process. */
	protected static final int EVENT_TERMINATE_PROCESS = 3;

	/** Relative ticks to the earliest upcoming event for the active process. */
	protected int nextEventTime;

	/** Last process executed on this CPU (used to charge context-switch overhead). */
	protected PCB lastExecutedPcb;

	/** True while {@link ProcessDispatcherInterface#removeCurrentPcb()} is executing so release hooks avoid double-enqueue. */
	protected boolean removingCurrentPcb;

	/** Active simulation tick cap enforced by {@link #run()}. */
	protected int maxSimulationTicks = SystemBounds.DEFAULT_MAX_LENGTH_SIMULATION;

	State advanceActiveProcess(int time) {
		if (time < 1 || time > nextEventTime) {
			time = 1;
		}
		currentPcb.increaseExecutedTime(time);
		enforceLockPriorityFloors();
		State state = computeState(time);
		currentTime += time;
		for (int i = 0; i < eventTable.length; i++) {
			if (eventTable[i] > 0) {
				eventTable[i] -= time;
			}
		}
		return state;
	}

	void preemptRunningProcess() {
		resetProcessEvents();
		currentPcb = null;
	}

	void removeRunningProcess() {
		removingCurrentPcb = true;
		try {
			if (eventTable[EVENT_TERMINATE_PROCESS] == 0) {
				handleProcessTerminationEvent();
			}
			if (eventTable[EVENT_RELEASE_RESOURCE] == 0) {
				releaseResource(currentPcb);
			}
			resetProcessEvents();
			currentPcb = null;
		} finally {
			removingCurrentPcb = false;
		}
	}

	/**
	 * Hook allowing concurrency-protocol subclasses (such as SRP and NPCS) to defer
	 * preemption while a lock holder executes inside a protected critical section.
	 *
	 * @param candidate arriving or woken ready process requesting preemption
	 * @return {@code true} if preemption of {@link #currentPcb} is allowed
	 */
	protected boolean isPreemptionPermitted(PCB candidate) {
		return true;
	}

	/**
	 * Creates a discrete-event scheduler for the specified simulation configuration.
	 *
	 * @param configuration validated simulation configuration
	 */
	public RainbowScheduler(Configuration configuration) {
		super(configuration);
		resetProcessEvents();
		if (!createdProcesses.isEmpty()) {
			eventTable[EVENT_ACTIVATE_PROCESS] = createdProcesses.getFirst().getActivationTime();
		} else {
			eventTable[EVENT_ACTIVATE_PROCESS] = -1;
		}
		setProcessDispatcherInterface(new SingleCoreProcessDispatcher(this));
	}

	/** Resets process-scoped event countdowns to inactive ({@code -1}). */
	protected void resetProcessEvents() {
		eventTable[EVENT_REQUEST_RESOURCE] = -1;
		eventTable[EVENT_RELEASE_RESOURCE] = -1;
		eventTable[EVENT_TERMINATE_PROCESS] = -1;
	}

	/** Populates process-scoped event countdowns from {@link #currentPcb}. */
	protected void setProcessEvents() {
		eventTable[EVENT_REQUEST_RESOURCE] = currentPcb.nextRequestTime();
		eventTable[EVENT_RELEASE_RESOURCE] = currentPcb.firstReleaseTime();
		eventTable[EVENT_TERMINATE_PROCESS] = currentPcb.getRemainingTime();
	}

	/**
	 * Computes the number of ticks until the next process-scoped event fires.
	 *
	 * @return minimum positive countdown to the next event (at least termination time)
	 */
	protected int nextEventTime() {
		eventTable[EVENT_REQUEST_RESOURCE] = currentPcb.nextRequestTime();
		eventTable[EVENT_RELEASE_RESOURCE] = currentPcb.firstReleaseTime();
		eventTable[EVENT_TERMINATE_PROCESS] = currentPcb.getRemainingTime();
		int min = eventTable[EVENT_TERMINATE_PROCESS];
		for (int i = 0; i < eventTable.length - 1; i++) {
			if (eventTable[i] > 0 && eventTable[i] < min) {
				min = eventTable[i];
			}
		}
		return min;
	}

	/** Activates all processes whose activation time matches {@link #currentTime}. */
	protected void activate() {
		while (eventTable[EVENT_ACTIVATE_PROCESS] == 0) {
			SimulatedProcess process = createdProcesses.removeFirst();
			PCB newPcb = new PCB(process);
			pcbTable.put(process.getId(), newPcb);
			schedulingPolicy.insert(newPcb);

			if (!createdProcesses.isEmpty()) {
				eventTable[EVENT_ACTIVATE_PROCESS] =
						createdProcesses.getFirst().getActivationTime() - currentTime;
			} else {
				eventTable[EVENT_ACTIVATE_PROCESS] = -1;
			}
		}
	}

	/** Advances simulation clock by one tick and updates activation countdown. */
	protected void increaseCurrentTime() {
		currentTime++;
		if (eventTable[EVENT_ACTIVATE_PROCESS] > 0) {
			eventTable[EVENT_ACTIVATE_PROCESS]--;
		}
	}

	/**
	 * Advances simulation clock by {@code time} ticks and updates activation countdown.
	 *
	 * @param time elapsed simulation ticks
	 */
	protected void increaseCurrentTime(int time) {
		currentTime += time;
		if (eventTable[EVENT_ACTIVATE_PROCESS] > 0) {
			eventTable[EVENT_ACTIVATE_PROCESS] -= time;
		}
	}

	/**
	 * Fast-forwards idle intervals if needed and activates any processes ready at {@link #currentTime}.
	 *
	 * @param history accumulated simulation state list
	 */
	protected void handleProcessActivationEvent(List<State> history) {
		if (schedulingPolicy.size() == 0 && currentPcb == null
				&& eventTable[EVENT_ACTIVATE_PROCESS] > 0) {
			int remainingBudget = Math.max(0, maxSimulationTicks - currentTime);
			if (remainingBudget == 0) {
				return;
			}
			int idleDuration = Math.min(eventTable[EVENT_ACTIVATE_PROCESS], remainingBudget);
			increaseCurrentTime(idleDuration);
			history.add(computeState(idleDuration));
		}
		if (eventTable[EVENT_ACTIVATE_PROCESS] == 0) {
			activate();
		}
	}

	/**
	 * Dispatches the next ready process when CPU is idle (applying context-switch overhead if configured)
	 * and handles immediate resource requests.
	 *
	 * @param history accumulated simulation state list
	 */
	protected void handleProcessExtractionEvent(List<State> history) {
		if (currentPcb == null) {
			PCB extracted = schedulingPolicy.extract();
			if (extracted == null) {
				return;
			}
			if (contextSwitchCost > 0 && lastExecutedPcb != null && lastExecutedPcb != extracted) {
				String fromName = lastExecutedPcb.getSimulatedProcess().getName();
				String toName = extracted.getSimulatedProcess().getName();
				int remainingSwitch = contextSwitchCost;
				while (remainingSwitch > 0 && currentTime < maxSimulationTicks) {
					int step = Math.min(remainingSwitch, maxSimulationTicks - currentTime);
					if (eventTable[EVENT_ACTIVATE_PROCESS] > 0 && eventTable[EVENT_ACTIVATE_PROCESS] < step) {
						step = eventTable[EVENT_ACTIVATE_PROCESS];
					}
					increaseCurrentTime(step);
					State switchState = computeState(step).toBuilder()
							.decisionReason("Context switch overhead (" + fromName + " -> "
									+ toName + ", " + contextSwitchCost + " ticks)")
							.build();
					history.add(switchState);
					remainingSwitch -= step;
					if (eventTable[EVENT_ACTIVATE_PROCESS] == 0) {
						activate();
					}
				}
				if (currentTime >= maxSimulationTicks) {
					schedulingPolicy.insert(extracted);
					return;
				}
				if (schedulingPolicy instanceof Preemptive pre) {
					PCB top = schedulingPolicy.peekReady();
					if (top != null && pre.shouldPreempt(top, extracted) && isPreemptionPermitted(top)) {
						schedulingPolicy.insert(extracted);
						extracted = schedulingPolicy.extract();
					}
				}
			}
			currentPcb = extracted;
			lastExecutedPcb = extracted;
			LinkedList<Resource> preemptiveResources = currentPcb.getPreemptiveResources();
			if (preemptiveResources != null) {
				while (!preemptiveResources.isEmpty()) {
					attributePreemptiveResource(preemptiveResources.pop());
				}
			}
			setProcessEvents();
		}
		if (eventTable[EVENT_REQUEST_RESOURCE] == 0) {
			Resource resource = currentPcb.getResource();
			if (resource == null) {
				eventTable[EVENT_REQUEST_RESOURCE] = -1;
			} else if (allocate(resource)) {
				eventTable[EVENT_REQUEST_RESOURCE] = currentPcb.nextRequestTime();
			} else {
				blockCurrentPcb(resource);
			}
		}
	}

	/**
	 * Blocks {@link #currentPcb} onto {@code resource}'s assignment queue and clears the CPU slot.
	 *
	 * @param resource contended non-preemptive resource
	 */
	protected void blockCurrentPcb(Resource resource) {
		assignment.get(resource).insert(new Request(currentPcb));
		trackBlockedResource(resource);
		currentPcb = null;
		resetProcessEvents();
	}

	/**
	 * Hook invoked after scheduling policy execution so concurrency-protocol subclasses
	 * can preserve active lock-protocol priority floors against dynamic quantum decay.
	 */
	protected void enforceLockPriorityFloors() {
	}

	/**
	 * Advances the active scheduling policy (or idle clock) and appends the resulting {@link State}.
	 *
	 * @param history accumulated simulation state list
	 */
	protected void handleSchedulerAdvancementEvent(List<State> history) {
		if (currentTime >= maxSimulationTicks) {
			return;
		}
		if (currentPcb != null) {
			lastExecutedPcb = currentPcb;
			nextEventTime = Math.min(nextEventTime(), maxSimulationTicks - currentTime);
			history.add(schedulingPolicy.execute(nextEventTime));
			enforceLockPriorityFloors();
		} else {
			increaseCurrentTime();
			history.add(computeState(1));
		}
	}

	/** Completes execution of {@link #currentPcb}, releases its resources, and records termination. */
	protected void handleProcessTerminationEvent() {
		if (eventTable[EVENT_TERMINATE_PROCESS] == 0) {
			PCB terminated = currentPcb;
			currentPcb = null;
			resetProcessEvents();
			releaseAllResources(terminated);
			pcbTable.remove(terminated.getSimulatedProcess().getId());
			recordTerminatedProcess(terminated.getSimulatedProcess());
		}
	}

	/** Releases the resource whose hold duration expires at the current tick. */
	protected void handleResourceReleaseEvent() {
		if (eventTable[EVENT_RELEASE_RESOURCE] == 0) {
			eventTable[EVENT_RELEASE_RESOURCE] = currentPcb.firstReleaseTime();
			releaseResource(currentPcb);
		}
	}

	@Override
	public SimulationTrace run() {
		List<State> history = new ArrayList<>();
		maxSimulationTicks = Math.max(100, RainbowConfig.getMaxLengthSimulation());
		try (SchedulingPolicy _ = schedulingPolicy) {
			while (currentTime < maxSimulationTicks
					&& (schedulingPolicy.size() > 0 || eventTable[EVENT_ACTIVATE_PROCESS] > -1
							|| currentPcb != null)) {
				handleProcessActivationEvent(history);
				if (currentTime >= maxSimulationTicks) {
					break;
				}
				handleProcessExtractionEvent(history);
				if (currentTime >= maxSimulationTicks) {
					break;
				}
				handleSchedulerAdvancementEvent(history);
				handleProcessTerminationEvent();
				handleResourceReleaseEvent();
			}
			boolean cappedWithPendingWork = currentTime >= maxSimulationTicks
					&& (schedulingPolicy.size() > 0 || eventTable[EVENT_ACTIVATE_PROCESS] > -1
							|| currentPcb != null);
			StateBuilder finalBuilder = computeState(1).toBuilder();
			if (cappedWithPendingWork) {
				finalBuilder.decisionReason("Simulation tick cap reached (" + maxSimulationTicks + " ticks)");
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
}
