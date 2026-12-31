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

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.rainbow.config.RainbowConfig;
import org.rainbow.data.Access;
import org.rainbow.data.AccessMode;
import org.rainbow.data.Configuration;
import org.rainbow.data.ImmutablePrefixList;
import org.rainbow.data.NoPreemptiveResource;
import org.rainbow.data.PeriodicWorkloadExpander;
import org.rainbow.data.Resource;
import org.rainbow.data.ResourceAttribution;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.SimulationTrace;
import org.rainbow.data.State;
import org.rainbow.data.StateBuilder;
import org.rainbow.scheduler.SchedulerInvariants;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/**
 * Optional replay adapter deserializing exported Rainbow Simulation Output YAML documents
 * ({@code kind: simulation_output}, schema v2.0) directly into an immutable
 * {@link SimulationTrace} without invoking any discrete-event scheduler.
 * <p>
 * Consecutive identical tick snapshots are run-length compressed automatically via
 * {@link SimulationTrace#fromTickSnapshots(Configuration, Configuration, List, boolean, String)}
 * and verified against {@link SchedulerInvariants#verifyTrace(SimulationTrace)}.
 */
public final class SimulationYamlImporter {

	private static final String SCHEMA_VERSION = "2.0";
	private static final String EXPECTED_KIND = "simulation_output";
	private static final int MAX_YAML_CODE_POINTS = 128 * 1024 * 1024;

	private SimulationYamlImporter() {
	}

	/**
	 * Performs a fast header inspection to determine whether {@code file} looks like an
	 * exported simulation output document ({@code kind: simulation_output}) rather than a
	 * standalone configuration YAML file.
	 *
	 * @param file candidate YAML file
	 * @return {@code true} if the file header declares {@code kind: simulation_output}
	 */
	public static boolean isSimulationOutputYaml(File file) {
		if (file == null || !file.isFile()) {
			return false;
		}
		try (BufferedReader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
			for (int i = 0; i < 40; i++) {
				String line = reader.readLine();
				if (line == null) {
					break;
				}
				String trimmed = line.trim();
				if (trimmed.isEmpty() || trimmed.startsWith("#")) {
					continue;
				}
				if (trimmed.startsWith("kind:")) {
					String val = trimmed.substring("kind:".length()).trim();
					val = val.replace("'", "").replace("\"", "");
					return EXPECTED_KIND.equals(val);
				}
			}
		} catch (IOException ignored) {
			return false;
		}
		return false;
	}

	/**
	 * Loads and validates an exported simulation output YAML file directly into an immutable
	 * replayed {@link SimulationTrace} without running any scheduler.
	 *
	 * @param file source simulation output YAML file
	 * @return immutable replayed {@link SimulationTrace}
	 * @throws IOException if the file is missing, unreadable, malformed, or violates trace contracts
	 */
	public static SimulationTrace loadYaml(File file) throws IOException {
		if (file == null || !file.isFile()) {
			throw new IOException("Simulation data file does not exist.");
		}
		String content = Files.readString(file.toPath(), StandardCharsets.UTF_8);
		return fromYamlString(content, file.getName());
	}

	/**
	 * Parses and validates an exported simulation output YAML document directly into an
	 * immutable replayed {@link SimulationTrace}.
	 *
	 * @param yamlText YAML simulation output text
	 * @return immutable replayed {@link SimulationTrace}
	 * @throws IOException if the document is blank, malformed, or violates schema/invariant rules
	 */
	public static SimulationTrace fromYamlString(String yamlText) throws IOException {
		return fromYamlString(yamlText, "YAML replay");
	}

