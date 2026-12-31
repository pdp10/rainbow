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

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.rainbow.data.ConcurrencyProtocol;
import org.rainbow.data.Configuration;
import org.rainbow.data.Id;
import org.rainbow.data.NoPreemptiveResource;
import org.rainbow.data.Resource;
import org.rainbow.data.ResourceAttribution;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;

/**
 * Unit tests for {@code org.rainbow.simulation} ({@link State}, {@link Evolution},
 * {@link ProcessStatistics}, and {@link Statistics}).
 */
class SimulationAndStatisticsTest {

	@BeforeEach
	void resetIds() {
		Id.resetCounter();
	}

	@Test
	void stateClampsDurationAndStoresCollectionsAndFlags() {
		State zero = new State(0);
		assertEquals(1, zero.getDuration());
		State neg = new State(-5);
		assertEquals(1, neg.getDuration());

		State state = new State(4);
		assertEquals(4, state.getDuration());

		SimulatedProcess p1 = new SimulatedProcess("P1", 0, 4, 1);
		SimulatedProcess p2 = new SimulatedProcess("P2", 1, 3, 2);
		ArrayList<SimulatedProcess> ready = new ArrayList<>();
		ready.add(p2);
		ArrayList<SimulatedProcess> terminated = new ArrayList<>();
		ArrayList<ResourceAttribution> attributed = new ArrayList<>();
		ArrayList<ResourceAttribution> blocked = new ArrayList<>();

		state.setRunning(p1);
		state.setReady(ready);
		state.setTerminated(terminated);
		state.setAttributedResources(attributed);
		state.setBlocked(blocked);
		state.setDeadlock(true);
		state.setPriorityInversion(true);
		state.setCeilingPriorityViolation(true);

		assertSame(p1, state.getRunning());
		assertEquals(ready, state.getReady());
		assertEquals(terminated, state.getTerminated());
		assertEquals(attributed, state.getAttributedResources());
		assertEquals(blocked, state.getBlockedQueues());
		assertThrows(UnsupportedOperationException.class, () -> state.getReady().add(p1));
		ready.clear();
		assertEquals(1, state.getReady().size());
		assertTrue(state.isDeadlock());
		assertTrue(state.isPriorityInversion());
		assertTrue(state.isCeilingPriorityViolation());
	}

	@Test
	void evolutionSupportsForwardBackwardAndStartNavigation() {
		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		procs.add(new SimulatedProcess("P1", 0, 2, 1));
		procs.add(new SimulatedProcess("P2", 0, 2, 1));

		Configuration cfg = new Configuration(
				"First In First Out", "First In First Out",
				procs, new ArrayList<Resource>());

		Evolution evo = new Evolution(cfg);
		// P1 (2 ticks) + P2 (2 ticks) + final terminated state (1 tick) = 5 ticks
		assertEquals(5, evo.getDuration());
		assertNull(evo.backward());

		State s0 = evo.forward();
		State s1 = evo.forward();
		assertNotNull(s0);
		assertSame(s0, s1);
		assertEquals("P1", s0.getRunning().getName());

		State s2 = evo.forward();
		State s3 = evo.forward();
		assertEquals("P2", s2.getRunning().getName());
		assertEquals("P2", s3.getRunning().getName());

		State s4 = evo.forward();
		assertNull(s4.getRunning());
		assertEquals(2, s4.getTerminated().size());
		assertNull(evo.forward());

		// Step backward
		assertSame(s3, evo.backward());
		assertSame(s2, evo.backward());
		assertSame(s1, evo.backward());
		assertSame(s0, evo.backward());
		assertNull(evo.backward());

		// Forward again then reset with start()
		assertSame(s0, evo.forward());
		evo.start();
		assertSame(s0, evo.forward());
	}

