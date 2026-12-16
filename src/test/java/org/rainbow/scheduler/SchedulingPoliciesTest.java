package org.rainbow.scheduler;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedList;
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
		LinkedList<State> states = scheduler.run();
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
	void priorityRoundRobinAndLinuxAndUnixScheduleByPriorityQueues() {
		for (String policy : new String[] {
				"Priority Round Robin", "Linux", "UNIX" }) {
			SimulatedProcess low = new SimulatedProcess("Low", 0, 2, 1);
			SimulatedProcess high1 = new SimulatedProcess("H1", 1, 3, 10);
			SimulatedProcess high2 = new SimulatedProcess("H2", 1, 2, 10);

			// Non-preemptive PRR lets Low finish its 2-tick quantum (t=0..2), then H1 & H2 rotate with q=2
			List<String> timeline = runTimeline(policy, 2, low, high1, high2);
			assertEquals(List.of("Low", "Low", "H1", "H1", "H2", "H2", "H1"), timeline, policy);
		}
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
	void linuxSchedulingFavorsLowestExecutedCpuTimeWithinPriority() {
		LinuxScheduling linux = new LinuxScheduling(2, -50, 50);
		PCB busy = new PCB(new SimulatedProcess("Busy", 0, 10, 5));
		busy.increaseExecutedTime(4);
		PCB fresh = new PCB(new SimulatedProcess("Fresh", 0, 4, 5));

		linux.insert(busy);
		linux.insert(fresh);
		assertSame(fresh, linux.extract());
		assertSame(busy, linux.extract());
	}

	@Test
	void unixSchedulingDecaysPriorityWithConsumedQuanta() {
		UNIXScheduling unix = new UNIXScheduling(2, -50, 50);
		PCB cpuHog = new PCB(new SimulatedProcess("Hog", 0, 10, 5));
		cpuHog.increaseExecutedTime(4); // decays 5 -> 3
		PCB normal = new PCB(new SimulatedProcess("Normal", 0, 4, 4));

		unix.insert(cpuHog);
		unix.insert(normal);
		assertSame(normal, unix.extract());
		assertSame(cpuHog, unix.extract());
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
			return new State(t);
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
}
