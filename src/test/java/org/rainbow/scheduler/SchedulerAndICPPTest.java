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

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.rainbow.data.AccessMode;
import org.rainbow.data.ConcurrencyProtocol;
import org.rainbow.data.Configuration;
import org.rainbow.data.Id;
import org.rainbow.data.NoPreemptiveResource;
import org.rainbow.data.PreemptiveResource;
import org.rainbow.data.Resource;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.SimulationTrace;
import org.rainbow.data.State;

/**
 * Tests for {@link RainbowScheduler} and {@link RainbowICPPScheduler} covering
 * idle intervals, resource contention, deadlock detection, and ICPP semantics.
 */
class SchedulerAndICPPTest {

	@BeforeEach
	void resetIds() {
		Id.resetCounter();
	}

	@Test
	void schedulerProducesIdleStatesBeforeActivationAndBetweenGaps() {
		SimulatedProcess p1 = new SimulatedProcess("P1", 2, 2, 1);
		SimulatedProcess p2 = new SimulatedProcess("P2", 6, 1, 1);
		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		procs.add(p1);
		procs.add(p2);

		Configuration cfg = new Configuration(
				"First In First Out", "First In First Out",
				procs, new ArrayList<Resource>());

		List<State> states = new RainbowScheduler(cfg).run().getIntervals();
		int totalTicks = 0;
		int idleTicks = 0;
		int p1Ticks = 0;
		int p2Ticks = 0;
		for (State s : states) {
			totalTicks += s.getDuration();
			if (s.getRunning() == null) {
				idleTicks += s.getDuration();
			} else if ("P1".equals(s.getRunning().getName())) {
				p1Ticks += s.getDuration();
			} else if ("P2".equals(s.getRunning().getName())) {
				p2Ticks += s.getDuration();
			}
		}
		// t=0..2 idle (2), t=2..4 P1 (2), t=4..6 idle (2), t=6..7 P2 (1), t=7..8 final terminated state (1)
		assertEquals(8, totalTicks);
		assertEquals(5, idleTicks);
		assertEquals(2, p1Ticks);
		assertEquals(1, p2Ticks);
	}

	@Test
	void schedulerDetectsDeadlockOnCircularNonPreemptiveRequests() {
		NoPreemptiveResource r1 = new NoPreemptiveResource("R1", 1, 10);
		NoPreemptiveResource r2 = new NoPreemptiveResource("R2", 1, 10);

		// P1 holds R1 at t=0..4 and requests R2 at t=1..3
		// P2 holds R2 at t=0..4 and requests R1 at t=1..3
		SimulatedProcess p1 = new SimulatedProcess("P1", 0, 5, 1);
		assertTrue(p1.addNewAccessRequest(r1, 0, 4));
		assertTrue(p1.addNewAccessRequest(r2, 1, 2));

		SimulatedProcess p2 = new SimulatedProcess("P2", 0, 5, 1);
		assertTrue(p2.addNewAccessRequest(r2, 0, 4));
		assertTrue(p2.addNewAccessRequest(r1, 1, 2));

		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		procs.add(p1);
		procs.add(p2);
		ArrayList<Resource> resources = new ArrayList<>();
		resources.add(r1);
		resources.add(r2);

		Configuration cfg = new Configuration(
				"First In First Out", "Round Robin", procs, resources, 1);

		SimulationTrace trace = new RainbowScheduler(cfg).run();
		assertFalse(trace.getIntervals().isEmpty());
		assertTrue(trace.isDeadlocked(), "Final state should flag deadlock");
	}

	@Test
	void schedulerAllowsSharedPreemptiveResourceWithPreemption() {
		PreemptiveResource shared = new PreemptiveResource("Bus", 1);

		SimulatedProcess low = new SimulatedProcess("Low", 0, 4, 1);
		assertTrue(low.addNewAccessRequest(shared, 0, 3));

		SimulatedProcess high = new SimulatedProcess("High", 1, 2, 10);
		assertTrue(high.addNewAccessRequest(shared, 0, 2));

		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		procs.add(low);
		procs.add(high);
		ArrayList<Resource> resources = new ArrayList<>();
		resources.add(shared);

		Configuration cfg = new Configuration(
				"First In First Out", "Preemptive Highest Priority First", procs, resources);

		SimulationTrace trace = new RainbowScheduler(cfg).run();
		State last = trace.getFinalState();
		assertFalse(last.isDeadlock());
		assertEquals(2, last.getTerminated().size());
	}

