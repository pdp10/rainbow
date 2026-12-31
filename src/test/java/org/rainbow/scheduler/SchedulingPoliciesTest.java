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
import java.util.HashMap;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.rainbow.data.Configuration;
import org.rainbow.data.Id;
import org.rainbow.data.PCB;
import org.rainbow.data.Resource;
import org.rainbow.data.SchedulingClass;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;

/**
 * Unit and end-to-end scheduling tests for all scheduling policies in
 * {@code org.rainbow.scheduler}.
 */
class SchedulingPoliciesTest {

	@BeforeEach
	void resetIds() {
		Id.resetCounter();
	}

	private static List<String> runTimeline(String schedulingPolicy, int timeslice,
			SimulatedProcess... processes) {
		ArrayList<SimulatedProcess> procList = new ArrayList<>();
		for (SimulatedProcess p : processes) {
			procList.add(p);
		}
		Configuration cfg = new Configuration(
				"First In First Out", schedulingPolicy, procList, new ArrayList<Resource>(), timeslice);
		RainbowScheduler scheduler = new RainbowScheduler(cfg);
		List<State> states = scheduler.run().getIntervals();
		List<String> timeline = new ArrayList<>();
		for (State s : states) {
			for (int t = 0; t < s.getDuration(); t++) {
				if (s.getRunning() != null) {
					timeline.add(s.getRunning().getName());
				}
			}
		}
		return timeline;
	}

	@Test
	void fifoExecutesInArrivalOrderWithoutPreemption() {
		SimulatedProcess p1 = new SimulatedProcess("P1", 0, 3, 1);
		SimulatedProcess p2 = new SimulatedProcess("P2", 1, 2, 10);
		SimulatedProcess p3 = new SimulatedProcess("P3", 1, 1, 5);

		List<String> timeline = runTimeline("First In First Out", -1, p1, p2, p3);
		assertEquals(List.of("P1", "P1", "P1", "P2", "P2", "P3"), timeline);
	}

	@Test
	void sjfSelectsShortestJobAmongReadyProcesses() {
		SimulatedProcess p1 = new SimulatedProcess("P1", 0, 4, 1);
		SimulatedProcess p2 = new SimulatedProcess("P2", 1, 3, 1);
		SimulatedProcess p3 = new SimulatedProcess("P3", 2, 1, 1);

		// P1 runs to completion (4 ticks); then P3 (len 1) runs before P2 (len 3)
		List<String> timeline = runTimeline("Shortest Job First", -1, p1, p2, p3);
		assertEquals(List.of("P1", "P1", "P1", "P1", "P3", "P2", "P2", "P2"), timeline);
	}

	@Test
	void srtfPreemptsRunningJobWhenShorterJobArrives() {
		SimulatedProcess p1 = new SimulatedProcess("P1", 0, 5, 1);
		SimulatedProcess p2 = new SimulatedProcess("P2", 1, 2, 1);

		// t=0: P1 (rem=4 at t=1); t=1: P2 arrives (rem=2 < 4) -> preempts P1
		List<String> timeline = runTimeline("Shortest Remaining Time First", -1, p1, p2);
		assertEquals(List.of("P1", "P2", "P2", "P1", "P1", "P1", "P1"), timeline);
	}

	@Test
	void hpfIsNonPreemptiveAndSelectsHighestPriorityNext() {
		SimulatedProcess low = new SimulatedProcess("Low", 0, 3, 1);
		SimulatedProcess mid = new SimulatedProcess("Mid", 1, 2, 5);
		SimulatedProcess high = new SimulatedProcess("High", 2, 2, 10);

		List<String> timeline = runTimeline("Highest Priority First", -1, low, mid, high);
		assertEquals(List.of("Low", "Low", "Low", "High", "High", "Mid", "Mid"), timeline);
	}

	@Test
	void preemptiveHpfPreemptsLowerPriorityProcessOnArrival() {
		SimulatedProcess low = new SimulatedProcess("Low", 0, 3, 1);
		SimulatedProcess high = new SimulatedProcess("High", 1, 2, 10);

		List<String> timeline = runTimeline("Preemptive Highest Priority First", -1, low, high);
		assertEquals(List.of("Low", "High", "High", "Low", "Low"), timeline);
	}

	@Test
	void hrrnPrefersHighestResponseRatioNext() {
		// At t=0: P1 (exec=3) runs until t=3.
		// At t=3: P2 (act=1, exec=4) has wait=2 -> RR=(4+2)/4=1.5;
		//         P3 (act=2, exec=1) has wait=1 -> RR=(1+1)/1=2.0 -> P3 runs before P2.
		SimulatedProcess p1 = new SimulatedProcess("P1", 0, 3, 1);
		SimulatedProcess p2 = new SimulatedProcess("P2", 1, 4, 1);
		SimulatedProcess p3 = new SimulatedProcess("P3", 2, 1, 1);

		List<String> timeline = runTimeline("Highest Remaining Ratio First", -1, p1, p2, p3);
		assertEquals(List.of("P1", "P1", "P1", "P3", "P2", "P2", "P2", "P2"), timeline);
	}

	@Test
	void roundRobinRotatesProcessesByTimeSlice() {
		SimulatedProcess p1 = new SimulatedProcess("P1", 0, 4, 1);
		SimulatedProcess p2 = new SimulatedProcess("P2", 0, 3, 1);

		List<String> timeline = runTimeline("Round Robin", 2, p1, p2);
		assertEquals(List.of("P1", "P1", "P2", "P2", "P1", "P1", "P2"), timeline);
	}

	@Test
	void priorityRoundRobinSchedulesByPriorityQueues() {
		SimulatedProcess low = new SimulatedProcess("Low", 0, 2, 1);
		SimulatedProcess high1 = new SimulatedProcess("H1", 1, 3, 10);
		SimulatedProcess high2 = new SimulatedProcess("H2", 1, 2, 10);

		// Non-preemptive PRR lets Low finish its 2-tick quantum (t=0..2), then H1 & H2 rotate with q=2
		List<String> timeline = runTimeline("Priority Round Robin", 2, low, high1, high2);
		assertEquals(List.of("Low", "Low", "H1", "H1", "H2", "H2", "H1"), timeline);
	}

