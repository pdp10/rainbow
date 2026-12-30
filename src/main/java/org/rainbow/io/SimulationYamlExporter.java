/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */
package org.rainbow.io;

import java.io.File;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.rainbow.config.RainbowConfig;
import org.rainbow.data.Configuration;
import org.rainbow.data.ResourceAttribution;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;
import org.rainbow.simulation.Evolution;
import org.rainbow.simulation.ProcessStatistics;
import org.rainbow.simulation.Simulation;
import org.rainbow.simulation.Statistics;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.Yaml;

/**
 * Exports a complete, self-contained simulation output document as schema-compliant YAML
 * ({@code schemas/rainbow-simulation-output.schema.json}), consolidating the input configuration,
 * aggregate summary KPIs, per-process metrics, and full tick-by-tick execution trace into a
 * single interoperable file.
 */
public final class SimulationYamlExporter {

	private static final String SCHEMA_VERSION = "2.0";

	private SimulationYamlExporter() {
	}

	/**
	 * Executes {@code configuration} to completion and serializes the full simulation output
	 * (configuration, summary KPIs, per-process statistics, and tick-by-tick timeline) as YAML.
	 *
	 * @param configuration simulation configuration to execute and export
	 * @return formatted YAML document
	 * @throws IllegalArgumentException if {@code configuration} is {@code null}
	 */
	public static String toYamlString(Configuration configuration) {
		if (configuration == null) {
			throw new IllegalArgumentException("configuration must not be null");
		}
		Simulation sim = new Simulation(configuration, null);
		sim.end();
		State lastState = sim.getCurrentState();
		Statistics stats = sim.computeStatistics();
		Configuration effectiveCfg = sim.getEffectiveConfiguration();

		boolean deadlock = (lastState != null && lastState.isDeadlock());
		int ticks = Math.max(0, sim.getDuration() - 1);

		int deadlinesMet = 0;
		int deadlinesTotal = 0;
		int totalCpuBusy = 0;
		for (ProcessStatistics ps : stats.getProcessesStatistics()) {
			totalCpuBusy += ps.getCPUUsage();
			if (ps.isDeadlineConfigured()) {
				deadlinesTotal++;
				if (ps.isDeadlineMet()) {
					deadlinesMet++;
				}
			}
		}
		double cpuUsagePercent = (ticks > 0)
				? (100.0 * totalCpuBusy) / (ticks * Math.max(1, effectiveCfg.getCpuCores()))
				: 0.0;

		Map<Integer, String> idToName = new LinkedHashMap<Integer, String>();
		for (SimulatedProcess p : effectiveCfg.getProcesses()) {
			idToName.put(p.getId(), p.getName());
		}

		Evolution evo = new Evolution(configuration);
		evo.start();
		List<Map<String, Object>> timeline = new ArrayList<Map<String, Object>>();
		int priorityBoostTicks = 0;
		int icppViolationTicks = 0;
		int deadlineMissTicks = 0;
		int tick = 0;
		State s;
		while ((s = evo.forward()) != null) {
			if (s.isPriorityInversion()) {
				priorityBoostTicks++;
			}
			if (s.isCeilingPriorityViolation()) {
				icppViolationTicks++;
			}
			if (s.isDeadlineMissed()) {
				deadlineMissTicks++;
			}
			Map<String, Object> entry = new LinkedHashMap<String, Object>();
			entry.put("tick", tick);
			entry.put("running", s.getRunning() != null ? s.getRunning().getName() : null);

			List<String> cores = new ArrayList<String>();
			for (SimulatedProcess cp : s.getRunningProcesses()) {
				cores.add(cp != null ? cp.getName() : null);
			}
			entry.put("runningCores", cores);

			List<String> ready = new ArrayList<String>();
			if (s.getReady() != null) {
				for (SimulatedProcess p : s.getReady()) {
					if (p != null && p.getActivationTime() != -1) {
						ready.add(p.getName());
					}
				}
			}
			entry.put("ready", ready);

			Map<String, List<String>> attributed = toResourceMap(s.getAttributedResources());
			if (!attributed.isEmpty()) {
				entry.put("attributed", attributed);
			}
			Map<String, List<String>> blocked = toResourceMap(s.getBlockedQueues());
			if (!blocked.isEmpty()) {
				entry.put("blocked", blocked);
			}
			Map<String, Integer> activePrios = new LinkedHashMap<String, Integer>();
			for (Map.Entry<Integer, Integer> pe : s.getActivePriorities().entrySet()) {
				String pName = idToName.getOrDefault(pe.getKey(), "P#" + pe.getKey());
				activePrios.put(pName, pe.getValue());
			}
			if (!activePrios.isEmpty()) {
				entry.put("activePriorities", activePrios);
			}
			entry.put("priorityBoosted", s.isPriorityInversion());
			entry.put("icppViolation", s.isCeilingPriorityViolation());
			entry.put("deadlineMissed", s.isDeadlineMissed());
			entry.put("deadlock", s.isDeadlock());
			if (!s.getDecisionReason().isBlank()) {
				entry.put("decisionReason", s.getDecisionReason());
			}
			timeline.add(entry);
			tick++;
		}

		Map<String, Object> summary = new LinkedHashMap<String, Object>();
		summary.put("ticks", ticks);
		summary.put("deadlock", deadlock);
		summary.put("throughputPercent", round4(stats.getThroughput()));
		summary.put("cpuUsagePercent", round4(stats.getCpuUtilizationPercent()));
		summary.put("cpuIdlePercent", round4(stats.getCpuIdlePercent()));
		summary.put("coreLoadBalancePercent", round4(stats.getCoreLoadBalancePercent()));
		List<Double> perCore = new ArrayList<Double>();
		for (Double u : stats.getPerCoreUtilizationPercent()) {
			perCore.add(round4(u));
		}
		summary.put("perCoreUtilizationPercent", perCore);
		summary.put("completedProcesses", stats.getCompletedProcesses());
		summary.put("jainsFairnessIndex", round4(stats.getJainsFairnessIndex()));
		summary.put("contextSwitches", stats.getContextSwitches());
		summary.put("totalPreemptions", stats.getTotalPreemptions());
		summary.put("totalMigrations", stats.getTotalMigrations());
		summary.put("averageWaitingTime", round4(stats.getAverageWaitingTime()));
		summary.put("p95WaitingTime", stats.getP95WaitingTime());
		summary.put("maxWaitingTime", stats.getMaxWaitingTime());
		summary.put("totalReadyWaitTime", stats.getTotalReadyWaitTime());
		summary.put("totalBlockedWaitTime", stats.getTotalBlockedWaitTime());
		summary.put("blockedWaitRatioPercent", round4(stats.getBlockedWaitRatioPercent()));
		summary.put("averageResponseTime", round4(stats.getAverageResponseTime()));
		summary.put("p95ResponseTime", stats.getP95ResponseTime());
		summary.put("maxResponseTime", stats.getMaxResponseTime());
		summary.put("averageTurnaroundTime", round4(stats.getAverageTurnAround()));
		summary.put("p95TurnaroundTime", stats.getP95TurnAround());
		summary.put("averageSlowdown", round4(stats.getAverageSlowdown()));
		summary.put("maxSlowdown", round4(stats.getMaxSlowdown()));
		summary.put("deadlinesMet", stats.getDeadlinesMet());
		summary.put("deadlinesTotal", stats.getDeadlinesTotal());
		summary.put("deadlineHitRatePercent", round4(stats.getDeadlineHitRatePercent()));
		summary.put("maxDeadlineTardiness", stats.getMaxDeadlineTardiness());
		summary.put("priorityBoostTicks", priorityBoostTicks);
		summary.put("icppViolationTicks", icppViolationTicks);
		summary.put("deadlineMissTicks", deadlineMissTicks);

		List<Map<String, Object>> processMetrics = new ArrayList<Map<String, Object>>();
		for (ProcessStatistics ps : stats.getProcessesStatistics()) {
			Map<String, Object> pm = new LinkedHashMap<String, Object>();
			SimulatedProcess sp = ps.getProcess();
			pm.put("name", sp.getName());
			pm.put("activationTime", sp.getActivationTime());
			pm.put("executionTime", sp.getExecutionTime());
			pm.put("basePriority", sp.getInitialPriority());
			pm.put("schedulingClass", sp.getSchedulingClass().getDisplayName());
			pm.put("waitingTime", ps.getWaitingTime());
			pm.put("readyWaitTime", ps.getReadyWaitTime());
			pm.put("blockedWaitTime", ps.getBlockedWaitTime());
			pm.put("responseTime", ps.getResponseTime());
			pm.put("turnaroundTime", ps.getTurnAround());
			pm.put("normalizedTurnaround", round4(ps.getNormalizedTurnAround()));
			pm.put("cpuUsageTicks", ps.getCPUUsage());
			pm.put("cpuUsagePercent", round4(ps.getCPUUsagePercent()));
			pm.put("preemptions", ps.getPreemptions());
			pm.put("migrations", ps.getMigrations());
			pm.put("deadlineConfigured", ps.isDeadlineConfigured());
			if (ps.isDeadlineConfigured()) {
				pm.put("absoluteDeadline", ps.getAbsoluteDeadline());
				pm.put("completionTick", ps.getCompletionTick());
				pm.put("deadlineMet", ps.isDeadlineMet());
				pm.put("deadlineLateness", ps.getDeadlineLateness());
			}
			processMetrics.add(pm);
		}

		ConfigurationFileService cfgSvc = new ConfigurationFileService();
		Map<String, Object> root = new LinkedHashMap<String, Object>();
		root.put("version", SCHEMA_VERSION);
		root.put("kind", "simulation_output");
		root.put("generatedBy", RainbowConfig.DEFAULT_APPLICATION_NAME);
		root.put("generatedAt", ZonedDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME));
		root.put("configuration", cfgSvc.toYamlMap(configuration));
		root.put("summary", summary);
		root.put("processes", processMetrics);
		root.put("timeline", timeline);