	@Test
	void schedulerUsesHpfAssignWhenConfigured() {
		NoPreemptiveResource res = new NoPreemptiveResource("Printer", 1, 10);

		SimulatedProcess holder = new SimulatedProcess("Holder", 0, 4, 10);
		assertTrue(holder.addNewAccessRequest(res, 0, 3));

		SimulatedProcess lowWaiter = new SimulatedProcess("LowWaiter", 0, 3, 1);
		assertTrue(lowWaiter.addNewAccessRequest(res, 1, 2));

		SimulatedProcess midWaiter = new SimulatedProcess("MidWaiter", 0, 3, 5);
		assertTrue(midWaiter.addNewAccessRequest(res, 1, 2));

		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		procs.add(holder);
		procs.add(lowWaiter);
		procs.add(midWaiter);
		ArrayList<Resource> resources = new ArrayList<>();
		resources.add(res);

		Configuration cfg = new Configuration(
				"Highest Priority First", "Round Robin", procs, resources, 1);

		SimulationTrace trace = new RainbowScheduler(cfg).run();
		State last = trace.getFinalState();
		assertFalse(last.isDeadlock());
		assertEquals(3, last.getTerminated().size());
		// MidWaiter has higher priority than LowWaiter so it finishes before LowWaiter
		assertEquals("MidWaiter", last.getTerminated().get(1).getName());
		assertEquals("LowWaiter", last.getTerminated().get(2).getName());
	}

	@Test
	void icppSchedulerFlagsCeilingPriorityViolationWhenProcessPriorityExceedsCeiling() {
		NoPreemptiveResource res = new NoPreemptiveResource("R1", 1, 3);
		SimulatedProcess high = new SimulatedProcess("High", 0, 3, 10);
		assertTrue(high.addNewAccessRequest(res, 0, 2));

		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		procs.add(high);
		ArrayList<Resource> resources = new ArrayList<>();
		resources.add(res);

		Configuration cfg = new Configuration(
				"First In First Out", "Preemptive Highest Priority First", procs, resources);
		cfg.setConcurrencyProtocol(ConcurrencyProtocol.ICPP);

		List<State> states = new RainbowICPPScheduler(cfg).run().getIntervals();
		boolean sawViolation = false;
		for (State s : states) {
			if (s.isCeilingPriorityViolation()) {
				sawViolation = true;
			}
		}
		assertTrue(sawViolation);
	}

	@Test
	void icppSchedulerPreventsPreemptionWhileHoldingCeilingResourceAndRestoresPriority() {
		NoPreemptiveResource res = new NoPreemptiveResource("R1", 1, 10);
		SimulatedProcess low = new SimulatedProcess("Low", 0, 5, 1);
		assertTrue(low.addNewAccessRequest(res, 0, 2));

		SimulatedProcess med = new SimulatedProcess("Med", 1, 1, 5);
		SimulatedProcess high = new SimulatedProcess("High", 3, 1, 3);

		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		procs.add(low);
		procs.add(med);
		procs.add(high);
		ArrayList<Resource> resources = new ArrayList<>();
		resources.add(res);

		Configuration cfg = new Configuration(
				"First In First Out", "Preemptive Highest Priority First", procs, resources);
		cfg.setConcurrencyProtocol(ConcurrencyProtocol.ICPP);

		List<State> states = new RainbowICPPScheduler(cfg).run().getIntervals();
		ArrayList<String> timeline = new ArrayList<>();
		for (State s : states) {
			for (int i = 0; i < s.getDuration(); i++) {
				if (s.getRunning() != null) {
					timeline.add(s.getRunning().getName());
				}
			}
		}
		// t=0..2: Low holds R1 with ceiling 10 -> Med (prio 5) arriving at t=1 cannot preempt Low.
		// t=2: Low releases R1 -> priority drops back to 1.
		// t=3: High (prio 3) arrives -> preempts Low (now prio 1); extract() picks Med (prio 5) then High (prio 3), then Low finishes!
		assertEquals(java.util.List.of("Low", "Low", "Low", "Med", "High", "Low", "Low"), timeline);
	}

