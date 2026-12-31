/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */
package org.rainbow.main;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.rainbow.config.RainbowConfig;
import org.rainbow.data.ConcurrencyProtocol;
import org.rainbow.data.Configuration;
import org.rainbow.data.PeriodicWorkloadExpander;
import org.rainbow.data.SchedulingClass;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.SimulationTrace;
import org.rainbow.data.State;
import org.rainbow.io.ConfigurationFileService;
import org.rainbow.io.SimulationCsvExporter;
import org.rainbow.io.SimulationYamlExporter;
import org.rainbow.scheduler.SchedulingPolicyType;
import org.rainbow.scheduler.assignment.AssignmentPolicyType;
import org.rainbow.simulation.ComparisonMode;
import org.rainbow.simulation.ComparisonResult;
import org.rainbow.simulation.DiagnosticFinding;
import org.rainbow.simulation.DiagnosticsAnalyzer;
import org.rainbow.simulation.PolicyComparator;
import org.rainbow.simulation.ProcessStatistics;
import org.rainbow.simulation.Simulation;
import org.rainbow.simulation.Statistics;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/**
 * Headless command-line and batch-streaming runner for Rainbow simulations.
 * <p>
 * Enables automated benchmarking, CI regression checks, and Python/Jupyter data-science
 * integration without initializing JavaFX or requiring a display server.
 */
public final class RainbowCli {

	private RainbowCli() {
	}

	/**
	 * Determines whether the supplied command-line arguments request headless CLI execution
	 * instead of launching the JavaFX desktop UI.
	 *
	 * @param args command-line arguments passed to {@link Rainbow#main(String[])}
	 * @return {@code true} if CLI mode should handle these arguments
	 */
	public static boolean shouldHandleArgs(String[] args) {
		if (args == null || args.length == 0) {
			return false;
		}
		for (String arg : args) {
			if (arg == null) {
				continue;
			}
			switch (arg) {
			case "--headless", "--list-policies", "--batch-stdin", "--compare",
					"--python-policy", "--help", "-h", "--version", "-v" -> {
				return true;
			}
			default -> {
			}
			}
		}
		return false;
	}