	/**
	 * Parses and validates an exported simulation output YAML document directly into an
	 * immutable replayed {@link SimulationTrace}.
	 *
	 * @param yamlText    YAML simulation output text
	 * @param sourceLabel human-readable source label stored on the resulting trace
	 * @return immutable replayed {@link SimulationTrace}
	 * @throws IOException if the document is blank, malformed, or violates schema/invariant rules
	 */
	public static SimulationTrace fromYamlString(String yamlText, String sourceLabel) throws IOException {
		if (yamlText == null || yamlText.isBlank()) {
			throw new IOException("Simulation output YAML content must not be empty.");
		}
		String label = (sourceLabel != null && !sourceLabel.isBlank()) ? sourceLabel : "YAML replay";
		try (Reader reader = new StringReader(yamlText)) {
			LoaderOptions loaderOptions = new LoaderOptions();
			loaderOptions.setAllowDuplicateKeys(false);
			loaderOptions.setMaxAliasesForCollections(50);
			loaderOptions.setCodePointLimit(MAX_YAML_CODE_POINTS);
			Yaml yaml = new Yaml(new SafeConstructor(loaderOptions));
			Object parsed = yaml.load(reader);
			Map<String, Object> root = requireMap(parsed, "root document");

			String version = requireString(root, "version", "root document");
			if (!SCHEMA_VERSION.equals(version)) {
				throw new IOException("Unsupported simulation output version: " + version
						+ " (expected " + SCHEMA_VERSION + ")");
			}
			String kind = requireString(root, "kind", "root document");
			if (!EXPECTED_KIND.equals(kind)) {
				throw new IOException("Expected simulation output document (kind: " + EXPECTED_KIND
						+ "), got: " + kind);
			}

			Map<String, Object> configMap = requireMap(root.get("configuration"), "configuration");
			ConfigurationFileService cfgSvc = new ConfigurationFileService();
			Configuration baseConfig = cfgSvc.fromYamlMap(configMap, label);
			Configuration effectiveConfig = PeriodicWorkloadExpander.expandIfPeriodic(baseConfig);

			List<Object> rawTimeline = requireList(root, "timeline", "root document");
			if (rawTimeline.isEmpty()) {
				throw new IOException("Simulation output timeline must contain at least one tick entry.");
			}
			int maxAllowedEntries = RainbowConfig.getMaxLengthSimulation() + 1;
			if (rawTimeline.size() > maxAllowedEntries) {
				throw new IOException("Simulation output timeline length (" + rawTimeline.size()
						+ ") exceeds maximum supported cap (" + maxAllowedEntries + ").");
			}

			Map<String, SimulatedProcess> processByName = new LinkedHashMap<>();
			for (SimulatedProcess p : effectiveConfig.getProcesses()) {
				processByName.put(p.getName(), p);
			}
			Map<String, Resource> resourceByName = new LinkedHashMap<>();
			for (Resource r : effectiveConfig.getResources()) {
				resourceByName.put(r.getName(), r);
			}

			List<State> tickStates = new ArrayList<>(rawTimeline.size());
			Map<Integer, Integer> executedTicks = new HashMap<>();
			Object[][] termChunks = new Object[8][];
			int cumulativeTermCount = 0;
			List<SimulatedProcess> lastTerminatedSnapshot = List.of();
			boolean usedDeltaTerminated = false;
			int expectedTick = 0;
			for (int idx = 0; idx < rawTimeline.size(); idx++) {
				String ctx = "timeline[" + idx + "]";
				Map<String, Object> entry = requireMap(rawTimeline.get(idx), ctx);
				int tick = requireInt(entry, "tick", ctx);
				if (tick != expectedTick) {
					throw new IOException("Non-sequential tick index in " + ctx
							+ ": expected " + expectedTick + ", got " + tick);
				}
				int duration = 1;
				if (entry.containsKey("duration") && entry.get("duration") != null) {
					duration = requireInt(entry, "duration", ctx);
					if (duration < 1) {
						throw new IOException("Interval duration must be >= 1 in " + ctx + ": " + duration);
					}
				}
				if ((long) expectedTick + duration > maxAllowedEntries) {
					throw new IOException("Simulation output timeline length (" + ((long) expectedTick + duration)
							+ ") exceeds maximum supported cap (" + maxAllowedEntries + ").");
				}

				SimulatedProcess running = resolveOptionalProcess(entry.get("running"), processByName, ctx + ".running");
				List<Object> rawCores = requireList(entry, "runningCores", ctx);
				List<SimulatedProcess> runningCores = new ArrayList<>(rawCores.size());
				for (int c = 0; c < rawCores.size(); c++) {
					runningCores.add(resolveOptionalProcess(
							rawCores.get(c), processByName, ctx + ".runningCores[" + c + "]"));
				}

				List<Object> rawReady = requireList(entry, "ready", ctx);
				List<SimulatedProcess> ready = resolveProcessList(rawReady, processByName, ctx + ".ready");

				List<ResourceAttribution> attributed = parseResourceAttributions(
						entry.get("attributed"), resourceByName, processByName, executedTicks, ctx + ".attributed");
				List<ResourceAttribution> blocked = parseResourceAttributions(
						entry.get("blocked"), resourceByName, processByName, executedTicks, ctx + ".blocked");

				List<SimulatedProcess> terminated;
				if (entry.containsKey("newlyTerminated") && entry.get("newlyTerminated") != null) {
					usedDeltaTerminated = true;
					List<Object> rawDelta = requireList(entry, "newlyTerminated", ctx);
					List<SimulatedProcess> delta = resolveProcessList(rawDelta, processByName, ctx + ".newlyTerminated");
					if (!delta.isEmpty()) {
						for (SimulatedProcess tp : delta) {
							int chunkIdx = cumulativeTermCount >>> ImmutablePrefixList.CHUNK_SHIFT;
							if (chunkIdx >= termChunks.length) {
								termChunks = java.util.Arrays.copyOf(termChunks, termChunks.length * 2);
							}
							if (termChunks[chunkIdx] == null) {
								termChunks[chunkIdx] = new Object[ImmutablePrefixList.CHUNK_SIZE];
							}
							termChunks[chunkIdx][cumulativeTermCount & (ImmutablePrefixList.CHUNK_SIZE - 1)] = tp;
							cumulativeTermCount++;
						}
						lastTerminatedSnapshot = new ImmutablePrefixList<>(termChunks, cumulativeTermCount);
					}
					terminated = lastTerminatedSnapshot;
				} else if (entry.containsKey("terminated") && entry.get("terminated") != null) {
					List<Object> rawTerm = requireList(entry, "terminated", ctx);
					terminated = List.copyOf(resolveProcessList(rawTerm, processByName, ctx + ".terminated"));
					lastTerminatedSnapshot = terminated;
					if (usedDeltaTerminated) {
						termChunks = new Object[Math.max(8, (terminated.size() >>> ImmutablePrefixList.CHUNK_SHIFT) + 2)][];
						cumulativeTermCount = 0;
						for (SimulatedProcess tp : terminated) {
							int chunkIdx = cumulativeTermCount >>> ImmutablePrefixList.CHUNK_SHIFT;
							if (termChunks[chunkIdx] == null) {
								termChunks[chunkIdx] = new Object[ImmutablePrefixList.CHUNK_SIZE];
							}
							termChunks[chunkIdx][cumulativeTermCount & (ImmutablePrefixList.CHUNK_SIZE - 1)] = tp;
							cumulativeTermCount++;
						}
					}
				} else if (usedDeltaTerminated) {
					terminated = lastTerminatedSnapshot;
				} else {
					terminated = inferTerminatedProcesses(
							effectiveConfig.getProcesses(), executedTicks, runningCores, ready, blocked);
				}

				Map<Integer, Integer> activePrios = parseActivePriorities(
						entry.get("activePriorities"), processByName, ctx + ".activePriorities");

				boolean priorityBoosted = requireBoolean(entry, "priorityBoosted", ctx);
				boolean icppViolation = requireBoolean(entry, "icppViolation", ctx);
				boolean deadlineMissed = requireBoolean(entry, "deadlineMissed", ctx);
				boolean deadlock = requireBoolean(entry, "deadlock", ctx);
				String decisionReason = optionalString(entry, "decisionReason", ctx);

				StateBuilder builder = State.builder(duration)
						.ready(ready)
						.attributedResources(attributed)
						.blocked(blocked)
						.terminated(terminated)
						.activePriorities(activePrios)
						.priorityInversion(priorityBoosted)
						.ceilingPriorityViolation(icppViolation)
						.deadlineMissed(deadlineMissed)
						.deadlock(deadlock)
						.decisionReason(decisionReason);
				if (!runningCores.isEmpty()) {
					builder.runningProcesses(runningCores);
				} else {
					builder.running(running);
				}
				tickStates.add(builder.build());

				// Advance executed tick counters for non-terminal intervals (used for AccessMode/legacy terminated inference)
				if (idx < rawTimeline.size() - 1) {
					if (!runningCores.isEmpty()) {
						for (SimulatedProcess cp : runningCores) {
							if (cp != null) {
								executedTicks.merge(cp.getId(), duration, Integer::sum);
							}
						}
					} else if (running != null) {
						executedTicks.merge(running.getId(), duration, Integer::sum);
					}
				}
				expectedTick += duration;
			}

			SimulationTrace trace = SimulationTrace.fromTickSnapshots(
					baseConfig, effectiveConfig, tickStates, true, label);
			try {
				SchedulerInvariants.verifyTrace(trace);
			} catch (IllegalStateException ex) {
				throw new IOException("Simulation trace failed invariant verification: " + ex.getMessage(), ex);
			}
			return trace;
		} catch (IOException e) {
			throw e;
		} catch (Exception e) {
			throw new IOException("Failed to parse simulation output YAML (" + label + "): " + e.getMessage(), e);
		}
	}

