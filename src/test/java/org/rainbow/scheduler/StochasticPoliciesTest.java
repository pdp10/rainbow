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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.rainbow.data.Configuration;
import org.rainbow.data.NoPreemptiveResource;
import org.rainbow.data.PCB;
import org.rainbow.data.Request;
import org.rainbow.data.Resource;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;
import org.rainbow.io.ConfigurationFileService;
import org.rainbow.main.RainbowCli;
import org.rainbow.scheduler.assignment.AssignmentPolicy;
import org.rainbow.scheduler.assignment.LotteryAssign;
import org.rainbow.scheduler.assignment.PowerOfTwoChoicesAssign;
import org.rainbow.scheduler.assignment.RandomAssign;
import org.rainbow.simulation.Evolution;

/**
 * Unit tests for Rainbow's Stochastic / Randomized scheduling and assignment suite
 * covering reproducibility, seed sensitivity, anti-starvation, YAML/CLI seed overrides,
 * and unsuccessful/edge-case inputs.
 */
class StochasticPoliciesTest {

	private static Configuration buildWorkload(String schedPolicy, String assignPolicy, long seed) {
		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		procs.add(new SimulatedProcess("P_High", 0, 8, 20));
		procs.add(new SimulatedProcess("P_Med", 0, 8, 10));
		procs.add(new SimulatedProcess("P_Low", 0, 8, 2));
		procs.add(new SimulatedProcess("P_Short", 1, 3, 6));
		Configuration cfg = new Configuration(assignPolicy, schedPolicy, procs, new ArrayList<Resource>(), 2);
		cfg.setRandomSeed(seed);
		return cfg;
	}

	private static List<String> traceSignature(Configuration cfg) {
		Evolution evo = new Evolution(cfg);
		List<State> states = evo.expandAllStates();
		SchedulerInvariants.verifyTrace(states, cfg.getConcurrencyProtocol());
		List<String> names = new ArrayList<>(states.size());
		for (State s : states) {
			names.add(s.getRunning() != null ? s.getRunning().getName() : "-");
		}
		return names;
	}

	@Test
	void allStochasticCpuPoliciesCompleteReproduciblyAndRespondToSeedChanges() {
		String[] stochasticPolicies = {
				SchedulingPolicyType.LOTTERY_SCHEDULING.getDisplayName(),
				SchedulingPolicyType.STOCHASTIC_P2C.getDisplayName(),
				SchedulingPolicyType.STOCHASTIC_SOFTMAX.getDisplayName(),
				SchedulingPolicyType.STOCHASTIC_EPSILON_GREEDY.getDisplayName()
		};

		for (String policy : stochasticPolicies) {
			List<String> run1 = traceSignature(buildWorkload(policy, "First In First Out", 12345L));
			List<String> run2 = traceSignature(buildWorkload(policy, "First In First Out", 12345L));
			assertEquals(run1, run2, "Same seed must yield identical trace for " + policy);

			Set<List<String>> distinctTraces = new HashSet<>();
			for (long seed = 1L; seed <= 12L; seed++) {
				distinctTraces.add(traceSignature(buildWorkload(policy, "First In First Out", seed)));
			}
			assertTrue(distinctTraces.size() >= 2,
					"Different seeds should produce stochastic variation for " + policy);
		}
	}

	@Test
	void stochasticCpuAndAssignmentPoliciesHandleEmptyNullAndRefreshEdgeCases() {
		SchedulingPolicy[] cpuPolicies = {
				new LotteryScheduling(0, 7L),
				new PowerOfTwoChoicesScheduling(-2, 7L),
				new SoftmaxPriorityScheduling(0, 7L),
				new EpsilonGreedyScheduling(-1, 7L)
		};
		for (SchedulingPolicy p : cpuPolicies) {
			assertNull(p.extract());
			assertNull(p.peekReady());
			assertEquals(0, p.size());
			p.insert(null);
			assertEquals(0, p.size());

			PCB sole = new PCB(new SimulatedProcess("Only", 0, 2, 5));
			p.insert(sole);
			assertEquals(1, p.size());
			assertSame(sole, p.peekReady());
			assertSame(sole, p.extract());
			assertFalse(p.getStatusNote().isBlank());
			assertTrue(p.getReadyQueue().isEmpty());
		}

		AssignmentPolicy[] assignPolicies = {
				new RandomAssign(99L),
				new LotteryAssign(99L),
				new PowerOfTwoChoicesAssign(99L)
		};
		for (AssignmentPolicy ap : assignPolicies) {
			assertNull(ap.extract());
			assertEquals(0, ap.size());
			ap.insert(null);
			assertEquals(0, ap.size());
			assertFalse(ap.removeRequest(null));

			PCB a = new PCB(new SimulatedProcess("WaitA", 0, 5, 2));
			PCB b = new PCB(new SimulatedProcess("WaitB", 0, 2, 15));
			Request ra = new Request(a);
			Request rb = new Request(b);
			ap.insert(ra);
			ap.insert(rb);
			assertEquals(2, ap.size());
			ap.refreshPriority(a.getSimulatedProcess().getId(), 25);
			assertEquals(25, ra.getPriority());
			assertTrue(ap.removeRequest(ra));
			assertEquals(1, ap.size());
			assertSame(rb, ap.extract());
			assertNull(ap.extract());
		}
	}

