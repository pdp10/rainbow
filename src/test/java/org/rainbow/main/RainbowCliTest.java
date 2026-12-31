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
package org.rainbow.main;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link RainbowCli} headless execution, comparison modes, and JSONL batch streaming.
 */
class RainbowCliTest {

	private static CliOutput invoke(String stdin, String... args) {
		ByteArrayInputStream in = new ByteArrayInputStream(
				(stdin != null ? stdin : "").getBytes(StandardCharsets.UTF_8));
		ByteArrayOutputStream outBuf = new ByteArrayOutputStream();
		ByteArrayOutputStream errBuf = new ByteArrayOutputStream();
		int rc = RainbowCli.run(args, in,
				new PrintStream(outBuf, true, StandardCharsets.UTF_8),
				new PrintStream(errBuf, true, StandardCharsets.UTF_8));
		return new CliOutput(
				rc,
				outBuf.toString(StandardCharsets.UTF_8),
				errBuf.toString(StandardCharsets.UTF_8));
	}

	@Test
	void shouldHandleArgsDetectsHeadlessFlagsAndIgnoresEmptyArgs() {
		assertFalse(RainbowCli.shouldHandleArgs(new String[0]));
		assertFalse(RainbowCli.shouldHandleArgs(null));
		assertTrue(RainbowCli.shouldHandleArgs(new String[] { "--headless", "examples/scheduler-fifo.yaml" }));
		assertTrue(RainbowCli.shouldHandleArgs(new String[] { "--list-policies" }));
		assertTrue(RainbowCli.shouldHandleArgs(new String[] { "--batch-stdin" }));
		assertTrue(RainbowCli.shouldHandleArgs(new String[] { "--version" }));
	}

	@Test
	void listPoliciesOutputsAllSchedulingAssignmentAndProtocolMetadata() {
		CliOutput res = invoke(null, "--list-policies");
		assertEquals(0, res.exitCode(), res.stderr());
		assertTrue(res.stdout().contains("\"ok\":true"));
		assertTrue(res.stdout().contains("Windows NT Priority (32-Level)"));
		assertTrue(res.stdout().contains("macOS QoS Unified (XNU Clutch)"));
		assertTrue(res.stdout().contains("ARINC 653 Partitioned (TDMA)"));
		assertTrue(res.stdout().contains("WINDOWS_AUTOBOOST"));
		assertTrue(res.stdout().contains("SRP"));
		assertTrue(res.stdout().contains("NPCS"));
	}

	@Test
	void headlessRunsScenarioWithTimelineOverridesAndCompareModes() {
		CliOutput single = invoke(null,
				"--headless", "examples/realtime-nasa_mars_pathfinder_rms_pi.yaml",
				"--timeline", "--cores", "2");
		assertEquals(0, single.exitCode(), single.stderr());
		assertTrue(single.stdout().contains("\"ok\":true"));
		assertTrue(single.stdout().contains("\"cpuCores\":2"));
		assertTrue(single.stdout().contains("\"deadlock\":false"));
		assertTrue(single.stdout().contains("\"timeline\":["));

		CliOutput cmpJson = invoke(null,
				"--headless", "examples/realtime-satellite_edf_srp_attitude.yaml",
				"--compare", "protocols", "--format", "json");
		assertEquals(0, cmpJson.exitCode(), cmpJson.stderr());
		assertTrue(cmpJson.stdout().contains("\"mode\":\"LOCK_PROTOCOLS\""));
		assertTrue(cmpJson.stdout().contains("Stack Resource Policy (SRP)"));

		CliOutput cmpCsv = invoke(null,
				"--headless", "examples/windows-balance_set_starvation.yaml",
				"--compare", "smp", "--format", "csv");
		assertEquals(0, cmpCsv.exitCode(), cmpCsv.stderr());
		assertTrue(cmpCsv.stdout().contains("Variant,Ticks,Deadlock"));

		CliOutput fullYaml = invoke(null,
				"--headless", "examples/realtime-nasa_mars_pathfinder_rms_pi.yaml",
				"--format", "yaml");
		assertEquals(0, fullYaml.exitCode(), fullYaml.stderr());
		assertTrue(fullYaml.stdout().contains("kind: simulation_output"));
		assertTrue(fullYaml.stdout().contains("configuration:"));
		assertTrue(fullYaml.stdout().contains("summary:"));
		assertTrue(fullYaml.stdout().contains("processes:"));
		assertTrue(fullYaml.stdout().contains("timeline:"));
	}

	@Test
	void batchStdinProcessesMultipleRequestsInSinglePassAndReportsItemErrors() {
		String jsonl = """
				{"file":"examples/windows-nt_wakeup_boost_decay.yaml"}
				{"file":"examples/macos-xnu_mach_timeshare_decay.yaml","cores":2}
				{"file":"examples/nonexistent.yaml"}
				""";
		CliOutput res = invoke(jsonl, "--batch-stdin");
		assertEquals(0, res.exitCode());
		String[] lines = res.stdout().trim().split("\\R");
		assertEquals(3, lines.length);
		assertTrue(lines[0].contains("\"ok\":true"));
		assertTrue(lines[1].contains("\"ok\":true") && lines[1].contains("\"cpuCores\":2"));
		assertTrue(lines[2].contains("\"ok\":false"));
	}