	@Test
	void preemptiveOnPriorityRoundRobinPreemptsLowerPriorityImmediately() {
		SimulatedProcess low = new SimulatedProcess("Low", 0, 4, 1);
		SimulatedProcess high = new SimulatedProcess("High", 1, 2, 10);

		List<String> timeline = runTimeline("Preemptive on Priority Round Robin", 3, low, high);
		assertEquals(List.of("Low", "High", "High", "Low", "Low", "Low"), timeline);
	}

	@Test
	void multilevelFeedbackDemotesCpuBoundProcessesAcrossLevels() {
		SimulatedProcess p1 = new SimulatedProcess("P1", 0, 4, 1);
		SimulatedProcess p2 = new SimulatedProcess("P2", 0, 2, 1);

		// Level 0 (q=2): P1 runs 2 (demoted to L1), P2 runs 2 (terminates), then P1 finishes in L1
		List<String> timeline = runTimeline("Multilevel Feedback", 2, p1, p2);
		assertEquals(List.of("P1", "P1", "P2", "P2", "P1", "P1"), timeline);
	}

	@Test
	void preemptiveMultilevelFeedbackPreemptsLowerLevelWhenLevel0Arrives() {
		SimulatedProcess p1 = new SimulatedProcess("P1", 0, 4, 1);
		SimulatedProcess p2 = new SimulatedProcess("P2", 3, 1, 1);

		// t=0..2: P1 in L0 (q=2) -> demoted to L1; t=2..3: P1 starts in L1;
		// t=3: P2 arrives in L0 -> preempts P1 immediately; t=4..5: P1 resumes in L2
		List<String> timeline = runTimeline("Preemptive Multilevel Feedback", 2, p1, p2);
		assertEquals(List.of("P1", "P1", "P1", "P2", "P1"), timeline);
	}

	@Test
	void multilevelFeedbackDynamicQuantumDoublesQuantumPerLevel() {
		SimulatedProcess p1 = new SimulatedProcess("P1", 0, 5, 1);
		SimulatedProcess p2 = new SimulatedProcess("P2", 3, 2, 1);

		// Non-preemptive MFDQ (base q=2):
		// t=0..2: P1 runs L0 (q=2) -> demoted to L1 (dynamic q=4)
		// t=2..5: P1 runs 3 ticks in L1 (doesn't get preempted at t=3 when P2 arrives) -> finishes!
		// t=5..7: P2 runs L0 (q=2) -> finishes!
		List<String> timeline = runTimeline("Multilevel Feedback Dynamic Quantum", 2, p1, p2);
		assertEquals(List.of("P1", "P1", "P1", "P1", "P1", "P2", "P2"), timeline);

		MFDQ mfdq = new MFDQ(2, 4);
		HashMap<Integer, PCB> table = new HashMap<>();
		StubDispatcher stub = new StubDispatcher(table);
		mfdq.setProcessDispatcherInterface(stub);
		PCB pcb = new PCB(new SimulatedProcess("Probe", 0, 10, 1));
		table.put(pcb.getSimulatedProcess().getId(), pcb);
		mfdq.insert(pcb);
		assertSame(pcb, mfdq.extract());
		assertEquals(2, mfdq.getDynamicTimeSlice());
		mfdq.insert(pcb);
		assertSame(pcb, mfdq.extract());
		assertEquals(4, mfdq.getDynamicTimeSlice());
		mfdq.insert(pcb);
		assertSame(pcb, mfdq.extract());
		assertEquals(8, mfdq.getDynamicTimeSlice());
	}

	@Test
	void preemptiveMultilevelFeedbackDynamicQuantumPreemptsLowerLevel() {
		SimulatedProcess p1 = new SimulatedProcess("P1", 0, 5, 1);
		SimulatedProcess p2 = new SimulatedProcess("P2", 3, 2, 1);

		// t=0..2: P1 runs L0 (q=2) -> demoted to L1; t=2..3: P1 runs L1;
		// t=3: P2 arrives in L0 -> preempts P1; t=3..5: P2 finishes; t=5..7: P1 finishes
		List<String> timeline = runTimeline("Preemptive Multilevel Feedback Dynamic Quantum", 2, p1, p2);
		assertEquals(List.of("P1", "P1", "P1", "P2", "P2", "P1", "P1"), timeline);
	}

	@Test
	void directPolicyQueueOperationsRespectEmptyAndSize() {
		FIFO fifo = new FIFO();
		assertNull(fifo.extract());
		assertEquals(0, fifo.size());
		assertTrue(fifo.getReadyQueue().isEmpty());

		PCB pcb = new PCB(new SimulatedProcess("P1", 0, 3, 2));
		fifo.insert(pcb);
		assertEquals(1, fifo.size());
		assertEquals(1, fifo.getReadyQueue().size());
		assertSame(pcb, fifo.extract());
		assertEquals(0, fifo.size());
	}

	@Test
	void srtfKeepsReadyQueueSortedWhenPreemptingWithNonEmptyQueue() {
		SRTF srtf = new SRTF();
		HashMap<Integer, PCB> table = new HashMap<>();
		StubDispatcher stub = new StubDispatcher(table);
		srtf.setProcessDispatcherInterface(stub);

		PCB runningLong = new PCB(new SimulatedProcess("Long", 0, 8, 1));
		PCB queuedMid = new PCB(new SimulatedProcess("Mid", 0, 5, 1));
		PCB arrivingShort = new PCB(new SimulatedProcess("Short", 1, 2, 1));
		stub.current = runningLong;

		srtf.insert(queuedMid);
		srtf.insert(arrivingShort);

		assertSame(arrivingShort, srtf.extract());
		assertSame(queuedMid, srtf.extract());
		assertSame(runningLong, srtf.extract());
	}