	@Test
	void processStatisticsComputesMetricsForCompletedAndPartialProcesses() {
		SimulatedProcess p1 = new SimulatedProcess("P1", 0, 2, 1);
		SimulatedProcess p2 = new SimulatedProcess("P2", 1, 3, 1);
		SimulatedProcess p3 = new SimulatedProcess("P3", 2, 2, 1);

		// Timeline: [P1, P1, P2, P2] (len = 4)
		// P1: executed 2 (completed at t=2), activation=0 => waiting=0, response=0, turnaround=2, cpu%=50
		// P2: executed 2 of 3 (not completed), activation=1 => waiting=4-1-2=1, response=2-1=1, turnaround=-1
		// P3: executed 0 of 2 (not started), activation=2 => waiting=4-2-0=2, response=-1, turnaround=-1
		LinkedList<SimulatedProcess> executed = new LinkedList<>();
		executed.add(p1);
		executed.add(p1);
		executed.add(p2);
		executed.add(p2);

		ProcessStatistics ps1 = new ProcessStatistics(p1, executed);
		assertSame(p1, ps1.getProcess());
		assertEquals(2, ps1.getCPUUsage());
		assertEquals(50.0, ps1.getCPUUsagePercent(), 0.001);
		assertEquals(0, ps1.getWaitingTime());
		assertEquals(0, ps1.getResponseTime());
		assertEquals(2, ps1.getTurnAround());

		ProcessStatistics ps2 = new ProcessStatistics(p2, executed);
		assertEquals(2, ps2.getCPUUsage());
		assertEquals(50.0, ps2.getCPUUsagePercent(), 0.001);
		assertEquals(1, ps2.getWaitingTime());
		assertEquals(1, ps2.getResponseTime());
		assertEquals(-1, ps2.getTurnAround());

		ProcessStatistics ps3 = new ProcessStatistics(p3, executed);
		assertEquals(0, ps3.getCPUUsage());
		assertEquals(0.0, ps3.getCPUUsagePercent(), 0.001);
		assertEquals(2, ps3.getWaitingTime());
		assertEquals(-1, ps3.getResponseTime());
		assertEquals(-1, ps3.getTurnAround());
	}

	@Test
	void statisticsAggregatesCompletedSimulationAndIgnoresDummyReadyEntries() {
		SimulatedProcess p1 = new SimulatedProcess("P1", 0, 2, 1);
		SimulatedProcess p2 = new SimulatedProcess("P2", 0, 4, 1);
		SimulatedProcess dummy = new SimulatedProcess("dummy", -1, 1, 0);

		LinkedList<SimulatedProcess> executed = new LinkedList<>();
		executed.add(p1);
		executed.add(p1);
		executed.add(p2);
		executed.add(p2);
		executed.add(p2);
		executed.add(p2);

		State finalState = new State(1);
		ArrayList<SimulatedProcess> ready = new ArrayList<>();
		ready.add(dummy);
		ArrayList<SimulatedProcess> terminated = new ArrayList<>();
		terminated.add(p1);
		terminated.add(p2);
		finalState.setReady(ready);
		finalState.setBlocked(new ArrayList<ResourceAttribution>());
		finalState.setTerminated(terminated);

		Statistics stats = new Statistics(finalState, executed);
		assertEquals(2, stats.getProcessesStatistics().size());
		// P1: wait=0, resp=0, ta=2; P2: wait=2, resp=2, ta=6
		assertEquals(1.0, stats.getAverageWaitingTime(), 0.001);
		assertEquals(1.0, stats.getAverageResponseTime(), 0.001);
		assertEquals(4.0, stats.getAverageTurnAround(), 0.001);
		assertEquals(100.0 * 2 / 6, stats.getThroughput(), 0.001);
	}

	@Test
	void evolutionUsesIcppSchedulerWhenEnabled() {
		SimulatedProcess low = new SimulatedProcess("Low", 0, 4, 1);
		SimulatedProcess high = new SimulatedProcess("High", 1, 2, 5);
		NoPreemptiveResource res = new NoPreemptiveResource("R1", 1, 8);
		assertTrue(low.addNewAccessRequest(res, 0, 3));

		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		procs.add(low);
		procs.add(high);
		ArrayList<Resource> resources = new ArrayList<>();
		resources.add(res);

		Configuration cfg = new Configuration(
				"First In First Out", "Preemptive Highest Priority First",
				procs, resources);
		cfg.setConcurrencyProtocol(ConcurrencyProtocol.ICPP);

		Evolution evo = new Evolution(cfg);
		boolean sawPriorityInversion = false;
		State s;
		while ((s = evo.forward()) != null) {
			if (s.isPriorityInversion()) {
				sawPriorityInversion = true;
			}
		}
		assertTrue(sawPriorityInversion);
	}

	@Test
	void statisticsHandleEmptyTimelineAndNullStateFieldsGracefully() {
		SimulatedProcess p1 = new SimulatedProcess("P1", 0, 2, 1);
		ProcessStatistics psEmpty = new ProcessStatistics(p1, new LinkedList<SimulatedProcess>());
		assertEquals(0.0, psEmpty.getCPUUsagePercent(), 0.001);
		assertEquals(0, psEmpty.getCPUUsage());
		assertEquals(-1, psEmpty.getResponseTime());
		assertEquals(-1, psEmpty.getTurnAround());

		ProcessStatistics psNull = new ProcessStatistics(p1, null);
		assertEquals(0.0, psNull.getCPUUsagePercent(), 0.001);

		Statistics nullStats = new Statistics(null, null);
		assertEquals(0.0, nullStats.getThroughput(), 0.001);
		assertEquals(0.0, nullStats.getAverageWaitingTime(), 0.001);
		assertTrue(nullStats.getProcessesStatistics().isEmpty());

		State bareState = new State(1);
		Statistics bareStats = new Statistics(bareState, new LinkedList<SimulatedProcess>());
		assertEquals(0.0, bareStats.getThroughput(), 0.001);
		assertTrue(bareStats.getProcessesStatistics().isEmpty());
	}