	@Test
	void stochasticAssignmentPoliciesAreReproducibleAcrossContendedLocks() {
		String[] assignNames = {
				"Random",
				"Lottery Ticket (Proportional-Share)",
				"Power of Two Choices (P2C)"
		};
		for (String assign : assignNames) {
			Configuration c1 = buildLockContentionConfig(assign, 555L);
			Configuration c2 = buildLockContentionConfig(assign, 555L);
			assertEquals(traceSignature(c1), traceSignature(c2),
					"Same seed must reproduce identical lock wakeup trace for " + assign);
		}
	}

	private static Configuration buildLockContentionConfig(String assignPolicy, long seed) {
		NoPreemptiveResource lock = new NoPreemptiveResource("M", 1, 20);
		SimulatedProcess holder = new SimulatedProcess("Holder", 0, 6, 5);
		SimulatedProcess w1 = new SimulatedProcess("WaiterHigh", 1, 3, 18);
		SimulatedProcess w2 = new SimulatedProcess("WaiterMid", 1, 4, 10);
		SimulatedProcess w3 = new SimulatedProcess("WaiterLow", 1, 5, 2);
		assertTrue(holder.addNewAccessRequest(lock, 0, 4));
		assertTrue(w1.addNewAccessRequest(lock, 0, 2));
		assertTrue(w2.addNewAccessRequest(lock, 0, 2));
		assertTrue(w3.addNewAccessRequest(lock, 0, 2));

		ArrayList<SimulatedProcess> procs = new ArrayList<>(List.of(holder, w1, w2, w3));
		ArrayList<Resource> resources = new ArrayList<>(List.of(lock));
		Configuration cfg = new Configuration(assignPolicy, "Round Robin", procs, resources, 2);
		cfg.setRandomSeed(seed);
		return cfg;
	}

	@Test
	void yamlAndCliSupportRandomSeedAndRejectInvalidSeeds() throws Exception {
		ConfigurationFileService svc = new ConfigurationFileService();
		Configuration orig = buildWorkload("Power of Two Choices (P2C)", "Lottery Ticket (Proportional-Share)", 98765L);
		String yaml = svc.toYamlString(orig);
		assertTrue(yaml.contains("randomSeed: 98765"));
		Configuration parsed = svc.fromYamlString(yaml);
		assertEquals(98765L, parsed.getRandomSeed());

		// Unsuccessful path: non-integer randomSeed in YAML
		String badYaml = yaml.replace("randomSeed: 98765", "randomSeed: not_a_number");
		assertThrows(IOException.class, () -> svc.fromYamlString(badYaml));

		// CLI --seed override happy & error paths
		ByteArrayOutputStream outBytes = new ByteArrayOutputStream();
		ByteArrayOutputStream errBytes = new ByteArrayOutputStream();
		int rc = RainbowCli.run(
				new String[] {
						"--headless", "examples/stochastic-lottery_vs_stride_fairness.yaml",
						"--seed", "314159"
				},
				new ByteArrayInputStream(new byte[0]),
				new PrintStream(outBytes, true, StandardCharsets.UTF_8),
				new PrintStream(errBytes, true, StandardCharsets.UTF_8));
		assertEquals(0, rc, errBytes.toString(StandardCharsets.UTF_8));
		assertTrue(outBytes.toString(StandardCharsets.UTF_8).contains("\"randomSeed\":314159"));

		ByteArrayOutputStream badErr = new ByteArrayOutputStream();
		int badRc = RainbowCli.run(
				new String[] {
						"--headless", "examples/stochastic-lottery_vs_stride_fairness.yaml",
						"--seed", "abc"
				},
				new ByteArrayInputStream(new byte[0]),
				new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8),
				new PrintStream(badErr, true, StandardCharsets.UTF_8));
		assertEquals(1, badRc);
		assertFalse(badErr.toString(StandardCharsets.UTF_8).isBlank());
	}

	@Test
	void bundledStochasticExamplesRunCleanlyWithZeroDeadlocks() throws Exception {
		ConfigurationFileService svc = new ConfigurationFileService();
		String[] examples = {
				"examples/stochastic-lottery_vs_stride_fairness.yaml",
				"examples/stochastic-power_of_two_choices_smp.yaml",
				"examples/stochastic-softmax_boltzmann_antistarvation.yaml",
				"examples/stochastic-epsilon_greedy_lottery_locks.yaml"
		};
		for (String path : examples) {
			Configuration cfg = svc.loadYaml(new File(path));
			Evolution evo = new Evolution(cfg);
			List<State> states = evo.expandAllStates();
			assertFalse(states.get(states.size() - 1).isDeadlock(), "Unexpected deadlock in " + path);
			assertEquals(cfg.getProcesses().size(), states.get(states.size() - 1).getTerminated().size(),
					"All processes should complete in " + path);
		}
	}
}
