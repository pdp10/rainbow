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
package org.rainbow.io;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.rainbow.config.RainbowConfig;
import org.rainbow.config.SystemBounds;
import org.rainbow.data.Configuration;
import org.rainbow.data.Id;
import org.rainbow.data.NoPreemptiveResource;
import org.rainbow.data.Resource;
import org.rainbow.data.ResourceAttribution;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.SimulationTrace;
import org.rainbow.data.State;
import org.rainbow.scheduler.SchedulerInvariants;
import org.rainbow.simulation.Evolution;
import org.rainbow.simulation.Simulation;
import org.rainbow.simulation.SimulationEngine;
import org.rainbow.simulation.Statistics;

/**
 * Unit tests covering the immutable in-memory {@link SimulationTrace} MVC model,
 * {@link SimulationEngine}, {@link SimulationYamlExporter}, the optional
 * {@link SimulationYamlImporter} replay adapter, and the 1,000,000-tick simulation cap
 * across both successful and unsuccessful paths.
 */
class SimulationTraceAndReplayTest {

	@TempDir
	Path tempDir;

	@BeforeEach
	void resetState() {
		Id.resetCounter();
		RainbowConfig.setRainbowConfig();
	}

	private static Configuration simpleFifoConfig() {
		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		procs.add(new SimulatedProcess("P1", 0, 3, 5));
		procs.add(new SimulatedProcess("P2", 1, 2, 10));
		return new Configuration("First In First Out", "First In First Out", procs, new ArrayList<Resource>(), 1);
	}

	@Test
	void simulationTraceSupportsCompressionBinaryLookupRandomAccessAndImmutability() {
		Configuration cfg = simpleFifoConfig();
		SimulatedProcess p1 = cfg.getProcesses().get(0);
		SimulatedProcess p2 = cfg.getProcesses().get(1);

		State s0 = State.builder(1).running(p1).ready(List.of(p2)).decisionReason("P1 runs").build();
		State s1 = State.builder(1).running(p1).ready(List.of(p2)).decisionReason("P1 runs").build();
		State s2 = State.builder(1).running(p2).terminated(List.of(p1)).decisionReason("P2 runs").build();
		State s3 = State.builder(1).terminated(List.of(p1, p2)).decisionReason("Done").build();

		assertTrue(s0.isEquivalentTo(s1));
		assertFalse(s0.isEquivalentTo(s2));
		assertFalse(s0.isEquivalentTo(null));

		SimulationTrace trace = SimulationTrace.fromTickSnapshots(
				cfg, cfg, List.of(s0, s1, s2, s3), true, "unit.yaml");

		// s0 and s1 are run-length compressed into a single interval of duration 2
		assertEquals(3, trace.getIntervalCount());
		assertEquals(4, trace.getTotalDuration());
		assertEquals(0, trace.getIntervalStartTick(0));
		assertEquals(2, trace.getIntervalEndTick(0));
		assertEquals(2, trace.getIntervalStartTick(1));
		assertEquals(3, trace.getIntervalEndTick(1));
		assertEquals(3, trace.getIntervalStartTick(2));
		assertEquals(4, trace.getIntervalEndTick(2));
		assertTrue(trace.isReplayed());
		assertEquals("unit.yaml", trace.getSourceLabel());
		assertFalse(trace.isDeadlocked());
		assertSame(cfg, trace.getConfiguration());
		assertSame(cfg, trace.getEffectiveConfiguration());

		// O(log K) binary lookup across interval boundaries
		assertSame(p1, trace.getStateAtTick(0).getRunning());
		assertSame(p1, trace.getStateAtTick(1).getRunning());
		assertSame(p2, trace.getStateAtTick(2).getRunning());
		assertNull(trace.getStateAtTick(3).getRunning());
		assertEquals(2, trace.getFinalState().getTerminated().size());

		// O(1)-memory random-access & sequential iterator view
		List<State> expanded = trace.expandAllTicks();
		assertEquals(4, expanded.size());
		assertSame(trace.getInterval(0), expanded.get(0));
		assertSame(trace.getInterval(0), expanded.get(1));
		assertSame(trace.getInterval(1), expanded.get(2));
		assertSame(trace.getInterval(2), expanded.get(3));

		Iterator<State> it = expanded.iterator();
		int seen = 0;
		while (it.hasNext()) {
			assertNotNull(it.next());
			seen++;
		}
		assertEquals(4, seen);
		assertThrows(NoSuchElementException.class, it::next);

		// Strict immutability checks
		assertThrows(UnsupportedOperationException.class, () -> trace.getIntervals().add(s3));
		assertThrows(UnsupportedOperationException.class, () -> expanded.add(s3));
		assertThrows(UnsupportedOperationException.class, () -> expanded.set(0, s3));
	}

