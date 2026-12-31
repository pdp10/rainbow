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
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.rainbow.data.Configuration;
import org.rainbow.data.NoPreemptiveResource;
import org.rainbow.data.Resource;
import org.rainbow.data.ResourceAttribution;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;
import org.rainbow.language.Language;
import org.rainbow.simulation.ProcessStatistics;
import org.rainbow.simulation.Simulation;
import org.rainbow.simulation.Statistics;

/**
 * Pure headless unit tests for {@link GanttTimelineModel} and {@link GanttTooltipFormatter}
 * covering both nominal and invalid/boundary inputs without requiring a JavaFX display.
 */
class GanttViewModelTest {

	@BeforeAll
	static void ensureEnglishLocale() {
		Language.setLanguage("English");
	}

	@Test
	void coordinateAndRowHitTestingHandlesNormalScrolledAndInvalidInputs() {
		assertEquals(0, GanttTimelineModel.pixelXToTick(100.0, 100.0, 0.0, 20.0));
		assertEquals(3, GanttTimelineModel.pixelXToTick(165.0, 100.0, 0.0, 20.0));
		assertEquals(5, GanttTimelineModel.pixelXToTick(165.0, 100.0, 40.0, 20.0));
		assertEquals(-1, GanttTimelineModel.pixelXToTick(95.0, 100.0, 0.0, 20.0));
		// Guard against zero or negative tickWidth
		assertEquals(0, GanttTimelineModel.pixelXToTick(200.0, 100.0, 0.0, 0.0));
		assertEquals(0, GanttTimelineModel.pixelXToTick(200.0, 100.0, 0.0, -5.0));

		// Process rows are stacked bottom-to-top (visualRow 0 -> row totalRows-1)
		assertEquals(2, GanttTimelineModel.processRowFromY(15.0, 10.0, 0.0, 20.0, 3));
		assertEquals(0, GanttTimelineModel.processRowFromY(55.0, 10.0, 0.0, 20.0, 3));
		assertEquals(-1, GanttTimelineModel.processRowFromY(5.0, 10.0, 0.0, 20.0, 3));
		assertEquals(-1, GanttTimelineModel.processRowFromY(80.0, 10.0, 0.0, 20.0, 3));
		assertEquals(-1, GanttTimelineModel.processRowFromY(20.0, 10.0, 0.0, 0.0, 3));
		assertEquals(-1, GanttTimelineModel.processRowFromY(20.0, 10.0, 0.0, 20.0, 0));

		// SMP core rows are top-to-bottom
		assertEquals(0, GanttTimelineModel.coreRowFromY(15.0, 10.0, 0.0, 20.0, 4));
		assertEquals(3, GanttTimelineModel.coreRowFromY(75.0, 10.0, 0.0, 20.0, 4));
		assertEquals(-1, GanttTimelineModel.coreRowFromY(95.0, 10.0, 0.0, 20.0, 4));
		assertEquals(-1, GanttTimelineModel.coreRowFromY(15.0, 10.0, 0.0, -1.0, 4));
	}

	@Test
	void selectionMetricsAndExecutionLookupsSupportSingleCoreSmpAndBoundaryCases() {
		int[] timeline = { 0, 0, 1, 1, -1, 0 };
		GanttSelectionSummary single = GanttTimelineModel.computeSelectionMetrics(
				0, 6, 1, timeline, Collections.emptyList());
		assertEquals(0, single.startTick());
		assertEquals(6, single.endTick());
		assertEquals(6, single.duration());
		assertEquals(100.0 * 5 / 6, single.cpuBusyPercent(), 0.001);
		assertEquals(2, single.contextSwitches());

		assertTrue(GanttTimelineModel.wasRowRunningAtTick(0, 0, 1, timeline, null));
		assertFalse(GanttTimelineModel.wasRowRunningAtTick(0, 2, 1, timeline, null));
		assertFalse(GanttTimelineModel.wasRowRunningAtTick(0, -1, 1, timeline, null));
		assertEquals(3, GanttTimelineModel.executedTicksForRow(0, 6, 1, timeline, null));
		assertEquals(2, GanttTimelineModel.executedTicksForRow(0, 3, 1, timeline, null));
		assertEquals(0, GanttTimelineModel.executedTicksForRow(-1, 6, 1, timeline, null));

		// Multi-core SMP selection metrics
		List<int[]> smp = List.of(
				new int[] { 0, 1 },
				new int[] { 0, 2 },
				new int[] { 1, -1 },
				new int[] { -1, -1 });
		GanttSelectionSummary multi = GanttTimelineModel.computeSelectionMetrics(
				0, 4, 2, timeline, smp);
		assertEquals(4, multi.duration());
		assertEquals(62.5, multi.cpuBusyPercent(), 0.001); // 5 busy core-ticks out of 8
		assertEquals(2, multi.contextSwitches()); // core0: 0->1, core1: 1->2
		assertEquals(1, GanttTimelineModel.coreForRowAtTick(2, 1, smp));
		assertEquals(-1, GanttTimelineModel.coreForRowAtTick(2, 99, smp));
		assertEquals(2, GanttTimelineModel.procForCoreAtTick(1, 1, 2, timeline, smp));
		assertEquals(-1, GanttTimelineModel.procForCoreAtTick(5, 1, 2, timeline, smp));

		// Empty / inverted / null edge cases
		GanttSelectionSummary empty = GanttTimelineModel.computeSelectionMetrics(
				5, 2, 0, null, null);
		assertEquals(0, empty.duration());
		assertEquals(0.0, empty.cpuBusyPercent(), 0.001);
		assertEquals(0, empty.contextSwitches());
	}