	@Test
	void schedulerHandlesNullConfigEmptyProcessesAndNonPositiveQuantumSafely() {
		assertThrows(IllegalArgumentException.class, () -> new RainbowScheduler(null));

		Configuration empty = new Configuration(
				"First In First Out", "First In First Out",
				new ArrayList<SimulatedProcess>(), new ArrayList<Resource>());
		SimulationTrace emptyTrace = new RainbowScheduler(empty).run();
		assertEquals(1, emptyTrace.getIntervalCount());
		assertFalse(emptyTrace.isDeadlocked());

		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		procs.add(new SimulatedProcess("P1", 0, 2, 1));
		procs.add(new SimulatedProcess("P2", 0, 2, 1));
		Configuration zeroQuantum = new Configuration(
				"First In First Out", "Round Robin", procs, new ArrayList<Resource>(), 0);
		List<State> rrStates = new RainbowScheduler(zeroQuantum).run().getIntervals();
		ArrayList<String> timeline = new ArrayList<>();
		for (State s : rrStates) {
			for (int i = 0; i < s.getDuration(); i++) {
				if (s.getRunning() != null) {
					timeline.add(s.getRunning().getName());
				}
			}
		}
		assertEquals(java.util.List.of("P1", "P2", "P1", "P2"), timeline);
	}

	@Test
	void icppSchedulerBlocksAndWakesContenderOnCeilingViolationAndSupportsHighCeiling() {
		// Ceiling 80 exceeds maxPriority 50; another resource has ceiling 3 (< High prio 10)
		NoPreemptiveResource highCeil = new NoPreemptiveResource("HighCeil", 1, 80);
		NoPreemptiveResource lowCeil = new NoPreemptiveResource("LowCeil", 1, 3);

		SimulatedProcess holder = new SimulatedProcess("Holder", 0, 4, 1);
		assertTrue(holder.addNewAccessRequest(lowCeil, 0, 3));

		SimulatedProcess preemptor = new SimulatedProcess("Preemptor", 1, 3, 10);
		assertTrue(preemptor.addNewAccessRequest(lowCeil, 0, 2));

		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		procs.add(holder);
		procs.add(preemptor);
		ArrayList<Resource> resources = new ArrayList<>();
		resources.add(lowCeil);

		Configuration cfg = new Configuration(
				"First In First Out", "Preemptive Highest Priority First", procs, resources);
		cfg.setConcurrencyProtocol(ConcurrencyProtocol.ICPP);

		SimulationTrace trace = new RainbowICPPScheduler(cfg).run();
		State last = trace.getFinalState();
		assertFalse(last.isDeadlock(), "Blocked contender must be woken when holder releases resource");
		assertEquals(2, last.getTerminated().size());

		// Also verify PreemptiveHPF works with ceiling 80 > maxPriority 50 without NPE
		SimulatedProcess p1 = new SimulatedProcess("P1", 0, 4, 1);
		assertTrue(p1.addNewAccessRequest(highCeil, 0, 2));
		SimulatedProcess p2 = new SimulatedProcess("P2", 1, 2, 10);
		ArrayList<SimulatedProcess> pList = new ArrayList<>();
		pList.add(p1);
		pList.add(p2);
		ArrayList<Resource> rList = new ArrayList<>();
		rList.add(highCeil);
		Configuration cfg80 = new Configuration(
				"First In First Out", "Preemptive Highest Priority First", pList, rList);
		cfg80.setConcurrencyProtocol(ConcurrencyProtocol.ICPP);
		SimulationTrace trace80 = new RainbowICPPScheduler(cfg80).run();
		assertFalse(trace80.isDeadlocked());
		assertEquals(2, trace80.getFinalState().getTerminated().size());
	}

