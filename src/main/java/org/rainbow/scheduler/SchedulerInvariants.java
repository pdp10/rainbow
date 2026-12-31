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
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.rainbow.data.AccessMode;
import org.rainbow.data.ConcurrencyProtocol;
import org.rainbow.data.NoPreemptiveResource;
import org.rainbow.data.Resource;
import org.rainbow.data.ResourceAttribution;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.SimulationTrace;
import org.rainbow.data.State;

/**
 * Formal runtime contract verifier checking core operating-system and real-time scheduling
 * invariants on discrete {@link State} snapshots and complete simulation traces:
 * <ul>
 * <li><b>State partitioning:</b> Every process belongs to at most one execution state at any tick
 * ({@code running}, {@code ready}, {@code blocked}, or {@code terminated}) and never runs
 * simultaneously on two SMP cores.</li>
 * <li><b>Mutual exclusion and capacity:</b> No resource is held simultaneously in exclusive and
 * shared mode, exclusive holders never exceed resource multiplicity, and terminated processes
 * hold or wait on zero resources.</li>
 * <li><b>Concurrency protocol guarantees:</b> Active priorities satisfy Priority Inheritance,
 * Windows NT AutoBoost (including the variable-band ceiling {@code 15}), and ICPP ceiling
 * elevation invariants when active.</li>
 * <li><b>Trace monotonicity:</b> Terminated process sets never shrink across ticks, and deadlock
 * is flagged only on the terminal snapshot.</li>
 * </ul>
 */
public final class SchedulerInvariants {

	private SchedulerInvariants() {
	}

	/**
	 * Verifies all formal single-tick scheduler invariants on {@code state} under {@code protocol}.
	 *
	 * @param state    discrete state snapshot to verify
	 * @param protocol active concurrency protocol (defaults to {@link ConcurrencyProtocol#NONE} if {@code null})
	 * @throws IllegalStateException if any invariant is violated
	 */
	public static void verifyState(State state, ConcurrencyProtocol protocol) {
		if (state == null) {
			throw new IllegalStateException("Scheduler invariant violation: state snapshot must not be null");
		}
		if (state.getDuration() < 1) {
			throw new IllegalStateException(
					"Scheduler invariant violation: state duration must be >= 1, got " + state.getDuration());
		}
		ConcurrencyProtocol effectiveProtocol = (protocol != null) ? protocol : ConcurrencyProtocol.NONE;

		// 1. Disjoint process-state partitioning across running, ready, blocked, and terminated
		Set<Integer> runningIds = new HashSet<>();
		for (SimulatedProcess p : state.getRunningProcesses()) {
			if (p != null && !runningIds.add(p.getId())) {
				throw new IllegalStateException(
						"Scheduler invariant violation: process " + p.getName()
								+ " (id=" + p.getId() + ") executing on multiple cores simultaneously");
			}
		}

		Set<Integer> readyIds = new HashSet<>();
		for (SimulatedProcess p : state.getReady()) {
			if (p == null || p.getActivationTime() < 0) {
				// Skip legacy multi-queue header sentinel entries (activationTime == -1)
				continue;
			}
			Integer pid = p.getId();
			if (!readyIds.add(pid)) {
				throw new IllegalStateException(
						"Scheduler invariant violation: process " + p.getName()
								+ " (id=" + pid + ") duplicated in ready queue");
			}
			if (runningIds.contains(pid)) {
				throw new IllegalStateException(
						"Scheduler invariant violation: process " + p.getName()
								+ " (id=" + pid + ") is simultaneously running and ready");
			}
		}

		Set<Integer> blockedIds = new HashSet<>();
		Map<Resource, List<SimulatedProcess>> waitersByResource = new HashMap<>();
		for (ResourceAttribution ra : state.getBlockedQueues()) {
			if (ra == null || ra.getResource() == null) {
				continue;
			}
			List<SimulatedProcess> waiters = ra.getProcessList();
			waitersByResource.put(ra.getResource(), waiters);
			for (SimulatedProcess p : waiters) {
				if (p == null) {
					continue;
				}
				Integer pid = p.getId();
				if (!blockedIds.add(pid)) {
					throw new IllegalStateException(
							"Scheduler invariant violation: process " + p.getName()
									+ " (id=" + pid + ") blocked on multiple resources simultaneously");
				}
				if (runningIds.contains(pid)) {
					throw new IllegalStateException(
							"Scheduler invariant violation: process " + p.getName()
									+ " (id=" + pid + ") is simultaneously running and blocked");
				}
				if (readyIds.contains(pid)) {
					throw new IllegalStateException(
							"Scheduler invariant violation: process " + p.getName()
									+ " (id=" + pid + ") is simultaneously ready and blocked");
				}
			}
		}

		Set<Integer> terminatedIds = new HashSet<>();
		for (SimulatedProcess p : state.getTerminated()) {
			if (p == null) {
				continue;
			}
			Integer pid = p.getId();
			if (!terminatedIds.add(pid)) {
				throw new IllegalStateException(
						"Scheduler invariant violation: process " + p.getName()
								+ " (id=" + pid + ") duplicated in terminated list");
			}
			if (runningIds.contains(pid) || readyIds.contains(pid) || blockedIds.contains(pid)) {
				throw new IllegalStateException(
						"Scheduler invariant violation: terminated process " + p.getName()
								+ " (id=" + pid + ") is still active (running/ready/blocked)");
			}
		}

		// 2. Mutual exclusion, multiplicity bounds, and lock-protocol priority guarantees
		Map<Integer, Integer> activePrios = state.getActivePriorities();
		for (ResourceAttribution ra : state.getAttributedResources()) {
			if (ra == null || ra.getResource() == null) {
				continue;
			}
			Resource resource = ra.getResource();
			List<SimulatedProcess> holders = ra.getProcessList();
			int sharedCount = 0;
			int exclusiveCount = 0;
			for (int i = 0; i < holders.size(); i++) {
				SimulatedProcess holder = holders.get(i);
				if (holder == null) {
					continue;
				}
				if (terminatedIds.contains(holder.getId())) {
					throw new IllegalStateException(
							"Scheduler invariant violation: terminated process " + holder.getName()
									+ " still holds resource " + resource.getName());
				}
				if (ra.getModeAt(i) == AccessMode.SHARED) {
					sharedCount++;
				} else {
					exclusiveCount++;
				}
			}
			if (exclusiveCount > 0 && sharedCount > 0) {
				throw new IllegalStateException(
						"Scheduler invariant violation: resource " + resource.getName()
								+ " simultaneously held in EXCLUSIVE and SHARED modes");
			}
			if (exclusiveCount > resource.getMultiplicity()) {
				throw new IllegalStateException(
						"Scheduler invariant violation: resource " + resource.getName()
								+ " has " + exclusiveCount + " exclusive holders exceeding multiplicity "
								+ resource.getMultiplicity());
			}

			// 3. Concurrency protocol priority invariants for non-preemptive locks
			if (resource instanceof NoPreemptiveResource npr && effectiveProtocol != ConcurrencyProtocol.NONE) {
				verifyLockProtocolInvariants(state, effectiveProtocol, npr, holders,
						waitersByResource.get(resource), activePrios);
			}
		}
	}