	@Test
	void priorityPoliciesSupportElevatedCeilingPrioritiesAboveMaxPriority() {
		HPF hpf = new HPF(-50, 50);
		PCB normal = new PCB(new SimulatedProcess("Normal", 0, 3, 50));
		PCB elevated = new PCB(new SimulatedProcess("Elevated", 0, 3, 1));
		elevated.setActivePriority(80);

		hpf.insert(normal);
		hpf.insert(elevated);
		assertEquals(2, hpf.size());
		assertSame(elevated, hpf.extract());
		assertSame(normal, hpf.extract());

		PriorityRoundRobin prr = new PriorityRoundRobin(2, -50, 50);
		prr.insert(normal);
		prr.insert(elevated);
		assertEquals(2, prr.size());
		assertSame(elevated, prr.extract());
		assertSame(normal, prr.extract());
	}

	@Test
	void preemptiveMfDoesNotDemotePreemptedProcessMidQuantum() {
		PreemptiveMF pmf = new PreemptiveMF(2, 4);
		HashMap<Integer, PCB> table = new HashMap<>();
		StubDispatcher stub = new StubDispatcher(table);
		pmf.setProcessDispatcherInterface(stub);

		PCB p1 = new PCB(new SimulatedProcess("P1", 0, 6, 1));
		PCB p2 = new PCB(new SimulatedProcess("P2", 0, 2, 1));
		PCB p3 = new PCB(new SimulatedProcess("P3", 2, 1, 1));
		table.put(p1.getSimulatedProcess().getId(), p1);
		table.put(p2.getSimulatedProcess().getId(), p2);
		table.put(p3.getSimulatedProcess().getId(), p3);

		// Put P1 at level 1 and P2 at level 1
		pmf.insert(p1); // level 0
		assertSame(p1, pmf.extract());
		pmf.insert(p1); // level 1
		pmf.insert(p2); // level 0
		assertSame(p2, pmf.extract());
		pmf.insert(p2); // level 1
		assertSame(p1, pmf.extract());
		stub.current = p1;

		// P3 arrives at level 0 and preempts P1; P1 must stay at level 1 (front), ahead of P2
		pmf.insert(p3);
		assertSame(p3, pmf.extract());
		assertSame(p1, pmf.extract());
		assertSame(p2, pmf.extract());
	}

	@Test
	void hrrnUsesTrueWaitingTimeExcludingExecutedTime() {
		HRRN hrrn = new HRRN();
		HashMap<Integer, PCB> table = new HashMap<>();
		StubDispatcher stub = new StubDispatcher(table);
		stub.time = 6;
		hrrn.setProcessDispatcherInterface(stub);

		// AlreadyExecuted: act=0, exec=4, executed=3 -> rem=1, waited=6-0-3=3 -> RR=(1+3)/1=4.0
		PCB alreadyExecuted = new PCB(new SimulatedProcess("Exec", 0, 4, 1));
		alreadyExecuted.increaseExecutedTime(3);
		// FreshWaiter: act=0, exec=1, executed=0 -> rem=1, waited=6-0-0=6 -> RR=(1+6)/1=7.0
		PCB freshWaiter = new PCB(new SimulatedProcess("Waiter", 0, 1, 1));

		hrrn.insert(alreadyExecuted);
		hrrn.insert(freshWaiter);
		assertSame(freshWaiter, hrrn.extract());
		assertSame(alreadyExecuted, hrrn.extract());
	}

	@Test
	void linuxCfsGrantsHigherWeightMoreCpuWithoutStarvingLowerWeight() {
		SimulatedProcess hi = new SimulatedProcess("HighWeight", 0, 6, 6);
		SimulatedProcess lo = new SimulatedProcess("LowWeight", 0, 6, -6);
		List<String> timeline = runTimeline("Linux CFS (SCHED_OTHER)", 2, hi, lo);

		assertEquals(12, timeline.size());
		// First 6 ticks should favor HighWeight noticeably while still advancing LowWeight fairly
		int firstHalfHi = 0;
		for (int t = 0; t < 6; t++) {
			if ("HighWeight".equals(timeline.get(t))) {
				firstHalfHi++;
			}
		}
		assertTrue(firstHalfHi >= 4, "Higher CFS weight must receive more early CPU share: " + timeline);
		assertTrue(timeline.contains("LowWeight"));
	}

	@Test
	void linuxEevdfPrioritizesEligibleShortSliceVirtualDeadlines() {
		SimulatedProcess batch1 = new SimulatedProcess("Batch1", 0, 6, 0);
		batch1.setRuntimeBudget(4);
		SimulatedProcess batch2 = new SimulatedProcess("Batch2", 0, 6, 0);
		batch2.setRuntimeBudget(4);
		SimulatedProcess shortProbe = new SimulatedProcess("Probe", 1, 2, 0);
		shortProbe.setRuntimeBudget(1);

		List<String> timeline = runTimeline("Linux EEVDF (SCHED_OTHER 6.6+)", 4, batch1, batch2, shortProbe);
		assertEquals(14, timeline.size());
		assertEquals("Probe", timeline.get(1),
				"Short-slice eligible Probe should immediately preempt Batch1 on arrival: " + timeline);
		int probeLastTick = timeline.lastIndexOf("Probe");
		assertTrue(probeLastTick < timeline.lastIndexOf("Batch1")
				&& probeLastTick < timeline.lastIndexOf("Batch2"),
				"Short-slice RPC probe should finish ahead of both long Batch workers: " + timeline);
	}

	@Test
	void linuxRealTimeFifoAndRrRespectPriorityPreemptionAndQuantum() {
		SimulatedProcess lo = new SimulatedProcess("Low", 0, 4, 1);
		SimulatedProcess rt1 = new SimulatedProcess("RT1", 1, 4, 30);
		SimulatedProcess rt2 = new SimulatedProcess("RT2", 1, 4, 30);

		List<String> fifoTimeline = runTimeline("Linux SCHED_FIFO (Real-Time)", 2, lo, rt1, rt2);
		assertEquals(List.of("Low", "RT1", "RT1", "RT1", "RT1", "RT2", "RT2", "RT2", "RT2", "Low", "Low", "Low"),
				fifoTimeline);

		List<String> rrTimeline = runTimeline("Linux SCHED_RR (Real-Time)", 2, lo, rt1, rt2);
		assertEquals(List.of("Low", "RT1", "RT1", "RT2", "RT2", "RT1", "RT1", "RT2", "RT2", "Low", "Low", "Low"),
				rrTimeline);
	}

