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
package org.rainbow.config;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.rainbow.data.AccessMode;
import org.rainbow.data.ConcurrencyProtocol;
import org.rainbow.data.Configuration;
import org.rainbow.data.NoPreemptiveResource;
import org.rainbow.data.Resource;
import org.rainbow.data.SchedulingClass;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.simulation.Evolution;
import org.rainbow.language.Language;
import org.rainbow.language.LanguageItem;
import org.rainbow.scheduler.*;
import org.rainbow.scheduler.assignment.*;

/**
 * Unit tests for {@link InputControl}, {@link RainbowConfig}, and {@link Language}.
 */
class ConfigurationAndValidationTest {

	@BeforeAll
	static void loadConfig() {
		RainbowConfig.setRainbowConfig();
		Language.setLanguage("English");
	}

	@AfterEach
	void restoreEnglish() {
		Language.setLanguage("English");
	}

	@Test
	void configLoadsExpectedRangesAndDefaults() {
		assertTrue(RainbowConfig.setRainbowConfig());
		assertTrue(RainbowConfig.getApplicationName().startsWith("Rainbow"));
		assertTrue(RainbowConfig.getMaxProcessesNumber() >= 1);
		assertTrue(RainbowConfig.getMaxResourcesNumber() >= 1);
		assertTrue(RainbowConfig.getMaxAccessesNumber() >= 1);
		assertTrue(RainbowConfig.getMaxActivationTime() >= 1);
		assertTrue(RainbowConfig.getMaxExecutionTime() >= 1);
		assertTrue(RainbowConfig.getMinPriority() <= RainbowConfig.getMaxPriority());
		assertTrue(RainbowConfig.getMinCeilingPriority() <= RainbowConfig.getMaxCeilingPriority());
		assertTrue(RainbowConfig.getMaxMultiplicity() >= 1);
		assertTrue(RainbowConfig.getMaxQuantum() >= 1);
		assertTrue(RainbowConfig.getMaxLevelInMFpolicies() >= 1);
		assertTrue(RainbowConfig.getMaxLengthSimulation() >= 100);
		assertEquals(48, SchedulingPolicyType.selectableDisplayNames().length);
		assertTrue(SchedulingPolicyType.icppDisplayNames().length >= 40);
		assertEquals(17, AssignmentPolicyType.displayNames().length);
	}

	@Test
	void configFactoryInstantiatesAllSchedulingAndAssignmentPolicies() {
		Configuration cfg = new Configuration(
				"First In First Out", "First In First Out",
				new ArrayList<SimulatedProcess>(), new ArrayList<Resource>(), 2);

		assertInstanceOf(FIFO.class, withSched(cfg, "First In First Out"));
		assertInstanceOf(SJF.class, withSched(cfg, "Shortest Job First"));
		assertInstanceOf(SRTF.class, withSched(cfg, "Shortest Remaining Time First"));
		assertInstanceOf(RoundRobin.class, withSched(cfg, "Round Robin"));
		assertInstanceOf(PriorityRoundRobin.class, withSched(cfg, "Priority Round Robin"));
		assertInstanceOf(PreemptiveOnPriorityRoundRobin.class,
				withSched(cfg, "Preemptive on Priority Round Robin"));
		assertInstanceOf(HPF.class, withSched(cfg, "Highest Priority First"));
		assertInstanceOf(PreemptiveHPF.class, withSched(cfg, "Preemptive Highest Priority First"));
		assertInstanceOf(HRRN.class, withSched(cfg, "Highest Remaining Ratio First"));
		assertInstanceOf(MF.class, withSched(cfg, "Multilevel Feedback"));
		assertInstanceOf(PreemptiveMF.class, withSched(cfg, "Preemptive Multilevel Feedback"));
		assertInstanceOf(MFDQ.class, withSched(cfg, "Multilevel Feedback Dynamic Quantum"));
		assertInstanceOf(PreemptiveMFDQ.class,
				withSched(cfg, "Preemptive Multilevel Feedback Dynamic Quantum"));
		assertInstanceOf(LinuxCFSScheduling.class, withSched(cfg, "Linux CFS (SCHED_OTHER)"));
		assertInstanceOf(LinuxEEVDFScheduling.class, withSched(cfg, "Linux EEVDF (SCHED_OTHER 6.6+)"));
		assertInstanceOf(LinuxRealTimeFIFO.class, withSched(cfg, "Linux SCHED_FIFO (Real-Time)"));
		assertInstanceOf(LinuxRealTimeRR.class, withSched(cfg, "Linux SCHED_RR (Real-Time)"));
		assertInstanceOf(LinuxDeadlineScheduling.class, withSched(cfg, "Linux SCHED_DEADLINE (EDF)"));
		assertInstanceOf(LinuxUnifiedScheduling.class, withSched(cfg, "Linux Unified (RT + CFS)"));
		assertInstanceOf(WindowsNTPriorityScheduling.class, withSched(cfg, "Windows NT Priority (32-Level)"));
		assertInstanceOf(Windows11ForegroundEcoQoSScheduling.class, withSched(cfg, "Windows 11 Foreground / EcoQoS"));
		assertInstanceOf(MacOSXnuTimeshareScheduling.class, withSched(cfg, "macOS XNU Mach Timeshare"));
		assertInstanceOf(MacOSQoSUnifiedScheduling.class, withSched(cfg, "macOS QoS Unified (XNU Clutch)"));
		assertInstanceOf(RateMonotonicScheduling.class, withSched(cfg, "Rate-Monotonic (RMS)"));
		assertInstanceOf(DeadlineMonotonicScheduling.class, withSched(cfg, "Deadline-Monotonic (DMS)"));
		assertInstanceOf(LeastLaxityFirstScheduling.class, withSched(cfg, "Least Laxity First (LLF)"));
		assertInstanceOf(Arinc653PartitionedScheduling.class, withSched(cfg, "ARINC 653 Partitioned (TDMA)"));
		assertInstanceOf(MixedCriticalityScheduling.class, withSched(cfg, "Mixed-Criticality FP (HI/LO)"));
		assertInstanceOf(FIFO.class, withSched(cfg, "Unknown Policy"));

		assertTrue(PolicyFactory.isTimeSharing("Round Robin"));
		assertTrue(PolicyFactory.isTimeSharing("Linux CFS (SCHED_OTHER)"));
		assertTrue(PolicyFactory.isTimeSharing("Windows NT Priority (32-Level)"));
		assertTrue(PolicyFactory.isTimeSharing("macOS QoS Unified (XNU Clutch)"));
		assertTrue(PolicyFactory.isTimeSharing("ARINC 653 Partitioned (TDMA)"));
		assertFalse(PolicyFactory.isTimeSharing("Linux SCHED_FIFO (Real-Time)"));
		assertFalse(PolicyFactory.isTimeSharing("Rate-Monotonic (RMS)"));
		assertFalse(PolicyFactory.isTimeSharing("First In First Out"));

		cfg.setAssignmentPolicy("First In First Out");
		assertInstanceOf(FIFOAssign.class, PolicyFactory.createAssignmentPolicy(cfg));
		cfg.setAssignmentPolicy("Random");
		assertInstanceOf(RandomAssign.class, PolicyFactory.createAssignmentPolicy(cfg));
		cfg.setAssignmentPolicy("Highest Priority First");
		assertInstanceOf(HPFAssign.class, PolicyFactory.createAssignmentPolicy(cfg));
		cfg.setAssignmentPolicy("CFS Fair (Lowest Executed Time)");
		assertInstanceOf(CFSAssign.class, PolicyFactory.createAssignmentPolicy(cfg));
		cfg.setAssignmentPolicy("Shortest Remaining Time First");
		assertInstanceOf(SRTFAssign.class, PolicyFactory.createAssignmentPolicy(cfg));
		cfg.setAssignmentPolicy("Reader-Preferring RW");
		assertInstanceOf(ReaderPreferringRWAssign.class, PolicyFactory.createAssignmentPolicy(cfg));
		cfg.setAssignmentPolicy("Writer-Preferring RW");
		assertInstanceOf(WriterPreferringRWAssign.class, PolicyFactory.createAssignmentPolicy(cfg));
		cfg.setAssignmentPolicy("Windows SRW Lock (Fair RW)");
		assertInstanceOf(WindowsSRWLockAssign.class, PolicyFactory.createAssignmentPolicy(cfg));
		cfg.setAssignmentPolicy("macOS os_unfair_lock (QoS)");
		assertInstanceOf(MacOSUnfairLockAssign.class, PolicyFactory.createAssignmentPolicy(cfg));
		cfg.setAssignmentPolicy("macOS XNU QoS RW Lock");
		assertInstanceOf(MacOSQoSRWAssign.class, PolicyFactory.createAssignmentPolicy(cfg));
		cfg.setAssignmentPolicy("EDF (Earliest Deadline First)");
		assertInstanceOf(EDFAssign.class, PolicyFactory.createAssignmentPolicy(cfg));
		cfg.setAssignmentPolicy("Unknown");
		assertInstanceOf(FIFOAssign.class, PolicyFactory.createAssignmentPolicy(cfg));
	}

