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

import java.io.File;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.rainbow.data.AccessMode;
import org.rainbow.data.ConcurrencyProtocol;
import org.rainbow.data.Configuration;
import org.rainbow.data.NoPreemptiveResource;
import org.rainbow.data.ResourceAttribution;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;
import org.rainbow.io.ConfigurationFileService;
import org.rainbow.simulation.Evolution;

/**
 * Verifies {@link SchedulerInvariants} across both valid full-example traces and synthetic
 * invariant-violation edge cases.
 */
class SchedulerInvariantsTest {

	@Test
	void everyBundledExampleSatisfiesAllFormalSchedulerInvariants() throws Exception {
		ConfigurationFileService svc = new ConfigurationFileService();
		File dir = new File("examples");
		File[] files = dir.listFiles((d, name) -> name.endsWith(".yaml"));
		assertNotNull(files);
		Arrays.sort(files);
		assertTrue(files.length >= 82);

		for (File file : files) {
			Configuration cfg = svc.loadYaml(file);
			Evolution evo = new Evolution(cfg);
			List<State> states = evo.expandAllStates();
			assertDoesNotThrow(
					() -> SchedulerInvariants.verifyTrace(states, cfg.getConcurrencyProtocol()),
					"Invariant violation in bundled example: " + file.getName());
		}
	}

	@Test
	void rejectsNullEmptyAndStatePartitioningViolations() {
		assertThrows(IllegalStateException.class,
				() -> SchedulerInvariants.verifyState(null, ConcurrencyProtocol.NONE));
		assertThrows(IllegalStateException.class,
				() -> SchedulerInvariants.verifyTrace(null, ConcurrencyProtocol.NONE));
		assertThrows(IllegalStateException.class,
				() -> SchedulerInvariants.verifyTrace(Collections.emptyList(), ConcurrencyProtocol.NONE));

		SimulatedProcess p1 = new SimulatedProcess("P1", 0, 4, 5);
		SimulatedProcess p2 = new SimulatedProcess("P2", 0, 4, 5);
		NoPreemptiveResource lock = new NoPreemptiveResource("L1", 1, 10);

		// Duplicate running on two SMP cores
		State dupCore = State.builder(1).runningProcesses(List.of(p1, p1)).build();
		assertThrows(IllegalStateException.class,
				() -> SchedulerInvariants.verifyState(dupCore, ConcurrencyProtocol.NONE));

		// Simultaneously running and ready
		State runAndReady = State.builder(1).running(p1).ready(List.of(p1)).build();
		assertThrows(IllegalStateException.class,
				() -> SchedulerInvariants.verifyState(runAndReady, ConcurrencyProtocol.NONE));

		// Duplicate in ready queue
		State dupReady = State.builder(1).ready(List.of(p1, p1)).build();
		assertThrows(IllegalStateException.class,
				() -> SchedulerInvariants.verifyState(dupReady, ConcurrencyProtocol.NONE));

		// Simultaneously running and blocked
		State runAndBlocked = State.builder(1)
				.running(p1)
				.blocked(List.of(new ResourceAttribution(lock, List.of(p1))))
				.build();
		assertThrows(IllegalStateException.class,
				() -> SchedulerInvariants.verifyState(runAndBlocked, ConcurrencyProtocol.NONE));

		// Simultaneously ready and blocked
		State readyAndBlocked = State.builder(1)
				.ready(List.of(p1))
				.blocked(List.of(new ResourceAttribution(lock, List.of(p1))))
				.build();
		assertThrows(IllegalStateException.class,
				() -> SchedulerInvariants.verifyState(readyAndBlocked, ConcurrencyProtocol.NONE));

		// Terminated process still active
		State termAndReady = State.builder(1)
				.ready(List.of(p2))
				.terminated(List.of(p2))
				.build();
		assertThrows(IllegalStateException.class,
				() -> SchedulerInvariants.verifyState(termAndReady, ConcurrencyProtocol.NONE));
	}

