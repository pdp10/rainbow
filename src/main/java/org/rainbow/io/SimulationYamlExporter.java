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
 *
 * You should have received a copy of the GNU General Public License along
 * with this program; if not, write to the Free Software Foundation, Inc.,
 * 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301 USA.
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
import org.rainbow.data.SimulationTrace;
import org.rainbow.data.State;
import org.rainbow.simulation.ProcessStatistics;
import org.rainbow.simulation.SimulationEngine;
import org.rainbow.simulation.Statistics;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.Yaml;

/**
 * Exports a complete, self-contained simulation output document as schema-compliant YAML
 * ({@code schemas/rainbow-simulation-output.schema.json}), consolidating the input configuration,
 * aggregate summary KPIs, per-process metrics, and full tick-by-tick execution trace into a
 * single interoperable file that can be reloaded directly via {@link SimulationYamlImporter}.
 */
public final class SimulationYamlExporter {

	private static final String SCHEMA_VERSION = "2.0";

	/** Trace durations above this threshold automatically emit compressed interval entries in YAML. */
	public static final int AUTO_COMPRESS_TICK_THRESHOLD = 5_000;

	private SimulationYamlExporter() {
	}

	/**
	 * Executes {@code configuration} once and serializes the full simulation output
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
		return toYamlString(SimulationEngine.execute(configuration));
	}

	/**
	 * Serializes an already-computed (or replayed) immutable {@link SimulationTrace} as a
	 * schema-compliant YAML v2.0 simulation output document without re-running any scheduler.
	 * Traces longer than {@value #AUTO_COMPRESS_TICK_THRESHOLD} ticks automatically emit
	 * run-length-compressed interval entries ({@code tick} + {@code duration}).
	 *
	 * @param trace immutable simulation trace to export
	 * @return formatted YAML document
	 * @throws IllegalArgumentException if {@code trace} is {@code null}
	 */
	public static String toYamlString(SimulationTrace trace) {
		if (trace == null) {
			throw new IllegalArgumentException("trace must not be null");
		}
		return toYamlString(trace, trace.getTotalDuration() > AUTO_COMPRESS_TICK_THRESHOLD);
	}