	private static SchedulingPolicy withSched(Configuration cfg, String policyName) {
		cfg.setSchedulingPolicy(policyName);
		return PolicyFactory.createSchedulingPolicy(cfg);
	}

	@Test
	void inputControlValidatesProcessBoundsAndInvalidNumbers() {
		String maxAct = String.valueOf(RainbowConfig.getMaxActivationTime());
		String maxExec = String.valueOf(RainbowConfig.getMaxExecutionTime());
		String minPrio = String.valueOf(RainbowConfig.getMinPriority());
		String maxPrio = String.valueOf(RainbowConfig.getMaxPriority());

		assertFalse(InputControl.isProcessWrong("0", "1", minPrio));
		assertFalse(InputControl.isProcessWrong(maxAct, maxExec, maxPrio));

		assertTrue(InputControl.isProcessWrong("-1", "1", "0"));
		assertTrue(InputControl.isProcessWrong(
				String.valueOf(RainbowConfig.getMaxActivationTime() + 1), "1", "0"));
		assertTrue(InputControl.isProcessWrong("0", "0", "0"));
		assertTrue(InputControl.isProcessWrong("0",
				String.valueOf(RainbowConfig.getMaxExecutionTime() + 1), "0"));
		assertTrue(InputControl.isProcessWrong("0", "1",
				String.valueOf(RainbowConfig.getMinPriority() - 1)));
		assertTrue(InputControl.isProcessWrong("0", "1",
				String.valueOf(RainbowConfig.getMaxPriority() + 1)));
		assertTrue(InputControl.isProcessWrong("abc", "1", "0"));
	}

	@Test
	void inputControlValidatesResourcesAndAccesses() {
		String maxMult = String.valueOf(RainbowConfig.getMaxMultiplicity());
		String minCeil = String.valueOf(RainbowConfig.getMinCeilingPriority());
		String maxCeil = String.valueOf(RainbowConfig.getMaxCeilingPriority());

		assertFalse(InputControl.isPreemptiveResourceWrong("1"));
		assertFalse(InputControl.isPreemptiveResourceWrong(maxMult));
		assertTrue(InputControl.isPreemptiveResourceWrong("0"));
		assertTrue(InputControl.isPreemptiveResourceWrong(
				String.valueOf(RainbowConfig.getMaxMultiplicity() + 1)));
		assertTrue(InputControl.isPreemptiveResourceWrong("NaN"));

		assertFalse(InputControl.isNoPreemptiveResourceWrong("1", minCeil));
		assertFalse(InputControl.isNoPreemptiveResourceWrong(maxMult, maxCeil));
		assertTrue(InputControl.isNoPreemptiveResourceWrong("0", minCeil));
		assertTrue(InputControl.isNoPreemptiveResourceWrong("1",
				String.valueOf(RainbowConfig.getMinCeilingPriority() - 1)));
		assertTrue(InputControl.isNoPreemptiveResourceWrong("1",
				String.valueOf(RainbowConfig.getMaxCeilingPriority() + 1)));
		assertTrue(InputControl.isNoPreemptiveResourceWrong("1", "bad"));

		assertFalse(InputControl.isAccessWrong("0", "10", "0", "10"));
		assertFalse(InputControl.isAccessWrong("0", "10", "9", "1"));
		assertTrue(InputControl.isAccessWrong("-1", "10", "0", "1"));
		assertTrue(InputControl.isAccessWrong("0", "10", "10", "1"));
		assertTrue(InputControl.isAccessWrong("0", "10", "5", "6"));
		assertTrue(InputControl.isAccessWrong("0", "10", "5", "0"));
		assertTrue(InputControl.isAccessWrong("0", "10", "x", "1"));

		assertFalse(InputControl.isRequestTimeWrong("10", "0"));
		assertFalse(InputControl.isRequestTimeWrong("10", "9"));
		assertTrue(InputControl.isRequestTimeWrong("10", "-1"));
		assertTrue(InputControl.isRequestTimeWrong("10", "10"));
		assertTrue(InputControl.isRequestTimeWrong("0", "0"));
		assertTrue(InputControl.isRequestTimeWrong("x", "0"));

		assertFalse(InputControl.isRequestDurationWrong("10", "3", "7"));
		assertTrue(InputControl.isRequestDurationWrong("10", "3", "8"));
		assertTrue(InputControl.isRequestDurationWrong("10", "3", "0"));
		assertTrue(InputControl.isRequestDurationWrong("10", "bad", "1"));
	}

