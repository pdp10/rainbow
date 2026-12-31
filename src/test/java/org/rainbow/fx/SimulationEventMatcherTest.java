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
import org.rainbow.fx.SimulationEventMatcher.EventFilter;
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

		State sNormal = new State(1);
		sNormal.setRunning(p1);

		State sSwitch = new State(1);
		sSwitch.setRunning(p2);

		State sBoost = new State(1);
		sBoost.setRunning(p1);
		sBoost.setPriorityInversion(true);

		State sBoostContinued = new State(1);
		sBoostContinued.setRunning(p1);
		sBoostContinued.setPriorityInversion(true);

		State sDeadline = new State(1);
		sDeadline.setRunning(p1);
		sDeadline.setDeadlineMissed(true);

		State sIcpp = new State(1);
		sIcpp.setRunning(p1);
		sIcpp.setCeilingPriorityViolation(true);

		State sDeadlock = new State(1);
		sDeadlock.setDeadlock(true);

		// Null guards
		assertFalse(SimulationEventMatcher.matches(EventFilter.ANY, sNormal, null));
		assertFalse(SimulationEventMatcher.matches(null, sNormal, sSwitch));

		// ANY matches context switch, rising boost, rising deadline miss, ICPP violation, deadlock
		assertTrue(SimulationEventMatcher.matches(EventFilter.ANY, sNormal, sSwitch));
		assertFalse(SimulationEventMatcher.matches(EventFilter.ANY, sNormal, sNormal));
		assertTrue(SimulationEventMatcher.matches(EventFilter.ANY, sNormal, sBoost));
		assertFalse(SimulationEventMatcher.matches(EventFilter.ANY, sBoost, sBoostContinued));
		assertTrue(SimulationEventMatcher.matches(EventFilter.ANY, sNormal, sDeadline));
		assertTrue(SimulationEventMatcher.matches(EventFilter.ANY, sNormal, sIcpp));
		assertTrue(SimulationEventMatcher.matches(EventFilter.ANY, sNormal, sDeadlock));

		// Specific filters match only their targeted event categories
		assertTrue(SimulationEventMatcher.matches(EventFilter.PRIORITY_BOOST, sNormal, sBoost));
		assertFalse(SimulationEventMatcher.matches(EventFilter.PRIORITY_BOOST, sBoost, sBoostContinued));
		assertTrue(SimulationEventMatcher.matches(EventFilter.DEADLINE_MISS, sNormal, sDeadline));
		assertFalse(SimulationEventMatcher.matches(EventFilter.DEADLINE_MISS, sDeadline, sDeadline));
		assertTrue(SimulationEventMatcher.matches(EventFilter.ICPP_VIOLATION, sNormal, sIcpp));
		assertFalse(SimulationEventMatcher.matches(EventFilter.ICPP_VIOLATION, sNormal, sBoost));
		assertTrue(SimulationEventMatcher.matches(EventFilter.DEADLOCK, sNormal, sDeadlock));
		assertFalse(SimulationEventMatcher.matches(EventFilter.DEADLOCK, sNormal, sSwitch));

		// Every EventFilter has a non-blank localized label
		for (EventFilter filter : EventFilter.values()) {
			assertFalse(filter.toString().isBlank());
		}
	}

	@Test
	void runningSignatureYamlLookupSpeedClampingAndPolicyTooltipsHandleEdgeCases() throws Exception {
		SimulatedProcess p1 = new SimulatedProcess("Core0Job", 0, 3, 5);
		State idle = new State(1);
		assertEquals("-", SimulationEventMatcher.runningSignature(idle));
		assertEquals("-", SimulationEventMatcher.runningSignature(null));

		State smp = new State(1);
		smp.setRunningProcesses(Arrays.asList(p1, null));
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

		// Policy tooltip formatting
		assertEquals(Language.getSchedulingPolicy(),
				SimulationEventMatcher.buildPolicyTooltipText(null, null, null));
		Configuration cfg = new Configuration(
				"First In First Out", "Round Robin", new ArrayList<SimulatedProcess>(), new ArrayList<Resource>(), 2);
		cfg.setCategory("Classic");
		cfg.setTitle("Demo Scenario");
		cfg.setDescription("Demonstrates Round Robin fairness.");
		String tip = SimulationEventMatcher.buildPolicyTooltipText(cfg, "FIFO", "Round Robin -> P1");
		assertTrue(tip.contains("Round Robin"));
		assertTrue(tip.contains("[Classic] Demo Scenario"));
		assertTrue(tip.contains("Demonstrates Round Robin fairness."));
		assertTrue(tip.contains("Current tick: Round Robin -> P1"));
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