	@Test
	void piSchedulerMitigatesPriorityInversionDynamicallyAndPreemptsOnRelease() {
		NoPreemptiveResource mutex = new NoPreemptiveResource("BusMutex", 1, 25);
		SimulatedProcess low = new SimulatedProcess("Low", 0, 5, 1);
		assertTrue(low.addNewAccessRequest(mutex, 0, 3, AccessMode.EXCLUSIVE));

		SimulatedProcess high = new SimulatedProcess("High", 1, 3, 20);
		assertTrue(high.addNewAccessRequest(mutex, 0, 2, AccessMode.EXCLUSIVE));

		SimulatedProcess med = new SimulatedProcess("Med", 2, 2, 10);

		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		procs.add(low);
		procs.add(high);
		procs.add(med);
		ArrayList<Resource> resources = new ArrayList<>();
		resources.add(mutex);

		Configuration cfg = new Configuration(
				"Highest Priority First", "Linux SCHED_FIFO (Real-Time)", procs, resources);
		cfg.setConcurrencyProtocol(ConcurrencyProtocol.PRIORITY_INHERITANCE);

		SimulationTrace trace = new RainbowPIScheduler(cfg).run();
		ArrayList<String> timeline = new ArrayList<>();
		boolean sawPiFlag = false;
		for (State s : trace.getIntervals()) {
			if (s.isPriorityInversion()) {
				sawPiFlag = true;
			}
			for (int i = 0; i < s.getDuration(); i++) {
				if (s.getRunning() != null) {
					timeline.add(s.getRunning().getName());
				}
			}
		}
		assertTrue(sawPiFlag, "PI scheduler should report active priority inheritance boost");
		assertFalse(trace.isDeadlocked());
		// t=0: Low acquires mutex; t=1: High preempts & blocks on mutex -> Low boosted to 20!
		// t=1..3: Low finishes critical section (Med at t=2 cannot preempt boosted Low).
		// t=3: Low releases mutex -> High wakes & finishes t=3..6, then Med t=6..8, then Low finishes t=8..10!
		assertEquals(java.util.List.of(
				"Low", "Low", "Low", "High", "High", "High", "Med", "Med", "Low", "Low"), timeline);
	}

	@Test
	void rwSemAllowsConcurrentReadersAndBlocksIncomingReadersBehindWriter() {
		NoPreemptiveResource cache = new NoPreemptiveResource("CacheRW", 1, 10);
		SimulatedProcess r1 = new SimulatedProcess("Reader1", 0, 4, 5);
		assertTrue(r1.addNewAccessRequest(cache, 0, 4, AccessMode.SHARED));
		SimulatedProcess r2 = new SimulatedProcess("Reader2", 0, 4, 5);
		assertTrue(r2.addNewAccessRequest(cache, 0, 4, AccessMode.SHARED));
		SimulatedProcess writer = new SimulatedProcess("Writer", 0, 2, 1);
		assertTrue(writer.addNewAccessRequest(cache, 0, 2, AccessMode.EXCLUSIVE));

		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		procs.add(r1);
		procs.add(r2);
		procs.add(writer);
		ArrayList<Resource> resources = new ArrayList<>();
		resources.add(cache);

		Configuration cfg = new Configuration(
				"Writer-Preferring RW", "Round Robin", procs, resources, 1);
		SimulationTrace trace = new RainbowScheduler(cfg).run();
		assertFalse(trace.isDeadlocked());
		assertEquals(3, trace.getFinalState().getTerminated().size());

		// Both Reader1 and Reader2 hold CacheRW concurrently during time-slicing!
		boolean sawConcurrentReaders = false;
		for (State s : trace.getIntervals()) {
			if (s.getAttributedResources() != null && !s.getAttributedResources().isEmpty()
					&& s.getAttributedResources().get(0).getProcessList().size() >= 2) {
				sawConcurrentReaders = true;
				break;
			}
		}
		assertTrue(sawConcurrentReaders, "Multiple shared readers must hold CacheRW concurrently");
	}

	@Test
	void smpSchedulerExecutesConcurrentlyAcrossCoresWithPiAndRwLocks() {
		NoPreemptiveResource cache = new NoPreemptiveResource("ConfigCache", 1, 30);
		SimulatedProcess rA = new SimulatedProcess("ReaderA", 0, 4, 5);
		assertTrue(rA.addNewAccessRequest(cache, 0, 3, AccessMode.SHARED));
		SimulatedProcess rB = new SimulatedProcess("ReaderB", 0, 4, 5);
		assertTrue(rB.addNewAccessRequest(cache, 0, 3, AccessMode.SHARED));
		SimulatedProcess writer = new SimulatedProcess("Writer", 1, 3, 25);
		assertTrue(writer.addNewAccessRequest(cache, 0, 2, AccessMode.EXCLUSIVE));

		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		procs.add(rA);
		procs.add(rB);
		procs.add(writer);
		ArrayList<Resource> resources = new ArrayList<>();
		resources.add(cache);

		Configuration cfg = new Configuration(
				"Writer-Preferring RW", "Linux SCHED_FIFO (Real-Time)", procs, resources, 2);
		cfg.setConcurrencyProtocol(ConcurrencyProtocol.PRIORITY_INHERITANCE);
		cfg.setCpuCores(2);

		org.rainbow.simulation.Simulation sim = new org.rainbow.simulation.Simulation(cfg, null);
		sim.end();
		State last = sim.getCurrentState();
		assertNotNull(last);
		assertFalse(last.isDeadlock());
		assertEquals(3, last.getTerminated().size());
		// 2-core SMP completes 4+4+3=11 ticks of CPU work in significantly fewer wall-clock ticks
		assertTrue(sim.getDuration() <= 8,
				"Expected dual-core SMP parallelism to finish within 8 intervals, got " + sim.getDuration());
		org.rainbow.simulation.Statistics stats = sim.computeStatistics();
		assertEquals(3, stats.getProcessesStatistics().size());
		assertTrue(stats.getThroughput() > 0);
	}

