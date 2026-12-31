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
package org.rainbow.simulation;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.rainbow.config.InputControl;
import org.rainbow.config.RainbowConfig;
import org.rainbow.config.SystemBounds;
import org.rainbow.data.AccessMode;
import org.rainbow.data.ConcurrencyProtocol;
import org.rainbow.data.Configuration;
import org.rainbow.data.NoPreemptiveResource;
import org.rainbow.data.PCB;
import org.rainbow.data.Resource;
import org.rainbow.data.ResourceAttribution;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.SimulationTrace;
import org.rainbow.data.State;
import org.rainbow.io.ConfigurationFileService;
import org.rainbow.scheduler.LinuxCFSScheduling;
import org.rainbow.scheduler.LinuxEEVDFScheduling;
import org.rainbow.scheduler.SchedulerInvariants;

/**
 * Heavy-load scalability, accuracy, and negative-path tests validating Rainbow against
 * real-world workloads with up to 2,000 processes, 200 shared resources, 1,000,000 ticks,
 * and 16 SMP cores.
 */
class HeavyLoadScalabilityTest {

	@BeforeAll
	static void initConfig() {
		RainbowConfig.setRainbowConfig();
	}

	@Test
	void singlePassStatisticsMatchesDirectProcessStatisticsAcrossSingleCoreAndSmp() throws Exception {
		ConfigurationFileService svc = new ConfigurationFileService();
		String[] samples = {
				"examples/perf-80_processes_rr_quantum1.yaml",
				"examples/perf-high_contention_60_tasks_20_locks.yaml",
				"examples/perf-periodic_realtime_hyperperiod_240.yaml"
		};
		for (String path : samples) {
			Configuration cfg = svc.loadYaml(new File(path));
			SimulationTrace trace = SimulationEngine.execute(cfg);
			Simulation sim = new Simulation(trace, null);
			sim.end();
			Statistics fromTrace = sim.computeStatistics();

			int activeTicks = trace.getTotalDuration() - 1;
			List<State> fullStates = trace.expandAllTicks();
			List<State> activeStates = fullStates.subList(0, activeTicks);
			boolean smp = trace.getEffectiveConfiguration().getCpuCores() > 1;

			Statistics fromTimeline;
			Map<Integer, ProcessStatistics> directById = new HashMap<>();
			if (smp) {
				List<List<SimulatedProcess>> mc = new ArrayList<>(activeTicks);
				for (int t = 0; t < activeTicks; t++) {
					mc.add(activeStates.get(t).getRunningProcesses());
				}
				fromTimeline = Statistics.fromMultiCoreTimeline(trace.getFinalState(), mc, activeStates);
				for (ProcessStatistics ps : fromTrace.getProcessesStatistics()) {
					directById.put(ps.getProcess().getId(),
							new ProcessStatistics(ps.getProcess(), mc, activeStates, true));
				}
			} else {
				List<SimulatedProcess> sc = new ArrayList<>(activeTicks);
				for (int t = 0; t < activeTicks; t++) {
					sc.add(activeStates.get(t).getRunning());
				}
				fromTimeline = new Statistics(trace.getFinalState(), sc, activeStates);
				for (ProcessStatistics ps : fromTrace.getProcessesStatistics()) {
					directById.put(ps.getProcess().getId(),
							new ProcessStatistics(ps.getProcess(), sc, activeStates));
				}
			}

			assertEquals(fromTimeline.getCompletedProcesses(), fromTrace.getCompletedProcesses(), path);
			assertEquals(fromTimeline.getContextSwitches(), fromTrace.getContextSwitches(), path);
			assertEquals(fromTimeline.getTotalPreemptions(), fromTrace.getTotalPreemptions(), path);
			assertEquals(fromTimeline.getTotalMigrations(), fromTrace.getTotalMigrations(), path);
			assertEquals(fromTimeline.getTotalReadyWaitTime(), fromTrace.getTotalReadyWaitTime(), path);
			assertEquals(fromTimeline.getTotalBlockedWaitTime(), fromTrace.getTotalBlockedWaitTime(), path);
			assertEquals(fromTimeline.getPriorityBoostTicks(), fromTrace.getPriorityBoostTicks(), path);
			assertEquals(fromTimeline.getCpuUtilizationPercent(), fromTrace.getCpuUtilizationPercent(), 1e-6, path);
			assertEquals(fromTimeline.getJainsFairnessIndex(), fromTrace.getJainsFairnessIndex(), 1e-6, path);

			for (ProcessStatistics ps : fromTrace.getProcessesStatistics()) {
				ProcessStatistics ref = directById.get(ps.getProcess().getId());
				assertNotNull(ref);
				assertEquals(ref.getCPUUsage(), ps.getCPUUsage(), path + " " + ps.getProcess().getName());
				assertEquals(ref.getWaitingTime(), ps.getWaitingTime(), path + " " + ps.getProcess().getName());
				assertEquals(ref.getReadyWaitTime(), ps.getReadyWaitTime(), path + " " + ps.getProcess().getName());
				assertEquals(ref.getBlockedWaitTime(), ps.getBlockedWaitTime(), path + " " + ps.getProcess().getName());
				assertEquals(ref.getResponseTime(), ps.getResponseTime(), path + " " + ps.getProcess().getName());
				assertEquals(ref.getTurnAround(), ps.getTurnAround(), path + " " + ps.getProcess().getName());
				assertEquals(ref.getPreemptions(), ps.getPreemptions(), path + " " + ps.getProcess().getName());
				assertEquals(ref.getMigrations(), ps.getMigrations(), path + " " + ps.getProcess().getName());
				assertEquals(ref.isDeadlineMet(), ps.isDeadlineMet(), path + " " + ps.getProcess().getName());
			}
		}
	}