	@Test
	void simulationTraceAndEngineRejectInvalidArgumentsAndOutOfBoundsAccess() {
		Configuration cfg = simpleFifoConfig();
		State valid = State.ofDuration(2);

		// SimulationTrace unsuccessful construction paths
		assertThrows(IllegalArgumentException.class, () -> SimulationTrace.of(null, List.of(valid)));
		assertThrows(IllegalArgumentException.class, () -> SimulationTrace.of(cfg, null, List.of(valid)));
		assertThrows(IllegalArgumentException.class, () -> SimulationTrace.of(cfg, null));
		assertThrows(IllegalArgumentException.class, () -> SimulationTrace.of(cfg, List.of()));
		assertThrows(IllegalArgumentException.class, () -> SimulationTrace.of(cfg, Arrays.asList(valid, null)));
		assertThrows(IllegalArgumentException.class,
				() -> SimulationTrace.fromTickSnapshots(cfg, cfg, null, false, ""));
		assertThrows(IllegalArgumentException.class,
				() -> SimulationTrace.fromTickSnapshots(cfg, cfg, List.of(), false, ""));
		assertThrows(IllegalArgumentException.class,
				() -> SimulationTrace.fromTickSnapshots(cfg, cfg, Arrays.asList(valid, null), false, ""));

		// Duration integer overflow rejection
		State huge = State.ofDuration(Integer.MAX_VALUE);
		assertThrows(IllegalArgumentException.class,
				() -> SimulationTrace.of(cfg, List.of(huge, State.ofDuration(1))));
		assertThrows(IllegalArgumentException.class,
				() -> SimulationTrace.fromTickSnapshots(cfg, cfg, List.of(huge, State.ofDuration(1)), false, ""));

		// Out-of-bounds index queries
		SimulationTrace trace = SimulationTrace.of(cfg, List.of(valid));
		assertThrows(IndexOutOfBoundsException.class, () -> trace.getStateAtTick(-1));
		assertThrows(IndexOutOfBoundsException.class, () -> trace.getStateAtTick(2));
		assertThrows(IndexOutOfBoundsException.class, () -> trace.getIntervalStartTick(-1));
		assertThrows(IndexOutOfBoundsException.class, () -> trace.getIntervalStartTick(1));
		assertThrows(IndexOutOfBoundsException.class, () -> trace.getIntervalEndTick(-1));
		assertThrows(IndexOutOfBoundsException.class, () -> trace.getIntervalEndTick(1));

		// Engine, Evolution, Simulation, SchedulerInvariants null guards
		assertThrows(IllegalArgumentException.class, () -> SimulationEngine.execute(null));
		assertThrows(IllegalArgumentException.class, () -> new Evolution((SimulationTrace) null));
		assertThrows(IllegalArgumentException.class, () -> new Simulation((SimulationTrace) null, null));
		assertThrows(IllegalStateException.class, () -> SchedulerInvariants.verifyTrace((SimulationTrace) null));
	}