	@Test
	void singleCoreContextSwitchCostInsertsOverheadIntervalsAndPopulatesDecisionReason() {
		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		SimulatedProcess p1 = new SimulatedProcess("P1", 0, 4, 0);
		p1.setRelativeDeadline(6);
		SimulatedProcess p2 = new SimulatedProcess("P2", 0, 4, 0);
		p2.setRelativeDeadline(6);
		procs.add(p1);
		procs.add(p2);

		Configuration cfg = new Configuration(
				"First In First Out", "Round Robin", procs, new ArrayList<Resource>(), 2);
		cfg.setContextSwitchCost(2);

		List<State> states = new RainbowScheduler(cfg).run().getIntervals();
		int totalTicks = 0;
		int switchOverheadTicks = 0;
		boolean sawMiss = false;
		for (State s : states) {
			totalTicks += s.getDuration();
			if (s.getDecisionReason().contains("Context switch overhead")) {
				switchOverheadTicks += s.getDuration();
				assertNull(s.getRunning());
			}
			if (s.isDeadlineMissed()) {
				sawMiss = true;
			}
		}
		// P1(2) -> sw(2) -> P2(2) -> sw(2) -> P1(2) -> sw(2) -> P2(2) = 14 active ticks + 1 final state
		assertEquals(6, switchOverheadTicks);
		assertEquals(15, totalTicks);
		assertTrue(sawMiss, "Expected explicit deadline miss flag when switch overhead pushes completion past t=6");
	}

	@Test
	void smpAffinityPinsProcessesToAllowedCoresAndAppliesMigrationCost() {
		SimulatedProcess pCore1 = new SimulatedProcess("OnlyCore1", 0, 4, 10);
		pCore1.setCpuAffinity(java.util.List.of(1));
		SimulatedProcess pCore0 = new SimulatedProcess("OnlyCore0", 0, 4, 5);
		pCore0.setCpuAffinity(java.util.List.of(0));

		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		procs.add(pCore1);
		procs.add(pCore0);

		Configuration cfg = new Configuration(
				"First In First Out", "First In First Out", procs, new ArrayList<Resource>(), 2);
		cfg.setCpuCores(2);
		cfg.setContextSwitchCost(1);
		cfg.setMigrationCost(2);

		List<State> states = new RainbowSmpScheduler(cfg).run().getIntervals();
		boolean ranP0OnCore0 = false;
		boolean ranP1OnCore1 = false;
		for (State s : states) {
			java.util.List<SimulatedProcess> cores = s.getRunningProcesses();
			if (cores.size() == 2) {
				if (cores.get(0) != null) {
					assertEquals("OnlyCore0", cores.get(0).getName(), "Core 0 must only run process pinned to core 0");
					ranP0OnCore0 = true;
				}
				if (cores.get(1) != null) {
					assertEquals("OnlyCore1", cores.get(1).getName(), "Core 1 must only run process pinned to core 1");
					ranP1OnCore1 = true;
				}
			}
			assertFalse(s.getDecisionReason().isBlank(), "Expected non-empty SMP decisionReason");
		}
		assertTrue(ranP0OnCore0 && ranP1OnCore1);
	}