	/**
	 * Serializes an already-computed (or replayed) immutable {@link SimulationTrace} as a
	 * schema-compliant YAML v2.0 simulation output document with explicit control over
	 * run-length interval compression.
	 *
	 * @param trace             immutable simulation trace to export
	 * @param compressIntervals {@code true} to emit one interval entry ({@code tick} + {@code duration})
	 *                          per compressed state, or {@code false} to expand one entry per tick
	 * @return formatted YAML document
	 * @throws IllegalArgumentException if {@code trace} is {@code null}
	 */
	public static String toYamlString(SimulationTrace trace, boolean compressIntervals) {
		if (trace == null) {
			throw new IllegalArgumentException("trace must not be null");
		}
		State lastState = trace.getFinalState();
		Statistics stats = Statistics.fromTrace(trace);
		Configuration baseCfg = trace.getConfiguration();
		Configuration effectiveCfg = trace.getEffectiveConfiguration();

		boolean deadlock = lastState.isDeadlock();
		int ticks = Math.max(0, trace.getTotalDuration() - 1);

		Map<Integer, String> idToName = new LinkedHashMap<>();
		for (SimulatedProcess p : effectiveCfg.getProcesses()) {
			idToName.put(p.getId(), p.getName());
		}

		List<Map<String, Object>> timeline = new ArrayList<>(
				compressIntervals ? trace.getIntervalCount() : trace.getTotalDuration());
		int priorityBoostTicks = 0;
		int icppViolationTicks = 0;
		int deadlineMissTicks = 0;
		int tick = 0;
		int prevTerminatedCount = 0;
		for (State s : trace.getIntervals()) {
			int duration = s.getDuration();
			if (s.isPriorityInversion()) {
				priorityBoostTicks += duration;
			}
			if (s.isCeilingPriorityViolation()) {
				icppViolationTicks += duration;
			}
			if (s.isDeadlineMissed()) {
				deadlineMissTicks += duration;
			}
			String runningName = (s.getRunning() != null) ? s.getRunning().getName() : null;
			List<String> cores = new ArrayList<>();
			for (SimulatedProcess cp : s.getRunningProcesses()) {
				cores.add(cp != null ? cp.getName() : null);
			}
			List<String> ready = new ArrayList<>();
			for (SimulatedProcess p : s.getReady()) {
				if (p != null && p.getActivationTime() != -1) {
					ready.add(p.getName());
				}
			}
			List<SimulatedProcess> stateTerminated = s.getTerminated();
			Map<String, List<String>> attributed = toResourceMap(s.getAttributedResources());
			Map<String, List<String>> blocked = toResourceMap(s.getBlockedQueues());
			Map<String, Integer> activePrios = new LinkedHashMap<>();
			for (Map.Entry<Integer, Integer> pe : s.getActivePriorities().entrySet()) {
				String pName = idToName.getOrDefault(pe.getKey(), "P#" + pe.getKey());
				activePrios.put(pName, pe.getValue());
			}
			String decisionReason = s.getDecisionReason();

			if (compressIntervals) {
				Map<String, Object> entry = new LinkedHashMap<>();
				entry.put("tick", tick);
				if (duration > 1) {
					entry.put("duration", duration);
				}
				entry.put("running", runningName);
				entry.put("runningCores", cores);
				entry.put("ready", ready);
				int curTermCount = stateTerminated.size();
				if (curTermCount > prevTerminatedCount) {
					List<String> delta = new ArrayList<>(curTermCount - prevTerminatedCount);
					for (int ti = prevTerminatedCount; ti < curTermCount; ti++) {
						SimulatedProcess p = stateTerminated.get(ti);
						if (p != null) {
							delta.add(p.getName());
						}
					}
					if (!delta.isEmpty()) {
						entry.put("newlyTerminated", delta);
					}
				} else if (curTermCount < prevTerminatedCount) {
					List<String> fullTerm = new ArrayList<>(curTermCount);
					for (SimulatedProcess p : stateTerminated) {
						if (p != null) {
							fullTerm.add(p.getName());
						}
					}
					entry.put("terminated", fullTerm);
				}
				prevTerminatedCount = curTermCount;
				if (!attributed.isEmpty()) {
					entry.put("attributed", attributed);
				}
				if (!blocked.isEmpty()) {
					entry.put("blocked", blocked);
				}
				if (!activePrios.isEmpty()) {
					entry.put("activePriorities", activePrios);
				}
				entry.put("priorityBoosted", s.isPriorityInversion());
				entry.put("icppViolation", s.isCeilingPriorityViolation());
				entry.put("deadlineMissed", s.isDeadlineMissed());
				entry.put("deadlock", s.isDeadlock());
				if (!decisionReason.isBlank()) {
					entry.put("decisionReason", decisionReason);
				}
				timeline.add(entry);
				tick += duration;
			} else {
				List<String> terminated = new ArrayList<>(stateTerminated.size());
				for (SimulatedProcess p : stateTerminated) {
					if (p != null) {
						terminated.add(p.getName());
					}
				}
				prevTerminatedCount = stateTerminated.size();
				for (int d = 0; d < duration; d++) {
					Map<String, Object> entry = new LinkedHashMap<>();
					entry.put("tick", tick);
					entry.put("running", runningName);
					entry.put("runningCores", new ArrayList<>(cores));
					entry.put("ready", new ArrayList<>(ready));
					if (!terminated.isEmpty()) {
						entry.put("terminated", new ArrayList<>(terminated));
					}
					if (!attributed.isEmpty()) {
						entry.put("attributed", copyResourceMap(attributed));
					}
					if (!blocked.isEmpty()) {
						entry.put("blocked", copyResourceMap(blocked));
					}
					if (!activePrios.isEmpty()) {
						entry.put("activePriorities", new LinkedHashMap<>(activePrios));
					}
					entry.put("priorityBoosted", s.isPriorityInversion());
					entry.put("icppViolation", s.isCeilingPriorityViolation());
					entry.put("deadlineMissed", s.isDeadlineMissed());
					entry.put("deadlock", s.isDeadlock());
					if (!decisionReason.isBlank()) {
						entry.put("decisionReason", decisionReason);
					}
					timeline.add(entry);
					tick++;
				}
			}
		}

		Map<String, Object> summary = new LinkedHashMap<>();
		summary.put("ticks", ticks);
		summary.put("deadlock", deadlock);
		summary.put("throughputPercent", round4(stats.getThroughput()));
		summary.put("cpuUsagePercent", round4(stats.getCpuUtilizationPercent()));
		summary.put("cpuIdlePercent", round4(stats.getCpuIdlePercent()));
		summary.put("coreLoadBalancePercent", round4(stats.getCoreLoadBalancePercent()));
		List<Double> perCore = new ArrayList<>();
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

		List<Map<String, Object>> processMetrics = new ArrayList<>();
		for (ProcessStatistics ps : stats.getProcessesStatistics()) {
			Map<String, Object> pm = new LinkedHashMap<>();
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
		Map<String, Object> root = new LinkedHashMap<>();
		root.put("version", SCHEMA_VERSION);
		root.put("kind", "simulation_output");
		root.put("generatedBy", RainbowConfig.DEFAULT_APPLICATION_NAME);
		root.put("generatedAt", ZonedDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME));
		root.put("configuration", cfgSvc.toYamlMap(baseCfg));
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
		exportYaml(SimulationEngine.execute(configuration), file);
	}