	@Test
	void inputControlAndPolicyTypesValidatePoliciesAndQuantum() {
		assertTrue(SchedulingPolicyType.isKnownDisplayName("First In First Out"));
		assertTrue(SchedulingPolicyType.isKnownDisplayName("Round Robin"));
		assertFalse(SchedulingPolicyType.isKnownDisplayName("NonExistent"));
		assertFalse(SchedulingPolicyType.isKnownDisplayName("Linux"));
		assertFalse(SchedulingPolicyType.isKnownDisplayName("Custom Policy (Python)"));

		assertTrue(AssignmentPolicyType.isKnownDisplayName("First In First Out"));
		assertTrue(AssignmentPolicyType.isKnownDisplayName("Random"));
		assertTrue(AssignmentPolicyType.isKnownDisplayName("Highest Priority First"));
		assertFalse(AssignmentPolicyType.isKnownDisplayName("NonExistent"));

		assertFalse(InputControl.isQuantumWrong("1"));
		assertFalse(InputControl.isQuantumWrong(String.valueOf(RainbowConfig.getMaxQuantum())));
		assertTrue(InputControl.isQuantumWrong("0"));
		assertTrue(InputControl.isQuantumWrong(
				String.valueOf(RainbowConfig.getMaxQuantum() + 1)));
		assertTrue(InputControl.isQuantumWrong("nope"));
	}

	@Test
	void languageLoadsAll27TranslationsAndFallsBackGracefully() {
		LanguageItem[] languages = Language.getLanguages();
		assertEquals(27, languages.length);

		for (LanguageItem item : languages) {
			assertTrue(Language.setLanguage(item.getName()),
					"Failed to load language: " + item.getName() + " -> " + item.getFileName());
			assertNotNull(Language.getFile());
			assertFalse(Language.getFile().isEmpty());
			assertNotNull(Language.getThroughput());
			assertFalse(Language.getThroughput().isEmpty());
			assertNotNull(Language.getPlaySpeed());
			assertFalse(Language.getPlaySpeed().isEmpty());
			assertNotNull(Language.getLockProtocol());
			assertFalse(Language.getLockProtocol().isEmpty());
			assertNotNull(Language.getCpuCores());
			assertFalse(Language.getCpuCores().isEmpty());
			assertNotNull(Language.getDeadline());
			assertFalse(Language.getDeadline().isEmpty());
			assertNotNull(Language.getComparePolicies());
			assertFalse(Language.getComparePolicies().isEmpty());
			assertNotNull(Language.getOpenExample());
			assertFalse(Language.getOpenExample().isEmpty());
			assertNotNull(Language.getBrowseExamples());
			assertFalse(Language.getBrowseExamples().isEmpty());
			assertNotNull(Language.getConfigurationFile());
			assertFalse(Language.getConfigurationFile().isEmpty());
			assertNotNull(Language.getRainbowYamlFiles());
			assertFalse(Language.getRainbowYamlFiles().isEmpty());
			assertNotNull(Language.getSaveConfiguration());
			assertFalse(Language.getSaveConfiguration().isEmpty());
			assertNotNull(Language.getSaveConfigurationAs());
			assertFalse(Language.getSaveConfigurationAs().isEmpty());
			assertNotNull(Language.getExportMenu());
			assertFalse(Language.getExportMenu().isEmpty());
			assertNotNull(Language.getExportYamlOutput());
			assertFalse(Language.getExportYamlOutput().isEmpty());
			assertNotNull(Language.getExportCsvOutput());
			assertFalse(Language.getExportCsvOutput().isEmpty());
			assertNotNull(Language.getExportProcessMetricsCsv());
			assertFalse(Language.getExportProcessMetricsCsv().isEmpty());
			assertNotNull(Language.getLoadYamlOutput());
			assertFalse(Language.getLoadYamlOutput().isEmpty());
			assertNotNull(Language.getExportMarkdownShort());
			assertFalse(Language.getExportMarkdownShort().isEmpty());
			assertNotNull(Language.getUserManual());
			assertFalse(Language.getUserManual().isEmpty());
			assertNotNull(Language.getTicksUnit());
			assertFalse(Language.getTicksUnit().isEmpty());
			assertNotNull(Language.getCoreLanes());
			assertFalse(Language.getCoreLanes().isEmpty());
			assertNotNull(Language.getSystemTheme());
			assertFalse(Language.getSystemTheme().isEmpty());
			assertNotNull(Language.getColorblindPalette());
			assertFalse(Language.getColorblindPalette().isEmpty());
			assertNotNull(Language.getExportCsvShort());
			assertFalse(Language.getExportCsvShort().isEmpty());
			assertNotNull(Language.getExportGanttPng());
			assertFalse(Language.getExportGanttPng().isEmpty());
			assertNotNull(Language.getYamlEditor());
			assertFalse(Language.getYamlEditor().isEmpty());
			assertNotNull(Language.getChooseLanguage());
			assertFalse(Language.getChooseLanguage().isEmpty());
			assertNotNull(Language.getWindowsExamples());
			assertFalse(Language.getWindowsExamples().isEmpty());
			assertNotNull(Language.getMacosExamples());
			assertFalse(Language.getMacosExamples().isEmpty());
			assertNotNull(Language.getFreebsdExamples());
			assertFalse(Language.getFreebsdExamples().isEmpty());
			assertNotNull(Language.getMinixExamples());
			assertFalse(Language.getMinixExamples().isEmpty());
			assertNotNull(Language.getRealtimeExamples());
			assertFalse(Language.getRealtimeExamples().isEmpty());
			assertNotNull(Language.getResourceExamples());
			assertFalse(Language.getResourceExamples().isEmpty());
			assertNotNull(Language.getIcppExamples());
			assertFalse(Language.getIcppExamples().isEmpty());
			if ("Esperanto".equals(item.getName()) || "Italian".equals(item.getName())
					|| "Japanese".equals(item.getName()) || "Arabic".equals(item.getName())) {
				assertNotEquals("Interval (s)", Language.getPlaySpeed(),
						"Expected localized playSpeed for " + item.getName());
				assertNotEquals("Compare Policies...", Language.getComparePolicies(),
						"Expected localized comparePolicies for " + item.getName());
			}
			assertNotNull(item.getDisplayName());
			assertFalse(item.getDisplayName().isEmpty());
		}

		// Unknown or null language falls back to default (index 0) and returns false
		assertFalse(Language.setLanguage("NonExistentLanguage"));
		assertFalse(Language.setLanguage(null));
		assertNotNull(Language.getFile());
		assertEquals("Throughput", Language.getThroughput());
	}