	@Test
	void windowsAutoBoostElevatesVariableHolderUpToCeiling15WithoutCrossingIntoRt() {
		NoPreemptiveResource lock = new NoPreemptiveResource("VolumeLock", 1, 15);
		SimulatedProcess low = new SimulatedProcess("LowVar", 0, 5, 4);
		assertTrue(low.addNewAccessRequest(lock, 0, 3, AccessMode.EXCLUSIVE));

		SimulatedProcess hiVar = new SimulatedProcess("HighVar", 1, 3, 14);
		assertTrue(hiVar.addNewAccessRequest(lock, 0, 2, AccessMode.EXCLUSIVE));

		SimulatedProcess medVar = new SimulatedProcess("MedVar", 2, 2, 10);

		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		procs.add(low);
		procs.add(hiVar);
		procs.add(medVar);
		ArrayList<Resource> resources = new ArrayList<>();
		resources.add(lock);

		Configuration cfg = new Configuration(
				"Highest Priority First", "Windows NT Priority (32-Level)", procs, resources, 3);
		cfg.setConcurrencyProtocol(ConcurrencyProtocol.WINDOWS_AUTOBOOST);

		SimulationTrace trace = new RainbowWindowsAutoBoostScheduler(cfg).run();
		boolean sawBoost = false;
		for (State s : trace.getIntervals()) {
			if (s.isPriorityInversion() && s.getDecisionReason().contains("AutoBoost")) {
				sawBoost = true;
			}
			Integer lowPrio = s.getActivePriorities().get(low.getId());
			if (lowPrio != null) {
				assertTrue(lowPrio <= RainbowWindowsAutoBoostScheduler.NT_VARIABLE_CEILING,
						"AutoBoost must never cross NT variable ceiling 15");
			}
		}
		assertTrue(sawBoost, "Expected Windows AutoBoost priority elevation");
		assertFalse(trace.isDeadlocked());
		assertEquals(3, trace.getFinalState().getTerminated().size());
	}

	@Test
	void srpAndNpcsPreventPreemptionDuringProtectedCriticalSectionsUnderEdf() {
		NoPreemptiveResource bus = new NoPreemptiveResource("WheelBus", 1, 25);
		SimulatedProcess lowDl = new SimulatedProcess("StarTracker", 0, 5, 5);
		lowDl.setRelativeDeadline(14);
		assertTrue(lowDl.addNewAccessRequest(bus, 0, 3, AccessMode.EXCLUSIVE));

		SimulatedProcess hiDl = new SimulatedProcess("Thruster", 1, 2, 25);
		hiDl.setRelativeDeadline(6);
		assertTrue(hiDl.addNewAccessRequest(bus, 0, 2, AccessMode.EXCLUSIVE));

		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		procs.add(lowDl);
		procs.add(hiDl);
		ArrayList<Resource> resources = new ArrayList<>();
		resources.add(bus);

		// Verify SRP under EDF: StarTracker holds WheelBus (ceiling = Thruster's preemption level),
		// so Thruster arrival at t=1 is deferred until StarTracker releases WheelBus at t=3.
		Configuration srpCfg = new Configuration(
				"EDF (Earliest Deadline First)", "Linux SCHED_DEADLINE (EDF)", procs, resources, 1);
		srpCfg.setConcurrencyProtocol(ConcurrencyProtocol.SRP);

		List<State> srpStates = new RainbowSRPScheduler(srpCfg).run().getIntervals();
		ArrayList<String> srpTimeline = new ArrayList<>();
		boolean sawSrpFlag = false;
		for (State s : srpStates) {
			if (s.isPriorityInversion() && s.getDecisionReason().contains("SRP")) {
				sawSrpFlag = true;
			}
			for (int i = 0; i < s.getDuration(); i++) {
				if (s.getRunning() != null) {
					srpTimeline.add(s.getRunning().getName());
				}
			}
		}
		assertTrue(sawSrpFlag, "SRP scheduler should report active system ceiling");
		assertEquals(java.util.List.of(
				"StarTracker", "StarTracker", "StarTracker",
				"Thruster", "Thruster", "StarTracker", "StarTracker"), srpTimeline);

		// Verify NPCS: identically suppresses preemption while lock is held, then yields on release.
		Configuration npcsCfg = new Configuration(
				"EDF (Earliest Deadline First)", "Linux SCHED_DEADLINE (EDF)", procs, resources, 1);
		npcsCfg.setConcurrencyProtocol(ConcurrencyProtocol.NPCS);

		List<State> npcsStates = new RainbowNPCSScheduler(npcsCfg).run().getIntervals();
		ArrayList<String> npcsTimeline = new ArrayList<>();
		boolean sawNpcsFlag = false;
		for (State s : npcsStates) {
			if (s.isPriorityInversion() && s.getDecisionReason().contains("NPCS")) {
				sawNpcsFlag = true;
			}
			for (int i = 0; i < s.getDuration(); i++) {
				if (s.getRunning() != null) {
					npcsTimeline.add(s.getRunning().getName());
				}
			}
		}
		assertTrue(sawNpcsFlag, "NPCS scheduler should report non-preemptive critical section");
		assertEquals(java.util.List.of(
				"StarTracker", "StarTracker", "StarTracker",
				"Thruster", "Thruster", "StarTracker", "StarTracker"), npcsTimeline);
	}