	@Test
	void simulationNotifiesListenerThroughLifecycle() {
		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		procs.add(new SimulatedProcess("P1", 0, 2, 1));
		procs.add(new SimulatedProcess("P2", 0, 2, 1));
		Configuration cfg = new Configuration(
				"First In First Out", "Round Robin", procs, new ArrayList<Resource>(), 1);

		final int[] counts = new int[5]; // reset, state, timeline, stats, terminated
		SimulationListener listener = new SimulationListener() {
			@Override
			public void onSimulationReset() { counts[0]++; }
			@Override
			public void onStateChanged(State state) { counts[1]++; }
			@Override
			public void onRunningTimelineUpdated(List<SimulatedProcess> executed) { counts[2]++; }
			@Override
			public void onStatisticsUpdated(Statistics statistics) { counts[3]++; }
			@Override
			public void onSimulationTerminated() { counts[4]++; }
		};

		Simulation sim = new Simulation(cfg, listener);
		assertEquals(5, sim.getDuration());
		sim.forward();
		assertEquals(1, sim.getCurrentTick());
		sim.statistics();
		assertTrue(counts[1] >= 1);
		assertTrue(counts[2] >= 1);
		assertEquals(1, counts[3]);

		sim.end();
		assertEquals(5, sim.getCurrentTick());
		assertTrue(counts[4] >= 1);

		sim.start();
		assertEquals(0, sim.getCurrentTick());
		assertEquals(1, counts[0]);
	}

	@Test
	void simulationSeekToTickAndCsvExportWork() throws Exception {
		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		SimulatedProcess p1 = new SimulatedProcess("P1", 0, 3, 2);
		p1.setRelativeDeadline(5);
		SimulatedProcess p2 = new SimulatedProcess("P2", 1, 2, 1);
		procs.add(p1);
		procs.add(p2);
		Configuration cfg = new Configuration(
				"First In First Out", "Preemptive Highest Priority First", procs, new ArrayList<Resource>(), 1);

		final int[] stateTimelineCount = new int[1];
		SimulationListener listener = new SimulationListener() {
			@Override
			public void onSimulationReset() { stateTimelineCount[0] = 0; }
			@Override
			public void onStateChanged(State state) {}
			@Override
			public void onRunningTimelineUpdated(List<SimulatedProcess> executed) {}
			@Override
			public void onStateTimelineUpdated(List<State> states) { stateTimelineCount[0] = states.size(); }
			@Override
			public void onStatisticsUpdated(Statistics statistics) {}
			@Override
			public void onSimulationTerminated() {}
		};

		Simulation sim = new Simulation(cfg, listener);
		int dur = sim.getDuration();
		assertTrue(dur >= 5);

		sim.seekToTick(3);
		assertEquals(3, sim.getCurrentTick());
		assertEquals(3, stateTimelineCount[0]);

		sim.seekToTick(1000);
		assertEquals(dur, sim.getCurrentTick());
		assertEquals(dur, stateTimelineCount[0]);

		Statistics stats = sim.computeStatistics();
		String csv = stats.toCsv();
		assertTrue(csv.contains("Process,ResponseTime,WaitingTime"));
		assertTrue(csv.contains("\"P1\""));
		assertTrue(csv.contains("ThroughputPercent"));

		sim.seekToTick(-5);
		assertEquals(0, sim.getCurrentTick());
		assertEquals(0, stateTimelineCount[0]);
	}