	@Test
	void linuxDeadlineEdfSchedulesEarliestDeadlineFirstWithPreemption() {
		SimulatedProcess late = new SimulatedProcess("Late", 0, 5, 5);
		late.setRelativeDeadline(20);
		SimulatedProcess urgent = new SimulatedProcess("Urgent", 1, 2, 1);
		urgent.setRelativeDeadline(4);

		List<String> timeline = runTimeline("Linux SCHED_DEADLINE (EDF)", 1, late, urgent);
		assertEquals(List.of("Late", "Urgent", "Urgent", "Late", "Late", "Late", "Late"), timeline);
	}

	@Test
	void linuxUnifiedEnforcesBandHierarchy() {
		SimulatedProcess idleJob = new SimulatedProcess("IdleJob", 0, 2, -40);
		idleJob.setSchedulingClass(SchedulingClass.IDLE);
		SimulatedProcess cfsJob = new SimulatedProcess("CfsJob", 0, 3, 0);
		cfsJob.setSchedulingClass(SchedulingClass.OTHER);
		SimulatedProcess rtJob = new SimulatedProcess("RtJob", 1, 2, 30);
		rtJob.setSchedulingClass(SchedulingClass.FIFO);

		List<String> timeline = runTimeline("Linux Unified (RT + CFS)", 2, idleJob, cfsJob, rtJob);
		assertEquals(List.of("CfsJob", "RtJob", "RtJob", "CfsJob", "CfsJob", "IdleJob", "IdleJob"), timeline);
	}

	@Test
	void windowsNtPriorityAppliesBalanceSetStarvationRescueAndRtPreemption() {
		SimulatedProcess workerA = new SimulatedProcess("WorkerA", 0, 8, 10);
		workerA.setSchedulingClass(SchedulingClass.WIN_NORMAL);
		SimulatedProcess low = new SimulatedProcess("LowIdx", 0, 3, 4);
		low.setSchedulingClass(SchedulingClass.WIN_NORMAL);
		SimulatedProcess rt = new SimulatedProcess("RtAudio", 2, 2, 20);
		rt.setSchedulingClass(SchedulingClass.WIN_REALTIME);

		List<String> timeline = runTimeline("Windows NT Priority (32-Level)", 2, workerA, low, rt);
		// RT audio preempts at t=2..4; after starvation threshold (>= 6 ticks), LowIdx gets Balance Set boost to prio 15
		assertEquals("RtAudio", timeline.get(2));
		assertEquals("RtAudio", timeline.get(3));
		int firstLow = timeline.indexOf("LowIdx");
		int lastWorkerA = timeline.lastIndexOf("WorkerA");
		assertTrue(firstLow > 0 && firstLow < lastWorkerA,
				"Balance Set Manager should rescue LowIdx before WorkerA exhausts all CPU: " + timeline);
	}

	@Test
	void windows11ForegroundGetsExtendedQuantumAndEcoQoSIsCapped() {
		SimulatedProcess fg = new SimulatedProcess("FgApp", 0, 6, 8);
		fg.setSchedulingClass(SchedulingClass.WIN_FOREGROUND);
		SimulatedProcess eco = new SimulatedProcess("EcoBg", 0, 4, 10);
		eco.setSchedulingClass(SchedulingClass.WIN_ECOQOS);

		// Even though EcoBg has basePriority 10, EcoQoS caps it at <= 4 while FgApp gets prio 9 & 3x quantum
		List<String> timeline = runTimeline("Windows 11 Foreground / EcoQoS", 2, fg, eco);
		assertEquals(List.of("FgApp", "FgApp", "FgApp", "FgApp", "FgApp", "FgApp",
				"EcoBg", "EcoBg", "EcoBg", "EcoBg"), timeline);
	}

	@Test
	void macosXnuMachTimeshareDecaysCpuHogPriorityInFavorOfInteractiveTask() {
		SimulatedProcess hog = new SimulatedProcess("CpuHog", 0, 8, 12);
		SimulatedProcess ui = new SimulatedProcess("UiApp", 2, 4, 12);

		List<String> timeline = runTimeline("macOS XNU Mach Timeshare", 2, hog, ui);
		// CpuHog burns 2 ticks -> cpuUsage=2 -> priority decays from 12 to 11; UiApp arrives at t=2 at prio 12 and runs immediately
		assertEquals("CpuHog", timeline.get(0));
		assertEquals("CpuHog", timeline.get(1));
		assertEquals("UiApp", timeline.get(2));
		assertEquals("UiApp", timeline.get(3));
	}

	@Test
	void macosQoSUnifiedEnforcesTimeConstraintAndClutchQosOrdering() {
		SimulatedProcess bg = new SimulatedProcess("BgSync", 0, 4, -10);
		bg.setSchedulingClass(SchedulingClass.MAC_BACKGROUND);
		SimulatedProcess ui = new SimulatedProcess("UiAnim", 0, 4, 22);
		ui.setSchedulingClass(SchedulingClass.MAC_USER_INTERACTIVE);
		SimulatedProcess audio = new SimulatedProcess("CoreAudio", 1, 2, 35);
		audio.setSchedulingClass(SchedulingClass.MAC_TIME_CONSTRAINT);
		audio.setRelativeDeadline(4);

		List<String> timeline = runTimeline("macOS QoS Unified (XNU Clutch)", 2, bg, ui, audio);
		// t=0: UiAnim starts ahead of BgSync; t=1..3: CoreAudio preempts; BgSync completes cleanly
		assertEquals("UiAnim", timeline.get(0));
		assertEquals("CoreAudio", timeline.get(1));
		assertEquals("CoreAudio", timeline.get(2));
		assertEquals(10, timeline.size());
	}

