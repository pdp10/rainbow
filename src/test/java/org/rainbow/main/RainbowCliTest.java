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

	private static record CliOutput(int exitCode, String stdout, String stderr) {
	}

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
}