	/**
	 * Executes the headless CLI command, writing structured output to {@code out} and errors to {@code err}.
	 *
	 * @param args command-line arguments
	 * @param in   standard input stream (used for {@code --input -} and {@code --batch-stdin})
	 * @param out  standard output stream
	 * @param err  standard error stream
	 * @return process exit code ({@code 0} on success, non-zero on error)
	 */
	public static int run(String[] args, InputStream in, PrintStream out, PrintStream err) {
		RainbowConfig.setRainbowConfig();
		if (args == null || args.length == 0) {
			printUsage(out);
			return 0;
		}

		boolean listPolicies = false;
		boolean batchStdin = false;
		boolean includeTimeline = false;
		boolean includeDiagnostics = false;
		String inputPath = null;
		String format = "json";
		String compareMode = null;
		String schedOverride = null;
		String assignOverride = null;
		String protocolOverride = null;
		String pythonPolicyPath = null;
		Integer coresOverride = null;
		Integer timeSliceOverride = null;
		Integer ctxSwitchOverride = null;
		Integer migrationOverride = null;
		Long seedOverride = null;
		String horizonOverride = null;

		try {
			for (int i = 0; i < args.length; i++) {
				String a = args[i];
				switch (a) {
				case "--help", "-h" -> {
					printUsage(out);
					return 0;
				}
				case "--version", "-v" -> {
					out.println(RainbowConfig.DEFAULT_APPLICATION_NAME);
					return 0;
				}
				case "--headless" -> {
					if (i + 1 < args.length && !args[i + 1].startsWith("--") && inputPath == null) {
						inputPath = args[++i];
					}
				}
				case "--input", "-i" -> inputPath = requireNext(args, ++i, a);
				case "--format", "-f" -> format = requireNext(args, ++i, a).toLowerCase(Locale.ROOT);
				case "--compare" -> compareMode = requireNext(args, ++i, a).toLowerCase(Locale.ROOT);
				case "--scheduling" -> schedOverride = requireNext(args, ++i, a);
				case "--assignment" -> assignOverride = requireNext(args, ++i, a);
				case "--protocol" -> protocolOverride = requireNext(args, ++i, a);
				case "--python-policy" -> pythonPolicyPath = requireNext(args, ++i, a);
				case "--cores" -> coresOverride = Integer.valueOf(Integer.parseInt(requireNext(args, ++i, a)));
				case "--timeslice" -> timeSliceOverride = Integer.valueOf(Integer.parseInt(requireNext(args, ++i, a)));
				case "--context-switch-cost" -> ctxSwitchOverride = Integer.valueOf(Integer.parseInt(requireNext(args, ++i, a)));
				case "--migration-cost" -> migrationOverride = Integer.valueOf(Integer.parseInt(requireNext(args, ++i, a)));
				case "--seed" -> seedOverride = Long.valueOf(Long.parseLong(requireNext(args, ++i, a)));
				case "--periodic-horizon" -> horizonOverride = requireNext(args, ++i, a);
				case "--diagnostics" -> includeDiagnostics = true;
				case "--timeline" -> includeTimeline = true;
				case "--list-policies" -> listPolicies = true;
				case "--batch-stdin" -> batchStdin = true;
				default -> {
					if (!a.startsWith("-") && inputPath == null) {
						inputPath = a;
					} else {
						throw new IllegalArgumentException("Unknown CLI option: " + a);
					}
				}
				}
			}

			if (listPolicies) {
				out.println(buildPoliciesJson());
				return 0;
			}
			if (batchStdin) {
				return runBatchStdin(in, out, err);
			}
			if (inputPath == null || inputPath.isBlank()) {
				throw new IllegalArgumentException("Missing scenario YAML path (use --headless <file.yaml> or --input -)");
			}

			ConfigurationFileService svc = new ConfigurationFileService();
			Configuration cfg = loadConfiguration(svc, inputPath, in);
			cfg = applyOverrides(cfg, schedOverride, assignOverride, protocolOverride,
					coresOverride, timeSliceOverride, ctxSwitchOverride, migrationOverride,
					seedOverride, horizonOverride, pythonPolicyPath, null);

			if (compareMode != null) {
				ComparisonMode mode = parseComparisonMode(compareMode);
				List<ComparisonResult> rows = PolicyComparator.evaluateVariants(cfg, mode);
				switch (format) {
				case "json" -> out.println(comparisonToJson(mode, rows));
				case "csv" -> out.print(PolicyComparator.toCsv(mode, rows));
				case "markdown", "md" -> out.print(PolicyComparator.toMarkdown(mode, rows));
				default -> throw new IllegalArgumentException("Unsupported format: " + format);
				}
				return 0;
			}

			out.println(runSingleSimulation(cfg, format, includeTimeline, includeDiagnostics));
			return 0;
		} catch (IOException | RuntimeException ex) {
			err.println("Rainbow CLI error: " + ex.getMessage());
			return 1;
		}
	}

	private static String requireNext(String[] args, int index, String flag) {
		if (index >= args.length) {
			throw new IllegalArgumentException("Missing value after " + flag);
		}
		return args[index];
	}

	private static Configuration loadConfiguration(ConfigurationFileService svc, String inputPath, InputStream in)
			throws IOException {
		if ("-".equals(inputPath)) {
			String yaml = new String(in.readAllBytes(), StandardCharsets.UTF_8);
			return svc.fromYamlString(yaml);
		}
		return svc.loadYaml(new File(inputPath));
	}

