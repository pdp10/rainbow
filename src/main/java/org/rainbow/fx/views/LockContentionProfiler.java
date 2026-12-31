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
package org.rainbow.fx.views;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import org.rainbow.data.NoPreemptiveResource;
import org.rainbow.data.Resource;
import org.rainbow.data.ResourceAttribution;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;

/**
 * Pure JavaFX-free lock contention profiler and on-demand hotspot/deadlock subgraph extractor
 * scaling cleanly to thousands of locks and 1,000,000-tick traces in a single interval-skipping pass.
 */
public final class LockContentionProfiler {

	/** Resource count above which {@link ResourcesGraphPane} recommends Profiler mode automatically. */
	public static final int AUTO_PROFILER_RESOURCE_THRESHOLD = 50;

	/** Default maximum rows displayed in the Top-K Contention Profiler table. */
	public static final int DEFAULT_TOP_K = 100;

	private LockContentionProfiler() {
	}

	/**
	 * Returns whether a configuration has enough resources that Profiler mode should activate
	 * automatically using the default threshold ({@value #AUTO_PROFILER_RESOURCE_THRESHOLD}).
	 *
	 * @param resourceCount total configured resources
	 * @return {@code true} if {@code resourceCount > 50}
	 */
	public static boolean shouldAutoEnableProfiler(int resourceCount) {
		return shouldAutoEnableProfiler(resourceCount, AUTO_PROFILER_RESOURCE_THRESHOLD);
	}

	/**
	 * Returns whether Profiler mode should auto-activate given a user-configured resource threshold
	 * ({@code <= 0} disables auto-activation).
	 *
	 * @param resourceCount     total configured resources
	 * @param resourceThreshold threshold above which Profiler activates ({@code <= 0} disables)
	 * @return {@code true} if auto-Profiler should activate
	 */
	public static boolean shouldAutoEnableProfiler(int resourceCount, int resourceThreshold) {
		return resourceThreshold > 0 && resourceCount > resourceThreshold;
	}

	/**
	 * Computes ranked per-resource contention metrics in one run-length-skipping pass over {@code stateTimeline}.
	 *
	 * @param resources     configured resources (may be empty)
	 * @param stateTimeline tick-ordered trace states (may be empty or {@code null})
	 * @return sorted immutable list of {@link LockContentionEntry} (deadlock cycles &amp; hottest locks first)
	 */
	public static List<LockContentionEntry> profile(List<Resource> resources, List<State> stateTimeline) {
		if (resources == null || resources.isEmpty()) {
			return List.of();
		}
		int rCount = resources.size();
		Map<String, Integer> idxByName = new HashMap<>(rCount * 2);
		for (int i = 0; i < rCount; i++) {
			Resource r = resources.get(i);
			if (r != null) {
				idxByName.put(r.getName(), Integer.valueOf(i));
			}
		}

		long[] blockedWaitTicks = new long[rCount];
		long[] heldTicks = new long[rCount];
		int[] peakWaiters = new int[rCount];
		int[] contentionTicks = new int[rCount];
		int[] boostOverlapTicks = new int[rCount];
		int[] firstContentionTick = new int[rCount];
		for (int i = 0; i < rCount; i++) {
			firstContentionTick[i] = -1;
		}

		State lastDeadlockState = null;
		if (stateTimeline != null && !stateTimeline.isEmpty()) {
			Iterator<State> it = stateTimeline.iterator();
			State runState = it.next();
			int runStart = 0;
			int tick = 1;
			while (it.hasNext()) {
				State next = it.next();
				if (next != runState) {
					int dur = tick - runStart;
					accumulateState(runState, runStart, dur, idxByName,
							blockedWaitTicks, heldTicks, peakWaiters, contentionTicks,
							boostOverlapTicks, firstContentionTick);
					if (runState != null && runState.isDeadlock()) {
						lastDeadlockState = runState;
					}
					runState = next;
					runStart = tick;
				}
				tick++;
			}
			int tailDur = tick - runStart;
			accumulateState(runState, runStart, tailDur, idxByName,
					blockedWaitTicks, heldTicks, peakWaiters, contentionTicks,
					boostOverlapTicks, firstContentionTick);
			if (runState != null && runState.isDeadlock()) {
				lastDeadlockState = runState;
			}
		}

		Set<String> cycleResources = (lastDeadlockState != null)
				? extractDeadlockCycleResources(lastDeadlockState)
				: Set.of();

		List<LockContentionEntry> entries = new ArrayList<>(rCount);
		for (int i = 0; i < rCount; i++) {
			Resource r = resources.get(i);
			if (r == null) {
				continue;
			}
			int ceil = (r instanceof NoPreemptiveResource npr) ? npr.getCeilingPriority() : Integer.MIN_VALUE;
			entries.add(new LockContentionEntry(
					r.getName(),
					r.getMultiplicity(),
					ceil,
					blockedWaitTicks[i],
					heldTicks[i],
					peakWaiters[i],
					contentionTicks[i],
					boostOverlapTicks[i],
					firstContentionTick[i],
					cycleResources.contains(r.getName())));
		}

		entries.sort(Comparator
				.comparing(LockContentionEntry::inDeadlockCycle).reversed()
				.thenComparing(Comparator.comparingLong(LockContentionEntry::totalBlockedWaitTicks).reversed())
				.thenComparing(Comparator.comparingInt(LockContentionEntry::peakWaiters).reversed())
				.thenComparing(Comparator.comparingLong(LockContentionEntry::totalHeldTicks).reversed())
				.thenComparing(LockContentionEntry::resourceName));
		return List.copyOf(entries);
	}