	@Test
	void simulationYamlExporterProducesCompleteInteroperableYamlAndRejectsNulls() throws Exception {
		assertThrows(IllegalArgumentException.class,
				() -> org.rainbow.io.SimulationYamlExporter.toYamlString(null));
		assertThrows(IllegalArgumentException.class,
				() -> org.rainbow.io.SimulationYamlExporter.exportYaml(null, null));

		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		SimulatedProcess p1 = new SimulatedProcess("Nav", 0, 3, 10);
		p1.setRelativeDeadline(6);
		SimulatedProcess p2 = new SimulatedProcess("Log", 1, 2, 2);
		procs.add(p1);
		procs.add(p2);
		Configuration cfg = new Configuration(
				"First In First Out", "Preemptive Highest Priority First",
				procs, new ArrayList<Resource>(), 1);
		cfg.setTitle("YAML Export Test");

		java.nio.file.Path tmpYaml = java.nio.file.Files.createTempFile("rainbow-output-", ".yaml");
		try {
			org.rainbow.io.SimulationYamlExporter.exportYaml(cfg, tmpYaml.toFile());
			String yamlText = java.nio.file.Files.readString(tmpYaml);
			assertTrue(yamlText.contains("version: '2.0'") || yamlText.contains("version: \"2.0\"") || yamlText.contains("version: 2.0"));
			assertTrue(yamlText.contains("kind: simulation_output"));
			assertTrue(yamlText.contains("configuration:"));
			assertTrue(yamlText.contains("summary:"));
			assertTrue(yamlText.contains("processes:"));
			assertTrue(yamlText.contains("timeline:"));

			// Parse back with SnakeYAML SafeConstructor to verify valid structured YAML
			org.yaml.snakeyaml.LoaderOptions opts = new org.yaml.snakeyaml.LoaderOptions();
			opts.setAllowDuplicateKeys(false);
			Object parsed = new org.yaml.snakeyaml.Yaml(
					new org.yaml.snakeyaml.constructor.SafeConstructor(opts)).load(yamlText);
			assertInstanceOf(java.util.Map.class, parsed);
			java.util.Map<?, ?> root = (java.util.Map<?, ?>) parsed;
			assertEquals("2.0", root.get("version"));
			assertEquals("simulation_output", root.get("kind"));
			assertInstanceOf(java.util.Map.class, root.get("configuration"));
			assertInstanceOf(java.util.Map.class, root.get("summary"));
			assertInstanceOf(java.util.List.class, root.get("processes"));
			assertInstanceOf(java.util.List.class, root.get("timeline"));
			assertEquals(2, ((java.util.List<?>) root.get("processes")).size());
			assertFalse(((java.util.List<?>) root.get("timeline")).isEmpty());
		} finally {
			java.nio.file.Files.deleteIfExists(tmpYaml);
		}
	}

	@Test
	void policyComparatorBuildsVariantConfigurationsAndRejectsUnknownVariants() {
		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		procs.add(new SimulatedProcess("P1", 0, 3, 5));
		procs.add(new SimulatedProcess("P2", 0, 2, 1));
		Configuration base = new Configuration(
				"First In First Out", "Round Robin", procs, new ArrayList<Resource>(), 2);

		Configuration edf = PolicyComparator.buildVariantConfiguration(
				base, PolicyComparator.ComparisonMode.CPU_POLICIES, "Linux SCHED_DEADLINE (EDF)");
		assertNotNull(edf);
		assertEquals("Linux SCHED_DEADLINE (EDF)", edf.getSchedulingPolicy());

		Configuration smp4 = PolicyComparator.buildVariantConfiguration(
				base, PolicyComparator.ComparisonMode.SMP_SCALING, "4 Cores");
		assertNotNull(smp4);
		assertEquals(4, smp4.getCpuCores());

		Configuration srp = PolicyComparator.buildVariantConfiguration(
				base, PolicyComparator.ComparisonMode.LOCK_PROTOCOLS, "Stack Resource Policy (SRP)");
		assertNotNull(srp);
		assertEquals(org.rainbow.data.ConcurrencyProtocol.SRP, srp.getConcurrencyProtocol());

		assertNull(PolicyComparator.buildVariantConfiguration(
				base, PolicyComparator.ComparisonMode.CPU_POLICIES, "NonExistentPolicy"));
		assertNull(PolicyComparator.buildVariantConfiguration(
				null, PolicyComparator.ComparisonMode.CPU_POLICIES, "Round Robin"));
	}