	@Test
	void rateMonotonicAndDeadlineMonotonicPrioritizeByPeriodAndRelativeDeadline() {
		SimulatedProcess slowPeriod = new SimulatedProcess("Slow", 0, 4, 20);
		slowPeriod.setPeriod(20);
		slowPeriod.setRelativeDeadline(20);
		SimulatedProcess fastPeriod = new SimulatedProcess("Fast", 1, 2, 5);
		fastPeriod.setPeriod(8);
		fastPeriod.setRelativeDeadline(8);

		// RMS ignores higher basePriority of Slow and strictly favors Fast (period 8 < 20)
		List<String> rmsTimeline = runTimeline("Rate-Monotonic (RMS)", 1, slowPeriod, fastPeriod);
		assertEquals(List.of("Slow", "Fast", "Fast", "Slow", "Slow", "Slow"), rmsTimeline);

		// DMS: equal period (12) but constrained deadline (4 < 10)
		SimulatedProcess looseDl = new SimulatedProcess("Loose", 0, 4, 20);
		looseDl.setPeriod(12);
		looseDl.setRelativeDeadline(10);
		SimulatedProcess tightDl = new SimulatedProcess("Tight", 1, 2, 5);
		tightDl.setPeriod(12);
		tightDl.setRelativeDeadline(4);

		List<String> dmsTimeline = runTimeline("Deadline-Monotonic (DMS)", 1, looseDl, tightDl);
		assertEquals(List.of("Loose", "Tight", "Tight", "Loose", "Loose", "Loose"), dmsTimeline);
	}

	@Test
	void leastLaxityFirstPreemptsDynamicallyAsWaitingSlackDrops() {
		SimulatedProcess a = new SimulatedProcess("TaskA", 0, 3, 5);
		a.setRelativeDeadline(6); // initial laxity at t=0: 6 - 3 = 3
		SimulatedProcess b = new SimulatedProcess("TaskB", 0, 4, 5);
		b.setRelativeDeadline(8); // initial laxity at t=0: 8 - 4 = 4 -> at t=2 laxity becomes (8-2)-4=2 < 3 -> preempts!

		List<String> llfTimeline = runTimeline("Least Laxity First (LLF)", 1, a, b);
		assertEquals(7, llfTimeline.size());
		assertEquals("TaskA", llfTimeline.get(0));
		assertEquals("TaskA", llfTimeline.get(1));
		assertEquals("TaskB", llfTimeline.get(2));
	}

	@Test
	void arinc653PartitionedEnforcesStrictTemporalIsolationWindows() {
		SimulatedProcess partA = new SimulatedProcess("PartA", 0, 2, 20);
		partA.setSchedulingClass(SchedulingClass.RT_PARTITION_A);
		SimulatedProcess partB = new SimulatedProcess("PartB", 0, 2, 10);
		partB.setSchedulingClass(SchedulingClass.RT_PARTITION_B);
		SimulatedProcess partC = new SimulatedProcess("PartC", 0, 2, 5);
		partC.setSchedulingClass(SchedulingClass.RT_PARTITION_C);

		ArrayList<SimulatedProcess> procs = new ArrayList<>(List.of(partA, partB, partC));
		Configuration cfg = new Configuration(
				"First In First Out", "ARINC 653 Partitioned (TDMA)", procs, new ArrayList<Resource>(), 3);
		List<State> states = new RainbowScheduler(cfg).run().getIntervals();
		List<String> tickByTick = new ArrayList<>();
		for (State s : states) {
			for (int t = 0; t < s.getDuration(); t++) {
				tickByTick.add(s.getRunning() != null ? s.getRunning().getName() : "IDLE");
			}
		}
		// Window=3: t=0..1 PartA, t=2 IDLE (temporal isolation!), t=3..4 PartB, t=5 IDLE, t=6..7 PartC
		assertEquals("PartA", tickByTick.get(0));
		assertEquals("PartA", tickByTick.get(1));
		assertEquals("IDLE", tickByTick.get(2));
		assertEquals("PartB", tickByTick.get(3));
		assertEquals("PartB", tickByTick.get(4));
		assertEquals("IDLE", tickByTick.get(5));
		assertEquals("PartC", tickByTick.get(6));
		assertEquals("PartC", tickByTick.get(7));
	}

	@Test
	void mixedCriticalitySwitchesToHiCritModeOnBudgetOverrunAndShedsLoCritTasks() {
		SimulatedProcess hiMain = new SimulatedProcess("FlightCtrl", 0, 5, 20);
		hiMain.setSchedulingClass(SchedulingClass.RT_HI_CRIT);
		hiMain.setRuntimeBudget(2); // overruns at t=2 -> triggers HI-CRIT mode!

		SimulatedProcess loHighPrio = new SimulatedProcess("Telemetry", 1, 3, 18);
		loHighPrio.setSchedulingClass(SchedulingClass.RT_LO_CRIT);

		SimulatedProcess hiSecond = new SimulatedProcess("Radar", 2, 2, 12);
		hiSecond.setSchedulingClass(SchedulingClass.RT_HI_CRIT);

		List<String> timeline = runTimeline("Mixed-Criticality FP (HI/LO)", 1, hiMain, loHighPrio, hiSecond);
		// In HI-CRIT mode triggered at t=2, Radar (HI-CRIT, prio 12) MUST run before Telemetry (LO-CRIT, prio 18)!
		assertEquals(List.of("FlightCtrl", "FlightCtrl", "FlightCtrl", "FlightCtrl", "FlightCtrl",
				"Radar", "Radar", "Telemetry", "Telemetry", "Telemetry"), timeline);
	}

