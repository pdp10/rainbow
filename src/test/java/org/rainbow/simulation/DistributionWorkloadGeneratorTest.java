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

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.rainbow.config.RainbowConfig;
import org.rainbow.data.Access;
import org.rainbow.data.AccessMode;
import org.rainbow.data.ConcurrencyProtocol;
import org.rainbow.data.Configuration;
import org.rainbow.data.Id;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.SimulationTrace;
import org.rainbow.io.ConfigurationFileService;
import org.rainbow.scheduler.SchedulingPolicyType;
import org.rainbow.scheduler.assignment.AssignmentPolicyType;

/**
 * Unit tests for {@link DistributionWorkloadGenerator}, {@link DistributionWorkloadSpec},
 * {@link ArrivalDistribution}, and {@link ServiceDistribution} across successful and
 * unsuccessful paths.
 */
class DistributionWorkloadGeneratorTest {

	@BeforeEach
	void resetState() {
		Id.resetCounter();
		RainbowConfig.setRainbowConfig();
	}

	@Test
	void generatesValidSimulatableAndYamlRoundTrippableConfigsAcrossAllDistributionPairs() throws Exception {
		ConfigurationFileService cfgSvc = new ConfigurationFileService();
		for (ArrivalDistribution arr : ArrivalDistribution.values()) {
			assertFalse(arr.getDisplayName().isBlank());
			assertFalse(arr.getDescription().isBlank());
			assertEquals(arr.getDisplayName(), arr.toString());

			for (ServiceDistribution srv : ServiceDistribution.values()) {
				assertFalse(srv.getDisplayName().isBlank());
				assertFalse(srv.getDescription().isBlank());
				assertEquals(srv.getDisplayName(), srv.toString());

				DistributionWorkloadSpec spec = new DistributionWorkloadSpec(
						1234L,
						18,
						4,
						2,
						SchedulingPolicyType.LINUX_EEVDF.getDisplayName(),
						AssignmentPolicyType.FIFO.getDisplayName(),
						ConcurrencyProtocol.PRIORITY_INHERITANCE,
						3,
						arr,
						0.30,
						srv,
						8.0,
						1.2,
						0.65,
						2,
						0.40,
						true);

				Configuration cfg = DistributionWorkloadGenerator.generate(spec);
				assertEquals(18, cfg.getProcesses().size());
				assertEquals(4, cfg.getResources().size());
				assertEquals(2, cfg.getCpuCores());
				assertEquals(3, cfg.getTimeSlice());

				// Arrivals sorted ascending and every access within [0, exec)
				int prevAct = 0;
				for (SimulatedProcess p : cfg.getProcesses()) {
					assertTrue(p.getActivationTime() >= prevAct);
					prevAct = p.getActivationTime();
					assertTrue(p.getExecutionTime() >= 1);
					for (Access req : p.getAccessesList()) {
						assertTrue(req.getRequestTime() >= 0);
						assertTrue(req.getDuration() >= 1);
						assertTrue(req.getRequestTime() + req.getDuration() <= p.getExecutionTime());
					}
				}

				// Must survive YAML v2.0 export/import and full simulation invariant check
				String yaml = cfgSvc.toYamlString(cfg);
				Configuration reloaded = cfgSvc.fromYamlString(yaml);
				SimulationTrace trace = SimulationEngine.execute(reloaded);
				assertFalse(trace.isDeadlocked(),
						"Deadlock-free ascending lock order must not deadlock for " + arr + " / " + srv);
				assertEquals(18, trace.getFinalState().getTerminated().size());

				String summary = DistributionWorkloadGenerator.summarize(cfg, spec);
				assertTrue(summary.contains("Offered load"));
				assertTrue(summary.contains("Service ticks:"));
			}
		}
	}

