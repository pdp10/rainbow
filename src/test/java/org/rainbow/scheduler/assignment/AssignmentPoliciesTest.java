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
package org.rainbow.scheduler.assignment;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.rainbow.data.AccessMode;
import org.rainbow.data.Id;
import org.rainbow.data.NoPreemptiveResource;
import org.rainbow.data.PCB;
import org.rainbow.data.Request;
import org.rainbow.data.SimulatedProcess;

/**
 * Unit tests for {@code org.rainbow.scheduler.assignpolicies}.
 */
class AssignmentPoliciesTest {

	@BeforeEach
	void resetIds() {
		Id.resetCounter();
	}

	private static Request makeRequest(String name, int priority) {
		SimulatedProcess proc = new SimulatedProcess(name, 0, 5, priority);
		return new Request(new PCB(proc));
	}

	@Test
	void fifoAssignPreservesInsertionOrder() {
		FIFOAssign policy = new FIFOAssign();
		assertEquals("First In First Out", policy.toString());
		assertEquals(0, policy.size());
		assertNull(policy.extract());

		Request r1 = makeRequest("P1", 1);
		Request r2 = makeRequest("P2", 10);
		Request r3 = makeRequest("P3", 5);
		policy.insert(r1);
		policy.insert(r2);
		policy.insert(r3);

		assertEquals(3, policy.size());
		assertEquals(3, policy.getRequestsQueue().size());
		assertSame(r1, policy.extract());
		assertSame(r2, policy.extract());
		assertSame(r3, policy.extract());
		assertEquals(0, policy.size());
		assertNull(policy.extract());
	}

	@Test
	void hpfAssignOrdersByHighestPriorityAndBreaksTiesFifo() {
		HPFAssign policy = new HPFAssign();
		assertEquals("Highest Priority First", policy.toString());
		assertEquals(0, policy.size());
		assertNull(policy.extract());

		Request low = makeRequest("Low", 1);
		Request high1 = makeRequest("High1", 10);
		Request mid = makeRequest("Mid", 5);
		Request high2 = makeRequest("High2", 10);

		policy.insert(low);
		policy.insert(high1);
		policy.insert(mid);
		policy.insert(high2);

		assertEquals(4, policy.size());
		assertEquals(4, policy.getRequestsQueue().size());
		assertSame(high1, policy.extract());
		assertSame(high2, policy.extract());
		assertSame(mid, policy.extract());
		assertSame(low, policy.extract());
		assertNull(policy.extract());
	}

	@Test
	void randomAssignExtractsAllInsertedRequests() {
		RandomAssign policy = new RandomAssign();
		assertEquals("Random", policy.toString());
		assertEquals(0, policy.size());
		assertNull(policy.extract());

		Request r1 = makeRequest("P1", 1);
		Request r2 = makeRequest("P2", 2);
		Request r3 = makeRequest("P3", 3);
		policy.insert(r1);
		policy.insert(r2);
		policy.insert(r3);

		assertEquals(3, policy.size());
		assertEquals(3, policy.getRequestsQueue().size());

		Set<Integer> extractedIds = new HashSet<>();
		while (policy.size() > 0) {
			Request next = policy.extract();
			assertNotNull(next);
			extractedIds.add(next.getId());
		}
		assertEquals(3, extractedIds.size());
		assertNull(policy.extract());
	}

	@Test
	void assignmentPoliciesIgnoreNullInsertions() {
		FIFOAssign fifo = new FIFOAssign();
		HPFAssign hpf = new HPFAssign();
		RandomAssign rnd = new RandomAssign();

		fifo.insert(null);
		hpf.insert(null);
		rnd.insert(null);

		assertEquals(0, fifo.size());
		assertEquals(0, hpf.size());
		assertEquals(0, rnd.size());
	}