	@Test
	void thousandProcessesOnSixteenCoresAndFiveHundredProcessesWithTwoHundredResourcesCompleteExactly()
			throws Exception {
		ConfigurationFileService svc = new ConfigurationFileService();

		// 1. 2,500 processes x 16 SMP cores (Linux EEVDF dual-RB-tree + CS=1 + Mig=1)
		Configuration eevdfCfg = svc.loadYaml(new File("examples/perf-2500_processes_16_core_smp_eevdf.yaml"));
		assertEquals(2500, eevdfCfg.getProcesses().size());
		SimulationTrace eevdfTrace = SimulationEngine.execute(eevdfCfg);
		assertFalse(eevdfTrace.isDeadlocked());
		assertDoesNotThrow(() -> SchedulerInvariants.verifyTrace(eevdfTrace));
		Statistics eevdfStats = Statistics.fromTrace(eevdfTrace);
		assertEquals(2500, eevdfStats.getCompletedProcesses());
		assertTrue(eevdfStats.getCoreLoadBalancePercent() > 90.0);
		for (ProcessStatistics ps : eevdfStats.getProcessesStatistics()) {
			assertEquals(ps.getProcess().getExecutionTime(), ps.getCPUUsage());
		}

		// 2. 500 processes x 2,000 resources (1,500 mixed RW accesses, 16 SMP cores, Priority Inheritance)
		Configuration rwCfg = svc.loadYaml(new File("examples/perf-500_processes_2000_resources_rw_locks.yaml"));
		assertEquals(500, rwCfg.getProcesses().size());
		assertEquals(2000, rwCfg.getResources().size());
		SimulationTrace rwTrace = SimulationEngine.execute(rwCfg);
		assertFalse(rwTrace.isDeadlocked());
		assertDoesNotThrow(() -> SchedulerInvariants.verifyTrace(rwTrace));
		for (State interval : rwTrace.getIntervals()) {
			for (ResourceAttribution ra : interval.getAttributedResources()) {
				assertFalse(ra.getProcessList().isEmpty(), "Sparse attributedResources must omit free locks");
			}
			for (ResourceAttribution ra : interval.getBlockedQueues()) {
				assertFalse(ra.getProcessList().isEmpty(), "Sparse blockedQueues must omit empty wait queues");
			}
		}
		Statistics rwStats = Statistics.fromTrace(rwTrace);
		assertEquals(500, rwStats.getCompletedProcesses());
		assertTrue(rwStats.getTotalBlockedWaitTime() > 0);
		for (ProcessStatistics ps : rwStats.getProcessesStatistics()) {
			assertEquals(ps.getProcess().getExecutionTime(), ps.getCPUUsage(),
					"Exact execution tick count required for " + ps.getProcess().getName());
		}
		List<DiagnosticFinding> rwFindings = DiagnosticsAnalyzer.analyze(
				rwTrace.getEffectiveConfiguration(), rwTrace.expandAllTicks(), rwStats);
		assertFalse(rwFindings.isEmpty());
	}