	@Test
	void sameSeedIsDeterministicAndZipfSkewConcentratesContentionOnHotResource() {
		DistributionWorkloadSpec spec = new DistributionWorkloadSpec(
				777L,
				200,
				10,
				4,
				SchedulingPolicyType.ROUND_ROBIN.getDisplayName(),
				AssignmentPolicyType.READER_PREFERRING_RW.getDisplayName(),
				ConcurrencyProtocol.NONE,
				4,
				ArrivalDistribution.POISSON,
				0.50,
				ServiceDistribution.PARETO_HEAVY_TAIL,
				12.0,
				1.60,
				1.0,
				2,
				0.50,
				true);

		Configuration c1 = DistributionWorkloadGenerator.generate(spec);
		Configuration c2 = DistributionWorkloadGenerator.generate(spec);
		assertEquals(c1.getProcesses().size(), c2.getProcesses().size());

		int lock1Count = 0;
		int lock10Count = 0;
		int readCount = 0;
		int writeCount = 0;
		int maxExec = 0;
		for (int i = 0; i < c1.getProcesses().size(); i++) {
			SimulatedProcess p1 = c1.getProcesses().get(i);
			SimulatedProcess p2 = c2.getProcesses().get(i);
			assertEquals(p1.getActivationTime(), p2.getActivationTime());
			assertEquals(p1.getExecutionTime(), p2.getExecutionTime());
			assertEquals(p1.getInitialPriority(), p2.getInitialPriority());
			maxExec = Math.max(maxExec, p1.getExecutionTime());

			// Verify deadlock-free ascending lock order within each process
			int prevResNum = -1;
			List<Access> reqs = p1.getAccessesList();
			for (Access req : reqs) {
				String name = req.getResource().getName();
				int resNum = Integer.parseInt(name.substring("Lock_".length()));
				assertTrue(resNum > prevResNum, "Expected strictly ascending lock order, saw " + resNum + " after " + prevResNum);
				prevResNum = resNum;
				if (resNum == 1) {
					lock1Count++;
				} else if (resNum == 10) {
					lock10Count++;
				}
				if (req.getMode() == AccessMode.SHARED) {
					readCount++;
				} else {
					writeCount++;
				}
			}
		}

		assertTrue(lock1Count > lock10Count * 3,
				"Zipf alpha=1.60 must heavily favor Lock_1 (" + lock1Count + ") over Lock_10 (" + lock10Count + ")");
		assertTrue(readCount > 0 && writeCount > 0, "Expected mix of SHARED and EXCLUSIVE accesses");
		assertTrue(maxExec >= 25, "Pareto heavy tail should produce at least one long elephant job, max=" + maxExec);
	}