	@Test
	void cfsAssignWakesLowestExecutedAndVirtualRuntimeFirst() {
		CFSAssign cfs = new CFSAssign();
		PCB busy = new PCB(new SimulatedProcess("Busy", 0, 10, 0));
		busy.increaseExecutedTime(6);
		busy.setVirtualRuntime(6000L);

		PCB light = new PCB(new SimulatedProcess("Light", 0, 10, 0));
		light.increaseExecutedTime(1);
		light.setVirtualRuntime(1000L);

		cfs.insert(new Request(busy));
		cfs.insert(new Request(light));
		assertEquals(light.getSimulatedProcess().getId(), cfs.extract().getId());
		assertEquals(busy.getSimulatedProcess().getId(), cfs.extract().getId());
	}

	@Test
	void srtfAssignWakesShortestRemainingTimeFirst() {
		SRTFAssign srtf = new SRTFAssign();
		PCB longJob = new PCB(new SimulatedProcess("Long", 0, 10, 10));
		PCB shortJob = new PCB(new SimulatedProcess("Short", 0, 2, 1));

		srtf.insert(new Request(longJob));
		srtf.insert(new Request(shortJob));
		assertEquals(shortJob.getSimulatedProcess().getId(), srtf.extract().getId());
		assertEquals(longJob.getSimulatedProcess().getId(), srtf.extract().getId());
	}

	@Test
	void rwPoliciesDistinguishReaderAndWriterStarvationPrevention() {
		NoPreemptiveResource res = new NoPreemptiveResource("RWLock", 1, 10);
		SimulatedProcess r1 = new SimulatedProcess("Reader1", 0, 5, 1);
		r1.addNewAccessRequest(res, 0, 3, AccessMode.SHARED);
		SimulatedProcess r2 = new SimulatedProcess("Reader2", 0, 5, 1);
		r2.addNewAccessRequest(res, 0, 3, AccessMode.SHARED);
		SimulatedProcess w1 = new SimulatedProcess("Writer1", 0, 5, 5);
		w1.addNewAccessRequest(res, 0, 2, AccessMode.EXCLUSIVE);

		PCB pcbR1 = new PCB(r1);
		pcbR1.getResource();
		PCB pcbR2 = new PCB(r2);
		pcbR2.getResource();
		PCB pcbW1 = new PCB(w1);
		pcbW1.getResource();

		ReaderPreferringRWAssign rp = new ReaderPreferringRWAssign();
		rp.insert(new Request(pcbW1));
		rp.insert(new Request(pcbR1));
		assertTrue(rp.canAcquireShared(1, 0), "Reader-preferring allows readers even when writer is queued");
		assertEquals(2, rp.extractOnRelease(0, 0).size() + (rp.extract() != null ? 1 : 0));

		WriterPreferringRWAssign wp = new WriterPreferringRWAssign();
		wp.insert(new Request(pcbR1));
		wp.insert(new Request(pcbW1));
		assertFalse(wp.canAcquireShared(1, 0), "Writer-preferring blocks incoming readers while writer waits");
		var firstWake = wp.extractOnRelease(0, 0);
		assertEquals(1, firstWake.size());
		assertEquals(pcbW1.getSimulatedProcess().getId(), firstWake.get(0).getId());
		wp.insert(new Request(pcbR2));
		var readersWake = wp.extractOnRelease(0, 0);
		assertEquals(2, readersWake.size());
	}