	@Test
	void simulationPlaysBackReplayedTraceDirectlyWithoutInvokingScheduler() {
		// Under FIFO, P1 (at=0) would run before P2 (at=1). Build a synthetic replayed trace where
		// P2 runs first and verify Simulation replays it verbatim without re-running FIFO!
		Configuration cfg = simpleFifoConfig();
		SimulatedProcess p1 = cfg.getProcesses().get(0);
		SimulatedProcess p2 = cfg.getProcesses().get(1);

		List<State> synthetic = List.of(
				State.builder(2).running(p2).ready(List.of(p1)).decisionReason("External trace: P2 first").build(),
				State.builder(3).running(p1).terminated(List.of(p2)).decisionReason("External trace: P1 second").build(),
				State.builder(1).terminated(List.of(p2, p1)).decisionReason("External trace complete").build());
		SimulationTrace replayed = SimulationTrace.ofReplayed(cfg, cfg, synthetic, "external.yaml");

		Simulation sim = new Simulation(replayed, null);
		assertTrue(sim.isReplayed());
		assertSame(replayed, sim.getTrace());
		assertSame(cfg, sim.getConfiguration());
		assertEquals(6, sim.getDuration());

		assertTrue(sim.forward());
		assertSame(p2, sim.getCurrentState().getRunning());
		assertEquals("External trace: P2 first", sim.getCurrentState().getDecisionReason());

		sim.seekToTick(3);
		assertSame(p1, sim.getCurrentState().getRunning());

		sim.end();
		assertEquals(6, sim.getCurrentTick());
		assertEquals("External trace complete", sim.getCurrentState().getDecisionReason());
		assertEquals(2, sim.computeStatistics().getCompletedProcesses());
	}

	@Test
	void yamlExportAndImportRoundTripPreservesSingleCoreSmpDeadlockIcppAndPeriodicTraces() throws Exception {
		ConfigurationFileService cfgSvc = new ConfigurationFileService();
		List<String> scenarios = List.of(
				"examples/realtime-nasa_mars_pathfinder_rms_pi.yaml",
				"examples/freebsd-ule_smp_load_balance.yaml",
				"examples/linux-smp_2core_rwsem.yaml",
				"examples/diagnostics-deadlock_cycle.yaml",
				"examples/scheduler_icpp-ceiling_violation_demo.yaml",
				"examples/linux-periodic_edf_rt_control.yaml");

		for (String relPath : scenarios) {
			File scenarioFile = new File(relPath);
			assertFalse(SimulationYamlImporter.isSimulationOutputYaml(scenarioFile),
					"Configuration file must not be misidentified as simulation output: " + relPath);

			Configuration cfg = cfgSvc.loadYaml(scenarioFile);
			SimulationTrace liveTrace = SimulationEngine.execute(cfg);
			assertFalse(liveTrace.isReplayed());

			File exported = tempDir.resolve(scenarioFile.getName() + ".out.yaml").toFile();
			SimulationYamlExporter.exportYaml(liveTrace, exported);
			assertTrue(SimulationYamlImporter.isSimulationOutputYaml(exported),
					"Exported YAML must be detected as simulation output: " + relPath);

			SimulationTrace imported = SimulationYamlImporter.loadYaml(exported);
			assertTrue(imported.isReplayed());
			assertEquals(exported.getName(), imported.getSourceLabel());
			assertEquals(liveTrace.getTotalDuration(), imported.getTotalDuration(),
					"Total duration mismatch for " + relPath);
			assertEquals(liveTrace.isDeadlocked(), imported.isDeadlocked(),
					"Deadlock flag mismatch for " + relPath);

			// Verify tick-by-tick equivalence and identical computed statistics
			for (int t = 0; t < liveTrace.getTotalDuration(); t++) {
				State expected = liveTrace.getStateAtTick(t);
				State actual = imported.getStateAtTick(t);
				assertEquals(
						expected.getRunning() != null ? expected.getRunning().getName() : null,
						actual.getRunning() != null ? actual.getRunning().getName() : null,
						"Running mismatch at tick " + t + " for " + relPath);
				assertEquals(expected.isDeadlock(), actual.isDeadlock());
				assertEquals(expected.isPriorityInversion(), actual.isPriorityInversion());
				assertEquals(expected.isCeilingPriorityViolation(), actual.isCeilingPriorityViolation());
				assertEquals(expected.isDeadlineMissed(), actual.isDeadlineMissed());
				assertEquals(expected.getDecisionReason(), actual.getDecisionReason());
				assertEquals(expected.getTerminated().size(), actual.getTerminated().size(),
						"Terminated count mismatch at tick " + t + " for " + relPath);
			}

			Simulation liveSim = new Simulation(liveTrace, null);
			liveSim.end();
			Statistics liveStats = liveSim.computeStatistics();

			Simulation replaySim = new Simulation(imported, null);
			replaySim.end();
			Statistics replayStats = replaySim.computeStatistics();

			assertEquals(liveStats.getCompletedProcesses(), replayStats.getCompletedProcesses(), relPath);
			assertEquals(liveStats.getThroughput(), replayStats.getThroughput(), 0.0001, relPath);
			assertEquals(liveStats.getAverageWaitingTime(), replayStats.getAverageWaitingTime(), 0.0001, relPath);
			assertEquals(liveStats.getAverageResponseTime(), replayStats.getAverageResponseTime(), 0.0001, relPath);
			assertEquals(liveStats.getAverageTurnAround(), replayStats.getAverageTurnAround(), 0.0001, relPath);
			assertEquals(liveStats.getCpuUtilizationPercent(), replayStats.getCpuUtilizationPercent(), 0.0001, relPath);
		}
	}