	@Test
	void advancedStatisticsComputeFairnessSwitchesPreemptionsBlockedWaitSlowdownAndLateness() {
		// Scenario with lock blocking, preemption, early deadline margin, and deadline overrun
		NoPreemptiveResource mutex = new NoPreemptiveResource("Lock", 1, 20);
		SimulatedProcess holder = new SimulatedProcess("Holder", 0, 4, 2);
		holder.setRelativeDeadline(10); // finishes around t=6 -> negative lateness (margin)
		assertTrue(holder.addNewAccessRequest(mutex, 0, 3));

		SimulatedProcess waiter = new SimulatedProcess("Waiter", 1, 2, 10);
		waiter.setRelativeDeadline(3); // abs deadline 4, blocked until t=3, finishes t=5 -> +1 tardiness
		assertTrue(waiter.addNewAccessRequest(mutex, 0, 2));

		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		procs.add(holder);
		procs.add(waiter);
		ArrayList<Resource> resources = new ArrayList<>();
		resources.add(mutex);

		Configuration cfg = new Configuration(
				"First In First Out", "Preemptive Highest Priority First", procs, resources, 1);
		Simulation sim = new Simulation(cfg, null);
		sim.end();
		Statistics stats = sim.computeStatistics();

		assertTrue(stats.getCpuUtilizationPercent() > 80.0 && stats.getCpuUtilizationPercent() <= 100.0);
		assertEquals(1, stats.getPerCoreUtilizationPercent().size());
		assertTrue(stats.getContextSwitches() >= 2, "Expected context switches between Holder and Waiter");
		assertTrue(stats.getJainsFairnessIndex() > 0.0 && stats.getJainsFairnessIndex() <= 1.0);
		assertTrue(stats.getAverageSlowdown() >= 1.0);
		assertTrue(stats.getMaxSlowdown() >= stats.getAverageSlowdown());
		assertEquals(2, stats.getDeadlinesTotal());
		assertEquals(1, stats.getDeadlinesMet());
		assertEquals(50.0, stats.getDeadlineHitRatePercent(), 0.01);
		assertTrue(stats.getMaxDeadlineTardiness() >= 1);
		assertTrue(stats.getTotalBlockedWaitTime() > 0, "Waiter must accumulate blocked wait while Lock is held");

		ProcessStatistics waiterStats = null;
		ProcessStatistics holderStats = null;
		for (ProcessStatistics ps : stats.getProcessesStatistics()) {
			if ("Waiter".equals(ps.getProcess().getName())) {
				waiterStats = ps;
			} else if ("Holder".equals(ps.getProcess().getName())) {
				holderStats = ps;
			}
		}
		assertNotNull(waiterStats);
		assertNotNull(holderStats);
		assertTrue(waiterStats.getBlockedWaitTime() > 0);
		assertEquals(waiterStats.getWaitingTime(), waiterStats.getReadyWaitTime() + waiterStats.getBlockedWaitTime());
		assertTrue(waiterStats.getDeadlineLateness() > 0);
		assertTrue(holderStats.getDeadlineLateness() < 0, "Holder should finish early with negative margin");
		assertTrue(holderStats.getPreemptions() >= 1);

		// Verify CSV includes new columns and metrics
		String csv = stats.toCsv();
		assertTrue(csv.contains("ReadyWait,BlockedWait"));
		assertTrue(csv.contains("JainsFairnessIndex"));
		assertTrue(csv.contains("CpuUtilizationPercent"));

		// Empty / null statistics handle defaults cleanly without NaN or division by zero
		Statistics emptyStats = new Statistics(null, null, null);
		assertEquals(0.0, emptyStats.getCpuUtilizationPercent(), 0.001);
		assertEquals(1.0, emptyStats.getJainsFairnessIndex(), 0.001);
		assertEquals(0, emptyStats.getContextSwitches());
		assertEquals(0, emptyStats.getTotalPreemptions());
		assertEquals(0, emptyStats.getTotalMigrations());
		assertEquals(-1, emptyStats.getMaxResponseTime());
		assertEquals(0, emptyStats.getMaxDeadlineTardiness());
	}

	@Test
	void smpStatisticsTrackPerCoreUtilizationAndMigrations() {
		SimulatedProcess p1 = new SimulatedProcess("P1", 0, 2, 1);
		SimulatedProcess p2 = new SimulatedProcess("P2", 0, 2, 1);
		List<List<SimulatedProcess>> smpTimeline = List.of(
				List.of(p1, p2), // t=0: P1 on C0, P2 on C1
				List.of(p2, p1)  // t=1: P2 migrated to C0, P1 migrated to C1
		);
		State finalState = new State(1);
		ArrayList<SimulatedProcess> term = new ArrayList<>();
		term.add(p1);
		term.add(p2);
		finalState.setTerminated(term);

		Statistics smpStats = Statistics.fromMultiCoreTimeline(finalState, smpTimeline, null);
		assertEquals(100.0, smpStats.getCpuUtilizationPercent(), 0.001);
		assertEquals(0.0, smpStats.getCpuIdlePercent(), 0.001);
		assertEquals(100.0, smpStats.getCoreLoadBalancePercent(), 0.001);
		assertEquals(List.of(100.0, 100.0), smpStats.getPerCoreUtilizationPercent());
		assertEquals(2, smpStats.getCompletedProcesses());
		assertEquals(2, smpStats.getTotalSimulatedTicks());
		assertEquals(0, smpStats.getP95WaitingTime());
		assertEquals(0, smpStats.getP95ResponseTime());
		assertEquals(2, smpStats.getP95TurnAround());
		assertEquals(0.0, smpStats.getBlockedWaitRatioPercent(), 0.001);
		assertEquals(2, smpStats.getContextSwitches());
		assertEquals(2, smpStats.getTotalMigrations());
		assertEquals(1.0, smpStats.getJainsFairnessIndex(), 0.001);
		assertEquals(1.0, smpStats.getAverageSlowdown(), 0.001);
	}