	@Test
	void windowsSrwLockAlternatesFairlyBetweenReadersAndWriters() {
		NoPreemptiveResource res = new NoPreemptiveResource("SRW", 1, 15);
		SimulatedProcess r1 = new SimulatedProcess("R1", 0, 5, 8);
		r1.addNewAccessRequest(res, 0, 3, AccessMode.SHARED);
		SimulatedProcess r2 = new SimulatedProcess("R2", 0, 5, 8);
		r2.addNewAccessRequest(res, 0, 3, AccessMode.SHARED);
		SimulatedProcess w1 = new SimulatedProcess("W1", 0, 5, 8);
		w1.addNewAccessRequest(res, 0, 2, AccessMode.EXCLUSIVE);

		PCB pcbR1 = new PCB(r1);
		pcbR1.getResource();
		PCB pcbR2 = new PCB(r2);
		pcbR2.getResource();
		PCB pcbW1 = new PCB(w1);
		pcbW1.getResource();

		WindowsSRWLockAssign srw = new WindowsSRWLockAssign();
		srw.insert(new Request(pcbR1));
		srw.insert(new Request(pcbW1));
		assertFalse(srw.canAcquireShared(1, 0), "SRW blocks new readers while writer is queued");

		// First release wakes reader batch, setting lastGrantedReaders = true
		var wake1 = srw.extractOnRelease(0, 0);
		assertEquals(1, wake1.size());
		assertEquals(pcbR1.getSimulatedProcess().getId(), wake1.get(0).getId());

		// Enqueue another reader while writer still waits -> next release alternates to writer!
		srw.insert(new Request(pcbR2));
		var wake2 = srw.extractOnRelease(0, 0);
		assertEquals(1, wake2.size());
		assertEquals(pcbW1.getSimulatedProcess().getId(), wake2.get(0).getId());
	}

	@Test
	void macosUnfairLockAndQoSRwAndEdfAssignOrderByQosAndDeadline() {
		// macOS os_unfair_lock: highest priority / QoS first, shortest remaining tie-break
		SimulatedProcess bg = new SimulatedProcess("Bg", 0, 6, -10);
		bg.setSchedulingClass(org.rainbow.data.SchedulingClass.MAC_BACKGROUND);
		SimulatedProcess ui = new SimulatedProcess("Ui", 0, 6, 22);
		ui.setSchedulingClass(org.rainbow.data.SchedulingClass.MAC_USER_INTERACTIVE);

		MacOSUnfairLockAssign unfair = new MacOSUnfairLockAssign();
		unfair.insert(new Request(new PCB(bg)));
		unfair.insert(new Request(new PCB(ui)));
		assertEquals(ui.getId(), unfair.extract().getId());
		assertEquals(bg.getId(), unfair.extract().getId());

		// macOS XNU QoS RW Lock: high-QoS writer wakes before low-QoS reader
		NoPreemptiveResource rwRes = new NoPreemptiveResource("XnuRW", 1, 25);
		SimulatedProcess lowReader = new SimulatedProcess("LowR", 0, 5, -10);
		lowReader.setSchedulingClass(org.rainbow.data.SchedulingClass.MAC_BACKGROUND);
		lowReader.addNewAccessRequest(rwRes, 0, 2, AccessMode.SHARED);
		SimulatedProcess hiWriter = new SimulatedProcess("HiW", 0, 5, 22);
		hiWriter.setSchedulingClass(org.rainbow.data.SchedulingClass.MAC_USER_INTERACTIVE);
		hiWriter.addNewAccessRequest(rwRes, 0, 2, AccessMode.EXCLUSIVE);

		PCB pR = new PCB(lowReader);
		pR.getResource();
		PCB pW = new PCB(hiWriter);
		pW.getResource();

		MacOSQoSRWAssign qosRw = new MacOSQoSRWAssign();
		qosRw.insert(new Request(pR));
		qosRw.insert(new Request(pW));
		var woken = qosRw.extractOnRelease(0, 0);
		assertEquals(1, woken.size());
		assertEquals(hiWriter.getId(), woken.get(0).getId());

		// EDF Assign: earliest absolute deadline first
		SimulatedProcess later = new SimulatedProcess("Later", 0, 5, 20);
		later.setRelativeDeadline(15);
		SimulatedProcess sooner = new SimulatedProcess("Sooner", 0, 5, 5);
		sooner.setRelativeDeadline(6);

		EDFAssign edfAssign = new EDFAssign();
		edfAssign.insert(new Request(new PCB(later)));
		edfAssign.insert(new Request(new PCB(sooner)));
		assertEquals(sooner.getId(), edfAssign.extract().getId());
		assertEquals(later.getId(), edfAssign.extract().getId());
	}