	@Test
	void yamlImporterSupportsLegacyV2OutputWithoutExplicitTerminatedField() throws Exception {
		Configuration cfg = simpleFifoConfig();
		String exported = SimulationYamlExporter.toYamlString(cfg);
		// Strip explicit 'terminated:' blocks to simulate a legacy v2.0 export
		StringBuilder legacy = new StringBuilder();
		boolean skippingTerminated = false;
		for (String line : exported.split("\n")) {
			if (line.trim().startsWith("terminated:")) {
				skippingTerminated = true;
				continue;
			}
			if (skippingTerminated) {
				if (line.startsWith("      - ")) {
					continue;
				}
				skippingTerminated = false;
			}
			legacy.append(line).append('\n');
		}

		SimulationTrace replayed = SimulationYamlImporter.fromYamlString(legacy.toString(), "legacy.yaml");
		assertTrue(replayed.isReplayed());
		assertEquals(6, replayed.getTotalDuration());
		assertEquals(2, replayed.getFinalState().getTerminated().size());
	}

	@Test
	void yamlExporterAndImporterRejectInvalidInputsAndCorruptedTraces() throws Exception {
		Configuration cfg = simpleFifoConfig();
		File outFile = tempDir.resolve("dummy.yaml").toFile();

		// Exporter null guards
		assertThrows(IllegalArgumentException.class, () -> SimulationYamlExporter.toYamlString((Configuration) null));
		assertThrows(IllegalArgumentException.class, () -> SimulationYamlExporter.toYamlString((SimulationTrace) null));
		assertThrows(IllegalArgumentException.class, () -> SimulationYamlExporter.exportYaml((Configuration) null, outFile));
		assertThrows(IllegalArgumentException.class, () -> SimulationYamlExporter.exportYaml(cfg, null));
		assertThrows(IllegalArgumentException.class, () -> SimulationYamlExporter.exportYaml((SimulationTrace) null, outFile));
		assertThrows(IllegalArgumentException.class,
				() -> SimulationYamlExporter.exportYaml(SimulationEngine.execute(cfg), null));

		// Importer file/content guards
		assertFalse(SimulationYamlImporter.isSimulationOutputYaml(null));
		assertFalse(SimulationYamlImporter.isSimulationOutputYaml(tempDir.resolve("missing.yaml").toFile()));
		assertThrows(IOException.class, () -> SimulationYamlImporter.loadYaml(null));
		assertThrows(IOException.class, () -> SimulationYamlImporter.loadYaml(tempDir.resolve("missing.yaml").toFile()));
		assertThrows(IOException.class, () -> SimulationYamlImporter.fromYamlString(null));
		assertThrows(IOException.class, () -> SimulationYamlImporter.fromYamlString("   "));
		assertThrows(IOException.class, () -> SimulationYamlImporter.fromYamlString("- not-a-map\n"));
		assertThrows(IOException.class, () -> SimulationYamlImporter.fromYamlString(":::bad yaml::: ["));

		String validYaml = SimulationYamlExporter.toYamlString(cfg);

		// Wrong version
		assertThrows(IOException.class,
				() -> SimulationYamlImporter.fromYamlString(validYaml.replace("version: '2.0'", "version: '1.0'")));

		// Plain configuration YAML (missing kind: simulation_output)
		String plainConfig = new ConfigurationFileService().toYamlString(cfg);
		assertThrows(IOException.class, () -> SimulationYamlImporter.fromYamlString(plainConfig));

		// Wrong kind
		assertThrows(IOException.class,
				() -> SimulationYamlImporter.fromYamlString(
						validYaml.replace("kind: simulation_output", "kind: configuration")));

		// Empty timeline
		String emptyTimeline = validYaml.substring(0, validYaml.indexOf("timeline:")) + "timeline: []\n";
		assertThrows(IOException.class, () -> SimulationYamlImporter.fromYamlString(emptyTimeline));

		// Non-sequential tick index
		assertThrows(IOException.class,
				() -> SimulationYamlImporter.fromYamlString(validYaml.replace("tick: 1", "tick: 9")));

		// Unknown process name in timeline
		assertThrows(IOException.class,
				() -> SimulationYamlImporter.fromYamlString(validYaml.replace("running: P1", "running: GhostProc")));

		// Unknown resource name in attributed map
		String badResource = validYaml.replaceFirst(
				"priorityBoosted: false",
				"attributed:\n      GhostLock:\n        - P1\n    priorityBoosted: false");
		assertThrows(IOException.class, () -> SimulationYamlImporter.fromYamlString(badResource));

		// Wrong boolean type in timeline
		int timelineIdx = validYaml.indexOf("timeline:");
		String badBool = validYaml.substring(0, timelineIdx)
				+ validYaml.substring(timelineIdx).replaceFirst("deadlock: false", "deadlock: notabool");
		assertThrows(IOException.class, () -> SimulationYamlImporter.fromYamlString(badBool));

		// Invariant violation: process simultaneously running and ready
		String invariantBroken = validYaml.substring(0, timelineIdx)
				+ validYaml.substring(timelineIdx).replaceFirst("ready: \\[\\s*\\]", "ready:\n      - P1");
		assertNotEquals(validYaml, invariantBroken);
		assertThrows(IOException.class, () -> SimulationYamlImporter.fromYamlString(invariantBroken));

		// Non-terminal deadlock invariant violation (mutate timeline[0].deadlock, not summary.deadlock)
		String midDeadlock = validYaml.substring(0, timelineIdx)
				+ validYaml.substring(timelineIdx).replaceFirst("deadlock: false", "deadlock: true");
		assertThrows(IOException.class, () -> SimulationYamlImporter.fromYamlString(midDeadlock));

		// Wrong activePriorities value type (non-integer)
		String badPrio = validYaml.substring(0, timelineIdx)
				+ validYaml.substring(timelineIdx).replaceFirst(
						"priorityBoosted: false",
						"activePriorities:\n      P1: not_an_int\n    priorityBoosted: false");
		assertThrows(IOException.class, () -> SimulationYamlImporter.fromYamlString(badPrio));

		// Unknown process in activePriorities
		String ghostPrio = validYaml.substring(0, timelineIdx)
				+ validYaml.substring(timelineIdx).replaceFirst(
						"priorityBoosted: false",
						"activePriorities:\n      GhostProc: 5\n    priorityBoosted: false");
		assertThrows(IOException.class, () -> SimulationYamlImporter.fromYamlString(ghostPrio));

		// Missing configuration section
		String noConfig = "version: '2.0'\nkind: simulation_output\ntimeline: []\n";
		assertThrows(IOException.class, () -> SimulationYamlImporter.fromYamlString(noConfig));

		// Save invalid file and confirm loadYaml rejects it
		File badFile = tempDir.resolve("bad_output.yaml").toFile();
		Files.writeString(badFile.toPath(), noConfig, StandardCharsets.UTF_8);
		assertTrue(SimulationYamlImporter.isSimulationOutputYaml(badFile));
		assertThrows(IOException.class, () -> SimulationYamlImporter.loadYaml(badFile));
	}