	private static void verifyLockProtocolInvariants(
			State state,
			ConcurrencyProtocol protocol,
			NoPreemptiveResource resource,
			List<SimulatedProcess> holders,
			List<SimulatedProcess> waiters,
			Map<Integer, Integer> activePrios) {
		if (holders.isEmpty()) {
			return;
		}
		if (protocol == ConcurrencyProtocol.ICPP && !state.isCeilingPriorityViolation()) {
			int ceiling = resource.getCeilingPriority();
			for (SimulatedProcess holder : holders) {
				if (holder == null || holder.getInitialPriority() > ceiling) {
					continue;
				}
				Integer active = activePrios.get(holder.getId());
				int effectivePrio = (active != null) ? active.intValue() : holder.getInitialPriority();
				if (effectivePrio < ceiling) {
					throw new IllegalStateException(
							"ICPP invariant violation: holder " + holder.getName()
									+ " activePriority=" + effectivePrio + " < ceiling=" + ceiling
									+ " for resource " + resource.getName());
				}
			}
		} else if (protocol == ConcurrencyProtocol.PRIORITY_INHERITANCE && waiters != null && !waiters.isEmpty()) {
			int maxWaiterPrio = Integer.MIN_VALUE;
			for (SimulatedProcess waiter : waiters) {
				if (waiter == null) {
					continue;
				}
				Integer wp = activePrios.get(waiter.getId());
				int prio = (wp != null) ? wp.intValue() : waiter.getInitialPriority();
				if (prio > maxWaiterPrio) {
					maxWaiterPrio = prio;
				}
			}
			for (SimulatedProcess holder : holders) {
				if (holder == null) {
					continue;
				}
				Integer hp = activePrios.get(holder.getId());
				int effectivePrio = (hp != null) ? hp.intValue() : holder.getInitialPriority();
				if (effectivePrio < maxWaiterPrio) {
					throw new IllegalStateException(
							"Priority Inheritance invariant violation: holder " + holder.getName()
									+ " activePriority=" + effectivePrio + " < max waiter priority=" + maxWaiterPrio
									+ " on resource " + resource.getName());
				}
			}
		} else if (protocol == ConcurrencyProtocol.WINDOWS_AUTOBOOST && waiters != null && !waiters.isEmpty()) {
			int maxCappedWaiter = Integer.MIN_VALUE;
			for (SimulatedProcess waiter : waiters) {
				if (waiter == null) {
					continue;
				}
				Integer wp = activePrios.get(waiter.getId());
				int prio = (wp != null) ? wp.intValue() : waiter.getInitialPriority();
				int capped = Math.min(RainbowWindowsAutoBoostScheduler.NT_VARIABLE_CEILING, prio);
				if (capped > maxCappedWaiter) {
					maxCappedWaiter = capped;
				}
			}
			for (SimulatedProcess holder : holders) {
				if (holder == null
						|| holder.getInitialPriority() > RainbowWindowsAutoBoostScheduler.NT_VARIABLE_CEILING) {
					continue;
				}
				Integer hp = activePrios.get(holder.getId());
				int effectivePrio = (hp != null) ? hp.intValue() : holder.getInitialPriority();
				if (effectivePrio > RainbowWindowsAutoBoostScheduler.NT_VARIABLE_CEILING) {
					throw new IllegalStateException(
							"Windows AutoBoost invariant violation: variable-band holder " + holder.getName()
									+ " crossed RT ceiling 15 with activePriority=" + effectivePrio);
				}
				if (effectivePrio < maxCappedWaiter) {
					throw new IllegalStateException(
							"Windows AutoBoost invariant violation: variable-band holder " + holder.getName()
									+ " activePriority=" + effectivePrio + " < capped waiter priority=" + maxCappedWaiter
									+ " on resource " + resource.getName());
				}
			}
		}
	}