	@Test
	void dominantResourceFairnessAssignGrantsLowestDominantShareAndHandlesNullOrEmpty() {
		DominantResourceFairnessAssign drf = new DominantResourceFairnessAssign();
		assertNull(drf.extract());
		drf.insert(null);
		assertEquals(0, drf.size());

		SimulatedProcess heavy = new SimulatedProcess("HeavyTrain", 0, 10, 15);
		PCB pcbHeavy = new PCB(heavy);
		pcbHeavy.increaseExecutedTime(6); // 60% CPU share already consumed

		SimulatedProcess light = new SimulatedProcess("LightInfer", 0, 10, 5);
		PCB pcbLight = new PCB(light);
		pcbLight.increaseExecutedTime(1); // 10% CPU share consumed

		drf.insert(new Request(pcbHeavy));
		drf.insert(new Request(pcbLight));
		// LightInfer has lower dominant share (0.1 vs 0.6) -> wakes first despite lower priority
		assertEquals(light.getId(), drf.extract().getId());
		assertEquals(heavy.getId(), drf.extract().getId());
		assertNull(drf.extract());

		// After equal grants, a brand-new requester with 0 grants wakes ahead of prior recipients
		SimulatedProcess fresh = new SimulatedProcess("FreshWorker", 0, 10, 1);
		PCB pcbFresh = new PCB(fresh);
		drf.insert(new Request(pcbLight));
		drf.insert(new Request(pcbFresh));
		assertEquals(fresh.getId(), drf.extract().getId());
	}

	@Test
	void agingPriorityAssignPreventsLowPriorityStarvation() {
		AgingPriorityAssign aging = new AgingPriorityAssign();
		assertNull(aging.extract());
		aging.insert(null);
		assertEquals(0, aging.size());

		SimulatedProcess low = new SimulatedProcess("LowWaiter", 0, 5, 2);
		SimulatedProcess hi1 = new SimulatedProcess("Hi1", 0, 5, 5);
		SimulatedProcess hi2 = new SimulatedProcess("Hi2", 0, 5, 5);
		SimulatedProcess hi3 = new SimulatedProcess("Hi3", 0, 5, 5);

		aging.insert(new Request(new PCB(low)));
		aging.insert(new Request(new PCB(hi1)));
		// First extract picks Hi1 (5 > 2); LowWaiter ages 2 -> 4
		assertEquals(hi1.getId(), aging.extract().getId());
		aging.insert(new Request(new PCB(hi2)));
		// Second extract picks Hi2 (5 > 4); LowWaiter ages 4 -> 6
		assertEquals(hi2.getId(), aging.extract().getId());
		aging.insert(new Request(new PCB(hi3)));
		// Third extract MUST pick LowWaiter (effective 6 > Hi3's 5)!
		assertEquals(low.getId(), aging.extract().getId());
		assertEquals(hi3.getId(), aging.extract().getId());
	}

	@Test
	void bankersAlgorithmAvoidsDeadlockOnDiningPhilosophers() throws Exception {
		org.rainbow.io.ConfigurationFileService svc = new org.rainbow.io.ConfigurationFileService();
		org.rainbow.data.Configuration deadlockCfg = svc.loadYaml(
				new java.io.File("examples/scheduler_assign_deadlock_dining_philosophers.yaml"));
		org.rainbow.simulation.Simulation dlSim = new org.rainbow.simulation.Simulation(deadlockCfg, null);
		dlSim.end();
		assertTrue(dlSim.getCurrentState().isDeadlock(), "Dining Philosophers must deadlock under FIFO");

		org.rainbow.data.Configuration bankersCfg = svc.loadYaml(
				new java.io.File("examples/scheduler_assign_bankers_deadlock_avoidance.yaml"));
		org.rainbow.simulation.Simulation safeSim = new org.rainbow.simulation.Simulation(bankersCfg, null);
		safeSim.end();
		assertFalse(safeSim.getCurrentState().isDeadlock(),
				"Banker's Algorithm must avoid circular deadlock on Dining Philosophers");
		assertEquals(4, safeSim.getCurrentState().getTerminated().size(),
				"All 4 philosophers must complete safely under Banker's Algorithm");
	}