	@Test
	void simulationSupportsMoreThan15kTicksAndEnforcesOneMillionTickCap() {
		assertEquals(1_000_000, SystemBounds.DEFAULT_MAX_LENGTH_SIMULATION);
		assertEquals(1_000_000, RainbowConfig.getMaxLengthSimulation());

		// 1. Run a 50,000-tick single-core simulation (far exceeding legacy 15,000 cap)
		ArrayList<SimulatedProcess> longProcs = new ArrayList<>();
		longProcs.add(new SimulatedProcess("LongA", 0, 25_000, 5));
		longProcs.add(new SimulatedProcess("LongB", 0, 25_000, 5));
		Configuration longCfg = new Configuration(
				"First In First Out", "First In First Out", longProcs, new ArrayList<Resource>(), 1);

		SimulationTrace longTrace = SimulationEngine.execute(longCfg);
		assertEquals(50_001, longTrace.getTotalDuration());
		assertEquals(3, longTrace.getIntervalCount(),
				"Compressed trace should store 50,001 ticks in just 3 intervals");
		assertFalse(longTrace.isDeadlocked());
		assertEquals("LongA", longTrace.getStateAtTick(0).getRunning().getName());
		assertEquals("LongA", longTrace.getStateAtTick(24_999).getRunning().getName());
		assertEquals("LongB", longTrace.getStateAtTick(25_000).getRunning().getName());
		assertEquals("LongB", longTrace.getStateAtTick(49_999).getRunning().getName());
		assertEquals(2, longTrace.getFinalState().getTerminated().size());

		// 2. Run a simulation exceeding the 1,000,000-tick cap and verify clean truncation (no false deadlock)
		ArrayList<SimulatedProcess> cappedProcs = new ArrayList<>();
		cappedProcs.add(new SimulatedProcess("MegaA", 0, 600_000, 5));
		cappedProcs.add(new SimulatedProcess("MegaB", 0, 600_000, 5));
		Configuration cappedCfg = new Configuration(
				"First In First Out", "First In First Out", cappedProcs, new ArrayList<Resource>(), 1);

		SimulationTrace cappedTrace = SimulationEngine.execute(cappedCfg);
		assertEquals(1_000_001, cappedTrace.getTotalDuration());
		assertFalse(cappedTrace.isDeadlocked(), "Hitting the 1M tick cap must not falsely flag deadlock");
		assertTrue(cappedTrace.getFinalState().getDecisionReason().contains("1000000"),
				"Expected cap reason, got: " + cappedTrace.getFinalState().getDecisionReason());
		assertEquals(1, cappedTrace.getFinalState().getTerminated().size());

		// 3. Verify State.toBuilder preserves resource attributions and priorities immutably
		NoPreemptiveResource res = new NoPreemptiveResource("Lock", 1, 10);
		SimulatedProcess p = cappedProcs.get(0);
		State original = State.builder(5)
				.running(p)
				.attributedResources(List.of(new ResourceAttribution(res, List.of(p))))
				.activePriorities(Map.of(p.getId(), 10))
				.priorityInversion(true)
				.decisionReason("boosted")
				.build();
		State extended = original.toBuilder(10).build();
		assertEquals(5, original.getDuration());
		assertEquals(10, extended.getDuration());
		assertTrue(original.isEquivalentTo(extended));
	}

