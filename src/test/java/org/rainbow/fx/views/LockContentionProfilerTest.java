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

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.rainbow.config.RagViewMode;
import org.rainbow.config.RainbowConfig;
import org.rainbow.data.Configuration;
import org.rainbow.data.Id;
import org.rainbow.data.NoPreemptiveResource;
import org.rainbow.data.Resource;
import org.rainbow.data.ResourceAttribution;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.SimulationTrace;
import org.rainbow.data.State;
import org.rainbow.io.ConfigurationFileService;
import org.rainbow.simulation.SimulationEngine;

/**
 * Unit tests for {@link LockContentionProfiler} and {@link LockContentionEntry} covering
 * contention ranking, deadlock cycle extraction, on-demand hotspot subgraphs, large-scale
 * 2,000-resource profiling, and invalid/empty edge cases.
 */
class LockContentionProfilerTest {

	@BeforeEach
	void resetState() {
		Id.resetCounter();
		RainbowConfig.setRainbowConfig();
	}

	@Test
	void autoProfilerThresholdAndModeEnumHandleValidAndInvalidTokens() {
		assertFalse(LockContentionProfiler.shouldAutoEnableProfiler(50));
		assertTrue(LockContentionProfiler.shouldAutoEnableProfiler(51));
		assertFalse(LockContentionProfiler.shouldAutoEnableProfiler(200, 0));
		assertTrue(LockContentionProfiler.shouldAutoEnableProfiler(15, 10));
		assertFalse(LockContentionProfiler.shouldAutoEnableProfiler(10, 10));
		assertEquals(RagViewMode.PROFILER, RagViewMode.fromName("profiler"));
		assertEquals(RagViewMode.PROFILER, RagViewMode.fromName("PROFILER"));
	}

	@Test
	void ranksContendedLocksDetectsDeadlockCycleAndExtractsFocusedSubgraphs() {
		SimulatedProcess p1 = new SimulatedProcess("P1", 0, 10, 5);
		SimulatedProcess p2 = new SimulatedProcess("P2", 0, 10, 5);
		SimulatedProcess p3 = new SimulatedProcess("P3", 0, 10, 5);
		NoPreemptiveResource rCold = new NoPreemptiveResource("ColdLock", 1, 10);
		NoPreemptiveResource rHot = new NoPreemptiveResource("HotLock", 1, 10);
		NoPreemptiveResource rCycleA = new NoPreemptiveResource("CycleA", 1, 10);
		NoPreemptiveResource rCycleB = new NoPreemptiveResource("CycleB", 1, 10);
		List<Resource> allRes = List.of(rCold, rHot, rCycleA, rCycleB);

		// 10 ticks: P1 holds HotLock, P2 & P3 blocked on HotLock with priority boost active
		State sHot = State.builder(10)
				.running(p1)
				.attributedResources(List.of(new ResourceAttribution(rHot, List.of(p1))))
				.blocked(List.of(new ResourceAttribution(rHot, List.of(p2, p3))))
				.priorityInversion(true)
				.build();
		// Final tick: deadlock cycle P1 holds CycleA waits CycleB; P2 holds CycleB waits CycleA
		State sDead = State.builder(1)
				.attributedResources(List.of(
						new ResourceAttribution(rCycleA, List.of(p1)),
						new ResourceAttribution(rCycleB, List.of(p2))))
				.blocked(List.of(
						new ResourceAttribution(rCycleB, List.of(p1)),
						new ResourceAttribution(rCycleA, List.of(p2))))
				.deadlock(true)
				.build();

		List<State> expanded = new java.util.ArrayList<>(11);
		for (int i = 0; i < 10; i++) {
			expanded.add(sHot);
		}
		expanded.add(sDead);

		List<LockContentionEntry> ranked = LockContentionProfiler.profile(allRes, expanded);
		assertEquals(4, ranked.size());

		// Deadlock cycle locks sort to the very top
		assertTrue(ranked.get(0).inDeadlockCycle());
		assertTrue(ranked.get(1).inDeadlockCycle());
		assertEquals("DEADLOCK", ranked.get(0).statusLabel());

		// HotLock ranks right behind deadlock locks with exact wait-tick accounting
		LockContentionEntry hot = ranked.get(2);
		assertEquals("HotLock", hot.resourceName());
		assertEquals(20L, hot.totalBlockedWaitTicks());
		assertEquals(10L, hot.totalHeldTicks());
		assertEquals(2, hot.peakWaiters());
		assertEquals(10, hot.contentionTicks());
		assertEquals(10, hot.boostOverlapTicks());
		assertEquals(0, hot.firstContentionTick());
		assertEquals("HOTSPOT", hot.statusLabel());

		// ColdLock has zero contention
		LockContentionEntry cold = ranked.get(3);
		assertEquals("ColdLock", cold.resourceName());
		assertEquals(0L, cold.totalBlockedWaitTicks());
		assertEquals(-1, cold.firstContentionTick());
		assertEquals("OK", cold.statusLabel());

		// Subgraph extraction: deadlock cycle extracts ONLY CycleA & CycleB (excluding HotLock & ColdLock)
		Set<String> cycleSub = LockContentionProfiler.extractSubgraphResources(sDead, null, true);
		assertEquals(Set.of("CycleA", "CycleB"), cycleSub);

		// Hotspot subgraph at sHot extracts HotLock cleanly
		Set<String> hotSub = LockContentionProfiler.extractSubgraphResources(sHot, "HotLock", false);
		assertEquals(Set.of("HotLock"), hotSub);
	}

	@Test
	void profiles2000ResourceScenarioFastAndHandlesNullOrInvalidInputs() throws Exception {
		ConfigurationFileService svc = new ConfigurationFileService();
		Configuration rwCfg = svc.loadYaml(new File("examples/perf-500_processes_2000_resources_rw_locks.yaml"));
		SimulationTrace trace = SimulationEngine.execute(rwCfg);

		long t0 = System.nanoTime();
		List<LockContentionEntry> entries = LockContentionProfiler.profile(
				rwCfg.getResources(), trace.expandAllTicks());
		long elapsedMs = (System.nanoTime() - t0) / 1_000_000L;

		assertEquals(rwCfg.getResources().size(), entries.size());
		assertTrue(elapsedMs < 1_000, "2,000-resource profiling must be fast, took " + elapsedMs + " ms");

		// Unsuccessful / empty inputs
		assertTrue(LockContentionProfiler.profile(null, List.of()).isEmpty());
		assertTrue(LockContentionProfiler.profile(List.of(), null).isEmpty());
		assertTrue(LockContentionProfiler.extractDeadlockCycleResources(null).isEmpty());
		assertTrue(LockContentionProfiler.extractSubgraphResources(null, "R1", false).isEmpty());
		assertTrue(LockContentionProfiler.extractSubgraphResources(State.ofDuration(1), " ", false).isEmpty());
		assertThrows(IllegalArgumentException.class,
				() -> new LockContentionEntry(" ", 1, 0, 0, 0, 0, 0, 0, -1, false));
	}
}