	@Test
	void configurationFileServiceLoadsAllExamplesAndRoundTripsYaml() throws Exception {
		org.rainbow.io.ConfigurationFileService svc = new org.rainbow.io.ConfigurationFileService();
		java.io.File examplesDir = new java.io.File("examples");
		java.io.File[] files = examplesDir.listFiles((d, n) -> n.endsWith(".yaml"));
		assertNotNull(files);
		assertEquals(91, files.length);

		for (java.io.File f : files) {
			Configuration loaded = svc.loadYaml(f);
			assertNotNull(loaded, "Loaded null for " + f.getName());
			assertFalse(loaded.getProcesses().isEmpty(), "No processes in " + f.getName());
		}

		Configuration sample = svc.loadYaml(new java.io.File(examplesDir, "perf-high_contention_60_tasks_20_locks.yaml"));
		java.nio.file.Path tmpYaml = java.nio.file.Files.createTempFile("rainbow-roundtrip", ".yaml");
		try {
			svc.saveYaml(sample, tmpYaml.toFile());
			Configuration reloaded = svc.loadYaml(tmpYaml.toFile());
			assertEquals(sample.getSchedulingPolicy(), reloaded.getSchedulingPolicy());
			assertEquals(sample.getAssignmentPolicy(), reloaded.getAssignmentPolicy());
			assertEquals(sample.getProcesses().size(), reloaded.getProcesses().size());
			assertEquals(sample.getResources().size(), reloaded.getResources().size());

			String yamlText = svc.toYamlString(sample);
			Configuration parsedInline = svc.fromYamlString(yamlText);
			assertEquals(sample.getProcesses().size(), parsedInline.getProcesses().size());
			assertThrows(java.io.IOException.class, () -> svc.fromYamlString(""));
			assertThrows(IllegalArgumentException.class, () -> svc.saveYaml(null, tmpYaml.toFile()));
		} finally {
			java.nio.file.Files.deleteIfExists(tmpYaml);
		}
	}

	@Test
	void nullInputsToValidationAndConfigFactoriesAreHandledSafely() {
		assertFalse(SchedulingPolicyType.isKnownDisplayName(null));
		assertFalse(AssignmentPolicyType.isKnownDisplayName(null));
		assertEquals(SchedulingPolicyType.FIFO, SchedulingPolicyType.fromName(null));
		assertEquals(AssignmentPolicyType.FIFO, AssignmentPolicyType.fromName(null));

		assertInstanceOf(FIFO.class, PolicyFactory.createSchedulingPolicy(null));
		assertInstanceOf(FIFOAssign.class, PolicyFactory.createAssignmentPolicy(null));

		Configuration nullPolicies = new Configuration(
				null, null, new ArrayList<>(), new ArrayList<>());
		assertInstanceOf(FIFO.class, PolicyFactory.createSchedulingPolicy(nullPolicies));
		assertInstanceOf(FIFOAssign.class, PolicyFactory.createAssignmentPolicy(nullPolicies));

		// Exercise every SystemBounds invalid field check (unsuccessful paths)
		assertEquals("max_number_processes",
				new SystemBounds(0, 100, 100, 10, 10, -50, 50, 0, 99, 10, 10, 5, 15000).findFirstInvalidField());
		assertEquals("max_number_resources",
				new SystemBounds(10, 0, 100, 10, 10, -50, 50, 0, 99, 10, 10, 5, 15000).findFirstInvalidField());
		assertEquals("max_number_accesses",
				new SystemBounds(10, 10, 0, 10, 10, -50, 50, 0, 99, 10, 10, 5, 15000).findFirstInvalidField());
		assertEquals("max_activation_time",
				new SystemBounds(10, 10, 10, 0, 10, -50, 50, 0, 99, 10, 10, 5, 15000).findFirstInvalidField());
		assertEquals("max_execution_time",
				new SystemBounds(10, 10, 10, 10, 0, -50, 50, 0, 99, 10, 10, 5, 15000).findFirstInvalidField());
		assertEquals("min_priority",
				new SystemBounds(10, 10, 10, 10, 10, 1, 50, 0, 99, 10, 10, 5, 15000).findFirstInvalidField());
		assertEquals("max_priority",
				new SystemBounds(10, 10, 10, 10, 10, -50, 0, 0, 99, 10, 10, 5, 15000).findFirstInvalidField());
		assertEquals("min_ceiling_priority",
				new SystemBounds(10, 10, 10, 10, 10, -50, 50, 1, 99, 10, 10, 5, 15000).findFirstInvalidField());
		assertEquals("max_ceiling_priority",
				new SystemBounds(10, 10, 10, 10, 10, -50, 50, 0, 0, 10, 10, 5, 15000).findFirstInvalidField());
		assertEquals("max_multiplicity",
				new SystemBounds(10, 10, 10, 10, 10, -50, 50, 0, 99, 0, 10, 5, 15000).findFirstInvalidField());
		assertEquals("max_quantum",
				new SystemBounds(10, 10, 10, 10, 10, -50, 50, 0, 99, 10, 0, 5, 15000).findFirstInvalidField());
		assertEquals("number_levels_MF_policies",
				new SystemBounds(10, 10, 10, 10, 10, -50, 50, 0, 99, 10, 10, 0, 15000).findFirstInvalidField());
		assertEquals("max_activation_time",
				new SystemBounds(10, 10, 10, SystemBounds.MAX_ACTIVATION_TIME_LIMIT + 1, 10, -50, 50, 0, 99, 10, 10, 5, 1_000_000)
						.findFirstInvalidField());
		assertEquals("max_execution_time",
				new SystemBounds(10, 10, 10, 10, SystemBounds.MAX_EXECUTION_TIME_LIMIT + 1, -50, 50, 0, 99, 10, 10, 5, 1_000_000)
						.findFirstInvalidField());
		assertEquals("max_length_simulation",
				new SystemBounds(10, 10, 10, 10, 10, -50, 50, 0, 99, 10, 10, 5, 0).findFirstInvalidField());
		assertEquals("max_length_simulation",
				new SystemBounds(10, 10, 10, 10, 10, -50, 50, 0, 99, 10, 10, 5, 1_000_001).findFirstInvalidField());
		assertNull(new SystemBounds(
				10, 10, 10, SystemBounds.MAX_ACTIVATION_TIME_LIMIT, SystemBounds.MAX_EXECUTION_TIME_LIMIT,
				-50, 50, 0, 99, 10, 10, 5, 1_000_000).findFirstInvalidField());
		assertEquals(1_000_000, SystemBounds.DEFAULT_MAX_LENGTH_SIMULATION);
		assertNull(SystemBounds.defaults().findFirstInvalidField());

		// Verify cleaned-up English File menu labels and ER003 1M tick message
		Language.setLanguage("English");
		assertEquals("New Configuration...", Language.getNewConfiguration());
		assertEquals("Examples", Language.getOpenExample());
		assertEquals("Browse Examples...", Language.getBrowseExamples());
		assertEquals("Save Configuration", Language.getSaveConfiguration());
		assertEquals("Save Configuration As...", Language.getSaveConfigurationAs());
		assertEquals("Export", Language.getExportMenu());
		assertEquals("Simulation Data (YAML)...", Language.getExportYamlOutput());
		assertEquals("Timeline Data (CSV)...", Language.getExportCsvOutput());
		assertEquals("Process Metrics (CSV)...", Language.getExportProcessMetricsCsv());
		assertEquals("Workspace Screenshot (PNG)...", Language.getExportGanttPng());
		assertEquals("Rainbow YAML (*.yaml, *.yml)", Language.getRainbowYamlFiles());
		assertEquals("Load Simulation Data (YAML)", Language.getLoadYamlOutput());
		assertTrue(Language.getER003().contains("1000000"));

		// RainbowConfig saveConfiguration rejects invalid bounds without corrupting defaults
		assertTrue(RainbowConfig.saveConfiguration("Bad", 0, 10, 10, 10, 10, -10, 10, 0, 10, 5, 5, 5));
		assertEquals("max_number_processes", RainbowConfig.getLastErrorField());
		assertTrue(RainbowConfig.setRainbowConfig());
	}