	@Test
	void compressedIntervalYamlRoundTripsLongTracesAndRejectsInvalidDurations() throws Exception {
		// 1. Explicit compressed-interval round-trip on a short trace
		Configuration shortCfg = simpleFifoConfig();
		SimulationTrace shortTrace = SimulationEngine.execute(shortCfg);
		String compressedShort = SimulationYamlExporter.toYamlString(shortTrace, true);
		assertTrue(compressedShort.contains("duration:"), "Expected run-length duration key in compressed YAML");
		SimulationTrace replayedShort = SimulationYamlImporter.fromYamlString(compressedShort, "compressed.yaml");
		assertEquals(shortTrace.getTotalDuration(), replayedShort.getTotalDuration());
		for (int t = 0; t < shortTrace.getTotalDuration(); t++) {
			assertEquals(
					shortTrace.getStateAtTick(t).getRunning() != null ? shortTrace.getStateAtTick(t).getRunning().getName() : null,
					replayedShort.getStateAtTick(t).getRunning() != null ? replayedShort.getStateAtTick(t).getRunning().getName() : null);
		}

		// 2. Automatic compression above AUTO_COMPRESS_TICK_THRESHOLD (5,000 ticks)
		ArrayList<SimulatedProcess> longProcs = new ArrayList<>();
		longProcs.add(new SimulatedProcess("BatchA", 0, 5_000, 5));
		longProcs.add(new SimulatedProcess("BatchB", 0, 5_000, 5));
		Configuration longCfg = new Configuration(
				"First In First Out", "First In First Out", longProcs, new ArrayList<Resource>(), 1);
		SimulationTrace longTrace = SimulationEngine.execute(longCfg);
		assertEquals(10_001, longTrace.getTotalDuration());
		assertTrue(longTrace.getTotalDuration() > SimulationYamlExporter.AUTO_COMPRESS_TICK_THRESHOLD);

		File autoFile = tempDir.resolve("long_auto_compressed.yaml").toFile();
		SimulationYamlExporter.exportYaml(longTrace, autoFile);
		String autoYaml = Files.readString(autoFile.toPath(), StandardCharsets.UTF_8);
		assertTrue(autoYaml.contains("duration: 5000"), "Expected auto-compressed interval duration: 5000");
		assertTrue(autoYaml.length() < 8_000,
				"Auto-compressed 10,001-tick YAML must stay compact, was " + autoYaml.length() + " chars");

		SimulationTrace replayedLong = SimulationYamlImporter.loadYaml(autoFile);
		assertEquals(10_001, replayedLong.getTotalDuration());
		assertEquals(3, replayedLong.getIntervalCount());
		assertEquals("BatchA", replayedLong.getStateAtTick(0).getRunning().getName());
		assertEquals("BatchA", replayedLong.getStateAtTick(4_999).getRunning().getName());
		assertEquals("BatchB", replayedLong.getStateAtTick(5_000).getRunning().getName());
		assertEquals("BatchB", replayedLong.getStateAtTick(9_999).getRunning().getName());
		assertEquals(2, replayedLong.getFinalState().getTerminated().size());

		// 3. Unsuccessful paths: invalid duration values and null arguments
		assertThrows(IllegalArgumentException.class, () -> SimulationYamlExporter.toYamlString(null, true));
		assertThrows(IllegalArgumentException.class, () -> SimulationYamlExporter.exportYaml(null, autoFile, true));
		assertThrows(IllegalArgumentException.class, () -> SimulationYamlExporter.exportYaml(shortTrace, null, true));

		String zeroDur = compressedShort.replaceFirst("duration: \\d+", "duration: 0");
		assertThrows(IOException.class, () -> SimulationYamlImporter.fromYamlString(zeroDur));

		String negDur = compressedShort.replaceFirst("duration: \\d+", "duration: -2");
		assertThrows(IOException.class, () -> SimulationYamlImporter.fromYamlString(negDur));

		String badDurType = compressedShort.replaceFirst("duration: \\d+", "duration: not_a_number");
		assertThrows(IOException.class, () -> SimulationYamlImporter.fromYamlString(badDurType));

		String overflowDur = compressedShort.replaceFirst("duration: \\d+", "duration: 2000000");
		assertThrows(IOException.class, () -> SimulationYamlImporter.fromYamlString(overflowDur));

		// 3. Large periodic avionics hyperperiod (48,000 ticks, 2,108 jobs) exports cleanly via newlyTerminated deltas
		ConfigurationFileService cfgSvc = new ConfigurationFileService();
		Configuration avionicsCfg = cfgSvc.loadYaml(
				new File("examples/perf-periodic_avionics_hyperperiod_48000.yaml"));
		SimulationTrace avionicsTrace = SimulationEngine.execute(avionicsCfg);
		String avionicsYaml = SimulationYamlExporter.toYamlString(avionicsTrace);
		assertTrue(avionicsYaml.contains("newlyTerminated:"),
				"Compressed long-horizon export should use delta newlyTerminated entries");
		SimulationTrace replayedAvionics = SimulationYamlImporter.fromYamlString(avionicsYaml);
		assertEquals(avionicsTrace.getTotalDuration(), replayedAvionics.getTotalDuration());
		assertEquals(2108, replayedAvionics.getFinalState().getTerminated().size());
		assertEquals(
				Statistics.fromTrace(avionicsTrace).getCompletedProcesses(),
				Statistics.fromTrace(replayedAvionics).getCompletedProcesses());

		// Unsuccessful path: unknown process in newlyTerminated is rejected
		String badDelta = compressedShort.replace("ready:", "newlyTerminated:\n      - GhostProcess\n    ready:");
		assertThrows(IOException.class, () -> SimulationYamlImporter.fromYamlString(badDelta));
	}