	private static Configuration applyOverrides(
			Configuration base,
			String schedOverride,
			String assignOverride,
			String protocolOverride,
			Integer coresOverride,
			Integer timeSliceOverride,
			Integer ctxSwitchOverride,
			Integer migrationOverride,
			Long seedOverride,
			String horizonOverride,
			String pythonPolicyPath,
			String pythonPolicySource) throws IOException {
		String sched = (schedOverride != null && !schedOverride.isBlank())
				? schedOverride : base.getSchedulingPolicy();
		String assign = (assignOverride != null && !assignOverride.isBlank())
				? assignOverride : base.getAssignmentPolicy();
		ConcurrencyProtocol proto = (protocolOverride != null && !protocolOverride.isBlank())
				? ConcurrencyProtocol.fromName(protocolOverride) : base.getConcurrencyProtocol();
		int cores = (coresOverride != null) ? coresOverride.intValue() : base.getCpuCores();
		Configuration copy = base.copyWith(sched, assign, proto, cores);
		if (timeSliceOverride != null && timeSliceOverride.intValue() >= 1) {
			copy.setTimeSlice(timeSliceOverride.intValue());
		}
		if (ctxSwitchOverride != null) {
			if (ctxSwitchOverride.intValue() < 0) {
				throw new IllegalArgumentException("--context-switch-cost must be >= 0");
			}
			copy.setContextSwitchCost(ctxSwitchOverride.intValue());
		}
		if (migrationOverride != null) {
			if (migrationOverride.intValue() < 0) {
				throw new IllegalArgumentException("--migration-cost must be >= 0");
			}
			copy.setMigrationCost(migrationOverride.intValue());
		}
		if (seedOverride != null) {
			copy.setRandomSeed(seedOverride.longValue());
		}
		if (horizonOverride != null && !horizonOverride.isBlank()) {
			if ("auto".equalsIgnoreCase(horizonOverride.trim())) {
				copy.setPeriodicHorizon(PeriodicWorkloadExpander.computeHyperperiod(copy));
			} else {
				int h = Integer.parseInt(horizonOverride.trim());
				if (h < 0) {
					throw new IllegalArgumentException("--periodic-horizon must be >= 0 or 'auto'");
				}
				copy.setPeriodicHorizon(h);
			}
		}
		if (pythonPolicyPath != null && !pythonPolicyPath.isBlank()) {
			Path scriptPath = Path.of(pythonPolicyPath);
			String src = Files.readString(scriptPath, StandardCharsets.UTF_8);
			Path fileName = scriptPath.getFileName();
			copy.setPythonPolicy(fileName != null ? fileName.toString() : pythonPolicyPath, src);
			if (schedOverride == null || schedOverride.isBlank()) {
				copy.setSchedulingPolicy(SchedulingPolicyType.CUSTOM_PYTHON.getDisplayName());
			}
		} else if (pythonPolicySource != null && !pythonPolicySource.isBlank()) {
			copy.setPythonPolicy("inline.py", pythonPolicySource);
			if (schedOverride == null || schedOverride.isBlank()) {
				copy.setSchedulingPolicy(SchedulingPolicyType.CUSTOM_PYTHON.getDisplayName());
			}
		}
		return copy;
	}

	private static ComparisonMode parseComparisonMode(String raw) {
		return switch (raw.trim().toLowerCase(Locale.ROOT)) {
		case "cpu", "cpu_policies", "scheduling" -> ComparisonMode.CPU_POLICIES;
		case "assignment", "assignment_policies", "assign" -> ComparisonMode.ASSIGNMENT_POLICIES;
		case "protocols", "protocol", "lock_protocols", "locks" -> ComparisonMode.LOCK_PROTOCOLS;
		case "smp", "smp_scaling", "cores" -> ComparisonMode.SMP_SCALING;
		default -> throw new IllegalArgumentException(
				"Unsupported --compare mode: " + raw + " (expected cpu, assignment, protocols, or smp)");
		};
	}