	@Test
	void schemaV2MetadataProtocolClassDeadlineAndAccessModeRoundTrip() throws Exception {
		NoPreemptiveResource res = new NoPreemptiveResource("Lock", 1, 20);
		SimulatedProcess p = new SimulatedProcess("Worker", 0, 6, 15);
		p.setSchedulingClass(SchedulingClass.FIFO);
		p.setRelativeDeadline(10);
		p.setPeriod(20);
		p.setRuntimeBudget(4);
		assertTrue(p.addNewAccessRequest(res, 1, 2, AccessMode.SHARED));

		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		procs.add(p);
		ArrayList<Resource> resources = new ArrayList<>();
		resources.add(res);

		Configuration cfg = new Configuration(
				"Writer-Preferring RW", "Linux Unified (RT + CFS)", procs, resources, 2);
		cfg.setConcurrencyProtocol(ConcurrencyProtocol.PRIORITY_INHERITANCE);
		cfg.setCpuCores(4);
		cfg.setPeriodicHorizon(30);
		cfg.setTitle("Schema v2 Test");
		cfg.setCategory("Verification");
		cfg.setDescription("Round-trip test for Linux v2.0 schema fields");

		org.rainbow.io.ConfigurationFileService svc = new org.rainbow.io.ConfigurationFileService();
		java.nio.file.Path tmpYaml = java.nio.file.Files.createTempFile("rainbow-v2-", ".yaml");
		try {
			svc.saveYaml(cfg, tmpYaml.toFile());
			Configuration reloaded = svc.loadYaml(tmpYaml.toFile());
			assertEquals(ConcurrencyProtocol.PRIORITY_INHERITANCE, reloaded.getConcurrencyProtocol());
			assertEquals(4, reloaded.getCpuCores());
			assertEquals(30, reloaded.getPeriodicHorizon());
			assertEquals("Schema v2 Test", reloaded.getTitle());
			assertEquals("Verification", reloaded.getCategory());
			assertEquals("Round-trip test for Linux v2.0 schema fields", reloaded.getDescription());

			SimulatedProcess rp = reloaded.getProcesses().get(0);
			assertEquals(SchedulingClass.FIFO, rp.getSchedulingClass());
			assertEquals(10, rp.getRelativeDeadline());
			assertEquals(20, rp.getPeriod());
			assertEquals(4, rp.getRuntimeBudget());
			assertEquals(AccessMode.SHARED, rp.getAccessesList().get(0).getMode());
		} finally {
			java.nio.file.Files.deleteIfExists(tmpYaml);
		}

		// Verify strict YAML schema rejection for unknown keys and invalid versions
		java.nio.file.Path badYaml = java.nio.file.Files.createTempFile("rainbow-bad-", ".yaml");
		try {
			java.nio.file.Files.writeString(badYaml, """
					version: "2.0"
					schedulingPolicy: "First In First Out"
					assignmentPolicy: "First In First Out"
					timeSlice: 2
					unexpectedField: true
					processes:
					  - name: P1
					    activationTime: 0
					    executionTime: 3
					    basePriority: 0
					""");
			assertThrows(java.io.IOException.class, () -> svc.loadYaml(badYaml.toFile()));

			java.nio.file.Files.writeString(badYaml, """
					version: "1.0"
					schedulingPolicy: "First In First Out"
					assignmentPolicy: "First In First Out"
					timeSlice: 2
					processes:
					  - name: P1
					    activationTime: 0
					    executionTime: 3
					    basePriority: 0
					""");
			assertThrows(java.io.IOException.class, () -> svc.loadYaml(badYaml.toFile()));
		} finally {
			java.nio.file.Files.deleteIfExists(badYaml);
		}
	}

	@Test
	void allNewLinuxRealWorldExamplesExecuteCleanlyWithoutDeadlockAndCompareVariants() throws Exception {
		org.rainbow.io.ConfigurationFileService svc = new org.rainbow.io.ConfigurationFileService();
		java.io.File examplesDir = new java.io.File("examples");
		java.io.File[] linuxFiles = examplesDir.listFiles((d, n) -> n.startsWith("linux-") && n.endsWith(".yaml"));
		assertNotNull(linuxFiles);
		assertEquals(12, linuxFiles.length);

		for (java.io.File f : linuxFiles) {
			Configuration cfg = svc.loadYaml(f);
			Evolution evo = new Evolution(cfg);
			assertTrue(evo.getDuration() > 0, "Expected non-zero duration for " + f.getName());
			evo.start();
			org.rainbow.data.State last = null;
			while (true) {
				org.rainbow.data.State next = evo.forward();
				if (next == null) {
					break;
				}
				last = next;
			}
			assertNotNull(last, "No states produced for " + f.getName());
			assertFalse(last.isDeadlock(), "Unexpected deadlock in " + f.getName());
			assertEquals(evo.getEffectiveConfiguration().getProcesses().size(), last.getTerminated().size(),
					"Not all processes terminated in " + f.getName());
		}

		// Verify contextSwitchCost, migrationCost, and cpuAffinity YAML v2 round-trip + comparator exports
		Configuration smpAffinityCfg = svc.loadYaml(
				new java.io.File(examplesDir, "linux-smp_cpu_affinity_pinning.yaml"));
		assertEquals(1, smpAffinityCfg.getContextSwitchCost());
		assertEquals(2, smpAffinityCfg.getMigrationCost());
		assertEquals(java.util.List.of(0), smpAffinityCfg.getProcesses().get(0).getCpuAffinity());
		assertEquals(java.util.List.of(2, 3), smpAffinityCfg.getProcesses().get(2).getCpuAffinity());

		String roundTrippedYaml = svc.toYamlString(smpAffinityCfg);
		Configuration reparsedAffinity = svc.fromYamlString(roundTrippedYaml);
		assertEquals(1, reparsedAffinity.getContextSwitchCost());
		assertEquals(2, reparsedAffinity.getMigrationCost());
		assertEquals(java.util.List.of(0), reparsedAffinity.getProcesses().get(0).getCpuAffinity());

		var smpRows = org.rainbow.simulation.PolicyComparator.evaluateVariants(
				svc.loadYaml(new java.io.File(examplesDir, "linux-rt_mutex_priority_inversion_pi.yaml")),
				org.rainbow.simulation.ComparisonMode.SMP_SCALING);
		assertEquals(4, smpRows.size());
		String csvReport = org.rainbow.simulation.PolicyComparator.toCsv(
				org.rainbow.simulation.ComparisonMode.SMP_SCALING, smpRows);
		assertTrue(csvReport.contains("Variant,Ticks,Deadlock"));
		String mdReport = org.rainbow.simulation.PolicyComparator.toMarkdown(
				org.rainbow.simulation.ComparisonMode.SMP_SCALING, smpRows);
		assertTrue(mdReport.contains("| Variant | Ticks |"));

		var protoRows = org.rainbow.simulation.PolicyComparator.evaluateVariants(
				svc.loadYaml(new java.io.File(examplesDir, "linux-rt_mutex_priority_inversion_pi.yaml")),
				org.rainbow.simulation.ComparisonMode.LOCK_PROTOCOLS);
		assertEquals(6, protoRows.size());
	}

