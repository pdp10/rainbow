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

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.rainbow.config.RainbowConfig;
import org.rainbow.data.Configuration;
import org.rainbow.data.Id;
import org.rainbow.data.NoPreemptiveResource;
import org.rainbow.data.Resource;
import org.rainbow.data.ResourceAttribution;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.SimulationTrace;
import org.rainbow.data.State;

/**
 * Unit tests for {@link GanttHeatmapModel}, {@link GanttHeatmapBucket}, and {@link TimelineViewMode}
 * covering single-core/SMP aggregation, 1M-tick traces, hit-testing, tooltip formatting, and
 * invalid/empty edge cases.
 */
class GanttHeatmapModelTest {

	@BeforeEach
	void resetState() {
		Id.resetCounter();
		RainbowConfig.setRainbowConfig();
	}

	@Test
	void autoHeatmapThresholdTriggersAbove100ProcessesOr10kTicks() {
		assertFalse(GanttHeatmapModel.shouldAutoEnableHeatmap(100, 10_000));
		assertTrue(GanttHeatmapModel.shouldAutoEnableHeatmap(101, 50));
		assertTrue(GanttHeatmapModel.shouldAutoEnableHeatmap(5, 10_001));
		assertFalse(GanttHeatmapModel.shouldAutoEnableHeatmap(500, 50_000, 0, 0));
		assertTrue(GanttHeatmapModel.shouldAutoEnableHeatmap(25, 50, 20, 0));
		assertFalse(GanttHeatmapModel.shouldAutoEnableHeatmap(25, 50, 30, 100));
		assertEquals(3, TimelineViewMode.values().length);
	}

	@Test
	void buildsAccurateSmpBucketsMatchingBetweenTraceAndExpandedStateList() {
		SimulatedProcess p1 = new SimulatedProcess("P1", 0, 10, 5);
		SimulatedProcess p2 = new SimulatedProcess("P2", 0, 10, 5);
		SimulatedProcess p3 = new SimulatedProcess("P3", 0, 10, 5);
		NoPreemptiveResource lock = new NoPreemptiveResource("L1", 1, 10);
		ArrayList<SimulatedProcess> procs = new ArrayList<>(List.of(p1, p2, p3));
		ArrayList<Resource> resources = new ArrayList<>(List.of(lock));
		Configuration cfg = new Configuration("First In First Out", "First In First Out", procs, resources, 2);
		cfg.setCpuCores(2);

		// First 50 ticks: Core 0 busy (P1), Core 1 idle, 1 ready (P2), 1 blocked (P3), priority boost active
		State s0 = State.builder(50)
				.runningProcesses(java.util.Arrays.asList(p1, null))
				.ready(List.of(p2))
				.blocked(List.of(new ResourceAttribution(lock, List.of(p3))))
				.priorityInversion(true)
				.build();
		// Next 50 ticks: Both cores busy (P1, P2), 0 ready, 0 blocked, deadline missed + deadlock on last tick
		State s1 = State.builder(49)
				.runningProcesses(List.of(p1, p2))
				.deadlineMissed(true)
				.build();
		State s2 = State.builder(1)
				.runningProcesses(java.util.Arrays.asList(null, null))
				.deadlock(true)
				.build();

		SimulationTrace trace = SimulationTrace.of(cfg, List.of(s0, s1, s2));
		List<GanttHeatmapBucket> fromTrace = GanttHeatmapModel.buildBuckets(trace, 2);
		List<GanttHeatmapBucket> fromList = GanttHeatmapModel.buildBuckets(trace.expandAllTicks(), 2, 2);

		assertEquals(2, fromTrace.size());
		assertEquals(fromTrace, fromList, "Trace and expanded state list binning must match identically");

		GanttHeatmapBucket b0 = fromTrace.get(0);
		assertEquals(0, b0.startTick());
		assertEquals(50, b0.endTick());
		assertEquals(50, b0.spanTicks());
		assertEquals(1.0, b0.coreUtilization().get(0), 0.0001);
		assertEquals(0.0, b0.coreUtilization().get(1), 0.0001);
		assertEquals(0.5, b0.averageCoreUtilization(), 0.0001);
		assertEquals(1.0, b0.avgReadyCount(), 0.0001);
		assertEquals(1, b0.maxReadyCount());
		assertEquals(1.0, b0.avgBlockedCount(), 0.0001);
		assertEquals(1, b0.maxBlockedCount());
		assertEquals(1.0, b0.boostFraction(), 0.0001);
		assertEquals(0, b0.deadlineMissTicks());
		assertFalse(b0.deadlockPresent());

		GanttHeatmapBucket b1 = fromTrace.get(1);
		assertEquals(50, b1.startTick());
		assertEquals(100, b1.endTick());
		assertEquals(49.0 / 50.0, b1.coreUtilization().get(0), 0.0001);
		assertEquals(49.0 / 50.0, b1.coreUtilization().get(1), 0.0001);
		assertEquals(49, b1.deadlineMissTicks());
		assertTrue(b1.deadlockPresent());

		String tip = GanttHeatmapModel.formatBucketTooltip(b1, 2, 100);
		assertTrue(tip.contains("t50"));
		assertTrue(tip.contains("Core 0"));
		assertTrue(tip.contains("DeadlineMiss(49t)"));
		assertTrue(tip.contains("DEADLOCK"));
		assertTrue(tip.contains("inspect [50..100) in Gantt lanes"));
	}