	/**
	 * Extracts the exact set of resource names participating in circular wait-for deadlock cycles
	 * in {@code state} (using Kahn's iterative sink pruning).
	 *
	 * @param state simulation state to inspect
	 * @return immutable set of resource names belonging to a deadlock cycle
	 */
	public static Set<String> extractDeadlockCycleResources(State state) {
		if (state == null || state.getBlockedQueues().isEmpty()) {
			return Set.of();
		}
		Map<String, Set<String>> out = new LinkedHashMap<>();
		Map<String, Integer> outDeg = new LinkedHashMap<>();
		Map<String, Set<String>> in = new LinkedHashMap<>();

		for (ResourceAttribution ra : state.getAttributedResources()) {
			if (ra == null || ra.getResource() == null || ra.getProcessList() == null) {
				continue;
			}
			String rNode = "R:" + ra.getResource().getName();
			for (SimulatedProcess p : ra.getProcessList()) {
				if (p != null) {
					addEdge(rNode, "P:" + p.getId(), out, in, outDeg);
				}
			}
		}
		for (ResourceAttribution ra : state.getBlockedQueues()) {
			if (ra == null || ra.getResource() == null || ra.getProcessList() == null) {
				continue;
			}
			String rNode = "R:" + ra.getResource().getName();
			for (SimulatedProcess p : ra.getProcessList()) {
				if (p != null) {
					addEdge("P:" + p.getId(), rNode, out, in, outDeg);
				}
			}
		}

		// Iteratively prune nodes with out-degree 0 or in-degree 0
		Set<String> remaining = new HashSet<>(outDeg.keySet());
		Map<String, Integer> inDeg = new HashMap<>();
		for (String n : remaining) {
			inDeg.put(n, Integer.valueOf(in.getOrDefault(n, Set.of()).size()));
		}
		Queue<String> queue = new ArrayDeque<>();
		for (String n : remaining) {
			if (outDeg.getOrDefault(n, Integer.valueOf(0)).intValue() == 0
					|| inDeg.getOrDefault(n, Integer.valueOf(0)).intValue() == 0) {
				queue.add(n);
			}
		}
		while (!queue.isEmpty()) {
			String cur = queue.poll();
			if (!remaining.remove(cur)) {
				continue;
			}
			for (String pred : in.getOrDefault(cur, Set.of())) {
				if (remaining.contains(pred)) {
					int nextOut = outDeg.getOrDefault(pred, Integer.valueOf(1)).intValue() - 1;
					outDeg.put(pred, Integer.valueOf(nextOut));
					if (nextOut <= 0) {
						queue.add(pred);
					}
				}
			}
			for (String succ : out.getOrDefault(cur, Set.of())) {
				if (remaining.contains(succ)) {
					int nextIn = inDeg.getOrDefault(succ, Integer.valueOf(1)).intValue() - 1;
					inDeg.put(succ, Integer.valueOf(nextIn));
					if (nextIn <= 0) {
						queue.add(succ);
					}
				}
			}
		}

		Set<String> cycleResources = new LinkedHashSet<>();
		for (String node : remaining) {
			if (node.startsWith("R:")) {
				cycleResources.add(node.substring(2));
			}
		}
		return Set.copyOf(cycleResources);
	}