	@Test
	void windowsAutoBoostCapsVariableHolderAtCeiling15EvenAgainstRealTimeWaiter() {
		NoPreemptiveResource lock = new NoPreemptiveResource("KernelLock", 1, 24);
		SimulatedProcess lowVar = new SimulatedProcess("LowVar", 0, 5, 4);
		lowVar.setSchedulingClass(org.rainbow.data.SchedulingClass.WIN_NORMAL);
		assertTrue(lowVar.addNewAccessRequest(lock, 0, 3, AccessMode.EXCLUSIVE));

		SimulatedProcess rtWaiter = new SimulatedProcess("RtAudio", 1, 2, 24);
		rtWaiter.setSchedulingClass(org.rainbow.data.SchedulingClass.WIN_REALTIME);
		assertTrue(rtWaiter.addNewAccessRequest(lock, 0, 2, AccessMode.EXCLUSIVE));

		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		procs.add(lowVar);
		procs.add(rtWaiter);
		ArrayList<Resource> resources = new ArrayList<>();
		resources.add(lock);

		Configuration cfg = new Configuration(
				"Highest Priority First", "Windows NT Priority (32-Level)", procs, resources, 3);
		cfg.setConcurrencyProtocol(ConcurrencyProtocol.WINDOWS_AUTOBOOST);

		SimulationTrace trace = new RainbowWindowsAutoBoostScheduler(cfg).run();
		int maxObservedLowPrio = 0;
		for (State s : trace.getIntervals()) {
			Integer lowPrio = s.getActivePriorities().get(lowVar.getId());
			if (lowPrio != null) {
				maxObservedLowPrio = Math.max(maxObservedLowPrio, lowPrio);
				assertTrue(lowPrio <= RainbowWindowsAutoBoostScheduler.NT_VARIABLE_CEILING,
						"Variable holder must never cross NT ceiling 15 even when RT waiter (prio 24) blocks");
			}
		}
		assertEquals(RainbowWindowsAutoBoostScheduler.NT_VARIABLE_CEILING, maxObservedLowPrio,
				"Variable holder should be boosted to exactly ceiling 15 against RT waiter");
		assertFalse(trace.isDeadlocked());
		assertEquals(2, trace.getFinalState().getTerminated().size());
	}

	@Test
	void smpAndProtocolSchedulersRejectNullConfigAndDetectSmpDeadlock() {
		assertThrows(IllegalArgumentException.class, () -> new RainbowSmpScheduler(null));
		assertThrows(IllegalArgumentException.class, () -> new RainbowWindowsAutoBoostScheduler(null));
		assertThrows(IllegalArgumentException.class, () -> new RainbowSRPScheduler(null));
		assertThrows(IllegalArgumentException.class, () -> new RainbowNPCSScheduler(null));

		Configuration emptySmp = new Configuration(
				"First In First Out", "First In First Out",
				new ArrayList<SimulatedProcess>(), new ArrayList<Resource>(), 2);
		emptySmp.setCpuCores(2);
		SimulationTrace emptyTrace = new RainbowSmpScheduler(emptySmp).run();
		assertEquals(1, emptyTrace.getIntervalCount());
		assertFalse(emptyTrace.isDeadlocked());

		// Circular deadlock across 2 SMP cores
		NoPreemptiveResource r1 = new NoPreemptiveResource("R1", 1, 10);
		NoPreemptiveResource r2 = new NoPreemptiveResource("R2", 1, 10);
		SimulatedProcess p1 = new SimulatedProcess("P1", 0, 5, 5);
		assertTrue(p1.addNewAccessRequest(r1, 0, 4));
		assertTrue(p1.addNewAccessRequest(r2, 1, 2));
		SimulatedProcess p2 = new SimulatedProcess("P2", 0, 5, 5);
		assertTrue(p2.addNewAccessRequest(r2, 0, 4));
		assertTrue(p2.addNewAccessRequest(r1, 1, 2));

		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		procs.add(p1);
		procs.add(p2);
		ArrayList<Resource> resources = new ArrayList<>();
		resources.add(r1);
		resources.add(r2);

		Configuration deadlockSmp = new Configuration(
				"First In First Out", "Round Robin", procs, resources, 1);
		deadlockSmp.setCpuCores(2);
		SimulationTrace dlTrace = new RainbowSmpScheduler(deadlockSmp).run();
		assertFalse(dlTrace.getIntervals().isEmpty());
		assertTrue(dlTrace.isDeadlocked(), "SMP scheduler must detect circular deadlock");
	}