	@Test
	void deadlockExampleRunsCleanlyWithMatchingFullStateTraceAndStatistics() throws Exception {
		org.rainbow.io.ConfigurationFileService svc = new org.rainbow.io.ConfigurationFileService();
		Configuration cfg = svc.loadYaml(new java.io.File("examples/perf-large_deadlock_cascade_50_tasks.yaml"));
		Simulation sim = new Simulation(cfg, null);
		List<State> fullTrace = sim.getFullStateTrace();
		assertEquals(sim.getDuration(), fullTrace.size());
		assertTrue(sim.getDuration() > 0);
		sim.end();
		assertEquals(sim.getDuration(), sim.getCurrentTick());
		assertTrue(sim.getCurrentState().isDeadlock());
		Statistics stats = sim.computeStatistics();
		assertEquals(cfg.getProcesses().size(), stats.getProcessesStatistics().size());
		assertTrue(stats.getCpuUtilizationPercent() > 0.0 && stats.getCpuUtilizationPercent() <= 100.0);
	}

	@Test
	void allPerformanceStressExamplesRunCleanlyWithFullStatisticsAndDiagnostics() throws Exception {
		org.rainbow.io.ConfigurationFileService svc = new org.rainbow.io.ConfigurationFileService();
		java.io.File[] perfFiles = new java.io.File("examples").listFiles((d, n) -> n.startsWith("perf-") && n.endsWith(".yaml"));
		assertNotNull(perfFiles);
		assertEquals(5, perfFiles.length);
		for (java.io.File f : perfFiles) {
			Configuration cfg = svc.loadYaml(f);
			Simulation sim = new Simulation(cfg, null);
			assertTrue(sim.getDuration() > 0, "Duration must be > 0 for " + f.getName());
			assertTrue(sim.getDuration() < org.rainbow.config.RainbowConfig.getMaxLengthSimulation(),
					"Hit runaway cap on " + f.getName());
			sim.end();
			Statistics stats = sim.computeStatistics();
			assertTrue(stats.getProcessesStatistics().size() >= cfg.getProcesses().size());
			List<DiagnosticsAnalyzer.DiagnosticFinding> findings = DiagnosticsAnalyzer.analyze(
					sim.getEffectiveConfiguration(), sim.getFullStateTrace(), stats);
			assertFalse(findings.isEmpty(), "Diagnostics should emit findings for " + f.getName());
		}
	}