	@Test
	void completionTickCollectionHelpersAndTooltipsCoverNominalAndErrorPaths() {
		// Allocate >130 processes so IDs exceed Java's Integer cache boundary
		for (int i = 0; i < 135; i++) {
			new SimulatedProcess("PadGantt" + i, 0, 1, 1);
		}
		SimulatedProcess p1 = new SimulatedProcess("WorkerA", 0, 3, 5);
		p1.setRelativeDeadline(6);
		SimulatedProcess p2 = new SimulatedProcess("WorkerB", 0, 2, 10);
		NoPreemptiveResource res = new NoPreemptiveResource("DbLock", 1, 12);
		assertTrue(p1.getId() >= 128 && p2.getId() >= 128);

		State s0 = State.builder(1)
				.running(p1)
				.ready(List.of(p2))
				.activePriorities(Map.of(p1.getId(), 12))
				.decisionReason("ICPP ceiling elevation")
				.build();

		State s1 = State.builder(1)
				.running(p2)
				.blocked(List.of(new ResourceAttribution(res, List.of(p1))))
				.attributedResources(List.of(new ResourceAttribution(res, List.of(p2))))
				.build();

		State s2 = State.builder(1)
				.terminated(List.of(p1, p2))
				.build();

		int[] timeline = { 0, 1, 0 };
		assertEquals(3, GanttTimelineModel.findCompletionTick(
				0, p1, 1, timeline, Collections.emptyList(), List.of(s0, s1, s2)));
		assertEquals(-1, GanttTimelineModel.findCompletionTick(
				0, null, 1, timeline, Collections.emptyList(), List.of(s0, s1, s2)));
		assertEquals(-1, GanttTimelineModel.findCompletionTick(
				0, p1, 1, timeline, Collections.emptyList(), Collections.emptyList()));

		assertEquals(Set.of(p2.getId()), GanttTimelineModel.collectIds(s0.getReady()));
		assertTrue(GanttTimelineModel.collectIds(null).isEmpty());
		assertEquals(Set.of(p1.getId()), GanttTimelineModel.collectBlockedIds(s1));
		assertTrue(GanttTimelineModel.collectBlockedIds(null).isEmpty());
		Map<String, Set<Integer>> heldMap = GanttTimelineModel.mapResourceProcessIds(s1.getAttributedResources());
		assertEquals(Set.of(p2.getId()), heldMap.get("DbLock"));
		assertTrue(GanttTimelineModel.mapResourceProcessIds(null).isEmpty());

		// Tooltip state descriptions across blocked / ready / terminated / to-activate
		assertTrue(GanttTooltipFormatter.describeNonRunningState(p1, s1).contains("DbLock"));
		assertEquals(Language.getReadyState(), GanttTooltipFormatter.describeNonRunningState(p2, s0));
		assertEquals(Language.getTerminatedState(), GanttTooltipFormatter.describeNonRunningState(p1, s2));
		assertEquals(Language.getToActivateState(), GanttTooltipFormatter.describeNonRunningState(p1, null));

		// Run real simulation to obtain populated ProcessStatistics
		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		procs.add(p1);
		procs.add(p2);
		Configuration cfg = new Configuration(
				"First In First Out", "Preemptive Highest Priority First", procs, new ArrayList<Resource>(), 1);
		Simulation sim = new Simulation(cfg, null);
		sim.end();
		Statistics stats = sim.computeStatistics();
		ProcessStatistics ps1 = stats.getProcessesStatistics().stream()
				.filter(ps -> ps.getProcess().getId().equals(p1.getId()))
				.findFirst()
				.orElseThrow();

		String tickTip = GanttTooltipFormatter.buildTickProcessTooltip(
				p1, 0, 1, Language.getExecutingState(), s0, ps1);
		assertTrue(tickTip.contains("WorkerA"));
		assertTrue(tickTip.contains("5 \u2192 12"));
		assertTrue(tickTip.contains("Deadline: t=6"));
		assertTrue(tickTip.contains("ICPP ceiling elevation"));
		assertTrue(tickTip.contains("Resp:"));

		String summaryTip = GanttTooltipFormatter.buildProcessSummaryTooltip(p1, 3, ps1);
		assertTrue(summaryTip.contains("WorkerA"));
		assertTrue(summaryTip.contains("3/3 (0 rem)"));

		assertEquals("", GanttTooltipFormatter.buildTickProcessTooltip(null, 0, 0, "", s0, null));
		assertEquals("", GanttTooltipFormatter.buildProcessSummaryTooltip(null, 0, null));

		// Truncate boundaries
		assertEquals("", GanttTooltipFormatter.truncate(null, 5));
		assertEquals("abc", GanttTooltipFormatter.truncate("abc", 5));
		assertEquals("abc..", GanttTooltipFormatter.truncate("abcdefg", 5));
		assertEquals("..", GanttTooltipFormatter.truncate("abcdefg", 1));
	}