	/**
	 * Verifies every state in {@code trace} together with trace-level monotonicity invariants.
	 *
	 * @param trace    ordered simulation state history
	 * @param protocol active concurrency protocol
	 * @throws IllegalStateException if any state or trace invariant is violated
	 */
	public static void verifyTrace(List<State> trace, ConcurrencyProtocol protocol) {
		if (trace == null || trace.isEmpty()) {
			throw new IllegalStateException("Scheduler invariant violation: trace must not be null or empty");
		}
		Set<Integer> prevTerminated = new HashSet<>();
		State prevState = null;
		int lastIdx = trace.size() - 1;
		for (int i = 0; i < trace.size(); i++) {
			State state = trace.get(i);
			if (prevState != null && state == prevState) {
				if (state.isDeadlock() && i != lastIdx) {
					throw new IllegalStateException(
							"Scheduler invariant violation: deadlock flagged at non-terminal state index " + i);
				}
				continue;
			}
			verifyState(state, protocol);
			if (state.isDeadlock() && i != lastIdx) {
				throw new IllegalStateException(
						"Scheduler invariant violation: deadlock flagged at non-terminal state index " + i);
			}
			Set<Integer> currentTerminated = new HashSet<>();
			for (SimulatedProcess p : state.getTerminated()) {
				if (p != null) {
					currentTerminated.add(p.getId());
				}
			}
			if (!currentTerminated.containsAll(prevTerminated)) {
				throw new IllegalStateException(
						"Scheduler invariant violation: terminated set shrank at state index " + i);
			}
			prevTerminated = currentTerminated;
			prevState = state;
		}
	}

	/**
	 * Verifies every interval in an immutable {@link SimulationTrace} using the trace's
	 * effective concurrency protocol.
	 *
	 * @param trace immutable simulation trace to verify
	 * @throws IllegalStateException if {@code trace} is {@code null} or any invariant is violated
	 */
	public static void verifyTrace(SimulationTrace trace) {
		if (trace == null) {
			throw new IllegalStateException("Scheduler invariant violation: trace must not be null");
		}
		verifyTrace(trace.getIntervals(), trace.getEffectiveConfiguration().getConcurrencyProtocol());
	}

	/**
	 * Assertion helper invoking {@link #verifyTrace(SimulationTrace)} and returning
	 * {@code true} when all invariants hold. Intended for {@code assert} statements.
	 *
	 * @param trace immutable simulation trace to verify
	 * @return {@code true} if all invariants hold
	 */
	public static boolean checkTrace(SimulationTrace trace) {
		verifyTrace(trace);
		return true;
	}

	/**
	 * Assertion helper invoking {@link #verifyState(State, ConcurrencyProtocol)} and returning
	 * {@code true} when all invariants hold. Intended for {@code assert} statements.
	 *
	 * @param state    discrete state snapshot to verify
	 * @param protocol active concurrency protocol
	 * @return {@code true} if all invariants hold
	 */
	public static boolean checkState(State state, ConcurrencyProtocol protocol) {
		verifyState(state, protocol);
		return true;
	}

	/**
	 * Assertion helper invoking {@link #verifyTrace(List, ConcurrencyProtocol)} and returning
	 * {@code true} when all trace invariants hold. Intended for {@code assert} statements.
	 *
	 * @param trace    ordered simulation state history
	 * @param protocol active concurrency protocol
	 * @return {@code true} if all invariants hold
	 */
	public static boolean checkTrace(List<State> trace, ConcurrencyProtocol protocol) {
		verifyTrace(trace, protocol);
		return true;
	}
}