	@Test
	void aiTiresiasLasPreemptsLongTrainingJobWhenShortJobArrivesWithZeroAttainedService() {
		SimulatedProcess bigTrain = new SimulatedProcess("BigTrain", 0, 8, 10);
		bigTrain.setSchedulingClass(SchedulingClass.AI_TRAIN);
		SimulatedProcess shortEval = new SimulatedProcess("ShortEval", 3, 2, 10);
		shortEval.setSchedulingClass(SchedulingClass.AI_TRAIN);

		List<String> timeline = runTimeline("AI Tiresias (Least-Attained Service)", 2, bigTrain, shortEval);
		// BigTrain runs t=0..3 (attained=3), ShortEval arrives at t=3 (attained=0) -> preempts & finishes t=3..5!
		assertEquals("ShortEval", timeline.get(3));
		assertEquals("ShortEval", timeline.get(4));
		assertEquals(10, timeline.size());

		// Negative/empty checks
		TiresiasLASScheduling empty = new TiresiasLASScheduling(0);
		assertEquals(1, empty.getTimeSlice());
		assertNull(empty.extract());
		assertNull(empty.peekReady());
		empty.insert(null);
		assertEquals(0, empty.size());
	}

	@Test
	void aiLlmContinuousBatchingProtectsDecodeTpotOverChunkedPrefillAndTraining() {
		SimulatedProcess longPrefill = new SimulatedProcess("LongPrefill", 0, 6, 10);
		longPrefill.setSchedulingClass(SchedulingClass.AI_PREFILL);
		SimulatedProcess decode = new SimulatedProcess("DecodeStep", 1, 2, 20);
		decode.setSchedulingClass(SchedulingClass.AI_DECODE);
		SimulatedProcess bgTrain = new SimulatedProcess("BgTrain", 0, 2, 2);
		bgTrain.setSchedulingClass(SchedulingClass.AI_TRAIN);

		List<String> timeline = runTimeline("AI LLM Continuous Batching (Chunked Prefill)", 2,
				longPrefill, decode, bgTrain);
		// t=0: LongPrefill starts; t=1: DecodeStep arrives -> preempts immediately (t=1..3);
		// LongPrefill finishes before BgTrain!
		assertEquals("DecodeStep", timeline.get(1));
		assertEquals("DecodeStep", timeline.get(2));
		assertEquals("BgTrain", timeline.get(timeline.size() - 1));
	}

	@Test
	void aiSloAwareInferenceDefersInfeasibleRequestToProtectHealthySlos() {
		// Infeasible at t=0: exec=5 > deadline=3 -> must be deferred behind HealthySLO (exec=2, dl=3)!
		SimulatedProcess infeasible = new SimulatedProcess("TooLate", 0, 5, 20);
		infeasible.setRelativeDeadline(3);
		SimulatedProcess healthy = new SimulatedProcess("HealthySLO", 0, 2, 5);
		healthy.setRelativeDeadline(3);

		List<String> timeline = runTimeline("AI SLO-Aware Inference (Clockwork)", 1, infeasible, healthy);
		assertEquals("HealthySLO", timeline.get(0));
		assertEquals("HealthySLO", timeline.get(1));
		assertEquals("TooLate", timeline.get(2));
	}

	@Test
	void aiGangCoSchedulingCoSchedulesDistributedWorkersTogetherAcrossSmpCores() {
		SimulatedProcess ddp0 = new SimulatedProcess("DDP_Rank0", 0, 4, 10);
		SimulatedProcess ddp1 = new SimulatedProcess("DDP_Rank1", 0, 4, 10);
		SimulatedProcess eval0 = new SimulatedProcess("Eval_W0", 0, 4, 10);
		SimulatedProcess eval1 = new SimulatedProcess("Eval_W1", 0, 4, 10);

		ArrayList<SimulatedProcess> procs = new ArrayList<>(List.of(ddp0, ddp1, eval0, eval1));
		Configuration cfg = new Configuration(
				"AI Dominant Resource Fairness (DRF)",
				"AI Gang Co-Scheduling (Distributed Training)",
				procs, new ArrayList<Resource>(), 2);
		cfg.setCpuCores(2);
		org.rainbow.data.SimulationTrace trace = new RainbowSmpScheduler(cfg).run();
		assertFalse(trace.getIntervals().isEmpty());
		assertFalse(trace.isDeadlocked());
		assertEquals(4, trace.getFinalState().getTerminated().size());

		// Tick 0 should co-schedule both workers from the same gang together on Core 0 and Core 1!
		List<SimulatedProcess> tick0Cores = trace.getInterval(0).getRunningProcesses();
		assertEquals(2, tick0Cores.size());
		assertNotNull(tick0Cores.get(0));
		assertNotNull(tick0Cores.get(1));
		String gang0 = GangCoScheduling.gangKey(new PCB(tick0Cores.get(0)));
		String gang1 = GangCoScheduling.gangKey(new PCB(tick0Cores.get(1)));
		assertEquals(gang0, gang1, "Gang co-scheduling must dispatch sibling workers on SMP cores together");
	}