	@Test
	void pythonPolicyExecutesCustomStrideLotteryAndAgingScriptsAndBenchmarksAgainst28Policies() {
		CliOutput stride = invoke(null,
				"--headless", "examples/windows-balance_set_starvation.yaml",
				"--python-policy", "python/examples/custom_policies/stride_scheduling.py",
				"--timeline");
		assertEquals(0, stride.exitCode(), stride.stderr());
		assertTrue(stride.stdout().contains("\"ok\":true"));
		assertTrue(stride.stdout().contains("\"deadlock\":false"));
		assertTrue(stride.stdout().contains("Stride picked"));

		CliOutput aging = invoke(null,
				"--headless", "examples/windows-balance_set_starvation.yaml",
				"--python-policy", "python/examples/custom_policies/aging_priority.py");
		assertEquals(0, aging.exitCode(), aging.stderr());
		assertTrue(aging.stdout().contains("\"ok\":true"));

		// Compare Policies with an attached Python policy benchmarks all 28 built-in + 1 custom = 29 variants!
		CliOutput cmpWithPy = invoke(null,
				"--headless", "examples/windows-balance_set_starvation.yaml",
				"--python-policy", "python/examples/custom_policies/lottery_scheduling.py",
				"--compare", "cpu", "--format", "json");
		assertEquals(0, cmpWithPy.exitCode(), cmpWithPy.stderr());
		assertTrue(cmpWithPy.stdout().contains("Python: lottery_scheduling.py"));
	}

	@Test
	void cliRejectsUnknownOptionsMissingValuesAndInvalidNumericArguments() {
		CliOutput unknown = invoke(null, "--unknown-flag");
		assertEquals(1, unknown.exitCode());
		assertTrue(unknown.stderr().contains("Unknown CLI option"));

		CliOutput missingInput = invoke(null, "--input");
		assertEquals(1, missingInput.exitCode());
		assertTrue(missingInput.stderr().contains("Missing value after --input"));

		CliOutput missingCompare = invoke(null, "--headless", "examples/scheduler-fifo.yaml", "--compare");
		assertEquals(1, missingCompare.exitCode());
		assertTrue(missingCompare.stderr().contains("Missing value after --compare"));

		CliOutput missingScenario = invoke(null, "--headless");
		assertEquals(1, missingScenario.exitCode());
		assertTrue(missingScenario.stderr().contains("Missing scenario YAML path"));

		CliOutput badCores = invoke(null, "--headless", "examples/scheduler-fifo.yaml", "--cores", "not-a-number");
		assertEquals(1, badCores.exitCode());
		assertTrue(badCores.stderr().contains("Rainbow CLI error"));

		CliOutput badSlice = invoke(null, "--headless", "examples/scheduler-fifo.yaml", "--timeslice", "abc");
		assertEquals(1, badSlice.exitCode());
		assertTrue(badSlice.stderr().contains("Rainbow CLI error"));
	}

	@Test
	void cliRejectsMissingFilesInvalidYamlUnsupportedCompareModesAndFormats() {
		CliOutput missingFile = invoke(null, "--headless", "examples/does-not-exist.yaml");
		assertEquals(1, missingFile.exitCode());
		assertTrue(missingFile.stderr().contains("Rainbow CLI error"));

		CliOutput invalidYaml = invoke("version: \"1.0\"\nprocesses: []\n", "--headless", "--input", "-");
		assertEquals(1, invalidYaml.exitCode());
		assertTrue(invalidYaml.stderr().contains("Rainbow CLI error"));

		CliOutput badCompare = invoke(null,
				"--headless", "examples/scheduler-fifo.yaml", "--compare", "invalid_mode");
		assertEquals(1, badCompare.exitCode());
		assertTrue(badCompare.stderr().contains("Unsupported --compare mode"));

		CliOutput badSingleFormat = invoke(null,
				"--headless", "examples/scheduler-fifo.yaml", "--format", "xml");
		assertEquals(1, badSingleFormat.exitCode());
		assertTrue(badSingleFormat.stderr().contains("Unsupported format: xml"));

		CliOutput badCompareFormat = invoke(null,
				"--headless", "examples/scheduler-fifo.yaml", "--compare", "cpu", "--format", "xml");
		assertEquals(1, badCompareFormat.exitCode());
		assertTrue(badCompareFormat.stderr().contains("Unsupported format: xml"));
	}