	private static SimulatedProcess resolveOptionalProcess(
			Object raw,
			Map<String, SimulatedProcess> processByName,
			String context) throws IOException {
		if (raw == null) {
			return null;
		}
		if (!(raw instanceof String name) || name.isBlank()) {
			throw new IOException("Expected process name string or null in " + context);
		}
		SimulatedProcess proc = processByName.get(name);
		if (proc == null) {
			throw new IOException("Unknown process '" + name + "' in " + context);
		}
		return proc;
	}

	private static List<SimulatedProcess> resolveProcessList(
			List<Object> rawList,
			Map<String, SimulatedProcess> processByName,
			String context) throws IOException {
		List<SimulatedProcess> list = new ArrayList<>(rawList.size());
		for (int i = 0; i < rawList.size(); i++) {
			Object item = rawList.get(i);
			if (!(item instanceof String name) || name.isBlank()) {
				throw new IOException("Expected non-empty process name at " + context + "[" + i + "]");
			}
			SimulatedProcess proc = processByName.get(name);
			if (proc == null) {
				throw new IOException("Unknown process '" + name + "' at " + context + "[" + i + "]");
			}
			list.add(proc);
		}
		return list;
	}

	private static List<ResourceAttribution> parseResourceAttributions(
			Object rawObj,
			Map<String, Resource> resourceByName,
			Map<String, SimulatedProcess> processByName,
			Map<Integer, Integer> executedTicks,
			String context) throws IOException {
		if (rawObj == null) {
			return List.of();
		}
		Map<String, Object> rawMap = requireMap(rawObj, context);
		List<ResourceAttribution> result = new ArrayList<>(rawMap.size());
		for (Map.Entry<String, Object> entry : rawMap.entrySet()) {
			String resName = entry.getKey();
			Resource resource = resourceByName.get(resName);
			if (resource == null) {
				throw new IOException("Unknown resource '" + resName + "' in " + context);
			}
			if (!(entry.getValue() instanceof List<?> rawProcs)) {
				throw new IOException("Expected process list for resource '" + resName + "' in " + context);
			}
			List<SimulatedProcess> procs = new ArrayList<>(rawProcs.size());
			List<AccessMode> modes = new ArrayList<>(rawProcs.size());
			for (Object pObj : rawProcs) {
				if (!(pObj instanceof String pName) || pName.isBlank()) {
					throw new IOException("Expected process name for resource '" + resName + "' in " + context);
				}
				SimulatedProcess proc = processByName.get(pName);
				if (proc == null) {
					throw new IOException("Unknown process '" + pName + "' for resource '" + resName + "' in " + context);
				}
				procs.add(proc);
				modes.add(inferAccessMode(proc, resource, executedTicks.getOrDefault(proc.getId(), 0), rawProcs.size()));
			}
			if (!procs.isEmpty()) {
				result.add(new ResourceAttribution(resource, procs, modes));
			}
		}
		return result;
	}