	/**
	 * Writes an already-computed (or replayed) {@link SimulationTrace} as a full simulation output
	 * YAML document to {@code file} without re-running any scheduler.
	 *
	 * @param trace immutable simulation trace to export
	 * @param file  destination YAML ({@code .yaml}) file
	 * @throws IOException              if writing fails
	 * @throws IllegalArgumentException if {@code trace} or {@code file} is {@code null}
	 */
	public static void exportYaml(SimulationTrace trace, File file) throws IOException {
		if (trace == null || file == null) {
			throw new IllegalArgumentException("trace and file must not be null");
		}
		exportYaml(trace, file, trace.getTotalDuration() > AUTO_COMPRESS_TICK_THRESHOLD);
	}

	/**
	 * Writes an already-computed (or replayed) {@link SimulationTrace} as a full simulation output
	 * YAML document to {@code file} with explicit control over run-length interval compression.
	 *
	 * @param trace             immutable simulation trace to export
	 * @param file              destination YAML ({@code .yaml}) file
	 * @param compressIntervals {@code true} to emit compressed interval entries ({@code tick} + {@code duration})
	 * @throws IOException              if writing fails
	 * @throws IllegalArgumentException if {@code trace} or {@code file} is {@code null}
	 */
	public static void exportYaml(SimulationTrace trace, File file, boolean compressIntervals) throws IOException {
		if (trace == null || file == null) {
			throw new IllegalArgumentException("trace and file must not be null");
		}
		String body = toYamlString(trace, compressIntervals);
		try (Writer out = Files.newBufferedWriter(file.toPath(), StandardCharsets.UTF_8)) {
			out.write("# Rainbow Simulation Output Report (YAML v2.0)\n");
			out.write(body);
		}
	}

	private static Map<String, List<String>> toResourceMap(List<ResourceAttribution> attrs) {
		Map<String, List<String>> map = new LinkedHashMap<>();
		if (attrs == null) {
			return map;
		}
		for (ResourceAttribution ra : attrs) {
			if (ra == null || ra.getResource() == null || ra.getProcessList() == null || ra.getProcessList().isEmpty()) {
				continue;
			}
			List<String> names = new ArrayList<>(ra.getProcessList().size());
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

	private static Map<String, List<String>> copyResourceMap(Map<String, List<String>> source) {
		Map<String, List<String>> copy = new LinkedHashMap<>(source.size());
		for (Map.Entry<String, List<String>> entry : source.entrySet()) {
			copy.put(entry.getKey(), new ArrayList<>(entry.getValue()));
		}
		return copy;
	}

	private static double round4(double v) {
		if (!Double.isFinite(v)) {
			return 0.0;
		}
		return Math.round(v * 10000.0) / 10000.0;
	}
}