	@Test
	void diagnosticsAnalyzerDetectsDeadlockPriorityInversionRealTimeAndHealthyRuns() throws Exception {
		// Defensive empty/null inputs
		assertTrue(DiagnosticsAnalyzer.analyze(null, null, null).isEmpty());
		assertTrue(DiagnosticsAnalyzer.extractDeadlockCycle(null).isEmpty());

		// 1. Deadlock example produces CRITICAL Deadlock finding with circular wait trail
		org.rainbow.io.ConfigurationFileService svc = new org.rainbow.io.ConfigurationFileService();
		Configuration dlCfg = svc.loadYaml(new java.io.File("examples/scheduler_assign_deadlock_dining_philosophers.yaml"));
		Simulation dlSim = new Simulation(dlCfg, null);
		dlSim.end();
		List<DiagnosticsAnalyzer.DiagnosticFinding> dlFindings = DiagnosticsAnalyzer.analyze(
				dlSim.getEffectiveConfiguration(), dlSim.getFullStateTrace(), dlSim.computeStatistics());
		assertTrue(dlFindings.stream().anyMatch(f ->
				f.severity() == DiagnosticsAnalyzer.Severity.CRITICAL
						&& "Deadlock".equals(f.category())
						&& f.jumpTick() >= 0));

		// 2. Unbounded Priority Inversion detection (H blocked on R held by L while M runs)
		NoPreemptiveResource lockR = new NoPreemptiveResource("LockR", 1, 10);
		SimulatedProcess low = new SimulatedProcess("Low", 0, 5, 1);
		assertTrue(low.addNewAccessRequest(lockR, 0, 4));
		SimulatedProcess med = new SimulatedProcess("Med", 1, 4, 5);
		SimulatedProcess high = new SimulatedProcess("High", 1, 2, 10);
		assertTrue(high.addNewAccessRequest(lockR, 0, 2));
		ArrayList<SimulatedProcess> piProcs = new ArrayList<>();
		piProcs.add(low);
		piProcs.add(med);
		piProcs.add(high);
		ArrayList<Resource> piRes = new ArrayList<>();
		piRes.add(lockR);
		Configuration piCfg = new Configuration(
				"First In First Out", "Preemptive Highest Priority First", piProcs, piRes, 1);
		piCfg.setConcurrencyProtocol(org.rainbow.data.ConcurrencyProtocol.NONE);
		Simulation piSim = new Simulation(piCfg, null);
		piSim.end();
		List<DiagnosticsAnalyzer.DiagnosticFinding> piFindings = DiagnosticsAnalyzer.analyze(
				piSim.getEffectiveConfiguration(), piSim.getFullStateTrace(), piSim.computeStatistics());
		assertTrue(piFindings.stream().anyMatch(f ->
				f.severity() == DiagnosticsAnalyzer.Severity.WARNING
						&& "Priority Inversion".equals(f.category())
						&& f.jumpTick() >= 0));

		// 3. Overloaded real-time task set triggers CRITICAL Real-Time SLO / Schedulability
		SimulatedProcess rt1 = new SimulatedProcess("RT1", 0, 4, 5);
		rt1.setRelativeDeadline(5);
		SimulatedProcess rt2 = new SimulatedProcess("RT2", 0, 4, 4);
		rt2.setRelativeDeadline(5);
		ArrayList<SimulatedProcess> rtProcs = new ArrayList<>();
		rtProcs.add(rt1);
		rtProcs.add(rt2);
		Configuration rtCfg = new Configuration(
				"First In First Out", "Rate Monotonic (RMS)", rtProcs, new ArrayList<Resource>(), 1);
		Simulation rtSim = new Simulation(rtCfg, null);
		rtSim.end();
		List<DiagnosticsAnalyzer.DiagnosticFinding> rtFindings = DiagnosticsAnalyzer.analyze(
				rtSim.getEffectiveConfiguration(), rtSim.getFullStateTrace(), rtSim.computeStatistics());
		assertTrue(rtFindings.stream().anyMatch(f -> f.severity() == DiagnosticsAnalyzer.Severity.CRITICAL));

		// 4. Clean healthy workload emits OK finding
		ArrayList<SimulatedProcess> okProcs = new ArrayList<>();
		okProcs.add(new SimulatedProcess("A", 0, 2, 1));
		okProcs.add(new SimulatedProcess("B", 2, 2, 1));
		Configuration okCfg = new Configuration(
				"First In First Out", "First Come First Served", okProcs, new ArrayList<Resource>(), 1);
		Simulation okSim = new Simulation(okCfg, null);
		okSim.end();
		List<DiagnosticsAnalyzer.DiagnosticFinding> okFindings = DiagnosticsAnalyzer.analyze(
				okSim.getEffectiveConfiguration(), okSim.getFullStateTrace(), okSim.computeStatistics());
		assertEquals(1, okFindings.size());
		assertEquals(DiagnosticsAnalyzer.Severity.OK, okFindings.get(0).severity());
	}

	@Test
	void workloadGeneratorProducesDeterministicValidScenariosForAllPresets() {
		assertThrows(IllegalArgumentException.class,
				() -> WorkloadGenerator.generate(null, 1L, 5, 1, 0.8));

		for (WorkloadGenerator.Preset preset : WorkloadGenerator.Preset.values()) {
			Configuration c1 = WorkloadGenerator.generate(preset, 42L, 6, 2, 0.85);
			Configuration c2 = WorkloadGenerator.generate(preset, 42L, 6, 2, 0.85);
			assertEquals(c1.getProcesses().size(), c2.getProcesses().size());
			assertEquals(c1.getTitle(), c2.getTitle());
			assertTrue(c1.getProcesses().size() >= 3);

			Simulation sim = new Simulation(c1, null);
			sim.end();
			assertTrue(sim.getDuration() > 0);
			if (preset == WorkloadGenerator.Preset.DEADLOCK_CYCLE) {
				assertTrue(sim.getCurrentState().isDeadlock(), "Deadlock preset must trigger deadlock");
			}
		}
	}