	@Test
	void overlayTooltipDescriptionsExplainPreemptionMarkersLockHandoffsAndDeadlines() {
		SimulatedProcess holder = new SimulatedProcess("Writer", 0, 4, 5);
		holder.setRelativeDeadline(2);
		SimulatedProcess waiter = new SimulatedProcess("Reader", 0, 4, 10);
		NoPreemptiveResource rwsem = new NoPreemptiveResource("rwsem", 1, 12);

		// Tick 0: Writer runs & holds rwsem; Reader is blocked on rwsem
		State t0 = State.builder(1)
				.running(holder)
				.attributedResources(List.of(new ResourceAttribution(rwsem, List.of(holder))))
				.blocked(List.of(new ResourceAttribution(rwsem, List.of(waiter))))
				.build();
		// Tick 1: Writer releases rwsem -> handed off to Reader, and Writer is preempted -> Ready
		State t1 = State.builder(1)
				.running(waiter)
				.ready(List.of(holder))
				.attributedResources(List.of(new ResourceAttribution(rwsem, List.of(waiter))))
				.build();

		int[] timeline = { 0, 1 };
		List<State> states = List.of(t0, t1);
		List<String> names = List.of("Writer", "Reader");
		Map<Integer, Integer> idToRow = Map.of(holder.getId(), 0, waiter.getId(), 1);

		// Hovering on Writer at tick 0 (right edge of its bar before preemption & lock release)
		List<String> writerT0Notes = GanttTooltipFormatter.describeOverlayEvents(
				holder, 0, 0, 1, timeline, Collections.emptyList(), states, names, idToRow, true, true, true);
		assertTrue(writerT0Notes.stream().anyMatch(s -> s.contains("Preemption marker") && s.contains("Ready queue")));
		assertTrue(writerT0Notes.stream().anyMatch(s -> s.contains("Lock handoff") && s.contains("rwsem") && s.contains("Reader")));

		// Hovering on Writer at tick 1 (first preempted tick & deadline boundary)
		List<String> writerT1Notes = GanttTooltipFormatter.describeOverlayEvents(
				holder, 0, 1, 1, timeline, Collections.emptyList(), states, names, idToRow, true, true, true);
		assertTrue(writerT1Notes.stream().anyMatch(s -> s.contains("Preemption marker") && s.contains("t=1")));
		assertTrue(writerT1Notes.stream().anyMatch(s -> s.contains("Lock handoff") && s.contains("released rwsem")));
		assertTrue(writerT1Notes.stream().anyMatch(s -> s.contains("Deadline marker") && s.contains("t=2")));

		// Hovering on Reader at tick 1 (acquiring lock via teal handoff arrow)
		List<String> readerT1Notes = GanttTooltipFormatter.describeOverlayEvents(
				waiter, 1, 1, 1, timeline, Collections.emptyList(), states, names, idToRow, true, true, true);
		assertTrue(readerT1Notes.stream().anyMatch(s -> s.contains("Lock handoff") && s.contains("acquired rwsem") && s.contains("Writer")));

		// Tooltip embeds overlay notes cleanly
		String fullTooltip = GanttTooltipFormatter.buildTickProcessTooltip(
				waiter, 1, 1, Language.getExecutingState(), t1, null, readerT1Notes);
		assertTrue(fullTooltip.contains("Lock handoff (teal arrow)"));

		// Disabled overlays and invalid inputs return empty notes safely
		assertTrue(GanttTooltipFormatter.describeOverlayEvents(
				holder, 0, 0, 1, timeline, Collections.emptyList(), states, names, idToRow, false, false, false).isEmpty());
		assertTrue(GanttTooltipFormatter.describeOverlayEvents(
				null, 0, 0, 1, timeline, Collections.emptyList(), states, names, idToRow, true, true, true).isEmpty());
		assertTrue(GanttTooltipFormatter.describeOverlayEvents(
				holder, -1, 0, 1, timeline, Collections.emptyList(), states, names, idToRow, true, true, true).isEmpty());
	}
}