	@Test
	void halfMillionTickScenarioAndExactOneMillionTickCapRunCleanly() throws Exception {
		ConfigurationFileService svc = new ConfigurationFileService();
		Configuration batchCfg = svc.loadYaml(new File("examples/perf-750k_ticks_long_horizon_batch_server.yaml"));
		SimulationTrace batchTrace = SimulationEngine.execute(batchCfg);
		assertFalse(batchTrace.isDeadlocked());
		assertTrue(batchTrace.getTotalDuration() > 750_000,
				"Expected >750,000 ticks, got " + batchTrace.getTotalDuration());
		assertTrue(batchTrace.getIntervalCount() < 10_000,
				"Expected strong run-length compression, got " + batchTrace.getIntervalCount() + " intervals");
		assertDoesNotThrow(() -> SchedulerInvariants.verifyTrace(batchTrace));
		Statistics batchStats = Statistics.fromTrace(batchTrace);
		assertEquals(150, batchStats.getCompletedProcesses());
		List<DiagnosticFinding> batchFindings = DiagnosticsAnalyzer.analyze(
				batchTrace.getEffectiveConfiguration(), batchTrace.expandAllTicks(), batchStats);
		assertFalse(batchFindings.isEmpty());

		// Synthetic 1,000,000-tick ceiling test (1.2M total demand capped cleanly at 1,000,000)
		ArrayList<SimulatedProcess> longJobs = new ArrayList<>();
		for (int i = 1; i <= 4; i++) {
			longJobs.add(new SimulatedProcess(i, "Long" + i, 0, 300_000, 0));
		}
		Configuration capCfg = new Configuration(
				"First In First Out", "First In First Out",
				longJobs, new ArrayList<Resource>(), 100);
		SimulationTrace capTrace = SimulationEngine.execute(capCfg);
		assertEquals(SystemBounds.DEFAULT_MAX_LENGTH_SIMULATION + 1, capTrace.getTotalDuration());
		assertFalse(capTrace.isDeadlocked());
		assertTrue(capTrace.getFinalState().getDecisionReason().contains("1000000"));
		assertDoesNotThrow(() -> SchedulerInvariants.verifyTrace(capTrace));
		Statistics capStats = Statistics.fromTrace(capTrace);
		assertEquals(3, capStats.getCompletedProcesses());
		assertEquals(100.0, capStats.getCpuUtilizationPercent(), 0.01);
	}

	@Test
	void tenThousandResourcesAndProcessesWithOlogPQueuesAndDeadlockCascadeScaleCleanly() throws Exception {
		// 1. 10,000 shared resources (sparse snapshots) + 500 workers on 16 SMP cores under EEVDF + PI
		ArrayList<Resource> manyRes = new ArrayList<>(10_000);
		for (int r = 1; r <= 10_000; r++) {
			manyRes.add(new NoPreemptiveResource("Lock" + r, 1, 20));
		}
		ArrayList<SimulatedProcess> lockProcs = new ArrayList<>(500);
		for (int i = 1; i <= 500; i++) {
			SimulatedProcess p = new SimulatedProcess(i, "W" + i, i * 2, 8, i % 15);
			p.addNewAccessRequest(manyRes.get((i * 17) % 10_000), 1, 3, AccessMode.EXCLUSIVE);
			lockProcs.add(p);
		}
		Configuration resCfg = new Configuration(
				"Windows SRW Lock (Fair RW)", "Linux EEVDF (SCHED_OTHER 6.6+)",
				lockProcs, manyRes, 5);
		resCfg.setCpuCores(16);
		resCfg.setConcurrencyProtocol(ConcurrencyProtocol.PRIORITY_INHERITANCE);
		SimulationTrace resTrace = SimulationEngine.execute(resCfg);
		assertFalse(resTrace.isDeadlocked());
		assertDoesNotThrow(() -> SchedulerInvariants.verifyTrace(resTrace));
		assertEquals(500, Statistics.fromTrace(resTrace).getCompletedProcesses());

		// 2. 10,000 processes on single-core O(log P) SRTF (matching 10K factory default)
		ArrayList<SimulatedProcess> procs = new ArrayList<>(10_000);
		for (int i = 1; i <= 10_000; i++) {
			procs.add(new SimulatedProcess(i, "P" + i, (i - 1) * 20, 15, i % 10));
		}
		Configuration bigCfg = new Configuration(
				"First In First Out", "Shortest Remaining Time First",
				procs, new ArrayList<Resource>(), 4);
		SimulationTrace bigTrace = SimulationEngine.execute(bigCfg);
		assertFalse(bigTrace.isDeadlocked());
		assertDoesNotThrow(() -> SchedulerInvariants.verifyTrace(bigTrace));
		Statistics bigStats = Statistics.fromTrace(bigTrace);
		assertEquals(10_000, bigStats.getCompletedProcesses());

		// 3. 200 processes x 100 locks massive circular deadlock
		ConfigurationFileService svc = new ConfigurationFileService();
		Configuration dlCfg = svc.loadYaml(new File("examples/perf-200_processes_100_locks_deadlock_cascade.yaml"));
		SimulationTrace dlTrace = SimulationEngine.execute(dlCfg);
		assertTrue(dlTrace.isDeadlocked());
		assertDoesNotThrow(() -> SchedulerInvariants.verifyTrace(dlTrace));
		List<String> cycle = DiagnosticsAnalyzer.extractDeadlockCycle(dlTrace.getFinalState());
		assertTrue(cycle.size() >= 200, "Expected 100-hop P<->R deadlock cycle, got len=" + cycle.size());
		List<DiagnosticFinding> findings = DiagnosticsAnalyzer.analyze(
				dlTrace.getEffectiveConfiguration(), dlTrace.expandAllTicks(), Statistics.fromTrace(dlTrace));
		assertTrue(findings.stream().anyMatch(f ->
				f.severity() == DiagnosticSeverity.CRITICAL && "Deadlock".equals(f.category())));
	}