	@Test
	void smpSchedulerSupportsBankersAvoidanceAndWaitDiePreventionWithoutDeadlock() {
		// Same 2-core circular wait pattern that deadlocks under FIFO
		NoPreemptiveResource r1 = new NoPreemptiveResource("R1", 1, 15);
		NoPreemptiveResource r2 = new NoPreemptiveResource("R2", 1, 15);
		SimulatedProcess p1 = new SimulatedProcess("Older", 0, 5, 5);
		assertTrue(p1.addNewAccessRequest(r1, 0, 4));
		assertTrue(p1.addNewAccessRequest(r2, 1, 2));
		SimulatedProcess p2 = new SimulatedProcess("Younger", 0, 5, 5);
		assertTrue(p2.addNewAccessRequest(r2, 0, 4));
		assertTrue(p2.addNewAccessRequest(r1, 1, 2));

		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		procs.add(p1);
		procs.add(p2);
		ArrayList<Resource> resources = new ArrayList<>();
		resources.add(r1);
		resources.add(r2);

		// Happy path 1: Banker's Algorithm avoids deadlock on 2-core SMP
		Configuration bankersSmp = new Configuration(
				"Banker's Algorithm (Deadlock Avoidance)", "Round Robin", procs, resources, 1);
		bankersSmp.setCpuCores(2);
		SimulationTrace bTrace = new RainbowSmpScheduler(bankersSmp).run();
		assertFalse(bTrace.isDeadlocked(), "Banker's Algorithm must avoid circular deadlock on 2-core SMP");
		assertEquals(2, bTrace.getFinalState().getTerminated().size());

		// Happy path 2: Wait-Die prevents deadlock on 2-core SMP and restores ICPP priority after rollback
		Configuration waitDieSmp = new Configuration(
				"Wait-Die (Deadlock Prevention)", "Round Robin", procs, resources, 1);
		waitDieSmp.setCpuCores(2);
		waitDieSmp.setConcurrencyProtocol(ConcurrencyProtocol.ICPP);
		SimulationTrace wdTrace = new RainbowSmpScheduler(waitDieSmp).run();
		assertFalse(wdTrace.isDeadlocked(), "Wait-Die must break circular deadlock on 2-core SMP");
		assertEquals(2, wdTrace.getFinalState().getTerminated().size());

		// Happy path 3: Windows AutoBoost works on 2-core SMP even when contention triggers preemption
		NoPreemptiveResource lock = new NoPreemptiveResource("Shared", 1, 15);
		SimulatedProcess low = new SimulatedProcess("Low", 0, 5, 2);
		assertTrue(low.addNewAccessRequest(lock, 0, 3));
		SimulatedProcess high = new SimulatedProcess("High", 1, 3, 12);
		assertTrue(high.addNewAccessRequest(lock, 0, 2));
		SimulatedProcess med = new SimulatedProcess("Med", 1, 3, 8);
		ArrayList<SimulatedProcess> abProcs = new ArrayList<>();
		abProcs.add(low);
		abProcs.add(high);
		abProcs.add(med);
		ArrayList<Resource> abRes = new ArrayList<>();
		abRes.add(lock);
		Configuration abSmp = new Configuration(
				"Highest Priority First", "Preemptive Highest Priority First", abProcs, abRes, 2);
		abSmp.setCpuCores(2);
		abSmp.setConcurrencyProtocol(ConcurrencyProtocol.WINDOWS_AUTOBOOST);
		SimulationTrace abTrace = new RainbowSmpScheduler(abSmp).run();
		assertFalse(abTrace.isDeadlocked());
		assertEquals(3, abTrace.getFinalState().getTerminated().size());
	}
}