		DumperOptions opts = new DumperOptions();
		opts.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
		opts.setPrettyFlow(true);
		opts.setIndent(2);
		opts.setIndicatorIndent(2);
		opts.setIndentWithIndicator(true);
		opts.setSplitLines(false);
		return new Yaml(opts).dump(root);
	}

	/**
	 * Executes {@code configuration} and writes the full simulation output YAML document to {@code file}.
	 *
	 * @param configuration simulation configuration to execute and export
	 * @param file          destination YAML ({@code .yaml}) file
	 * @throws IOException              if writing fails
	 * @throws IllegalArgumentException if {@code configuration} or {@code file} is {@code null}
	 */
	public static void exportYaml(Configuration configuration, File file) throws IOException {
		if (configuration == null || file == null) {
			throw new IllegalArgumentException("configuration and file must not be null");
		}
		String body = toYamlString(configuration);
		try (Writer out = Files.newBufferedWriter(file.toPath(), StandardCharsets.UTF_8)) {
			out.write("# Rainbow Simulation Output Report (YAML v2.0)\n");
			out.write(body);
		}
	}

	private static Map<String, List<String>> toResourceMap(List<ResourceAttribution> attrs) {
		Map<String, List<String>> map = new LinkedHashMap<String, List<String>>();
		if (attrs == null) {
			return map;
		}
		for (ResourceAttribution ra : attrs) {
			if (ra == null || ra.getResource() == null || ra.getProcessList() == null || ra.getProcessList().isEmpty()) {
				continue;
			}
			List<String> names = new ArrayList<String>(ra.getProcessList().size());
			for (SimulatedProcess p : ra.getProcessList()) {
				if (p != null) {
					names.add(p.getName());
				}
			}
			if (!names.isEmpty()) {
				map.put(ra.getResource().getName(), names);
			}
		}
		return map;
	}

	private static double round4(double v) {
		if (!Double.isFinite(v)) {
			return 0.0;
		}
		return Math.round(v * 10000.0) / 10000.0;
	}
}