	@Test
	void supportsZeroResourcesClampsOutOfRangeCountsAndRejectsInvalidSpecs() {
		// Zero resources -> pure CPU workload with zero locks
		DistributionWorkloadSpec pureCpu = new DistributionWorkloadSpec(
				99L,
				50,
				0,
				99, // clamped to 16
				SchedulingPolicyType.FIFO.getDisplayName(),
				AssignmentPolicyType.FIFO.getDisplayName(),
				ConcurrencyProtocol.NONE,
				99999, // clamped to maxQuantum
				ArrivalDistribution.UNIFORM,
				0.25,
				ServiceDistribution.BIMODAL,
				6.0,
				0.0,
				0.80,
				1,
				0.0,
				false);
		Configuration cfg = DistributionWorkloadGenerator.generate(pureCpu);
		assertEquals(50, cfg.getProcesses().size());
		assertEquals(0, cfg.getResources().size());
		assertEquals(16, cfg.getCpuCores());
		assertEquals(RainbowConfig.getMaxQuantum(), cfg.getTimeSlice());
		assertTrue(DistributionWorkloadGenerator.summarize(cfg, pureCpu).contains("Lock accesses: 0"));

		// Unsuccessful / invalid paths
		assertThrows(IllegalArgumentException.class, () -> DistributionWorkloadGenerator.generate(null));
		assertThrows(IllegalArgumentException.class, () -> DistributionWorkloadGenerator.summarize(null, pureCpu));
		assertThrows(IllegalArgumentException.class, () -> DistributionWorkloadGenerator.summarize(cfg, null));

		DistributionWorkloadSpec d = DistributionWorkloadSpec.defaults();
		assertThrows(IllegalArgumentException.class, () -> new DistributionWorkloadSpec(
				d.seed(), d.processCount(), d.resourceCount(), d.cpuCores(),
				" ", d.assignmentPolicy(), d.concurrencyProtocol(), d.timeSlice(),
				d.arrivalDistribution(), d.arrivalRate(), d.serviceDistribution(), d.meanServiceTime(),
				d.zipfAlpha(), d.lockAccessProbability(), d.maxLocksPerProcess(), d.readRatio(), true));
		assertThrows(IllegalArgumentException.class, () -> new DistributionWorkloadSpec(
				d.seed(), d.processCount(), d.resourceCount(), d.cpuCores(),
				d.schedulingPolicy(), null, d.concurrencyProtocol(), d.timeSlice(),
				d.arrivalDistribution(), d.arrivalRate(), d.serviceDistribution(), d.meanServiceTime(),
				d.zipfAlpha(), d.lockAccessProbability(), d.maxLocksPerProcess(), d.readRatio(), true));
		assertThrows(IllegalArgumentException.class, () -> new DistributionWorkloadSpec(
				d.seed(), d.processCount(), d.resourceCount(), d.cpuCores(),
				d.schedulingPolicy(), d.assignmentPolicy(), null, d.timeSlice(),
				d.arrivalDistribution(), d.arrivalRate(), d.serviceDistribution(), d.meanServiceTime(),
				d.zipfAlpha(), d.lockAccessProbability(), d.maxLocksPerProcess(), d.readRatio(), true));
		assertThrows(IllegalArgumentException.class, () -> new DistributionWorkloadSpec(
				d.seed(), d.processCount(), d.resourceCount(), d.cpuCores(),
				d.schedulingPolicy(), d.assignmentPolicy(), d.concurrencyProtocol(), d.timeSlice(),
				null, d.arrivalRate(), d.serviceDistribution(), d.meanServiceTime(),
				d.zipfAlpha(), d.lockAccessProbability(), d.maxLocksPerProcess(), d.readRatio(), true));
		assertThrows(IllegalArgumentException.class, () -> new DistributionWorkloadSpec(
				d.seed(), d.processCount(), d.resourceCount(), d.cpuCores(),
				d.schedulingPolicy(), d.assignmentPolicy(), d.concurrencyProtocol(), d.timeSlice(),
				d.arrivalDistribution(), 0.0, d.serviceDistribution(), d.meanServiceTime(),
				d.zipfAlpha(), d.lockAccessProbability(), d.maxLocksPerProcess(), d.readRatio(), true));
		assertThrows(IllegalArgumentException.class, () -> new DistributionWorkloadSpec(
				d.seed(), d.processCount(), d.resourceCount(), d.cpuCores(),
				d.schedulingPolicy(), d.assignmentPolicy(), d.concurrencyProtocol(), d.timeSlice(),
				d.arrivalDistribution(), d.arrivalRate(), null, d.meanServiceTime(),
				d.zipfAlpha(), d.lockAccessProbability(), d.maxLocksPerProcess(), d.readRatio(), true));
		assertThrows(IllegalArgumentException.class, () -> new DistributionWorkloadSpec(
				d.seed(), d.processCount(), d.resourceCount(), d.cpuCores(),
				d.schedulingPolicy(), d.assignmentPolicy(), d.concurrencyProtocol(), d.timeSlice(),
				d.arrivalDistribution(), d.arrivalRate(), d.serviceDistribution(), 0.5,
				d.zipfAlpha(), d.lockAccessProbability(), d.maxLocksPerProcess(), d.readRatio(), true));
		assertThrows(IllegalArgumentException.class, () -> new DistributionWorkloadSpec(
				d.seed(), d.processCount(), d.resourceCount(), d.cpuCores(),
				d.schedulingPolicy(), d.assignmentPolicy(), d.concurrencyProtocol(), d.timeSlice(),
				d.arrivalDistribution(), d.arrivalRate(), d.serviceDistribution(), d.meanServiceTime(),
				-0.5, d.lockAccessProbability(), d.maxLocksPerProcess(), d.readRatio(), true));
		assertThrows(IllegalArgumentException.class, () -> new DistributionWorkloadSpec(
				d.seed(), d.processCount(), d.resourceCount(), d.cpuCores(),
				d.schedulingPolicy(), d.assignmentPolicy(), d.concurrencyProtocol(), d.timeSlice(),
				d.arrivalDistribution(), d.arrivalRate(), d.serviceDistribution(), d.meanServiceTime(),
				d.zipfAlpha(), 1.5, d.maxLocksPerProcess(), d.readRatio(), true));
		assertThrows(IllegalArgumentException.class, () -> new DistributionWorkloadSpec(
				d.seed(), d.processCount(), d.resourceCount(), d.cpuCores(),
				d.schedulingPolicy(), d.assignmentPolicy(), d.concurrencyProtocol(), d.timeSlice(),
				d.arrivalDistribution(), d.arrivalRate(), d.serviceDistribution(), d.meanServiceTime(),
				d.zipfAlpha(), d.lockAccessProbability(), 5, d.readRatio(), true));
		assertThrows(IllegalArgumentException.class, () -> new DistributionWorkloadSpec(
				d.seed(), d.processCount(), d.resourceCount(), d.cpuCores(),
				d.schedulingPolicy(), d.assignmentPolicy(), d.concurrencyProtocol(), d.timeSlice(),
				d.arrivalDistribution(), d.arrivalRate(), d.serviceDistribution(), d.meanServiceTime(),
				d.zipfAlpha(), d.lockAccessProbability(), d.maxLocksPerProcess(), -0.1, true));
	}
}
