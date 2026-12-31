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

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.rainbow.data.NoPreemptiveResource;
import org.rainbow.data.PCB;
import org.rainbow.data.ResourceAttribution;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;

/**
 * Unit tests for decomposed SMP scheduler helpers ({@link SmpStateHistory}).
 */
class SmpHelpersTest {

	@Test
	void appendMergedStateMergesEquivalentIntervalsAndSeparatesDistinctOnes() {
		SimulatedProcess p1 = new SimulatedProcess("A", 0, 5, 10);
		SimulatedProcess p2 = new SimulatedProcess("B", 0, 5, 5);
		NoPreemptiveResource lock = new NoPreemptiveResource("M", 1, 12);

		State s1 = State.builder(1)
				.runningProcesses(List.of(p1, p2))
				.attributedResources(List.of(new ResourceAttribution(lock, List.of(p1))))
				.decisionReason("SMP -> C0:A, C1:B")
				.build();

		State s2 = State.builder(1)
				.runningProcesses(List.of(p1, p2))
				.attributedResources(List.of(new ResourceAttribution(lock, List.of(p1))))
				.decisionReason("SMP -> C0:A, C1:B")
				.build();

		State s3 = State.builder(1)
				.runningProcesses(List.of(p1, p2))
				.attributedResources(List.of(new ResourceAttribution(lock, List.of(p2))))
				.decisionReason("SMP -> C0:A, C1:B")
				.build();

		List<State> history = new ArrayList<>();
		SmpStateHistory.appendMergedState(history, s1);
		SmpStateHistory.appendMergedState(history, s2);
		SmpStateHistory.appendMergedState(history, s3);

		assertEquals(2, history.size());
		assertEquals(2, history.get(0).getDuration());
		assertEquals(1, history.get(1).getDuration());
	}

	@Test
	void buildDecisionReasonFormatsIdleActiveOverheadViolationAndNotes() {
		SimulatedProcess p1 = new SimulatedProcess("Alpha", 0, 4, 8);
		SimulatedProcess p2 = new SimulatedProcess("Beta", 0, 4, 4);
		PCB pcb1 = new PCB(p1);
		PCB pcb2 = new PCB(p2);

		String idle = SmpStateHistory.buildDecisionReason(
				"Round Robin",
				new PCB[2],
				new PCB[2],
				new int[2],
				List.of(),
				false,
				false,
				"");
		assertEquals("SMP cores idle", idle);

		String rich = SmpStateHistory.buildDecisionReason(
				"Round Robin",
				new PCB[] { pcb1, null },
				new PCB[] { null, pcb2 },
				new int[] { 0, 1 },
				List.of("Core 1: migrate C0->C1 Beta (1t)"),
				true,
				false,
				"slice=2");
		assertTrue(rich.contains("migrate C0->C1 Beta"));
		assertTrue(rich.contains("C0:Alpha"));
		assertTrue(rich.contains("C1:overhead(Beta)"));
		assertTrue(rich.contains("Lock priority boost active"));
		assertTrue(rich.contains("slice=2"));

		String violated = SmpStateHistory.buildDecisionReason(
				"HPF",
				new PCB[] { pcb1 },
				new PCB[1],
				new int[1],
				null,
				true,
				true,
				null);
		assertTrue(violated.contains("ICPP violation"));
	}
}