	@Test
	void csvExporterProducesRfc4180TimelineAndProcessMetricsAndRejectsNulls() throws Exception {
		// 1. Single-core CSV export with special characters (comma + quotes) for RFC-4180 escaping
		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		SimulatedProcess quotedProc = new SimulatedProcess("Task,\"A\"", 0, 3, 5);
		procs.add(quotedProc);
		Configuration quotedCfg = new Configuration(
				"First In First Out", "First In First Out", procs, new ArrayList<Resource>(), 1);
		State st0 = State.builder(3).running(quotedProc).decisionReason("Dispatch, \"quoted\"").build();
		State st1 = State.builder(1).terminated(List.of(quotedProc)).decisionReason("Done").build();
		SimulationTrace customTrace = SimulationTrace.of(quotedCfg, List.of(st0, st1));

		File tlFile = tempDir.resolve("timeline.csv").toFile();
		SimulationCsvExporter.exportTimelineCsv(customTrace, tlFile);
		String tlCsv = Files.readString(tlFile.toPath(), StandardCharsets.UTF_8);
		String[] tlLines = tlCsv.trim().split("\\R");
		assertEquals(3, tlLines.length);
		assertTrue(tlLines[0].startsWith("start_tick,end_tick,duration,core,process,"));
		assertTrue(tlLines[1].contains("\"Task,\"\"A\"\"\""), "Process name must be RFC-4180 quoted: " + tlLines[1]);
		assertTrue(tlLines[1].contains("\"Dispatch, \"\"quoted\"\"\""), "Reason must be RFC-4180 quoted: " + tlLines[1]);
		assertTrue(tlLines[1].startsWith("0,3,3,0,"), tlLines[1]);

		// 2. SMP scenario emits one row per core per interval
		ConfigurationFileService cfgSvc = new ConfigurationFileService();
		Configuration smpCfg = cfgSvc.loadYaml(new File("examples/linux-smp_2core_rwsem.yaml"));
		SimulationTrace smpTrace = SimulationEngine.execute(smpCfg);
		String smpTlCsv = SimulationCsvExporter.toTimelineCsv(smpTrace);
		String[] smpLines = smpTlCsv.trim().split("\\R");
		assertEquals(1 + smpTrace.getIntervalCount() * 2, smpLines.length,
				"2-core SMP trace must emit 2 rows per compressed interval");
		assertTrue(smpTlCsv.contains(",0,"), "Expected core 0 rows");
		assertTrue(smpTlCsv.contains(",1,"), "Expected core 1 rows");

		// 3. Process metrics CSV export (including configured deadlines)
		Configuration rtCfg = cfgSvc.loadYaml(new File("examples/realtime-nasa_mars_pathfinder_rms_pi.yaml"));
		SimulationTrace rtTrace = SimulationEngine.execute(rtCfg);
		File pmFile = tempDir.resolve("processes.csv").toFile();
		SimulationCsvExporter.exportProcessMetricsCsv(rtTrace, pmFile);
		String pmCsv = Files.readString(pmFile.toPath(), StandardCharsets.UTF_8);
		String[] pmLines = pmCsv.trim().split("\\R");
		assertEquals(1 + rtTrace.getEffectiveConfiguration().getProcesses().size(), pmLines.length);
		assertTrue(pmLines[0].startsWith("process,activation_time,execution_time,base_priority,scheduling_class,"));
		assertTrue(pmCsv.contains(",true,"), "Expected deadlineConfigured=true rows for Pathfinder scenario");

		// 4. Unsuccessful paths: null arguments
		assertThrows(IllegalArgumentException.class, () -> SimulationCsvExporter.toTimelineCsv(null));
		assertThrows(IllegalArgumentException.class, () -> SimulationCsvExporter.exportTimelineCsv(null, tlFile));
		assertThrows(IllegalArgumentException.class, () -> SimulationCsvExporter.exportTimelineCsv(customTrace, null));
		assertThrows(IllegalArgumentException.class, () -> SimulationCsvExporter.toProcessMetricsCsv(null));
		assertThrows(IllegalArgumentException.class, () -> SimulationCsvExporter.exportProcessMetricsCsv(null, pmFile));
		assertThrows(IllegalArgumentException.class, () -> SimulationCsvExporter.exportProcessMetricsCsv(customTrace, null));
	}
}