	@Test
	void freeBsdUleMinix3StrideLotteryWfqAndDeferrableServerScheduleCorrectly() {
		// 1. FreeBSD ULE: newly arriving interactive thread preempts long-running CPU batch
		SimulatedProcess batch = new SimulatedProcess("Batch", 0, 8, 8);
		SimulatedProcess ui = new SimulatedProcess("UI", 3, 2, 6);
		List<String> ule = runTimeline("FreeBSD ULE (Interactive)", 2, batch, ui);
		assertEquals(10, ule.size());
		assertEquals("UI", ule.get(3), "Interactive arrival must preempt CPU-bound batch under FreeBSD ULE");

		// 2. MINIX 3 Microkernel: high-priority system server preempts demoted user job
		SimulatedProcess userJob = new SimulatedProcess("UserJob", 0, 6, 8);
		SimulatedProcess vfsServer = new SimulatedProcess("VFS", 2, 2, 28);
		List<String> minix = runTimeline("MINIX 3 Microkernel (16-Level)", 2, userJob, vfsServer);
		assertEquals(8, minix.size());
		assertEquals("VFS", minix.get(2), "MINIX 3 system server queue must preempt user queue");

		// 3. Stride Scheduling: higher ticket holder receives proportionally more early ticks
		SimulatedProcess gold = new SimulatedProcess("Gold", 0, 6, 10);
		gold.setRuntimeBudget(30);
		SimulatedProcess bronze = new SimulatedProcess("Bronze", 0, 6, 5);
		bronze.setRuntimeBudget(10);
		List<String> stride = runTimeline("Stride Scheduling (Proportional Share)", 1, gold, bronze);
		assertEquals(12, stride.size());
		long goldFirst6 = stride.subList(0, 6).stream().filter("Gold"::equals).count();
		assertTrue(goldFirst6 >= 4, "3:1 ticket ratio must give Gold >=4 of first 6 ticks, got " + goldFirst6);

		// 4. Lottery Scheduling: deterministic completion across all tasks
		List<String> lottery1 = runTimeline("Lottery Scheduling (Proportional Share)", 1, gold, bronze);
		List<String> lottery2 = runTimeline("Lottery Scheduling (Proportional Share)", 1, gold, bronze);
		assertEquals(12, lottery1.size());
		assertEquals(lottery1, lottery2, "Seeded Lottery Scheduling must be reproducible");

		// 5. Weighted Fair Queuing (WFQ / DRR): higher weight receives larger quantum per round
		SimulatedProcess heavyW = new SimulatedProcess("HeavyW", 0, 6, 22);
		SimulatedProcess lightW = new SimulatedProcess("LightW", 0, 6, 1);
		List<String> wfq = runTimeline("Weighted Fair Queuing (WFQ / DRR)", 1, heavyW, lightW);
		assertEquals(12, wfq.size());
		assertEquals("HeavyW", wfq.get(0));
		assertEquals("HeavyW", wfq.get(1));
		assertEquals("HeavyW", wfq.get(2));
		assertEquals("HeavyW", wfq.get(3));

		// 6. Real-Time Deferrable Server: urgent aperiodic task preempts while server budget lasts, then yields
		SimulatedProcess rt = new SimulatedProcess("RT_Ctrl", 0, 4, 15);
		rt.setRelativeDeadline(8);
		SimulatedProcess aperiodic = new SimulatedProcess("Alarm", 1, 4, 10);
		List<String> ds = runTimeline("Real-Time Deferrable Server", 2, rt, aperiodic);
		assertEquals(8, ds.size());
		assertEquals("Alarm", ds.get(1), "Aperiodic alarm should run immediately using Deferrable Server budget");
		assertEquals("Alarm", ds.get(2), "Server budget C_s=2 covers ticks 1 and 2");
		assertEquals("RT_Ctrl", ds.get(3), "Once server budget exhausts, hard real-time task must preempt aperiodic");
	}

	@Test
	void universityCurriculumPoliciesDemonstrateCoreTextbookProperties() throws Exception {
		org.rainbow.io.ConfigurationFileService svc = new org.rainbow.io.ConfigurationFileService();

		// 1. Virtual Round Robin (VRR): I/O-unblocked tasks complete via auxiliary queue without deadlock
		Configuration vrrCfg = svc.loadYaml(new java.io.File("examples/scheduler-virtual_round_robin_io.yaml"));
		org.rainbow.simulation.Simulation vrrSim = new org.rainbow.simulation.Simulation(vrrCfg, null);
		vrrSim.end();
		assertFalse(vrrSim.getCurrentState().isDeadlock());
		assertEquals(4, vrrSim.getCurrentState().getTerminated().size());

		// 2. Fair-Share (Group-Fair): UserB (1 process) gets ~50% of early CPU vs UserA (4 processes)
		SimulatedProcess a1 = new SimulatedProcess("UserA_1", 0, 6, 5);
		SimulatedProcess a2 = new SimulatedProcess("UserA_2", 0, 6, 5);
		SimulatedProcess a3 = new SimulatedProcess("UserA_3", 0, 6, 5);
		SimulatedProcess b1 = new SimulatedProcess("UserB_1", 0, 6, 5);
		List<String> fs = runTimeline("Fair-Share Scheduling (Group-Fair)", 2, a1, a2, a3, b1);
		assertEquals(24, fs.size());
		long userBFirst12 = fs.subList(0, 12).stream().filter("UserB_1"::equals).count();
		assertEquals(6, userBFirst12, "Fair-Share must give UserB 50% (6/12) of the first 12 ticks despite 3:1 process count");

		// 3. Guaranteed Scheduling: late-arriving process with ratio=0.0 immediately receives CPU
		SimulatedProcess early = new SimulatedProcess("Early", 0, 8, 5);
		SimulatedProcess late = new SimulatedProcess("Late", 4, 4, 5);
		List<String> gs = runTimeline("Guaranteed Scheduling (Entitled Ratio)", 2, early, late);
		assertEquals(12, gs.size());
		assertEquals("Late", gs.get(4), "Guaranteed Scheduling must preempt for newly arrived process with ratio 0.0");

		// 4. OSTEP MLFQ Rule 5: periodic priority boost prevents LongBatch starvation under continuous arrivals
		Configuration mlfqCfg = svc.loadYaml(new java.io.File("examples/scheduler-ostep_mlfq_priority_boost.yaml"));
		org.rainbow.simulation.Simulation mlfqSim = new org.rainbow.simulation.Simulation(mlfqCfg, null);
		mlfqSim.end();
		assertFalse(mlfqSim.getCurrentState().isDeadlock());
		assertEquals(6, mlfqSim.getCurrentState().getTerminated().size());

		// 5. HPF with Aging: LowPrio process finishes well before all high-priority bursts conclude
		Configuration agingCfg = svc.loadYaml(new java.io.File("examples/scheduler-hpf_aging_starvation_free.yaml"));
		org.rainbow.simulation.Simulation agingSim = new org.rainbow.simulation.Simulation(agingCfg, null);
		agingSim.end();
		assertEquals(5, agingSim.getCurrentState().getTerminated().size());
		org.rainbow.simulation.Statistics agingStats = new org.rainbow.simulation.Statistics(
				agingSim.getCurrentState(),
				agingSim.getFullStateTrace().stream().map(State::getRunning).toList(),
				agingSim.getFullStateTrace());
		int lowTurnAround = -1;
		for (var row : agingStats.getProcessesStatistics()) {
			if ("LowPrio_Report".equals(row.getProcess().getName())) {
				lowTurnAround = row.getTurnAround();
			}
		}
		assertTrue(lowTurnAround > 0 && lowTurnAround < 30,
				"HPF with Aging must allow LowPrio_Report to finish before all high bursts end, got turnaround=" + lowTurnAround);

		// 6. POSIX Sporadic Server: serves urgent aperiodic within budget then protects hard RT tasks
		Configuration spCfg = svc.loadYaml(new java.io.File("examples/realtime-sporadic_server_posix.yaml"));
		org.rainbow.simulation.Simulation spSim = new org.rainbow.simulation.Simulation(spCfg, null);
		spSim.end();
		assertFalse(spSim.getCurrentState().isDeadlock());
		assertEquals(7, spSim.getCurrentState().getTerminated().size());

		// 7. Constant Bandwidth Server (EDF-CBS): isolates FlightControl from MisbehavingVideo overrun
		Configuration cbsCfg = svc.loadYaml(new java.io.File("examples/realtime-cbs_temporal_isolation.yaml"));
		org.rainbow.simulation.Simulation cbsSim = new org.rainbow.simulation.Simulation(cbsCfg, null);
		cbsSim.end();
		assertFalse(cbsSim.getCurrentState().isDeadlock());
		assertEquals(4, cbsSim.getCurrentState().getTerminated().size());
		org.rainbow.simulation.Statistics cbsStats = new org.rainbow.simulation.Statistics(
				cbsSim.getCurrentState(),
				cbsSim.getFullStateTrace().stream().map(State::getRunning).toList(),
				cbsSim.getFullStateTrace());
		assertEquals(cbsStats.getDeadlinesTotal(), cbsStats.getDeadlinesMet(),
				"EDF-CBS must isolate well-behaved FlightControl/Telemetry with 100% deadlines met");
	}

