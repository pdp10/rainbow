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
package org.rainbow.fx;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javafx.beans.binding.StringBinding;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.rainbow.data.Configuration;
import org.rainbow.data.Resource;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;
import org.rainbow.fx.util.I18n;
import org.rainbow.language.Language;

/**
 * Headless unit tests for {@link SimulationEventMatcher} and reactive {@link I18n} property
 * bindings covering nominal and invalid/null paths without requiring a display.
 */
class SimulationEventMatcherTest {

	@AfterEach
	void restoreEnglishLocale() {
		Language.setLanguage("English");
		I18n.refresh();
	}

	@Test
	void eventFiltersDetectRisingEdgesContextSwitchesAndRejectNulls() {
		SimulatedProcess p1 = new SimulatedProcess("P1", 0, 4, 5);
		SimulatedProcess p2 = new SimulatedProcess("P2", 0, 4, 10);

		State sNormal = State.builder(1).running(p1).build();
		State sSwitch = State.builder(1).running(p2).build();
		State sBoost = State.builder(1).running(p1).priorityInversion(true).build();
		State sBoostContinued = State.builder(1).running(p1).priorityInversion(true).build();
		State sDeadline = State.builder(1).running(p1).deadlineMissed(true).build();
		State sIcpp = State.builder(1).running(p1).ceilingPriorityViolation(true).build();
		State sDeadlock = State.builder(1).deadlock(true).build();

		// Null guards
		assertFalse(SimulationEventMatcher.matches(SimulationEventFilter.ANY, sNormal, null));
		assertFalse(SimulationEventMatcher.matches(null, sNormal, sSwitch));

		// ANY matches context switch, rising boost, rising deadline miss, ICPP violation, deadlock
		assertTrue(SimulationEventMatcher.matches(SimulationEventFilter.ANY, sNormal, sSwitch));
		assertFalse(SimulationEventMatcher.matches(SimulationEventFilter.ANY, sNormal, sNormal));
		assertTrue(SimulationEventMatcher.matches(SimulationEventFilter.ANY, sNormal, sBoost));
		assertFalse(SimulationEventMatcher.matches(SimulationEventFilter.ANY, sBoost, sBoostContinued));
		assertTrue(SimulationEventMatcher.matches(SimulationEventFilter.ANY, sNormal, sDeadline));
		assertTrue(SimulationEventMatcher.matches(SimulationEventFilter.ANY, sNormal, sIcpp));
		assertTrue(SimulationEventMatcher.matches(SimulationEventFilter.ANY, sNormal, sDeadlock));

		// Specific filters match only their targeted event categories
		assertTrue(SimulationEventMatcher.matches(SimulationEventFilter.PRIORITY_BOOST, sNormal, sBoost));
		assertFalse(SimulationEventMatcher.matches(SimulationEventFilter.PRIORITY_BOOST, sBoost, sBoostContinued));
		assertTrue(SimulationEventMatcher.matches(SimulationEventFilter.DEADLINE_MISS, sNormal, sDeadline));
		assertFalse(SimulationEventMatcher.matches(SimulationEventFilter.DEADLINE_MISS, sDeadline, sDeadline));
		assertTrue(SimulationEventMatcher.matches(SimulationEventFilter.ICPP_VIOLATION, sNormal, sIcpp));
		assertFalse(SimulationEventMatcher.matches(SimulationEventFilter.ICPP_VIOLATION, sNormal, sBoost));
		assertTrue(SimulationEventMatcher.matches(SimulationEventFilter.DEADLOCK, sNormal, sDeadlock));
		assertFalse(SimulationEventMatcher.matches(SimulationEventFilter.DEADLOCK, sNormal, sSwitch));

		// Every SimulationEventFilter has a non-blank localized label
		for (SimulationEventFilter filter : SimulationEventFilter.values()) {
			assertFalse(filter.toString().isBlank());
		}
	}