	@Test
	void allWindowsMacosAndRealtimeExamplesExecuteCleanlyAndRoundTrip() throws Exception {
		org.rainbow.io.ConfigurationFileService svc = new org.rainbow.io.ConfigurationFileService();
		java.io.File examplesDir = new java.io.File("examples");

		String[] prefixes = { "windows-", "macos-", "freebsd-", "minix-", "realtime-", "ai-" };
		for (String prefix : prefixes) {
			java.io.File[] suiteFiles = examplesDir.listFiles((d, n) -> n.startsWith(prefix) && n.endsWith(".yaml"));
			assertNotNull(suiteFiles);
			int expectedCount = switch (prefix) {
			case "freebsd-", "minix-" -> 2;
			case "realtime-" -> 8;
			case "ai-" -> 6;
			default -> 5;
			};
			assertEquals(expectedCount, suiteFiles.length, "Expected " + expectedCount + " example scenarios for prefix " + prefix);

			for (java.io.File f : suiteFiles) {
				Configuration cfg = svc.loadYaml(f);
				// Verify YAML round-trip preserves all v2.0 fields cleanly
				Configuration reparsed = svc.fromYamlString(svc.toYamlString(cfg));
				assertEquals(cfg.getSchedulingPolicy(), reparsed.getSchedulingPolicy());
				assertEquals(cfg.getAssignmentPolicy(), reparsed.getAssignmentPolicy());
				assertEquals(cfg.getConcurrencyProtocol(), reparsed.getConcurrencyProtocol());

				Evolution evo = new Evolution(cfg);
				assertTrue(evo.getDuration() > 0, "Expected non-zero duration for " + f.getName());
				evo.start();
				org.rainbow.data.State last = null;
				while (true) {
					org.rainbow.data.State next = evo.forward();
					if (next == null) {
						break;
					}
					last = next;
				}
				assertNotNull(last, "No states produced for " + f.getName());
				assertFalse(last.isDeadlock(), "Unexpected deadlock in " + f.getName());
				assertEquals(evo.getEffectiveConfiguration().getProcesses().size(), last.getTerminated().size(),
						"Not all processes terminated in " + f.getName());
			}
		}

		// Verify Compare Policies across all 48 CPU policies and all 17 assignment policies
		Configuration benchBase = svc.loadYaml(
				new java.io.File(examplesDir, "realtime-satellite_edf_srp_attitude.yaml"));
		var cpuRows = org.rainbow.simulation.PolicyComparator.evaluateVariants(
				benchBase, org.rainbow.simulation.ComparisonMode.CPU_POLICIES);
		assertEquals(48, cpuRows.size());
		for (var row : cpuRows) {
			assertFalse(row.deadlock(), "Unexpected deadlock in CPU comparison for " + row.variant());
			assertTrue(row.ticks() > 0, "Expected positive ticks for " + row.variant());
		}
		var assignRows = org.rainbow.simulation.PolicyComparator.evaluateVariants(
				benchBase, org.rainbow.simulation.ComparisonMode.ASSIGNMENT_POLICIES);
		assertEquals(17, assignRows.size());
		for (var row : assignRows) {
			assertFalse(row.deadlock(), "Unexpected deadlock in assignment comparison for " + row.variant());
		}
	}