	@Test
	void rejectsMutualExclusionMultiplicityAndTerminatedHolderViolations() {
		SimulatedProcess p1 = new SimulatedProcess("P1", 0, 4, 5);
		SimulatedProcess p2 = new SimulatedProcess("P2", 0, 4, 5);
		NoPreemptiveResource mutex = new NoPreemptiveResource("Mutex", 1, 10);

		// Terminated process still holding resource
		State termHolder = State.builder(1)
				.terminated(List.of(p1))
				.attributedResources(List.of(new ResourceAttribution(mutex, List.of(p1))))
				.build();
		assertThrows(IllegalStateException.class,
				() -> SchedulerInvariants.verifyState(termHolder, ConcurrencyProtocol.NONE));

		// Exclusive + Shared concurrent holders on same resource
		State rwConflict = State.builder(1)
				.attributedResources(List.of(
						new ResourceAttribution(mutex, List.of(p1, p2), List.of(AccessMode.EXCLUSIVE, AccessMode.SHARED))))
				.build();
		assertThrows(IllegalStateException.class,
				() -> SchedulerInvariants.verifyState(rwConflict, ConcurrencyProtocol.NONE));

		// Exclusive holders exceeding multiplicity=1
		State overCap = State.builder(1)
				.attributedResources(List.of(
						new ResourceAttribution(mutex, List.of(p1, p2), List.of(AccessMode.EXCLUSIVE, AccessMode.EXCLUSIVE))))
				.build();
		assertThrows(IllegalStateException.class,
				() -> SchedulerInvariants.verifyState(overCap, ConcurrencyProtocol.NONE));

		// Valid concurrent SHARED readers on multiplicity=1 RW lock must pass
		State validReaders = State.builder(1)
				.attributedResources(List.of(
						new ResourceAttribution(mutex, List.of(p1, p2), List.of(AccessMode.SHARED, AccessMode.SHARED))))
				.build();
		assertTrue(SchedulerInvariants.checkState(validReaders, ConcurrencyProtocol.NONE));
	}

	@Test
	void rejectsProtocolPriorityAndTraceMonotonicityViolations() {
		SimulatedProcess low = new SimulatedProcess("Low", 0, 5, 2);
		SimulatedProcess high = new SimulatedProcess("High", 0, 5, 20);
		NoPreemptiveResource lock = new NoPreemptiveResource("Lock", 1, 15);

		// 1. Priority Inheritance violation: holder active priority < waiter active priority
		Map<Integer, Integer> piPrios = new HashMap<>();
		piPrios.put(low.getId(), 2);
		piPrios.put(high.getId(), 20);
		State piBad = State.builder(1)
				.running(low)
				.attributedResources(List.of(new ResourceAttribution(lock, List.of(low))))
				.blocked(List.of(new ResourceAttribution(lock, List.of(high))))
				.activePriorities(piPrios)
				.build();
		assertThrows(IllegalStateException.class,
				() -> SchedulerInvariants.verifyState(piBad, ConcurrencyProtocol.PRIORITY_INHERITANCE));

		// 2. Windows AutoBoost violations: under-boosted AND exceeding variable-band ceiling 15
		assertThrows(IllegalStateException.class,
				() -> SchedulerInvariants.verifyState(piBad, ConcurrencyProtocol.WINDOWS_AUTOBOOST));
		Map<Integer, Integer> overPrios = new HashMap<>();
		overPrios.put(low.getId(), 20);
		overPrios.put(high.getId(), 20);
		State autoBoostOver = State.builder(1)
				.running(low)
				.attributedResources(List.of(new ResourceAttribution(lock, List.of(low))))
				.blocked(List.of(new ResourceAttribution(lock, List.of(high))))
				.activePriorities(overPrios)
				.build();
		assertThrows(IllegalStateException.class,
				() -> SchedulerInvariants.verifyState(autoBoostOver, ConcurrencyProtocol.WINDOWS_AUTOBOOST));

		// 3. ICPP violation: holder active priority below ceiling without ceilingViolation flag
		State icppBad = State.builder(1)
				.running(low)
				.attributedResources(List.of(new ResourceAttribution(lock, List.of(low))))
				.activePriorities(Map.of(low.getId(), 2))
				.build();
		assertThrows(IllegalStateException.class,
				() -> SchedulerInvariants.verifyState(icppBad, ConcurrencyProtocol.ICPP));

		// 4. Trace monotonicity violations: shrinking terminated set & mid-trace deadlock
		State s1 = State.builder(1).terminated(List.of(low)).build();
		State s2 = State.ofDuration(1);
		assertThrows(IllegalStateException.class,
				() -> SchedulerInvariants.verifyTrace(List.of(s1, s2), ConcurrencyProtocol.NONE));

		State midDeadlock = State.builder(1).deadlock(true).build();
		State tail = State.ofDuration(1);
		assertThrows(IllegalStateException.class,
				() -> SchedulerInvariants.verifyTrace(List.of(midDeadlock, tail), ConcurrencyProtocol.NONE));
	}
}