	@Test
	void binsOneMillionTickCompressedTraceInMilliseconds() {
		SimulatedProcess p1 = new SimulatedProcess("Mega", 0, 500_000, 5);
		Configuration cfg = new Configuration(
				"First In First Out", "First In First Out",
				new ArrayList<>(List.of(p1)), new ArrayList<Resource>(), 1);
		State busyHalf = State.builder(500_000).running(p1).build();
		State idleHalf = State.builder(500_000).terminated(List.of(p1)).build();
		SimulationTrace millionTrace = SimulationTrace.of(cfg, List.of(busyHalf, idleHalf));

		long t0 = System.nanoTime();
		List<GanttHeatmapBucket> buckets = GanttHeatmapModel.buildBuckets(millionTrace, 100);
		long elapsedMs = (System.nanoTime() - t0) / 1_000_000L;

		assertEquals(100, buckets.size());
		assertEquals(1.0, buckets.get(0).coreUtilization().get(0), 0.0001);
		assertEquals(1.0, buckets.get(49).coreUtilization().get(0), 0.0001);
		assertEquals(0.0, buckets.get(50).coreUtilization().get(0), 0.0001);
		assertEquals(0.0, buckets.get(99).coreUtilization().get(0), 0.0001);
		assertTrue(elapsedMs < 500, "1M-tick heatmap binning must be instantaneous, took " + elapsedMs + " ms");
	}

	@Test
	void hitTestingAndValidationRejectInvalidInputsCleanly() {
		assertEquals(-1, GanttHeatmapModel.bucketIndexFromX(50, 100, 400, 10));
		assertEquals(-1, GanttHeatmapModel.bucketIndexFromX(500, 100, 400, 10));
		assertEquals(-1, GanttHeatmapModel.bucketIndexFromX(150, 100, 0, 10));
		assertEquals(-1, GanttHeatmapModel.bucketIndexFromX(150, 100, 400, 0));
		assertEquals(0, GanttHeatmapModel.bucketIndexFromX(100, 100, 400, 10));
		assertEquals(9, GanttHeatmapModel.bucketIndexFromX(499.9, 100, 400, 10));

		assertTrue(GanttHeatmapModel.buildBuckets((SimulationTrace) null, 10).isEmpty());
		assertTrue(GanttHeatmapModel.buildBuckets((List<State>) null, 1, 10).isEmpty());
		assertTrue(GanttHeatmapModel.buildBuckets(List.of(), 1, 10).isEmpty());
		assertTrue(GanttHeatmapModel.buildBuckets(List.of(State.ofDuration(1)), 1, 0).isEmpty());
		assertEquals("", GanttHeatmapModel.formatBucketTooltip(null, 10, 100));

		assertThrows(IllegalArgumentException.class,
				() -> new GanttHeatmapBucket(-1, 5, List.of(0.5), 0, 0, 0, 0, 0, 0, false));
		assertThrows(IllegalArgumentException.class,
				() -> new GanttHeatmapBucket(5, 5, List.of(0.5), 0, 0, 0, 0, 0, 0, false));
		assertThrows(IllegalArgumentException.class,
				() -> new GanttHeatmapBucket(0, 5, List.of(), 0, 0, 0, 0, 0, 0, false));
	}
}