	private static AccessMode inferAccessMode(
			SimulatedProcess proc,
			Resource resource,
			int executed,
			int concurrentCount) {
		AccessMode fallback = null;
		for (Access acc : proc.getAccessesList()) {
			if (!resource.equals(acc.getResource())) {
				continue;
			}
			if (executed >= acc.getRequestTime() && executed <= acc.getRequestTime() + acc.getDuration()) {
				return acc.getMode();
			}
			if (fallback == null) {
				fallback = acc.getMode();
			}
		}
		if (fallback != null) {
			return fallback;
		}
		if (resource instanceof NoPreemptiveResource && concurrentCount > resource.getMultiplicity()) {
			return AccessMode.SHARED;
		}
		return AccessMode.EXCLUSIVE;
	}

	private static List<SimulatedProcess> inferTerminatedProcesses(
			List<SimulatedProcess> allProcesses,
			Map<Integer, Integer> executedTicks,
			List<SimulatedProcess> runningCores,
			List<SimulatedProcess> ready,
			List<ResourceAttribution> blocked) {
		Set<Integer> activeIds = new HashSet<>();
		for (SimulatedProcess p : runningCores) {
			if (p != null) {
				activeIds.add(p.getId());
			}
		}
		for (SimulatedProcess p : ready) {
			if (p != null) {
				activeIds.add(p.getId());
			}
		}
		for (ResourceAttribution ra : blocked) {
			for (SimulatedProcess p : ra.getProcessList()) {
				if (p != null) {
					activeIds.add(p.getId());
				}
			}
		}
		List<SimulatedProcess> terminated = new ArrayList<>();
		for (SimulatedProcess p : allProcesses) {
			if (!activeIds.contains(p.getId())
					&& executedTicks.getOrDefault(p.getId(), 0) >= p.getExecutionTime()) {
				terminated.add(p);
			}
		}
		return terminated;
	}