	private static final class StubDispatcher implements ProcessDispatcherInterface {
		private final HashMap<Integer, PCB> table;
		private PCB current;
		private int time;

		StubDispatcher(HashMap<Integer, PCB> table) {
			this.table = table;
		}

		@Override
		public State increaseSchedulerTime(int t) {
			time += t;
			return State.ofDuration(t);
		}

		@Override
		public PCB getCurrentPcb() {
			return current;
		}

		@Override
		public int getCurrentTime() {
			return time;
		}

		@Override
		public HashMap<Integer, PCB> getPcbTable() {
			return table;
		}

		@Override
		public void preemptCurrentPcb() {
			current = null;
		}

		@Override
		public void removeCurrentPcb() {
			current = null;
		}
	}

	@Test
	void polymorphicPolicyHooksCoverPreemptionLevelCoreTickSliceAndUrgency() {
		SimulatedProcess rtProc = new SimulatedProcess("RT", 0, 4, 5);
		rtProc.setRelativeDeadline(12);
		rtProc.setPeriod(20);
		rtProc.setRuntimeBudget(3);

		SimulatedProcess plainProc = new SimulatedProcess("Plain", 0, 4, 7);

		// SRP preemption levels: EDF/DMS/LLF use inverse deadline, RMS uses inverse period, FIFO uses priority
		LinuxDeadlineScheduling edf = new LinuxDeadlineScheduling();
		DeadlineMonotonicScheduling dms = new DeadlineMonotonicScheduling();
		LeastLaxityFirstScheduling llf = new LeastLaxityFirstScheduling();
		RateMonotonicScheduling rms = new RateMonotonicScheduling();
		FIFO fifo = new FIFO();

		int expectedDeadlineLevel = SchedulingPolicy.SRP_DEADLINE_LEVEL_BASE - 12;
		int expectedPeriodLevel = SchedulingPolicy.SRP_DEADLINE_LEVEL_BASE - 20;
		assertEquals(expectedDeadlineLevel, edf.preemptionLevel(rtProc));
		assertEquals(expectedDeadlineLevel, dms.preemptionLevel(rtProc));
		assertEquals(expectedDeadlineLevel, llf.preemptionLevel(rtProc));
		assertEquals(expectedPeriodLevel, rms.preemptionLevel(rtProc));
		assertEquals(5, fifo.preemptionLevel(rtProc));

		// Unsuccessful / fallback paths: no deadline/period or null process
		assertEquals(7, edf.preemptionLevel(plainProc));
		assertEquals(7, dms.preemptionLevel(plainProc));
		assertEquals(7, llf.preemptionLevel(plainProc));
		assertEquals(7, rms.preemptionLevel(plainProc));
		assertEquals(Integer.MIN_VALUE, edf.preemptionLevel(null));
		assertEquals(Integer.MIN_VALUE, dms.preemptionLevel(null));
		assertEquals(Integer.MIN_VALUE, llf.preemptionLevel(null));
		assertEquals(Integer.MIN_VALUE, rms.preemptionLevel(null));
		assertEquals(Integer.MIN_VALUE, fifo.preemptionLevel(null));

		// CFS / EEVDF / Unified onCoreTick, sliceFor, and isHigherUrgency
		LinuxCFSScheduling cfs = new LinuxCFSScheduling(2);
		LinuxEEVDFScheduling eevdf = new LinuxEEVDFScheduling(2);
		LinuxUnifiedScheduling unified = new LinuxUnifiedScheduling(2);

		PCB p1 = new PCB(rtProc);
		PCB p2 = new PCB(plainProc);
		cfs.onCoreTick(p1, 1);
		assertTrue(p1.getVirtualRuntime() > 0);
		assertTrue(cfs.isHigherUrgency(p2, p1));
		assertFalse(cfs.isHigherUrgency(p1, p2));
		assertDoesNotThrow(() -> cfs.onCoreTick(null, 1));

		assertEquals(3, eevdf.sliceFor(p1, 2));
		assertEquals(2, eevdf.sliceFor(p2, 2));
		assertEquals(2, eevdf.sliceFor(null, 2));
		assertEquals(1, eevdf.sliceFor(p2, 0));

		long beforeUnified = p2.getVirtualRuntime();
		unified.onCoreTick(p2, 1);
		assertTrue(p2.getVirtualRuntime() > beforeUnified);
		assertDoesNotThrow(() -> unified.onCoreTick(null, 1));
	}
}