	@Test
	void uiSettingsResolvesPlatformPathsPersistsJsonAndHandlesCorruptOrMissingFiles() throws Exception {
		// Platform-specific default unified config.yaml paths & legacy settings.json paths
		java.nio.file.Path linuxPath = UiSettings.resolveSettingsPath("Linux", "/home/alice", null);
		assertEquals(java.nio.file.Paths.get("/home/alice", ".local", "rainbow", "config.yaml"), linuxPath);
		assertEquals(java.nio.file.Paths.get("/home/alice", ".local", "rainbow", "settings.json"),
				UiSettings.resolveLegacyJsonPath("Linux", "/home/alice", null));

		java.nio.file.Path macPath = UiSettings.resolveSettingsPath("Mac OS X", "/Users/alice", null);
		assertEquals(java.nio.file.Paths.get("/Users/alice", "Library", "Application Support", "Rainbow", "config.yaml"), macPath);

		java.nio.file.Path winPath = UiSettings.resolveSettingsPath("Windows 11", "C:/Users/alice", "C:/Users/alice/AppData/Roaming");
		assertEquals(java.nio.file.Paths.get("C:/Users/alice/AppData/Roaming", "Rainbow", "config.yaml"), winPath);

		java.nio.file.Path winFallback = UiSettings.resolveSettingsPath("Windows 11", "/home/win", null);
		assertEquals(java.nio.file.Paths.get("/home/win", "AppData", "Roaming", "Rainbow", "config.yaml"), winFallback);

		// Happy path: save & reload all visualization settings cleanly
		java.nio.file.Path tmpSettings = java.nio.file.Files.createTempFile("rainbow-ui-settings-", ".json");
		try {
			UiSettings custom = new UiSettings();
			custom.setPolicyBarVisible(false);
			custom.setWindowWidth(1440);
			custom.setWindowHeight(900);
			custom.setGanttShowReadyOverlay(false);
			custom.setGanttShowBlockedOverlay(true);
			custom.setGanttShowDeadlines(false);
			custom.setGanttShowTickCursor(false);
			custom.setGanttShowGridLines(false);
			custom.setGanttShowBlockLabels(false);
			custom.setGanttRowDensity(RowDensity.SPACIOUS);
			custom.setGanttZoom(1.75);
			custom.setRagViewMode(RagViewMode.GRAPH);
			custom.setRagHideUninvolvedProcesses(false);
			custom.setRagShowPriorityBadges(false);
			custom.setRagShowAccessModes(false);
			custom.setRagShowResourceMeta(false);
			custom.setStatsColumnPreset(StatsColumnPreset.REALTIME);
			custom.setStatsShowWaitSeries(false);
			custom.setStatsShowResponseSeries(true);
			custom.setStatsShowTurnaroundSeries(false);
			custom.setEventLogHideIdleTicks(true);
			custom.setEventLogAutoFollow(false);
			custom.save(tmpSettings);

			UiSettings loaded = UiSettings.load(tmpSettings);
			assertFalse(loaded.isPolicyBarVisible());
			assertEquals(1440.0, loaded.getWindowWidth(), 0.1);
			assertEquals(900.0, loaded.getWindowHeight(), 0.1);
			assertFalse(loaded.isGanttShowReadyOverlay());
			assertTrue(loaded.isGanttShowBlockedOverlay());
			assertFalse(loaded.isGanttShowDeadlines());
			assertFalse(loaded.isGanttShowTickCursor());
			assertFalse(loaded.isGanttShowGridLines());
			assertFalse(loaded.isGanttShowBlockLabels());
			assertEquals(RowDensity.SPACIOUS, loaded.getGanttRowDensity());
			assertEquals(1.75, loaded.getGanttZoom(), 0.01);
			assertEquals(RagViewMode.GRAPH, loaded.getRagViewMode());
			assertFalse(loaded.isRagHideUninvolvedProcesses());
			assertFalse(loaded.isRagShowPriorityBadges());
			assertFalse(loaded.isRagShowAccessModes());
			assertFalse(loaded.isRagShowResourceMeta());
			assertEquals(StatsColumnPreset.REALTIME, loaded.getStatsColumnPreset());
			assertFalse(loaded.isStatsShowWaitSeries());
			assertTrue(loaded.isStatsShowResponseSeries());
			assertFalse(loaded.isStatsShowTurnaroundSeries());
			assertTrue(loaded.isEventLogHideIdleTicks());
			assertFalse(loaded.isEventLogAutoFollow());

			// Unsuccessful paths: corrupt JSON and out-of-range/unknown tokens fall back safely
			java.nio.file.Files.writeString(tmpSettings, "{ broken json !!!");
			UiSettings fallback = UiSettings.load(tmpSettings);
			assertTrue(fallback.isPolicyBarVisible());
			assertEquals(RowDensity.NORMAL, fallback.getGanttRowDensity());

			java.nio.file.Files.writeString(tmpSettings,
					"{\"version\": \"1.0\", \"ragViewMode\": \"GRAPH\", \"ragHideUninvolvedProcesses\": false}");
			UiSettings migrated = UiSettings.load(tmpSettings);
			assertEquals(RagViewMode.CARDS, migrated.getRagViewMode());
			assertTrue(migrated.isRagHideUninvolvedProcesses());

			java.nio.file.Files.writeString(tmpSettings,
					"{\"version\": \"1.2\", \"ganttZoom\": 99.0, \"ganttRowDensity\": \"UNKNOWN\", \"ragViewMode\": \"NOPE\", \"statsColumnPreset\": \"BOGUS\", \"windowWidth\": 100}");
			UiSettings clamped = UiSettings.load(tmpSettings);
			assertEquals(2.5, clamped.getGanttZoom(), 0.001);
			assertEquals(960.0, clamped.getWindowWidth(), 0.001);
			assertEquals(RowDensity.NORMAL, clamped.getGanttRowDensity());
			assertEquals(RagViewMode.CARDS, clamped.getRagViewMode());
			assertEquals(StatsColumnPreset.FULL, clamped.getStatsColumnPreset());
		} finally {
			java.nio.file.Files.deleteIfExists(tmpSettings);
		}

		// Missing file and null paths handled cleanly
		UiSettings missing = UiSettings.load(java.nio.file.Paths.get("/nonexistent/rainbow/settings.json"));
		assertTrue(missing.isGanttShowDeadlines());
		assertThrows(IllegalArgumentException.class, () -> missing.save(null));

		// Top-level UI preference enum parsers cover valid, blank, null, and unknown inputs
		assertEquals(RowDensity.COMPACT, RowDensity.fromName("compact"));
		assertEquals(20.0, RowDensity.COMPACT.rowHeight(), 0.001);
		assertEquals(RowDensity.NORMAL, RowDensity.fromName(null));
		assertEquals(RowDensity.NORMAL, RowDensity.fromName("   "));
		assertEquals(RowDensity.NORMAL, RowDensity.fromName("invalid"));

		assertEquals(StatsColumnPreset.BASIC, StatsColumnPreset.fromName("basic"));
		assertEquals(StatsColumnPreset.FULL, StatsColumnPreset.fromName(null));
		assertEquals(StatsColumnPreset.FULL, StatsColumnPreset.fromName("invalid"));

		assertEquals(RagViewMode.GRAPH, RagViewMode.fromName("graph"));
		assertEquals(RagViewMode.CARDS, RagViewMode.fromName(null));
		assertEquals(RagViewMode.CARDS, RagViewMode.fromName("invalid"));

		assertEquals(StatsDefaultTab.SUMMARY, StatsDefaultTab.fromName("summary"));
		assertEquals(StatsDefaultTab.INSIGHTS, StatsDefaultTab.fromName("INSIGHTS"));
		assertEquals(StatsDefaultTab.AUTO_ON_ALERTS, StatsDefaultTab.fromName(null));
		assertEquals(StatsDefaultTab.AUTO_ON_ALERTS, StatsDefaultTab.fromName(" "));
		assertEquals(StatsDefaultTab.AUTO_ON_ALERTS, StatsDefaultTab.fromName("unknown"));
		assertFalse(StatsDefaultTab.AUTO_ON_ALERTS.toString().isBlank());
	}