	@Test
	void everyDiagnosticsEdgeCaseExampleTriggersExpectedRootCauseFinding() throws Exception {
		org.rainbow.io.ConfigurationFileService svc = new org.rainbow.io.ConfigurationFileService();
		Object[][] expectations = {
				{ "examples/diagnostics-deadlock_cycle.yaml", DiagnosticsAnalyzer.Severity.CRITICAL, "Deadlock", true },
				{ "examples/diagnostics-priority_inversion_unbounded.yaml", DiagnosticsAnalyzer.Severity.WARNING, "Priority Inversion", true },
				{ "examples/diagnostics-priority_inversion_mitigated.yaml", DiagnosticsAnalyzer.Severity.INFO, "Priority Inversion", true },
				{ "examples/diagnostics-realtime_rms_bound_exceeded.yaml", DiagnosticsAnalyzer.Severity.WARNING, "Schedulability", false },
				{ "examples/diagnostics-realtime_overload.yaml", DiagnosticsAnalyzer.Severity.CRITICAL, "Real-Time SLO", true },
				{ "examples/diagnostics-realtime_overload.yaml", DiagnosticsAnalyzer.Severity.CRITICAL, "Schedulability", false },
				{ "examples/diagnostics-convoy_effect_fcfs.yaml", DiagnosticsAnalyzer.Severity.WARNING, "Convoy Effect", true },
				{ "examples/diagnostics-starvation_ready_queue.yaml", DiagnosticsAnalyzer.Severity.WARNING, "Starvation", true },
				{ "examples/diagnostics-lock_contention_hotspot.yaml", DiagnosticsAnalyzer.Severity.WARNING, "Lock Contention", true },
				{ "examples/diagnostics-smp_imbalance.yaml", DiagnosticsAnalyzer.Severity.WARNING, "SMP Balance", false },
				{ "examples/diagnostics-smp_frequent_migrations.yaml", DiagnosticsAnalyzer.Severity.INFO, "SMP Migrations", false },
				{ "examples/diagnostics-healthy_balanced_baseline.yaml", DiagnosticsAnalyzer.Severity.OK, "Health", false }
		};

		for (Object[] row : expectations) {
			String path = (String) row[0];
			DiagnosticsAnalyzer.Severity expectedSev = (DiagnosticsAnalyzer.Severity) row[1];
			String expectedCat = (String) row[2];
			boolean requireJumpTick = (Boolean) row[3];

			Configuration cfg = svc.loadYaml(new java.io.File(path));
			Simulation sim = new Simulation(cfg, null);
			sim.end();
			List<DiagnosticsAnalyzer.DiagnosticFinding> findings = DiagnosticsAnalyzer.analyze(
					sim.getEffectiveConfiguration(), sim.getFullStateTrace(), sim.computeStatistics());
			boolean matched = findings.stream().anyMatch(f ->
					f.severity() == expectedSev
							&& expectedCat.equals(f.category())
							&& (!requireJumpTick || f.jumpTick() >= 0));
			assertTrue(matched,
					"Expected [" + expectedSev + "] " + expectedCat + " for " + path + " but got: " + findings);
		}
	}

	@Test
	void diagnosticsHandlesHighProcessIdsAboveIntegerCacheAndNullInputs() {
		assertTrue(DiagnosticsAnalyzer.analyze(null, null, null).isEmpty());

		// Construct >130 processes first so IDs exceed Java's Integer cache (-128..127),
		// verifying value equality (Objects.equals) in priority-inversion detection.
		for (int i = 0; i < 140; i++) {
			new SimulatedProcess("Pad" + i, 0, 1, 1);
		}
		SimulatedProcess low = new SimulatedProcess("LowHighId", 0, 6, 1);
		SimulatedProcess med = new SimulatedProcess("MedHighId", 1, 4, 5);
		SimulatedProcess high = new SimulatedProcess("HighHighId", 2, 2, 10);
		assertTrue(low.getId() >= 128 && med.getId() >= 128 && high.getId() >= 128);

		org.rainbow.data.NoPreemptiveResource lock = new org.rainbow.data.NoPreemptiveResource("Lock", 1, 10);
		assertTrue(low.addNewAccessRequest(lock, 0, 5));
		assertTrue(high.addNewAccessRequest(lock, 0, 1));

		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		procs.add(low);
		procs.add(med);
		procs.add(high);
		ArrayList<Resource> resources = new ArrayList<>();
		resources.add(lock);

		Configuration cfg = new Configuration(
				"First In First Out", "Preemptive Highest Priority First", procs, resources, 1);
		Simulation sim = new Simulation(cfg, null);
		sim.end();

		List<DiagnosticsAnalyzer.DiagnosticFinding> findings = DiagnosticsAnalyzer.analyze(
				sim.getEffectiveConfiguration(), sim.getFullStateTrace(), sim.computeStatistics());
		assertTrue(findings.stream().anyMatch(
				f -> f.severity() == DiagnosticsAnalyzer.Severity.WARNING
						&& "Priority Inversion".equals(f.category())),
				"Expected Priority Inversion warning for process IDs >= 128, got: " + findings);
	}
}