	@Test
	void runningSignatureYamlLookupSpeedClampingAndPolicyTooltipsHandleEdgeCases() throws Exception {
		SimulatedProcess p1 = new SimulatedProcess("Core0Job", 0, 3, 5);
		State idle = State.ofDuration(1);
		assertEquals("-", SimulationEventMatcher.runningSignature(idle));
		assertEquals("-", SimulationEventMatcher.runningSignature(null));

		State smp = State.builder(1).runningProcesses(Arrays.asList(p1, null)).build();
		assertEquals("Core0Job,-,", SimulationEventMatcher.runningSignature(smp));

		// Play interval clamping
		assertEquals(0.5, SimulationEventMatcher.clampPlayIntervalSeconds(null), 0.0001);
		assertEquals(0.5, SimulationEventMatcher.clampPlayIntervalSeconds(Double.NaN), 0.0001);
		assertEquals(0.5, SimulationEventMatcher.clampPlayIntervalSeconds(0.01), 0.0001);
		assertEquals(10.0, SimulationEventMatcher.clampPlayIntervalSeconds(42.0), 0.0001);
		assertEquals(1.25, SimulationEventMatcher.clampPlayIntervalSeconds(1.25), 0.0001);

		// YAML file drag-and-drop filter
		Path tmpDir = Files.createTempDirectory("rainbow-drop-test-");
		try {
			Path txt = Files.writeString(tmpDir.resolve("notes.txt"), "hello");
			Path yml = Files.writeString(tmpDir.resolve("scenario.YML"), "version: '2.0'\n");
			assertNull(SimulationEventMatcher.findFirstYamlFile(null));
			assertNull(SimulationEventMatcher.findFirstYamlFile(List.of(tmpDir.toFile(), txt.toFile())));
			assertEquals(yml.toFile(), SimulationEventMatcher.findFirstYamlFile(
					Arrays.asList(null, txt.toFile(), yml.toFile())));
		} finally {
			Files.walk(tmpDir)
					.sorted((a, b) -> b.compareTo(a))
					.map(Path::toFile)
					.forEach(File::delete);
		}

		// Clean Policy ComboBox tooltips (Row 1 = Policy type header, then policy description only)
		assertEquals(Language.getSchedulingPolicy(),
				SimulationEventMatcher.buildSchedulingPolicyTooltip(null, null));
		assertEquals(Language.getAssignmentPolicy(),
				SimulationEventMatcher.buildAssignmentPolicyTooltip(null, null));
		assertEquals(Language.getLockProtocol(),
				SimulationEventMatcher.buildLockProtocolTooltip(null, null));
		Configuration cfg = new Configuration(
				"First In First Out", "Round Robin", new ArrayList<SimulatedProcess>(), new ArrayList<Resource>(), 2);
		cfg.setConcurrencyProtocol(org.rainbow.data.ConcurrencyProtocol.PRIORITY_INHERITANCE);
		cfg.setCategory("Classic");
		cfg.setTitle("Demo Scenario");
		cfg.setDescription("Demonstrates Round Robin fairness.");

		String schedTip = SimulationEventMatcher.buildSchedulingPolicyTooltip(cfg, "FIFO");
		assertTrue(schedTip.startsWith(Language.getSchedulingPolicy() + "\n"));
		assertTrue(schedTip.contains("Round Robin"));
		assertFalse(schedTip.contains("Current tick"), "Scheduling tooltip must not contain Current tick");
		assertFalse(schedTip.contains("Demonstrates Round Robin fairness"),
				"Scheduling tooltip must not contain scenario description");

		String assignTip = SimulationEventMatcher.buildAssignmentPolicyTooltip(cfg, "Random");
		assertTrue(assignTip.startsWith(Language.getAssignmentPolicy() + "\n"));
		assertTrue(assignTip.contains("First In First Out"));

		String protoTip = SimulationEventMatcher.buildLockProtocolTooltip(
				cfg, org.rainbow.data.ConcurrencyProtocol.NONE);
		assertTrue(protoTip.startsWith(Language.getLockProtocol() + "\n"));
		assertTrue(protoTip.contains("Linux PI (rt_mutex)"));
		assertTrue(protoTip.contains("Priority Inheritance"));
		assertFalse(protoTip.contains("Demonstrates Round Robin fairness"));

		String descText = SimulationEventMatcher.buildConfigurationDescription(cfg, null);
		assertTrue(descText.contains("Demo Scenario"));
		assertTrue(descText.contains("Demonstrates Round Robin fairness."));
		assertTrue(SimulationEventMatcher.buildConfigurationDescription(null, null).contains("No configuration"));

		// Every AssignmentPolicyType and ConcurrencyProtocol has a non-blank description
		for (org.rainbow.scheduler.assignment.AssignmentPolicyType t
				: org.rainbow.scheduler.assignment.AssignmentPolicyType.values()) {
			assertFalse(t.getDescription().isBlank(), "Missing description for " + t);
		}
		for (org.rainbow.data.ConcurrencyProtocol p : org.rainbow.data.ConcurrencyProtocol.values()) {
			assertFalse(p.getDescription().isBlank(), "Missing description for " + p);
		}

		// Window title formatting with OS-native home-directory abbreviation and unsaved fallback
		Path fakeHome = Path.of("fake-home-alice").toAbsolutePath().normalize();
		Path homeCfgPath = fakeHome.resolve("local_software").resolve("rainbow").resolve("examples")
				.resolve("scheduler-fifo.yaml");
		String expectedRel = "~" + File.separator + "local_software" + File.separator + "rainbow"
				+ File.separator + "examples" + File.separator + "scheduler-fifo.yaml";
		assertEquals("Rainbow 5.0.6 [" + expectedRel + "]",
				SimulationEventMatcher.formatWindowTitle(
						"Rainbow 5.0.6", homeCfgPath.toFile(), "FIFO", fakeHome.toString()));
		Path otherCfgPath = Path.of("other-root-scenarios", "custom.yaml").toAbsolutePath().normalize();
		assertEquals("Rainbow 5.0.6 [" + otherCfgPath + "]",
				SimulationEventMatcher.formatWindowTitle(
						"Rainbow 5.0.6", otherCfgPath.toFile(), "Custom", fakeHome.toString()));
		assertEquals("Rainbow 5.0.6 [Generated Scenario]",
				SimulationEventMatcher.formatWindowTitle(
						"Rainbow 5.0.6", null, "Generated Scenario", fakeHome.toString()));
		assertEquals("Rainbow 4.19.29",
				SimulationEventMatcher.formatWindowTitle("Rainbow 4.19.29", null, null, fakeHome.toString()));

		// Status bar truncation
		assertEquals("", SimulationEventMatcher.truncateStatusText(null, 20));
		assertEquals("", SimulationEventMatcher.truncateStatusText("   ", 20));
		assertEquals("Short log", SimulationEventMatcher.truncateStatusText("Short log", 20));
		assertEquals("Line1 Line2", SimulationEventMatcher.truncateStatusText("Line1\nLine2", 40));
		String longMsg = "A".repeat(120);
		String truncated = SimulationEventMatcher.truncateStatusText(longMsg, 20);
		assertEquals(20, truncated.length());
		assertTrue(truncated.endsWith("\u2026"));

		// In-place Save Configuration protection and export filename helpers
		Path saveTmpDir = Files.createTempDirectory("rainbow-save-guard-");
		try {
			Path examplesSubdir = Files.createDirectories(saveTmpDir.resolve("examples"));
			Path bundledExample = Files.writeString(examplesSubdir.resolve("demo.yaml"), "version: '2.0'\n");
			Path userConfig = Files.writeString(saveTmpDir.resolve("custom.yaml"), "version: '2.0'\n");
			assertFalse(SimulationEventMatcher.canOverwriteConfigurationFile(null, false, examplesSubdir.toFile()));
			assertFalse(SimulationEventMatcher.canOverwriteConfigurationFile(
					userConfig.toFile(), true, examplesSubdir.toFile()));
			assertFalse(SimulationEventMatcher.canOverwriteConfigurationFile(
					bundledExample.toFile(), false, examplesSubdir.toFile()));
			assertTrue(SimulationEventMatcher.canOverwriteConfigurationFile(
					userConfig.toFile(), false, examplesSubdir.toFile()));

			assertEquals("custom-simulation.yaml", SimulationEventMatcher.suggestExportFileName(
					userConfig.toFile(), "-simulation", ".yaml", "rainbow"));
			assertEquals("custom-metrics.csv", SimulationEventMatcher.suggestExportFileName(
					new File("custom.YML"), "-metrics", ".csv", "rainbow"));
			assertEquals("rainbow-config.yaml", SimulationEventMatcher.suggestExportFileName(
					null, "-config", ".yaml", "rainbow"));
			assertEquals("Simulation Data (YAML)",
					SimulationEventMatcher.stripTrailingEllipsis("Simulation Data (YAML)..."));
			assertEquals("Open", SimulationEventMatcher.stripTrailingEllipsis("Open\u2026"));
			assertEquals("", SimulationEventMatcher.stripTrailingEllipsis(null));
		} finally {
			Files.walk(saveTmpDir)
					.sorted((a, b) -> b.compareTo(a))
					.map(Path::toFile)
					.forEach(File::delete);
		}

		// O(K) interval-skipping Next Event search on compressed traces
		assertEquals(0, SimulationEventMatcher.findNextEventTick(null, 0, SimulationEventFilter.ANY));
		SimulatedProcess tp1 = new SimulatedProcess("TP1", 0, 1000, 5);
		SimulatedProcess tp2 = new SimulatedProcess("TP2", 0, 200, 5);
		org.rainbow.data.SimulationTrace trace = org.rainbow.data.SimulationTrace.of(
				cfg, List.of(
						State.builder(1000).running(tp1).build(),
						State.builder(500).running(tp1).priorityInversion(true).build(),
						State.builder(200).running(tp2).deadlock(true).build()));
		assertEquals(1001, SimulationEventMatcher.findNextEventTick(trace, 0, SimulationEventFilter.ANY));
		assertEquals(1001, SimulationEventMatcher.findNextEventTick(trace, 1, SimulationEventFilter.PRIORITY_BOOST));
		assertEquals(1501, SimulationEventMatcher.findNextEventTick(trace, 1001, SimulationEventFilter.DEADLOCK));
		assertEquals(1700, SimulationEventMatcher.findNextEventTick(trace, 0, SimulationEventFilter.ICPP_VIOLATION));
		assertEquals(1700, SimulationEventMatcher.findNextEventTick(trace, 1700, SimulationEventFilter.ANY));
	}

	@Test
	void i18nReactiveBindingsUpdateLiveOnLocaleRefreshAndIgnoreNulls() {
		Language.setLanguage("English");
		I18n.refresh();
		StringBinding binding = I18n.createBinding(Language::getFile);
		StringProperty prop = new SimpleStringProperty();
		I18n.bind(prop, Language::getStatistics);

		String enFile = binding.get();
		String enStats = prop.get();
		assertFalse(enFile.isBlank());
		assertFalse(enStats.isBlank());

		assertTrue(Language.setLanguage("Italiano"));
		I18n.refresh();
		assertNotEquals(enStats, prop.get());

		// Null-safe no-ops
		assertDoesNotThrow(() -> I18n.bind(null, Language::getFile));
		assertDoesNotThrow(() -> I18n.bind(prop, null));
		assertNull(I18n.configureTooltip(null));
	}
}