	@Test
	void unsuccessfulPathsRejectInvalidHeavyConfigurationsAndEdgeInputsSafely() {
		// Raised factory defaults (10K procs/res, 50K accesses) and 50K/100K schema ceilings
		assertTrue(RainbowConfig.getMaxProcessesNumber() >= 10_000);
		assertTrue(RainbowConfig.getMaxResourcesNumber() >= 10_000);
		assertTrue(RainbowConfig.getMaxAccessesNumber() >= 50_000);
		assertNull(new SystemBounds(
				50_000, 50_000, 100_000, SystemBounds.MAX_ACTIVATION_TIME_LIMIT,
				SystemBounds.MAX_EXECUTION_TIME_LIMIT, -50, 50, 0, 99, 1_000, 1_000, 10, 1_000_000)
				.findFirstInvalidField());
		assertEquals("max_number_processes", new SystemBounds(
				50_001, 100, 100, 10, 10, -50, 50, 0, 99, 10, 10, 5, 1_000_000).findFirstInvalidField());
		assertEquals("max_number_resources", new SystemBounds(
				100, 50_001, 100, 10, 10, -50, 50, 0, 99, 10, 10, 5, 1_000_000).findFirstInvalidField());
		assertEquals("max_number_accesses", new SystemBounds(
				100, 100, 100_001, 10, 10, -50, 50, 0, 99, 10, 10, 5, 1_000_000).findFirstInvalidField());
		assertEquals("max_multiplicity", new SystemBounds(
				100, 100, 100, 10, 10, -50, 50, 0, 99, 1_001, 10, 5, 1_000_000).findFirstInvalidField());
		assertEquals("max_quantum", new SystemBounds(
				100, 100, 100, 10, 10, -50, 50, 0, 99, 10, 1_001, 5, 1_000_000).findFirstInvalidField());
		assertFalse(InputControl.isProcessWrong("999997", "999998", "0"));
		assertTrue(InputControl.isProcessWrong("999998", "10", "0"));
		assertTrue(InputControl.isProcessWrong("0", "999999", "0"));

		ConfigurationFileService svc = new ConfigurationFileService();
		String duplicateProcYaml = """
				version: "2.0"
				schedulingPolicy: Round Robin
				assignmentPolicy: First In First Out
				timeSlice: 2
				processes:
				  - name: Dup
				    activationTime: 0
				    executionTime: 5
				    basePriority: 0
				  - name: Dup
				    activationTime: 1
				    executionTime: 5
				    basePriority: 0
				""";
		assertThrows(IOException.class, () -> svc.fromYamlString(duplicateProcYaml));

		String duplicateResYaml = """
				version: "2.0"
				schedulingPolicy: Round Robin
				assignmentPolicy: First In First Out
				timeSlice: 2
				processes:
				  - name: P1
				    activationTime: 0
				    executionTime: 5
				    basePriority: 0
				resources:
				  - name: R1
				    preemptive: false
				    multiplicity: 1
				    ceilingPriority: 5
				  - name: R1
				    preemptive: false
				    multiplicity: 1
				    ceilingPriority: 5
				""";
		assertThrows(IOException.class, () -> svc.fromYamlString(duplicateResYaml));

		String unknownRefYaml = """
				version: "2.0"
				schedulingPolicy: Round Robin
				assignmentPolicy: First In First Out
				timeSlice: 2
				processes:
				  - name: P1
				    activationTime: 0
				    executionTime: 5
				    basePriority: 0
				accesses:
				  - processName: P1
				    resourceName: MissingLock
				    requestTime: 0
				    requestDuration: 1
				""";
		assertThrows(IOException.class, () -> svc.fromYamlString(unknownRefYaml));

		// Statistics.fromTrace handles null/zero-tick edge cases safely
		Statistics emptyFromNull = Statistics.fromTrace(null);
		assertEquals(0, emptyFromNull.getTotalSimulatedTicks());
		assertEquals(0, emptyFromNull.getCompletedProcesses());
		Statistics emptyFromZero = Statistics.fromTrace(null, 0, null);
		assertEquals(0, emptyFromZero.getTotalSimulatedTicks());

		// extractMatching on CFS and EEVDF returns null cleanly when empty or no match without losing items
		LinuxCFSScheduling cfs = new LinuxCFSScheduling(4);
		assertNull(cfs.extractMatching(p -> true));
		PCB p1 = new PCB(new SimulatedProcess(1, "A", 0, 5, 0));
		PCB p2 = new PCB(new SimulatedProcess(2, "B", 0, 5, 5));
		cfs.insert(p1);
		cfs.insert(p2);
		assertNull(cfs.extractMatching(p -> false));
		assertEquals(2, cfs.size());
		assertEquals(p2, cfs.extractMatching(p -> p.getSimulatedProcess().getName().equals("B")));
		assertEquals(1, cfs.size());

		LinuxEEVDFScheduling eevdf = new LinuxEEVDFScheduling(4);
		assertNull(eevdf.extractMatching(p -> true));
		PCB p3 = new PCB(new SimulatedProcess(3, "C", 0, 5, 0));
		PCB p4 = new PCB(new SimulatedProcess(4, "D", 0, 5, 10));
		eevdf.insert(p3);
		eevdf.insert(p4);
		assertNull(eevdf.extractMatching(p -> false));
		assertEquals(2, eevdf.size());
		assertEquals(p4, eevdf.extractMatching(p -> p.getSimulatedProcess().getName().equals("D")));
		assertEquals(1, eevdf.size());

		// Verify SchedulerInvariants catches deadlock on non-terminal repeated state reference
		State dlState = State.builder(1).deadlock(true).build();
		assertThrows(IllegalStateException.class,
				() -> SchedulerInvariants.verifyTrace(List.of(dlState, dlState), ConcurrencyProtocol.NONE));
	}