	private static Map<Integer, Integer> parseActivePriorities(
			Object rawObj,
			Map<String, SimulatedProcess> processByName,
			String context) throws IOException {
		if (rawObj == null) {
			return Map.of();
		}
		Map<String, Object> rawMap = requireMap(rawObj, context);
		Map<Integer, Integer> prios = new HashMap<>(rawMap.size());
		for (Map.Entry<String, Object> entry : rawMap.entrySet()) {
			String name = entry.getKey();
			Object val = entry.getValue();
			int prio;
			if (val instanceof Integer i) {
				prio = i;
			} else if (val instanceof Long l && l >= Integer.MIN_VALUE && l <= Integer.MAX_VALUE) {
				prio = l.intValue();
			} else {
				throw new IOException("Expected integer priority for '" + name + "' in " + context);
			}
			SimulatedProcess proc = processByName.get(name);
			if (proc != null) {
				prios.put(proc.getId(), Integer.valueOf(prio));
			} else {
				throw new IOException("Unknown process '" + name + "' in " + context);
			}
		}
		return prios;
	}

	private static Map<String, Object> requireMap(Object raw, String context) throws IOException {
		if (!(raw instanceof Map<?, ?> map)) {
			throw new IOException("Expected YAML mapping in " + context);
		}
		Map<String, Object> result = new LinkedHashMap<>();
		for (Map.Entry<?, ?> entry : map.entrySet()) {
			if (!(entry.getKey() instanceof String key)) {
				throw new IOException("Non-string key in " + context + ": " + entry.getKey());
			}
			result.put(key, entry.getValue());
		}
		return result;
	}

	private static String requireString(Map<String, Object> map, String key, String context) throws IOException {
		if (!map.containsKey(key) || map.get(key) == null) {
			throw new IOException("Missing required field '" + key + "' in " + context);
		}
		Object value = map.get(key);
		if (!(value instanceof String str) || str.isBlank()) {
			throw new IOException("Expected non-empty string for '" + key + "' in " + context);
		}
		return str;
	}

	private static String optionalString(Map<String, Object> map, String key, String context) throws IOException {
		if (!map.containsKey(key) || map.get(key) == null) {
			return "";
		}
		Object value = map.get(key);
		if (!(value instanceof String str)) {
			throw new IOException("Expected string for '" + key + "' in " + context);
		}
		return str;
	}

	private static int requireInt(Map<String, Object> map, String key, String context) throws IOException {
		if (!map.containsKey(key) || map.get(key) == null) {
			throw new IOException("Missing required field '" + key + "' in " + context);
		}
		Object value = map.get(key);
		if (value instanceof Integer i) {
			return i;
		}
		if (value instanceof Long l && l >= Integer.MIN_VALUE && l <= Integer.MAX_VALUE) {
			return l.intValue();
		}
		throw new IOException("Expected integer for '" + key + "' in " + context + ", got: " + value);
	}

	private static boolean requireBoolean(Map<String, Object> map, String key, String context) throws IOException {
		if (!map.containsKey(key) || map.get(key) == null) {
			throw new IOException("Missing required field '" + key + "' in " + context);
		}
		Object value = map.get(key);
		if (value instanceof Boolean b) {
			return b;
		}
		throw new IOException("Expected boolean for '" + key + "' in " + context + ", got: " + value);
	}

	@SuppressWarnings("unchecked")
	private static List<Object> requireList(Map<String, Object> map, String key, String context) throws IOException {
		if (!map.containsKey(key) || map.get(key) == null) {
			throw new IOException("Missing required list '" + key + "' in " + context);
		}
		Object value = map.get(key);
		if (!(value instanceof List<?> list)) {
			throw new IOException("Expected YAML sequence for '" + key + "' in " + context);
		}
		return (List<Object>) list;
	}
}