	/**
	 * Extracts the focused subgraph of resource names relevant to {@code focusResourceName}
	 * (the target resource plus any locks simultaneously held by its waiters or awaited by its holders),
	 * or the exact deadlock cycle resources when {@code deadlockOnly} is {@code true}.
	 *
	 * @param state             state snapshot to inspect
	 * @param focusResourceName selected hotspot resource name (ignored if {@code deadlockOnly})
	 * @param deadlockOnly      {@code true} to extract only resources in the deadlock cycle
	 * @return ordered set of resource names belonging to the focused subgraph
	 */
	public static Set<String> extractSubgraphResources(
			State state, String focusResourceName, boolean deadlockOnly) {
		if (state == null) {
			return Set.of();
		}
		if (deadlockOnly) {
			return extractDeadlockCycleResources(state);
		}
		if (focusResourceName == null || focusResourceName.isBlank()) {
			return Set.of();
		}
		Set<String> subRes = new LinkedHashSet<>();
		subRes.add(focusResourceName);

		Set<Integer> involvedPids = new HashSet<>();
		for (ResourceAttribution ra : state.getAttributedResources()) {
			if (ra != null && ra.getResource() != null && focusResourceName.equals(ra.getResource().getName())) {
				for (SimulatedProcess p : ra.getProcessList()) {
					if (p != null) {
						involvedPids.add(p.getId());
					}
				}
			}
		}
		for (ResourceAttribution ra : state.getBlockedQueues()) {
			if (ra != null && ra.getResource() != null && focusResourceName.equals(ra.getResource().getName())) {
				for (SimulatedProcess p : ra.getProcessList()) {
					if (p != null) {
						involvedPids.add(p.getId());
					}
				}
			}
		}
		// Include 1-hop related resources held or awaited by the directly involved processes (capped at 12)
		for (ResourceAttribution ra : state.getAttributedResources()) {
			if (subRes.size() >= 12) {
				break;
			}
			if (ra != null && ra.getResource() != null) {
				for (SimulatedProcess p : ra.getProcessList()) {
					if (p != null && involvedPids.contains(p.getId())) {
						subRes.add(ra.getResource().getName());
						break;
					}
				}
			}
		}
		for (ResourceAttribution ra : state.getBlockedQueues()) {
			if (subRes.size() >= 12) {
				break;
			}
			if (ra != null && ra.getResource() != null) {
				for (SimulatedProcess p : ra.getProcessList()) {
					if (p != null && involvedPids.contains(p.getId())) {
						subRes.add(ra.getResource().getName());
						break;
					}
				}
			}
		}
		return Set.copyOf(subRes);
	}

	private static void accumulateState(
			State st,
			int runStart,
			int duration,
			Map<String, Integer> idxByName,
			long[] blockedWaitTicks,
			long[] heldTicks,
			int[] peakWaiters,
			int[] contentionTicks,
			int[] boostOverlapTicks,
			int[] firstContentionTick) {
		if (st == null || duration <= 0) {
			return;
		}
		boolean boosted = st.isPriorityInversion() || st.isCeilingPriorityViolation();
		for (ResourceAttribution ra : st.getAttributedResources()) {
			if (ra == null || ra.getResource() == null || ra.getProcessList() == null) {
				continue;
			}
			int count = ra.getProcessList().size();
			if (count <= 0) {
				continue;
			}
			Integer idx = idxByName.get(ra.getResource().getName());
			if (idx != null) {
				heldTicks[idx.intValue()] += (long) count * duration;
			}
		}
		for (ResourceAttribution ra : st.getBlockedQueues()) {
			if (ra == null || ra.getResource() == null || ra.getProcessList() == null) {
				continue;
			}
			int count = ra.getProcessList().size();
			if (count <= 0) {
				continue;
			}
			Integer idx = idxByName.get(ra.getResource().getName());
			if (idx != null) {
				int i = idx.intValue();
				blockedWaitTicks[i] += (long) count * duration;
				if (count > peakWaiters[i]) {
					peakWaiters[i] = count;
				}
				contentionTicks[i] += duration;
				if (boosted) {
					boostOverlapTicks[i] += duration;
				}
				if (firstContentionTick[i] < 0) {
					firstContentionTick[i] = runStart;
				}
			}
		}
	}

	private static void addEdge(
			String from,
			String to,
			Map<String, Set<String>> out,
			Map<String, Set<String>> in,
			Map<String, Integer> outDeg) {
		outDeg.putIfAbsent(from, Integer.valueOf(0));
		outDeg.putIfAbsent(to, Integer.valueOf(0));
		if (out.computeIfAbsent(from, k -> new LinkedHashSet<>()).add(to)) {
			outDeg.put(from, Integer.valueOf(outDeg.get(from).intValue() + 1));
		}
		in.computeIfAbsent(to, k -> new LinkedHashSet<>()).add(from);
	}
}