	@Test
	void workloadGeneratorScalesUpToConfiguredBoundsAcrossPresets() {
		assertThrows(IllegalArgumentException.class,
				() -> WorkloadGenerator.generate(null, 42L, 500, 100, 4, 0.85));

		// High-scale General Random with explicit 500 processes x 200 resources on 16 cores
		Configuration randCfg = WorkloadGenerator.generate(
				WorkloadPreset.GENERAL_RANDOM, 99L, 500, 200, 16, 0.85);
		assertEquals(500, randCfg.getProcesses().size());
		assertEquals(200, randCfg.getResources().size());
		assertEquals(16, randCfg.getCpuCores());
		SimulationTrace randTrace = SimulationEngine.execute(randCfg);
		assertDoesNotThrow(() -> SchedulerInvariants.verifyTrace(randTrace));

		// High-scale Lock Contention with 600 processes x 150 explicit DB shards
		Configuration lockCfg = WorkloadGenerator.generate(
				WorkloadPreset.LOCK_CONTENTION, 7L, 600, 150, 8, 0.85);
		assertEquals(600, lockCfg.getProcesses().size());
		assertEquals(150, lockCfg.getResources().size());
		SimulationTrace lockTrace = SimulationEngine.execute(lockCfg);
		assertDoesNotThrow(() -> SchedulerInvariants.verifyTrace(lockTrace));

		// Deadlock Cycle scales past legacy 8-lock cap (e.g. 60-way circular deadlock + waiters for >500)
		Configuration dlCfg = WorkloadGenerator.generate(
				WorkloadPreset.DEADLOCK_CYCLE, 11L, 60, 0, 4, 0.85);
		assertEquals(60, dlCfg.getProcesses().size());
		assertEquals(60, dlCfg.getResources().size());
		SimulationTrace dlTrace = SimulationEngine.execute(dlCfg);
		assertTrue(dlTrace.isDeadlocked());
		assertDoesNotThrow(() -> SchedulerInvariants.verifyTrace(dlTrace));

		// Out-of-bounds process/resource counts clamp cleanly to SystemBounds
		Configuration clamped = WorkloadGenerator.generate(
				WorkloadPreset.GENERAL_RANDOM, 5L, 999_999, 999_999, 64, 5.0);
		assertEquals(RainbowConfig.getMaxProcessesNumber(), clamped.getProcesses().size());
		assertEquals(RainbowConfig.getMaxResourcesNumber(), clamped.getResources().size());
		assertEquals(16, clamped.getCpuCores());
	}