	@Test
	void cliRejectsMissingOrBrokenPythonPolicyScripts() throws Exception {
		CliOutput missingScript = invoke(null,
				"--headless", "examples/windows-balance_set_starvation.yaml",
				"--python-policy", "python/examples/custom_policies/does_not_exist.py");
		assertEquals(1, missingScript.exitCode());
		assertTrue(missingScript.stderr().contains("Rainbow CLI error"));

		java.nio.file.Path brokenPy = java.nio.file.Files.createTempFile("rainbow-broken-policy-", ".py");
		try {
			java.nio.file.Files.writeString(brokenPy, "def select_next(ready, tick, ctx:\n    return 0\n",
					StandardCharsets.UTF_8);
			CliOutput syntaxErr = invoke(null,
					"--headless", "examples/windows-balance_set_starvation.yaml",
					"--python-policy", brokenPy.toString());
			assertEquals(1, syntaxErr.exitCode());
			assertTrue(syntaxErr.stderr().contains("Python policy error"), syntaxErr.stderr());
		} finally {
			java.nio.file.Files.deleteIfExists(brokenPy);
		}
	}

	@Test
	void batchStdinHandlesMalformedLinesInvalidModesAndBrokenPythonPoliciesWithoutAbortingStream() {
		String jsonl = """
				not valid { json
				[1, 2, 3]
				{"cores": 2}
				{"file":"examples/scheduler-fifo.yaml","compare":"bogus"}
				{"file":"examples/windows-balance_set_starvation.yaml","pythonPolicySource":"def nope(): pass"}
				{"file":"examples/scheduler-fifo.yaml"}
				""";
		CliOutput res = invoke(jsonl, "--batch-stdin");
		assertEquals(0, res.exitCode());
		String[] lines = res.stdout().trim().split("\\R");
		assertEquals(6, lines.length);
		assertTrue(lines[0].contains("\"ok\":false"));
		assertTrue(lines[1].contains("\"ok\":false") && lines[1].contains("JSON object"));
		assertTrue(lines[2].contains("\"ok\":false") && lines[2].contains("either 'yaml' or 'file'"));
		assertTrue(lines[3].contains("\"ok\":false") && lines[3].contains("Unsupported --compare mode"));
		assertTrue(lines[4].contains("\"ok\":false") && lines[4].contains("select_next"));
		assertTrue(lines[5].contains("\"ok\":true"), "Valid request after errors must still succeed: " + lines[5]);
	}

	@Test
	void cliSupportsOverheadOverridesAutoHyperperiodAndDiagnosticsJson() {
		CliOutput res = invoke(null,
				"--headless", "examples/linux-periodic_edf_rt_control.yaml",
				"--context-switch-cost", "1",
				"--migration-cost", "2",
				"--periodic-horizon", "auto",
				"--diagnostics");
		assertEquals(0, res.exitCode(), res.stderr());
		assertTrue(res.stdout().contains("\"contextSwitchCost\":1"), res.stdout());
		assertTrue(res.stdout().contains("\"migrationCost\":2"), res.stdout());
		assertTrue(res.stdout().contains("\"diagnostics\":["), res.stdout());

		CliOutput badCtx = invoke(null,
				"--headless", "examples/scheduler-fifo.yaml", "--context-switch-cost", "-1");
		assertEquals(1, badCtx.exitCode());
		assertTrue(badCtx.stderr().contains("--context-switch-cost"));

		CliOutput badMig = invoke(null,
				"--headless", "examples/scheduler-fifo.yaml", "--migration-cost", "-2");
		assertEquals(1, badMig.exitCode());
		assertTrue(badMig.stderr().contains("--migration-cost"));

		CliOutput badHor = invoke(null,
				"--headless", "examples/scheduler-fifo.yaml", "--periodic-horizon", "-5");
		assertEquals(1, badHor.exitCode());
		assertTrue(badHor.stderr().contains("--periodic-horizon"));
	}

	@Test
	void cliExportsTimelineCsvAndProcessMetricsCsv() {
		CliOutput timelineCsv = invoke(null,
				"--headless", "examples/linux-smp_2core_rwsem.yaml",
				"--format", "timeline-csv");
		assertEquals(0, timelineCsv.exitCode(), timelineCsv.stderr());
		assertTrue(timelineCsv.stdout().startsWith("start_tick,end_tick,duration,core,process,"), timelineCsv.stdout());
		assertTrue(timelineCsv.stdout().contains(",0,") && timelineCsv.stdout().contains(",1,"));

		CliOutput csvWithTimelineFlag = invoke(null,
				"--headless", "examples/scheduler-fifo.yaml",
				"--format", "csv", "--timeline");
		assertEquals(0, csvWithTimelineFlag.exitCode(), csvWithTimelineFlag.stderr());
		assertTrue(csvWithTimelineFlag.stdout().startsWith("start_tick,end_tick,duration,core,process,"));

		CliOutput processesCsv = invoke(null,
				"--headless", "examples/realtime-nasa_mars_pathfinder_rms_pi.yaml",
				"--format", "processes-csv");
		assertEquals(0, processesCsv.exitCode(), processesCsv.stderr());
		assertTrue(processesCsv.stdout().startsWith(
				"process,activation_time,execution_time,base_priority,scheduling_class,"));
	}
}