	@Test
	void unifiedUserConfigPersistsBoundsUiMigratesLegacyJsonAndSeparatesUserFromBundledDirectories() throws Exception {
		java.nio.file.Path tmpDir = java.nio.file.Files.createTempDirectory("rainbow-unified-cfg-");
		java.nio.file.Path userWorkDir = java.nio.file.Files.createDirectories(tmpDir.resolve("my-scenarios"));
		java.nio.file.Path userConfig = tmpDir.resolve("config.yaml");
		java.nio.file.Path legacyJson = tmpDir.resolve("settings.json");
		java.nio.file.Path bundledConfig = java.nio.file.Paths.get("config/config.yaml");
		String bundledBefore = java.nio.file.Files.readString(bundledConfig);

		try {
			// 1. Write a legacy settings.json and verify RainbowConfig migrates it when config.yaml does not yet exist
			UiSettings legacy = new UiSettings();
			legacy.setPolicyBarVisible(false);
			legacy.setGanttRowDensity(RowDensity.COMPACT);
			legacy.setEventLogHideIdleTicks(true);
			legacy.save(legacyJson);

			RainbowConfig.setUserConfigPathOverride(userConfig);
			assertTrue(RainbowConfig.setRainbowConfig());
			UiSettings migrated = RainbowConfig.getUiSettings();
			assertFalse(migrated.isPolicyBarVisible());
			assertEquals(RowDensity.COMPACT, migrated.getGanttRowDensity());
			assertTrue(migrated.isEventLogHideIdleTicks());

			// 2. Save full unified preferences (bounds + appearance + UI sections) to user config.yaml
			SystemBounds customBounds = new SystemBounds(
					2500, 1500, 20000, 500000, 500000,
					-40, 40, -10, 80, 64, 250, 8,
					SystemBounds.DEFAULT_MAX_LENGTH_SIMULATION);
			UiSettings customUi = new UiSettings();
			customUi.setLastDirectory(userWorkDir.toString());
			customUi.setPolicyBarVisible(false);
			customUi.setGanttShowHandoffs(false);
			customUi.setGanttRowDensity(RowDensity.SPACIOUS);
			customUi.setGanttAutoHeatmapProcesses(250);
			customUi.setGanttAutoHeatmapTicks(25_000);
			customUi.setRagViewMode(RagViewMode.GRAPH);
			customUi.setRagAutoProfilerResources(75);
			customUi.setStatsColumnPreset(StatsColumnPreset.REALTIME);
			customUi.setStatsDefaultTab(StatsDefaultTab.INSIGHTS);
			customUi.setEventLogAutoFollow(false);

			assertNull(RainbowConfig.saveAllPreferences(customBounds, "Italian", "Dark", true, customUi));
			assertTrue(java.nio.file.Files.isRegularFile(userConfig));

			// Reload from disk and verify every field round-trips cleanly from unified YAML
			assertTrue(RainbowConfig.setRainbowConfig());
			assertEquals(2500, RainbowConfig.getMaxProcessesNumber());
			assertEquals(1500, RainbowConfig.getMaxResourcesNumber());
			assertEquals(250, RainbowConfig.getMaxQuantum());
			assertEquals("Italian", RainbowConfig.getLanguage());
			assertEquals("Dark", RainbowConfig.getTheme());
			assertTrue(RainbowConfig.isColorblindPalette());

			UiSettings reloadedUi = RainbowConfig.getUiSettings();
			assertEquals(userWorkDir.toString(), reloadedUi.getLastDirectory());
			assertFalse(reloadedUi.isPolicyBarVisible());
			assertFalse(reloadedUi.isGanttShowHandoffs());
			assertEquals(RowDensity.SPACIOUS, reloadedUi.getGanttRowDensity());
			assertEquals(250, reloadedUi.getGanttAutoHeatmapProcesses());
			assertEquals(25_000, reloadedUi.getGanttAutoHeatmapTicks());
			assertEquals(RagViewMode.GRAPH, reloadedUi.getRagViewMode());
			assertEquals(75, reloadedUi.getRagAutoProfilerResources());

			// Stale versioned application_name in user config.yaml auto-upgrades to current version
			String staleYaml = java.nio.file.Files.readString(userConfig)
					.replace(RainbowConfig.DEFAULT_APPLICATION_NAME, "Rainbow 4.19.23");
			java.nio.file.Files.writeString(userConfig, staleYaml);
			assertTrue(RainbowConfig.setRainbowConfig());
			assertEquals(RainbowConfig.DEFAULT_APPLICATION_NAME, RainbowConfig.getApplicationName());
			assertEquals(StatsColumnPreset.REALTIME, reloadedUi.getStatsColumnPreset());
			assertEquals(StatsDefaultTab.INSIGHTS, reloadedUi.getStatsDefaultTab());
			assertFalse(reloadedUi.isEventLogAutoFollow());

			// UiSettings.load(Path) also parses the unified config.yaml directly
			UiSettings directLoaded = UiSettings.load(userConfig);
			assertEquals(RowDensity.SPACIOUS, directLoaded.getGanttRowDensity());
			assertEquals(RagViewMode.GRAPH, directLoaded.getRagViewMode());

			// 3. User directory resolution remembers custom dir and ignores bundled examples/
			assertEquals(userWorkDir.toFile(), RainbowConfig.resolveUserDirectory());
			RainbowConfig.rememberUserDirectory(new java.io.File("examples/scheduler-fifo.yaml"));
			assertEquals(userWorkDir.toFile(), RainbowConfig.resolveUserDirectory(),
					"Loading a bundled example must never override the user's saved directory");

			// 4. Unsuccessful paths: invalid bounds rejected without corrupting state
			assertNotNull(RainbowConfig.saveAllPreferences(null, "English", "Light", false, customUi));
			SystemBounds invalidBounds = new SystemBounds(
					0, 10, 10, 10, 10, -10, 10, 0, 10, 5, 5, 5,
					SystemBounds.DEFAULT_MAX_LENGTH_SIMULATION);
			assertEquals("max_number_processes",
					RainbowConfig.saveAllPreferences(invalidBounds, "English", "Light", false, customUi));
			assertEquals(2500, RainbowConfig.getMaxProcessesNumber(), "Rejected bounds must keep previous valid state");
			assertFalse(RainbowConfig.saveUiSettings(null));

			// 5. Restore factory defaults and verify bundled config/config.yaml was NEVER mutated
			assertTrue(RainbowConfig.restoreFactoryDefaults());
			assertEquals(SystemBounds.defaults().maxProcessesNumber(), RainbowConfig.getMaxProcessesNumber());
			assertEquals("Light", RainbowConfig.getTheme());
			assertEquals(bundledBefore, java.nio.file.Files.readString(bundledConfig),
					"Bundled config/config.yaml must remain untouched at runtime");
		} finally {
			RainbowConfig.setUserConfigPathOverride(null);
			RainbowConfig.setRainbowConfig();
			java.nio.file.Files.walk(tmpDir)
					.sorted((a, b) -> b.compareTo(a))
					.map(java.nio.file.Path::toFile)
					.forEach(java.io.File::delete);
		}
	}
}