	@Test
	void immutablePrefixListAndSparsePrioritiesPreventMemoryExplosionAtTenThousandTasks() {
		// 1. Direct unit test for ImmutablePrefixList (valid + invalid paths)
		assertThrows(IllegalArgumentException.class, () -> new org.rainbow.data.ImmutablePrefixList<>(null, -1));
		assertThrows(IllegalArgumentException.class, () -> new org.rainbow.data.ImmutablePrefixList<>(null, 1));
		org.rainbow.data.ImmutablePrefixList<String> empty = new org.rainbow.data.ImmutablePrefixList<>(null, 0);
		assertTrue(empty.isEmpty());
		assertEquals(List.of(), empty);

		Object[][] chunks = new Object[2][];
		chunks[0] = new Object[org.rainbow.data.ImmutablePrefixList.CHUNK_SIZE];
		chunks[1] = new Object[org.rainbow.data.ImmutablePrefixList.CHUNK_SIZE];
		for (int i = 0; i < 300; i++) {
			chunks[i >>> org.rainbow.data.ImmutablePrefixList.CHUNK_SHIFT][i & (org.rainbow.data.ImmutablePrefixList.CHUNK_SIZE - 1)] =
					"Item" + i;
		}
		org.rainbow.data.ImmutablePrefixList<String> p260 = new org.rainbow.data.ImmutablePrefixList<>(chunks, 260);
		org.rainbow.data.ImmutablePrefixList<String> p300 = new org.rainbow.data.ImmutablePrefixList<>(chunks, 300);
		assertEquals(260, p260.size());
		assertEquals("Item0", p260.get(0));
		assertEquals("Item259", p260.get(259));
		assertEquals("Item299", p300.get(299));
		assertNotEquals(p260, p300);
		assertEquals(p260, new org.rainbow.data.ImmutablePrefixList<>(chunks, 260));
		assertThrows(IndexOutOfBoundsException.class, () -> p260.get(260));
		assertThrows(UnsupportedOperationException.class, () -> p260.add("X"));

		// 2. Generated 5,000-task Mixed Interactive/Batch & Deadlock presets run cleanly with sparse activePriorities
		Configuration mixed = WorkloadGenerator.generate(
				WorkloadPreset.MIXED_INTERACTIVE_BATCH, 42L, 5_000, 0, 4, 0.85);
		SimulationTrace mixedTrace = SimulationEngine.execute(mixed);
		assertFalse(mixedTrace.isDeadlocked());
		assertEquals(5_000, Statistics.fromTrace(mixedTrace).getCompletedProcesses());
		// No priority boosts occurred, so sparse activePriorities stays empty (zero HashMap bloat)
		for (State interval : mixedTrace.getIntervals()) {
			assertTrue(interval.getActivePriorities().isEmpty());
		}

		Configuration dlBig = WorkloadGenerator.generate(
				WorkloadPreset.DEADLOCK_CYCLE, 42L, 2_000, 0, 4, 0.85);
		SimulationTrace dlBigTrace = SimulationEngine.execute(dlBig);
		assertTrue(dlBigTrace.isDeadlocked());
		assertDoesNotThrow(() -> SchedulerInvariants.verifyTrace(dlBigTrace));
	}
}