	private static int runBatchStdin(InputStream in, PrintStream out, PrintStream err) throws IOException {
		ConfigurationFileService svc = new ConfigurationFileService();
		LoaderOptions opts = new LoaderOptions();
		opts.setAllowDuplicateKeys(false);
		opts.setCodePointLimit(10 * 1024 * 1024);
		Yaml jsonParser = new Yaml(new SafeConstructor(opts));

		try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
			String line;
			while ((line = reader.readLine()) != null) {
				String trimmed = line.trim();
				if (trimmed.isEmpty()) {
					continue;
				}
				try {
					Object parsed = jsonParser.load(trimmed);
					if (!(parsed instanceof Map<?, ?> req)) {
						throw new IllegalArgumentException("Each batch line must be a JSON object");
					}
					Object yamlObj = req.get("yaml");
					Object fileObj = req.get("file");
					Configuration cfg;
					if (yamlObj instanceof String yamlStr && !yamlStr.isBlank()) {
						cfg = svc.fromYamlString(yamlStr);
					} else if (fileObj instanceof String fileStr && !fileStr.isBlank()) {
						cfg = svc.loadYaml(new File(fileStr));
					} else {
						throw new IllegalArgumentException("Batch request requires either 'yaml' or 'file'");
					}
					String sched = asString(req.get("scheduling"));
					String assign = asString(req.get("assignment"));
					String proto = asString(req.get("protocol"));
					String pyPath = asString(req.get("pythonPolicy"));
					String pySource = asString(req.get("pythonPolicySource"));
					Integer cores = asInt(req.get("cores"));
					Integer ts = asInt(req.get("timeslice"));
					Integer ctxCost = asInt(req.get("contextSwitchCost"));
					Integer migCost = asInt(req.get("migrationCost"));
					Long seed = asLong(req.get("randomSeed"));
					if (seed == null) {
						seed = asLong(req.get("seed"));
					}
					Object hObj = req.get("periodicHorizon");
					String horizonStr = (hObj != null) ? String.valueOf(hObj) : null;
					boolean timeline = Boolean.TRUE.equals(req.get("timeline"));
					boolean diagnostics = Boolean.TRUE.equals(req.get("diagnostics"));
					String compare = asString(req.get("compare"));

					cfg = applyOverrides(cfg, sched, assign, proto, cores, ts,
							ctxCost, migCost, seed, horizonStr, pyPath, pySource);
					if (compare != null && !compare.isBlank()) {
						ComparisonMode mode = parseComparisonMode(compare);
						List<ComparisonResult> rows = PolicyComparator.evaluateVariants(cfg, mode);
						out.println(comparisonToJson(mode, rows));
					} else {
						out.println(runSingleSimulation(cfg, "json", timeline, diagnostics));
					}
					out.flush();
				} catch (IOException | RuntimeException ex) {
					out.println("{\"ok\":false,\"error\":" + jsonString(ex.getMessage()) + "}");
					out.flush();
					err.println("Batch item failed: " + ex.getMessage());
				}
			}
		}
		return 0;
	}

	private static String asString(Object o) {
		return (o instanceof String s) ? s : null;
	}

	private static Integer asInt(Object o) {
		if (o instanceof Number n) {
			return Integer.valueOf(n.intValue());
		}
		return null;
	}

	private static Long asLong(Object o) {
		if (o instanceof Number n) {
			return Long.valueOf(n.longValue());
		}
		return null;
	}

	private static String runSingleSimulation(
			Configuration cfg, String format, boolean includeTimeline, boolean includeDiagnostics) {
		Simulation sim = new Simulation(cfg, null);
		sim.end();
		State last = sim.getCurrentState();
		Statistics stats = sim.computeStatistics();
		boolean deadlock = (last != null && last.isDeadlock());
		int ticks = Math.max(0, sim.getDuration() - 1);

		int deadlinesMet = 0;
		int deadlinesTotal = 0;
		for (ProcessStatistics ps : stats.getProcessesStatistics()) {
			if (ps.isDeadlineConfigured()) {
				deadlinesTotal++;
				if (ps.isDeadlineMet()) {
					deadlinesMet++;
				}
			}
		}

		if ("yaml".equals(format) || "yml".equals(format)) {
			return SimulationYamlExporter.toYamlString(sim.getTrace());
		}
		if ("timeline-csv".equals(format)) {
			return SimulationCsvExporter.toTimelineCsv(sim.getTrace());
		}
		if ("processes-csv".equals(format)) {
			return SimulationCsvExporter.toProcessMetricsCsv(sim.getTrace());
		}
		if ("csv".equals(format)) {
			return includeTimeline
					? SimulationCsvExporter.toTimelineCsv(sim.getTrace())
					: singleRunToCsv(stats);
		}
		if ("markdown".equals(format) || "md".equals(format)) {
			return singleRunToMarkdown(cfg, ticks, deadlock, stats, deadlinesMet, deadlinesTotal);
		}
		if (!"json".equals(format)) {
			throw new IllegalArgumentException("Unsupported format: " + format);
		}

		StringBuilder sb = new StringBuilder(512);
		sb.append("{\"ok\":true");
		sb.append(",\"title\":").append(jsonString(cfg.getTitle()));
		sb.append(",\"schedulingPolicy\":").append(jsonString(cfg.getSchedulingPolicy()));
		sb.append(",\"assignmentPolicy\":").append(jsonString(cfg.getAssignmentPolicy()));
		sb.append(",\"concurrencyProtocol\":").append(jsonString(cfg.getConcurrencyProtocol().name()));
		sb.append(",\"cpuCores\":").append(cfg.getCpuCores());
		sb.append(",\"timeSlice\":").append(cfg.getTimeSlice());
		sb.append(",\"contextSwitchCost\":").append(cfg.getContextSwitchCost());
		sb.append(",\"migrationCost\":").append(cfg.getMigrationCost());
		sb.append(",\"randomSeed\":").append(cfg.getRandomSeed());
		sb.append(",\"periodicHorizon\":").append(cfg.getPeriodicHorizon());
		sb.append(",\"ticks\":").append(ticks);
		sb.append(",\"deadlock\":").append(deadlock);
		sb.append(",\"throughputPercent\":").append(formatNum(stats.getThroughput()));
		sb.append(",\"cpuUsagePercent\":").append(formatNum(stats.getCpuUtilizationPercent()));
		sb.append(",\"cpuIdlePercent\":").append(formatNum(stats.getCpuIdlePercent()));
		sb.append(",\"coreLoadBalancePercent\":").append(formatNum(stats.getCoreLoadBalancePercent()));
		sb.append(",\"jainsFairnessIndex\":").append(formatNum(stats.getJainsFairnessIndex()));
		sb.append(",\"contextSwitches\":").append(stats.getContextSwitches());
		sb.append(",\"totalPreemptions\":").append(stats.getTotalPreemptions());
		sb.append(",\"totalMigrations\":").append(stats.getTotalMigrations());
		sb.append(",\"averageWaitingTime\":").append(formatNum(stats.getAverageWaitingTime()));
		sb.append(",\"p95WaitingTime\":").append(stats.getP95WaitingTime());
		sb.append(",\"maxWaitingTime\":").append(stats.getMaxWaitingTime());
		sb.append(",\"totalReadyWaitTime\":").append(stats.getTotalReadyWaitTime());
		sb.append(",\"totalBlockedWaitTime\":").append(stats.getTotalBlockedWaitTime());
		sb.append(",\"blockedWaitRatioPercent\":").append(formatNum(stats.getBlockedWaitRatioPercent()));
		sb.append(",\"averageResponseTime\":").append(formatNum(stats.getAverageResponseTime()));
		sb.append(",\"p95ResponseTime\":").append(stats.getP95ResponseTime());
		sb.append(",\"maxResponseTime\":").append(stats.getMaxResponseTime());
		sb.append(",\"averageTurnaroundTime\":").append(formatNum(stats.getAverageTurnAround()));
		sb.append(",\"p95TurnaroundTime\":").append(stats.getP95TurnAround());
		sb.append(",\"averageSlowdown\":").append(formatNum(stats.getAverageSlowdown()));
		sb.append(",\"maxSlowdown\":").append(formatNum(stats.getMaxSlowdown()));
		sb.append(",\"deadlinesMet\":").append(stats.getDeadlinesMet());
		sb.append(",\"deadlinesTotal\":").append(stats.getDeadlinesTotal());
		sb.append(",\"deadlineHitRatePercent\":").append(formatNum(stats.getDeadlineHitRatePercent()));
		sb.append(",\"maxDeadlineTardiness\":").append(stats.getMaxDeadlineTardiness());
		sb.append(",\"priorityBoostTicks\":").append(stats.getPriorityBoostTicks());

		sb.append(",\"processes\":[");
		List<ProcessStatistics> pStats = stats.getProcessesStatistics();
		for (int i = 0; i < pStats.size(); i++) {
			ProcessStatistics ps = pStats.get(i);
			if (i > 0) {
				sb.append(',');
			}
			sb.append('{');
			sb.append("\"name\":").append(jsonString(ps.getProcess().getName()));
			sb.append(",\"activationTime\":").append(ps.getProcess().getActivationTime());
			sb.append(",\"executionTime\":").append(ps.getProcess().getExecutionTime());
			sb.append(",\"basePriority\":").append(ps.getProcess().getInitialPriority());
			sb.append(",\"schedulingClass\":").append(jsonString(ps.getProcess().getSchedulingClass().getDisplayName()));
			sb.append(",\"waitingTime\":").append(ps.getWaitingTime());
			sb.append(",\"readyWaitTime\":").append(ps.getReadyWaitTime());
			sb.append(",\"blockedWaitTime\":").append(ps.getBlockedWaitTime());
			sb.append(",\"responseTime\":").append(ps.getResponseTime());
			sb.append(",\"turnaroundTime\":").append(ps.getTurnAround());
			sb.append(",\"normalizedTurnaround\":").append(formatNum(ps.getNormalizedTurnAround()));
			sb.append(",\"cpuUsagePercent\":").append(formatNum(ps.getCPUUsagePercent()));
			sb.append(",\"preemptions\":").append(ps.getPreemptions());
			sb.append(",\"migrations\":").append(ps.getMigrations());
			sb.append(",\"deadlineConfigured\":").append(ps.isDeadlineConfigured());
			sb.append(",\"deadlineMet\":").append(ps.isDeadlineMet());
			sb.append(",\"deadlineLateness\":").append(ps.getDeadlineLateness());
			sb.append('}');
		}
		sb.append(']');

		if (includeDiagnostics) {
			List<DiagnosticFinding> findings = DiagnosticsAnalyzer.analyze(
					sim.getEffectiveConfiguration(), sim.getFullStateTrace(), stats);
			sb.append(",\"diagnostics\":[");
			for (int i = 0; i < findings.size(); i++) {
				DiagnosticFinding f = findings.get(i);
				if (i > 0) {
					sb.append(',');
				}
				sb.append("{\"severity\":").append(jsonString(f.severity().getBadge()))
						.append(",\"category\":").append(jsonString(f.category()))
						.append(",\"title\":").append(jsonString(f.title()))
						.append(",\"explanation\":").append(jsonString(f.explanation()))
						.append(",\"recommendation\":").append(jsonString(f.recommendation()))
						.append(",\"jumpTick\":").append(f.jumpTick())
						.append('}');
			}
			sb.append(']');
		}

		if (includeTimeline) {
			sb.append(",\"timeline\":");
			appendTimelineJson(sb, sim.getTrace());
		}
		sb.append('}');
		return sb.toString();
	}

	private static void appendTimelineJson(StringBuilder sb, SimulationTrace trace) {
		sb.append('[');
		int tick = 0;
		for (State s : trace.expandAllTicks()) {
			if (tick > 0) {
				sb.append(',');
			}
			sb.append('{');
			sb.append("\"tick\":").append(tick);
			sb.append(",\"running\":").append(s.getRunning() != null ? jsonString(s.getRunning().getName()) : "null");
			sb.append(",\"runningCores\":[");
			List<SimulatedProcess> cores = s.getRunningProcesses();
			for (int c = 0; c < cores.size(); c++) {
				if (c > 0) {
					sb.append(',');
				}
				sb.append(cores.get(c) != null ? jsonString(cores.get(c).getName()) : "null");
			}
			sb.append(']');
			sb.append(",\"priorityBoosted\":").append(s.isPriorityInversion());
			sb.append(",\"icppViolation\":").append(s.isCeilingPriorityViolation());
			sb.append(",\"deadlineMissed\":").append(s.isDeadlineMissed());
			sb.append(",\"deadlock\":").append(s.isDeadlock());
			sb.append(",\"decisionReason\":").append(jsonString(s.getDecisionReason()));
			sb.append('}');
			tick++;
		}
		sb.append(']');
	}

	private static String singleRunToCsv(Statistics stats) {
		StringBuilder sb = new StringBuilder();
		sb.append("Process,Waiting,Response,Turnaround,CPUUsagePercent,DeadlineConfigured,DeadlineMet\n");
		for (ProcessStatistics ps : stats.getProcessesStatistics()) {
			sb.append('"').append(ps.getProcess().getName().replace("\"", "\"\"")).append('"').append(',')
					.append(ps.getWaitingTime()).append(',')
					.append(ps.getResponseTime()).append(',')
					.append(ps.getTurnAround()).append(',')
					.append(formatNum(ps.getCPUUsagePercent())).append(',')
					.append(ps.isDeadlineConfigured()).append(',')
					.append(ps.isDeadlineMet()).append('\n');
		}
		return sb.toString();
	}

	private static String singleRunToMarkdown(
			Configuration cfg, int ticks, boolean deadlock, Statistics stats,
			int deadlinesMet, int deadlinesTotal) {
		StringBuilder sb = new StringBuilder();
		sb.append("# Rainbow Simulation Result\n\n");
		sb.append("- **Scheduling Policy:** ").append(cfg.getSchedulingPolicy()).append('\n');
		sb.append("- **Assignment Policy:** ").append(cfg.getAssignmentPolicy()).append('\n');
		sb.append("- **Lock Protocol:** ").append(cfg.getConcurrencyProtocol().getDisplayName()).append('\n');
		sb.append("- **CPU Cores:** ").append(cfg.getCpuCores()).append('\n');
		sb.append("- **Ticks:** ").append(ticks).append(" | **State:** ").append(deadlock ? "Deadlock" : "OK").append('\n');
		sb.append("- **Throughput:** ").append(formatNum(stats.getThroughput())).append("% | **Avg Wait:** ")
				.append(formatNum(stats.getAverageWaitingTime())).append(" | **Avg Response:** ")
				.append(formatNum(stats.getAverageResponseTime())).append(" | **Avg Turnaround:** ")
				.append(formatNum(stats.getAverageTurnAround())).append('\n');
		if (deadlinesTotal > 0) {
			sb.append("- **Deadlines:** ").append(deadlinesMet).append(" / ").append(deadlinesTotal).append(" Met\n");
		}
		return sb.toString();
	}

	private static String comparisonToJson(
			ComparisonMode mode,
			List<ComparisonResult> rows) {
		StringBuilder sb = new StringBuilder(512);
		sb.append("{\"ok\":true,\"mode\":").append(jsonString(mode.name()));
		sb.append(",\"label\":").append(jsonString(mode.toString()));
		sb.append(",\"results\":[");
		for (int i = 0; i < rows.size(); i++) {
			ComparisonResult r = rows.get(i);
			if (i > 0) {
				sb.append(',');
			}
			sb.append('{');
			sb.append("\"variant\":").append(jsonString(r.variant()));
			sb.append(",\"ticks\":").append(r.ticks());
			sb.append(",\"deadlock\":").append(r.deadlock());
			sb.append(",\"throughputPercent\":").append(formatNum(r.throughputPercent()));
			sb.append(",\"averageWaitingTime\":").append(formatNum(r.averageWaitingTime()));
			sb.append(",\"averageResponseTime\":").append(formatNum(r.averageResponseTime()));
			sb.append(",\"averageTurnaroundTime\":").append(formatNum(r.averageTurnAround()));
			sb.append(",\"deadlinesMet\":").append(r.deadlinesMet());
			sb.append(",\"deadlinesTotal\":").append(r.deadlinesTotal());
			sb.append('}');
		}
		sb.append("]}");
		return sb.toString();
	}

	private static String buildPoliciesJson() {
		StringBuilder sb = new StringBuilder(512);
		sb.append("{\"ok\":true,\"version\":").append(jsonString(RainbowConfig.APPLICATION_VERSION));
		sb.append(",\"schedulingPolicies\":");
		appendStringArray(sb, Arrays.asList(SchedulingPolicyType.selectableDisplayNames()));
		sb.append(",\"icppSchedulingPolicies\":");
		appendStringArray(sb, Arrays.asList(SchedulingPolicyType.icppDisplayNames()));
		sb.append(",\"assignmentPolicies\":");
		appendStringArray(sb, Arrays.asList(AssignmentPolicyType.displayNames()));
		sb.append(",\"concurrencyProtocols\":");
		List<String> protos = new ArrayList<>();
		for (ConcurrencyProtocol p : ConcurrencyProtocol.values()) {
			protos.add(p.name());
		}
		appendStringArray(sb, protos);
		sb.append(",\"schedulingClasses\":");
		List<String> classes = new ArrayList<>();
		for (SchedulingClass sc : SchedulingClass.values()) {
			classes.add(sc.getDisplayName());
		}
		appendStringArray(sb, classes);
		sb.append(",\"timeSharingPolicies\":");
		List<String> ts = new ArrayList<>();
		for (SchedulingPolicyType t : SchedulingPolicyType.values()) {
			if (t.isUserSelectable() && t.isTimeSharing()) {
				ts.add(t.getDisplayName());
			}
		}
		appendStringArray(sb, ts);
		sb.append(",\"assignmentPolicyCount\":").append(AssignmentPolicyType.values().length);
		sb.append('}');
		return sb.toString();
	}

	private static void appendStringArray(StringBuilder sb, List<String> items) {
		sb.append('[');
		for (int i = 0; i < items.size(); i++) {
			if (i > 0) {
				sb.append(',');
			}
			sb.append(jsonString(items.get(i)));
		}
		sb.append(']');
	}

	private static String formatNum(double value) {
		if (!Double.isFinite(value)) {
			return "0.0";
		}
		return String.format(Locale.ROOT, "%.4f", value);
	}

	private static String jsonString(String s) {
		if (s == null) {
			return "\"\"";
		}
		StringBuilder sb = new StringBuilder(s.length() + 2);
		sb.append('"');
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			switch (c) {
			case '"' -> sb.append("\\\"");
			case '\\' -> sb.append("\\\\");
			case '\b' -> sb.append("\\b");
			case '\f' -> sb.append("\\f");
			case '\n' -> sb.append("\\n");
			case '\r' -> sb.append("\\r");
			case '\t' -> sb.append("\\t");
			default -> {
				if (c < 0x20) {
					sb.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
				} else {
					sb.append(c);
				}
			}
			}
		}
		sb.append('"');
		return sb.toString();
	}

	private static void printUsage(PrintStream out) {
		out.println(RainbowConfig.DEFAULT_APPLICATION_NAME + " — Headless CLI");
		out.println("Usage:");
		out.println("  java -jar rainbow.jar --headless <scenario.yaml | -> [options]");
		out.println("  java -jar rainbow.jar --list-policies");
		out.println("  java -jar rainbow.jar --batch-stdin");
		out.println();
		out.println("Options:");
		out.println("  --headless [file]          Run in headless mode without JavaFX UI");
		out.println("  --input, -i <file | ->     Input YAML file (or '-' to read YAML from stdin)");
		out.println("  --compare <mode>           Benchmark variants: cpu | assignment | protocols | smp");
		out.println("  --format, -f <fmt>         Output format: json (default) | yaml | csv | timeline-csv | processes-csv | markdown");
		out.println("  --scheduling <name>        Override CPU scheduling policy");
		out.println("  --assignment <name>        Override resource assignment policy");
		out.println("  --protocol <token>         Override lock protocol (NONE, ICPP, PRIORITY_INHERITANCE, WINDOWS_AUTOBOOST, SRP, NPCS)");
		out.println("  --python-policy <file.py>  Run a custom user-authored Python 3 scheduling policy");
		out.println("  --cores <1..16>              Override SMP CPU core count");
		out.println("  --timeslice <N>              Override scheduler quantum in ticks");
		out.println("  --context-switch-cost <N>    Override context-switch overhead in ticks (>= 0)");
		out.println("  --migration-cost <N>         Override SMP cross-core migration penalty in ticks (>= 0)");
		out.println("  --seed <N>                   Override deterministic PRNG seed for stochastic policies");
		out.println("  --periodic-horizon <N|auto>  Override periodic job release horizon ('auto' computes LCM)");
		out.println("  --diagnostics                Include automated root-cause diagnostics in JSON output");
		out.println("  --timeline                   Include execution timeline in JSON output (or emit timeline CSV with --format csv)");
		out.println("  --list-policies            Print all supported policies, protocols, and classes as JSON");
		out.println("  --batch-stdin              Stream JSONL requests on stdin for high-throughput batch sweeps");
		out.println("  --version, -v              Print application version");
		out.println("  --help, -h                 Show this help message");
	}
}