	@Test
	void waitDiePreventsDeadlockOnDiningPhilosophers() throws Exception {
		WaitDieAssign wd = new WaitDieAssign();
		assertNull(wd.extract());
		wd.insert(null);
		assertEquals(0, wd.size());

		org.rainbow.io.ConfigurationFileService svc = new org.rainbow.io.ConfigurationFileService();
		org.rainbow.data.Configuration wdCfg = svc.loadYaml(
				new java.io.File("examples/scheduler_assign_wait_die_deadlock_prevention.yaml"));
		org.rainbow.simulation.Simulation wdSim = new org.rainbow.simulation.Simulation(wdCfg, null);
		wdSim.end();
		assertFalse(wdSim.getCurrentState().isDeadlock(),
				"Wait-Die timestamp deadlock prevention must break Dining Philosophers circular wait");
		assertEquals(4, wdSim.getCurrentState().getTerminated().size(),
				"All 4 philosophers must complete cleanly under Wait-Die");
	}

	@Test
	void allAssignmentPoliciesHandleEmptyNullPriorityRefreshAndActiveHoldersSafely() {
		for (AssignmentPolicyType type : AssignmentPolicyType.values()) {
			AssignmentPolicy policy = type.create();
			assertNotNull(policy.toString());
			assertFalse(policy.toString().isBlank());
			assertEquals(0, policy.size());
			assertNull(policy.extract());
			assertTrue(policy.extractOnRelease(0, 0).isEmpty());
			assertTrue(policy.getRequestsQueue().isEmpty());

			// Null insertion and priority refresh on absent PID must be no-ops
			policy.insert(null);
			assertEquals(0, policy.size());
			policy.refreshPriority(999, 42);

			// Shared acquisition is never allowed while an exclusive writer holds the lock
			assertFalse(policy.canAcquireShared(0, 1),
					type.getDisplayName() + " must deny shared acquisition while writer active");

			// Single request insert, priority refresh, and release wakeup
			SimulatedProcess low = new SimulatedProcess("P_low", 0, 6, 1);
			SimulatedProcess high = new SimulatedProcess("P_high", 0, 6, 10);
			policy.insert(new Request(new PCB(low)));
			policy.insert(new Request(new PCB(high)));
			assertEquals(2, policy.size());
			policy.refreshPriority(low.getId(), 25);

			// While a writer is active, extractOnRelease must not wake anyone
			if (type == AssignmentPolicyType.READER_PREFERRING_RW
					|| type == AssignmentPolicyType.WRITER_PREFERRING_RW
					|| type == AssignmentPolicyType.WINDOWS_SRW_LOCK
					|| type == AssignmentPolicyType.MACOS_QOS_RW) {
				assertTrue(policy.extractOnRelease(0, 1).isEmpty(),
						type.getDisplayName() + " must not wake waiters while writer holds lock");
			}
			// Drain remaining requests cleanly
			while (policy.size() > 0) {
				assertNotNull(policy.extract());
			}
			assertNull(policy.extract());
		}

		// BankersAssign removeRequest happy & null/missing paths + capability flags across all policies
		for (AssignmentPolicyType type : AssignmentPolicyType.values()) {
			AssignmentPolicy p = type.create();
			assertEquals(type == AssignmentPolicyType.BANKERS_AVOIDANCE, p.requiresSafetyCheck());
			assertEquals(type == AssignmentPolicyType.WAIT_DIE, p.usesWaitDieRollback());
			if (type != AssignmentPolicyType.BANKERS_AVOIDANCE) {
				assertFalse(p.removeRequest(null));
			}
		}
		BankersAssign bankers = new BankersAssign();
		Request r1 = makeRequest("B1", 5);
		bankers.insert(r1);
		assertEquals(1, bankers.size());
		assertFalse(bankers.removeRequest(null));
		assertEquals(1, bankers.size());
		assertTrue(bankers.removeRequest(r1));
		assertEquals(0, bankers.size());
		assertNull(bankers.extract());
	}
}
