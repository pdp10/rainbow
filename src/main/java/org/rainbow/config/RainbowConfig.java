/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006. E-mail: piero.dallepezze@gmail.com
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 *
 * File: RainbowConfig.java
 * Package: org.rainbow.config
 * Author: Dalle Pezze Piero
 */
package org.rainbow.config;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.rainbow.language.Language;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/**
 * Global configuration facade backed by an atomic {@link SystemBounds} snapshot
 * and YAML persistence ({@code config/config.yaml} conforming to
 * {@code schemas/rainbow-system-config.schema.json} with
 * {@code ~/.config/rainbow/config.yaml} fallback).
 *
 * @author Piero Dalle Pezze
 */
public final class RainbowConfig {

	/** Semantic version of the Rainbow application. */
	public static final String APPLICATION_VERSION = "4.19.2";

	/** Default window title and configured application name. */
	public static final String DEFAULT_APPLICATION_NAME = "Rainbow " + APPLICATION_VERSION;

	private static final System.Logger LOG = System.getLogger(RainbowConfig.class.getName());
	private static final String SCHEMA_VERSION = "2.0";
	private static final String RELATIVE_CONFIG_PATH = "config/config.yaml";

	private static final Set<String> ROOT_KEYS = Set.of("version", "application_name", "bounds", "ui");
	private static final Set<String> UI_KEYS = Set.of("language", "theme", "look_and_feel", "colorblind_palette");

	private static final AtomicReference<SystemBounds> boundsRef =
			new AtomicReference<SystemBounds>(SystemBounds.defaults());

	private static volatile String applicationName = DEFAULT_APPLICATION_NAME;
	private static volatile String language = Language.getLanguages()[0].getName();
	private static volatile String theme = "Light";
	private static volatile boolean colorblindPalette = false;
	private static volatile String laf = "JavaFX";
	private static volatile String lastErrorField = "";

	private static final String[] SCHEDULING_POLICIES = new String[] {
			"First In First Out",
			"Shortest Job First",
			"Shortest Remaining Time First",
			"Round Robin",
			"Priority Round Robin",
			"Preemptive on Priority Round Robin",
			"Highest Priority First",
			"Preemptive Highest Priority First",
			"Highest Remaining Ratio First",
			"Multilevel Feedback",
			"Preemptive Multilevel Feedback",
			"Multilevel Feedback Dynamic Quantum",
			"Preemptive Multilevel Feedback Dynamic Quantum",
			"Linux CFS (SCHED_OTHER)",
			"Linux EEVDF (SCHED_OTHER 6.6+)",
			"Linux SCHED_FIFO (Real-Time)",
			"Linux SCHED_RR (Real-Time)",
			"Linux SCHED_DEADLINE (EDF)",
			"Linux Unified (RT + CFS)",
			"Windows NT Priority (32-Level)",
			"Windows 11 Foreground / EcoQoS",
			"macOS XNU Mach Timeshare",
			"macOS QoS Unified (XNU Clutch)",
			"Rate-Monotonic (RMS)",
			"Deadline-Monotonic (DMS)",
			"Least Laxity First (LLF)",
			"ARINC 653 Partitioned (TDMA)",
			"Mixed-Criticality FP (HI/LO)",
			"AI Tiresias (Least-Attained Service)",
			"AI LLM Continuous Batching (Chunked Prefill)",
			"AI SLO-Aware Inference (Clockwork)",
			"AI Gang Co-Scheduling (Distributed Training)",
			"FreeBSD ULE (Interactive)",
			"MINIX 3 Microkernel (16-Level)",
			"Stride Scheduling (Proportional Share)",
			"Lottery Scheduling (Proportional Share)",
			"Weighted Fair Queuing (WFQ / DRR)",
			"Real-Time Deferrable Server",
			"Virtual Round Robin (VRR)",
			"Fair-Share Scheduling (Group-Fair)",
			"Guaranteed Scheduling (Entitled Ratio)",
			"MLFQ with Periodic Boost (OSTEP)",
			"HPF with Aging (Starvation-Free)",
			"Real-Time Sporadic Server (POSIX)",
			"Constant Bandwidth Server (EDF-CBS)"
	};

	private static final String[] SCHEDULING_POLICIES_ICPP = new String[] {
			"First In First Out",
			"Shortest Job First",
			"Priority Round Robin",
			"Preemptive on Priority Round Robin",
			"Highest Priority First",
			"Preemptive Highest Priority First",
			"Highest Remaining Ratio First",
			"Linux SCHED_FIFO (Real-Time)",
			"Linux SCHED_RR (Real-Time)",
			"Linux SCHED_DEADLINE (EDF)",
			"Linux Unified (RT + CFS)",
			"Windows NT Priority (32-Level)",
			"Windows 11 Foreground / EcoQoS",
			"macOS XNU Mach Timeshare",
			"macOS QoS Unified (XNU Clutch)",
			"Rate-Monotonic (RMS)",
			"Deadline-Monotonic (DMS)",
			"Least Laxity First (LLF)",
			"ARINC 653 Partitioned (TDMA)",
			"Mixed-Criticality FP (HI/LO)",
			"AI Tiresias (Least-Attained Service)",
			"AI LLM Continuous Batching (Chunked Prefill)",
			"AI SLO-Aware Inference (Clockwork)",
			"AI Gang Co-Scheduling (Distributed Training)",
			"FreeBSD ULE (Interactive)",
			"MINIX 3 Microkernel (16-Level)",
			"Stride Scheduling (Proportional Share)",
			"Lottery Scheduling (Proportional Share)",
			"Weighted Fair Queuing (WFQ / DRR)",
			"Real-Time Deferrable Server",
			"Virtual Round Robin (VRR)",
			"Fair-Share Scheduling (Group-Fair)",
			"Guaranteed Scheduling (Entitled Ratio)",
			"MLFQ with Periodic Boost (OSTEP)",
			"HPF with Aging (Starvation-Free)",
			"Real-Time Sporadic Server (POSIX)",
			"Constant Bandwidth Server (EDF-CBS)"
	};

	private static final String[] ASSIGNMENT_POLICIES = new String[] {
			"First In First Out",
			"Random",
			"Highest Priority First",
			"CFS Fair (Lowest Executed Time)",
			"Shortest Remaining Time First",
			"Reader-Preferring RW",
			"Writer-Preferring RW",
			"Windows SRW Lock (Fair RW)",
			"macOS os_unfair_lock (QoS)",
			"macOS XNU QoS RW Lock",
			"EDF (Earliest Deadline First)",
			"AI Dominant Resource Fairness (DRF)",
			"Banker's Algorithm (Deadlock Avoidance)",
			"Aging Priority (Starvation-Free)",
			"Wait-Die (Deadlock Prevention)"
	};

	private RainbowConfig() {
	}

	private static Path resolveReadPath() {
		Path local = Paths.get(RELATIVE_CONFIG_PATH);
		if (Files.isRegularFile(local)) {
			return local;
		}
		Path userFile = userConfigPath();
		if (Files.isRegularFile(userFile)) {
			return userFile;
		}
		return local;
	}

	private static Path resolveWritePath() {
		Path local = Paths.get(RELATIVE_CONFIG_PATH);
		if (Files.isWritable(local) || (local.getParent() != null && Files.isWritable(local.getParent()))) {
			return local;
		}
		return userConfigPath();
	}

	/**
	 * Returns the user-scoped directory under {@code ~/.config/rainbow}.
	 *
	 * @return path to user configuration directory
	 */
	public static Path getUserConfigDirectory() {
		String home = System.getProperty("user.home", ".");
		return Paths.get(home, ".config", "rainbow");
	}

	private static Path userConfigPath() {
		return getUserConfigDirectory().resolve("config.yaml");
	}

	/**
	 * Initializes Rainbow configuration from YAML ({@code config/config.yaml}, user config,
	 * or classpath fallback). Loads built-in defaults if missing or invalid.
	 *
	 * @return {@code true} if YAML configuration was parsed and validated without errors
	 */
	public static boolean setRainbowConfig() {
		Path yamlFile = resolveReadPath();
		try {
			Object parsed;
			LoaderOptions loaderOptions = new LoaderOptions();
			loaderOptions.setAllowDuplicateKeys(false);
			Yaml yaml = new Yaml(new SafeConstructor(loaderOptions));

			if (Files.isRegularFile(yamlFile)) {
				try (Reader reader = Files.newBufferedReader(yamlFile, StandardCharsets.UTF_8)) {
					parsed = yaml.load(reader);
				}
			} else {
				try (InputStream cpStream = RainbowConfig.class.getResourceAsStream("/config/config.yaml")) {
					if (cpStream == null) {
						setDefaultRainbowConfig();
						return false;
					}
					try (Reader reader = new InputStreamReader(cpStream, StandardCharsets.UTF_8)) {
						parsed = yaml.load(reader);
					}
				}
			}

			Map<String, Object> root = requireMap(parsed, "root config");
			for (String key : root.keySet()) {
				if (!ROOT_KEYS.contains(key)) {
					throw new IllegalArgumentException("Unknown config field: " + key);
				}
			}
			String version = requireString(root, "version");
			if (!SCHEMA_VERSION.equals(version)) {
				throw new IllegalArgumentException("Unsupported config version: " + version);
			}
			String parsedName = requireString(root, "application_name");
			Map<String, Object> boundsMap = requireMap(root.get("bounds"), "bounds");
			Map<String, Object> uiMap = requireMap(root.get("ui"), "ui");
			for (String key : uiMap.keySet()) {
				if (!UI_KEYS.contains(key)) {
					throw new IllegalArgumentException("Unknown ui field: " + key);
				}
			}

			int maxProcs = requireInt(boundsMap, "max_number_processes");
			int maxRes = requireInt(boundsMap, "max_number_resources");
			int maxAcc = requireInt(boundsMap, "max_number_accesses");
			int maxAt = requireInt(boundsMap, "max_activation_time");
			int maxEt = requireInt(boundsMap, "max_execution_time");
			int minPrio = requireInt(boundsMap, "min_priority");
			int maxPrio = requireInt(boundsMap, "max_priority");
			int minCeil = requireInt(boundsMap, "min_ceiling_priority");
			int maxCeil = requireInt(boundsMap, "max_ceiling_priority");
			int maxMult = requireInt(boundsMap, "max_multiplicity");
			int maxQ = requireInt(boundsMap, "max_quantum");
			int maxMf = requireInt(boundsMap, "number_levels_MF_policies");

			String parsedLang = requireString(uiMap, "language");
			String parsedTheme = requireString(uiMap, "theme");
			String parsedLaf = requireString(uiMap, "look_and_feel");
			boolean parsedColorblind = uiMap.get("colorblind_palette") instanceof Boolean b && b;

			SystemBounds candidate = new SystemBounds(
					maxProcs, maxRes, maxAcc, maxAt, maxEt,
					minPrio, maxPrio, minCeil, maxCeil,
					maxMult, maxQ, maxMf, SystemBounds.DEFAULT_MAX_LENGTH_SIMULATION);
			String invalidField = candidate.findFirstInvalidField();
			if (invalidField != null) {
				lastErrorField = invalidField;
				LOG.log(System.Logger.Level.WARNING, "{0} contains an error in {1}. Restoring defaults.",
						yamlFile, invalidField);
				setDefaultRainbowConfig();
				return false;
			}

			applicationName = parsedName;
			boundsRef.set(candidate);
			language = parsedLang;
			theme = parsedTheme;
			laf = parsedLaf;
			colorblindPalette = parsedColorblind;
		} catch (IOException ex) {
			LOG.log(System.Logger.Level.WARNING, "I/O error reading config file {0}: {1}",
					yamlFile, ex.getMessage());
			setDefaultRainbowConfig();
			return false;
		} catch (Exception ex) {
			LOG.log(System.Logger.Level.WARNING, "Invalid config file {0}: {1}",
					yamlFile, ex.getMessage());
			setDefaultRainbowConfig();
			return false;
		}

		if (!validateLanguage()) {
			LOG.log(System.Logger.Level.WARNING, "{0} contains an invalid language setting.", yamlFile);
		}
		if (!validateTheme()) {
			LOG.log(System.Logger.Level.WARNING, "{0} contains an invalid theme setting.", yamlFile);
		}
		if (!validateLookAndFeel()) {
			LOG.log(System.Logger.Level.WARNING, "{0} contains an invalid look_and_feel setting.", yamlFile);
		}
		return true;
	}

	private static Map<String, Object> requireMap(Object raw, String context) {
		if (!(raw instanceof Map<?, ?> map)) {
			throw new IllegalArgumentException("Expected mapping in " + context);
		}
		Map<String, Object> out = new LinkedHashMap<String, Object>();
		for (Map.Entry<?, ?> entry : map.entrySet()) {
			if (!(entry.getKey() instanceof String key)) {
				throw new IllegalArgumentException("Expected string key in " + context);
			}
			out.put(key, entry.getValue());
		}
		return out;
	}

	private static String requireString(Map<String, Object> map, String key) {
		Object v = map.get(key);
		if (!(v instanceof String str) || str.isBlank()) {
			throw new IllegalArgumentException("Missing or invalid string: " + key);
		}
		return str;
	}

	private static int requireInt(Map<String, Object> map, String key) {
		Object v = map.get(key);
		if (v instanceof Integer i) {
			return i;
		}
		if (v instanceof Long l && l >= Integer.MIN_VALUE && l <= Integer.MAX_VALUE) {
			return l.intValue();
		}
		throw new IllegalArgumentException("Missing or invalid integer: " + key);
	}

	private static void setDefaultRainbowConfig() {
		applicationName = DEFAULT_APPLICATION_NAME;
		boundsRef.set(SystemBounds.defaults());
		language = Language.getLanguages()[0].getName();
		theme = "Light";
		colorblindPalette = false;
		laf = "JavaFX";
		LOG.log(System.Logger.Level.INFO, "Restored default Rainbow configuration.");
	}

	private static boolean validateTheme() {
		if (theme == null) {
			theme = "Light";
			return false;
		}
		if (theme.equals("Light") || theme.equals("Dark") || theme.equals("System")) {
			return true;
		}
		if (theme.equals("Default Theme")
				|| theme.equals("Look and Feel Theme")
				|| theme.equals("Blue Highlight Theme")
				|| theme.equals("Slim Flat Theme")
				|| theme.equals("Gradient Theme")
				|| theme.equals("Shaped Gradient Theme")
				|| theme.equals("Soft Blue Ice Theme")
				|| theme.equals("Classic Theme")) {
			theme = "Light";
			return true;
		}
		theme = "Light";
		return false;
	}

	private static boolean validateLookAndFeel() {
		if ("JavaFX".equals(laf)
				|| "System".equals(laf)
				|| "InfoNode".equals(laf)
				|| "JGoodies".equals(laf)
				|| "NimRod".equals(laf)) {
			return true;
		}
		laf = "JavaFX";
		return false;
	}

	private static boolean validateLanguage() {
		final Language.LanguageItem[] languages = Language.getLanguages();
		for (Language.LanguageItem lang : languages) {
			if (language.equals(lang.getName())) {
				return true;
			}
		}
		LOG.log(System.Logger.Level.WARNING, "Language {0} does not exist; falling back to default.", language);
		language = Language.getLanguages()[0].getName();
		return false;
	}

	/**
	 * Saves the selected UI theme to the active YAML configuration file.
	 *
	 * @param themeName theme name (for example {@code "Light"} or {@code "Dark"})
	 * @return {@code true} if saved successfully, {@code false} otherwise
	 */
	public static boolean saveTheme(String themeName) {
		theme = themeName;
		return saveConfiguration();
	}

	/**
	 * Saves whether the colorblind-safe process palette is enabled.
	 *
	 * @param enabled {@code true} to enable the colorblind-safe palette
	 * @return {@code true} if saved successfully, {@code false} otherwise
	 */
	public static boolean saveColorblindPalette(boolean enabled) {
		colorblindPalette = enabled;
		return saveConfiguration();
	}

	/**
	 * Saves the selected look-and-feel identifier to the active YAML configuration file.
	 *
	 * @param lafName look-and-feel identifier
	 * @return {@code true} if saved successfully, {@code false} otherwise
	 */
	public static boolean saveLookAndFeel(String lafName) {
		laf = lafName;
		return saveConfiguration();
	}

	/**
	 * Saves the selected language to the active YAML configuration file.
	 *
	 * @param newLanguage language name or native display name
	 * @return {@code true} if saved successfully, {@code false} otherwise
	 */
	public static boolean saveLanguage(String newLanguage) {
		final Language.LanguageItem[] languages = Language.getLanguages();
		boolean found = false;
		if (newLanguage != null) {
			for (Language.LanguageItem lang : languages) {
				if (newLanguage.equals(lang.getName())) {
					language = newLanguage;
					found = true;
					break;
				} else if (newLanguage.equalsIgnoreCase(lang.getDisplayName())) {
					language = lang.getName();
					found = true;
					break;
				}
			}
		}
		if (!found) {
			language = Language.getLanguages()[0].getName();
			LOG.log(System.Logger.Level.WARNING, "Language {0} does not exist; falling back to default.", newLanguage);
		}
		return saveConfiguration();
	}

	private static boolean saveConfiguration() {
		Path targetPath = resolveWritePath();
		boolean saved = true;
		String timestamp = ZonedDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
		SystemBounds b = boundsRef.get();

		Map<String, Object> bounds = new LinkedHashMap<String, Object>();
		bounds.put("max_number_processes", b.maxProcessesNumber());
		bounds.put("max_number_resources", b.maxResourcesNumber());
		bounds.put("max_number_accesses", b.maxAccessesNumber());
		bounds.put("max_activation_time", b.maxActivationTime());
		bounds.put("max_execution_time", b.maxExecutionTime());
		bounds.put("min_priority", b.minPriority());
		bounds.put("max_priority", b.maxPriority());
		bounds.put("min_ceiling_priority", b.minCeilingPriority());
		bounds.put("max_ceiling_priority", b.maxCeilingPriority());
		bounds.put("max_multiplicity", b.maxMultiplicity());
		bounds.put("max_quantum", b.maxQuantum());
		bounds.put("number_levels_MF_policies", b.maxLevelInMFpolicies());

		Map<String, Object> ui = new LinkedHashMap<String, Object>();
		ui.put("language", language);
		ui.put("theme", theme);
		ui.put("look_and_feel", laf);
		if (colorblindPalette) {
			ui.put("colorblind_palette", Boolean.TRUE);
		}

		Map<String, Object> root = new LinkedHashMap<String, Object>();
		root.put("version", SCHEMA_VERSION);
		root.put("application_name", applicationName);
		root.put("bounds", bounds);
		root.put("ui", ui);

		DumperOptions dumperOptions = new DumperOptions();
		dumperOptions.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
		dumperOptions.setPrettyFlow(true);
		dumperOptions.setIndent(2);
		Yaml yaml = new Yaml(dumperOptions);

		try {
			if (targetPath.getParent() != null) {
				Files.createDirectories(targetPath.getParent());
			}
			try (Writer writer = Files.newBufferedWriter(targetPath, StandardCharsets.UTF_8)) {
				writer.write("# yaml-language-server: $schema=../schemas/rainbow-system-config.schema.json\n");
				writer.write("# Updated on: " + timestamp + "\n");
				yaml.dump(root, writer);
			}
		} catch (IOException e) {
			LOG.log(System.Logger.Level.WARNING, "Cannot save Rainbow configuration: {0}", e.getMessage());
			saved = false;
		}
		if (saved) {
			LOG.log(System.Logger.Level.DEBUG, "Saved Rainbow configuration to {0}", targetPath);
		}
		return saved;
	}

	/**
	 * Validates and saves core Rainbow bounds and application name to YAML.
	 *
	 * @param applicationNameValue      configured application name
	 * @param maxProcessesValue         maximum number of processes
	 * @param maxResourcesValue         maximum number of resources
	 * @param maxAccessesValue          maximum number of resource accesses
	 * @param maxATValue                maximum process activation time
	 * @param maxETValue                maximum process execution time
	 * @param minPriorityValue          minimum base process priority
	 * @param maxPriorityValue          maximum base process priority
	 * @param minCeilingPriorityValue   minimum resource ceiling priority
	 * @param maxCeilingPriorityValue   maximum resource ceiling priority
	 * @param maxMultiplicityValue      maximum resource multiplicity
	 * @param maxQuantumValue           maximum time slice / quantum
	 * @param maxLevelInMFpoliciesValue number of multilevel feedback queues
	 * @return {@code true} if validation errors occurred (so defaults were restored);
	 *         {@code false} if saved successfully
	 */
	public static boolean saveConfiguration(String applicationNameValue,
			int maxProcessesValue, int maxResourcesValue, int maxAccessesValue,
			int maxATValue, int maxETValue, int minPriorityValue,
			int maxPriorityValue, int minCeilingPriorityValue,
			int maxCeilingPriorityValue, int maxMultiplicityValue,
			int maxQuantumValue, int maxLevelInMFpoliciesValue) {
		SystemBounds candidate = new SystemBounds(
				maxProcessesValue, maxResourcesValue, maxAccessesValue,
				maxATValue, maxETValue, minPriorityValue, maxPriorityValue,
				minCeilingPriorityValue, maxCeilingPriorityValue,
				maxMultiplicityValue, maxQuantumValue, maxLevelInMFpoliciesValue,
				boundsRef.get().maxLengthSimulation());
		String invalid = candidate.findFirstInvalidField();
		if (invalid != null) {
			lastErrorField = invalid;
			LOG.log(System.Logger.Level.WARNING, "Invalid Rainbow config field {0}; restoring defaults.", invalid);
			setDefaultRainbowConfig();
			validateLanguage();
			validateLookAndFeel();
			return true;
		}
		applicationName = applicationNameValue;
		boundsRef.set(candidate);
		saveConfiguration();
		return false;
	}

	/**
	 * Returns the immutable active {@link SystemBounds} snapshot.
	 *
	 * @return active system bounds
	 */
	public static SystemBounds getBounds() {
		return boundsRef.get();
	}

	/**
	 * Returns the semantic version of the application.
	 *
	 * @return application version string
	 */
	public static String getApplicationVersion() {
		return APPLICATION_VERSION;
	}

	/**
	 * Returns the configured application name.
	 *
	 * @return application name
	 */
	public static String getApplicationName() {
		return applicationName;
	}

	/**
	 * Returns the supported resource assignment policy names.
	 *
	 * @return copy of assignment policy names
	 */
	public static String[] getAssignmentPolicies() {
		return ASSIGNMENT_POLICIES.clone();
	}

	/**
	 * Returns the supported CPU scheduling policy names.
	 *
	 * @return copy of scheduling policy names
	 */
	public static String[] getSchedulingPolicies() {
		return SCHEDULING_POLICIES.clone();
	}

	/**
	 * Returns scheduling policy names compatible with ICPP.
	 *
	 * @return copy of ICPP-compatible scheduling policy names
	 */
	public static String[] getSchedulingPoliciesICPP() {
		return SCHEDULING_POLICIES_ICPP.clone();
	}

	/** Returns maximum process activation time.
	 * @return maximum process activation time. */
	public static int getMaxActivationTime() {
		return boundsRef.get().maxActivationTime();
	}

	/** Returns maximum ICPP ceiling priority.
	 * @return maximum ICPP ceiling priority. */
	public static int getMaxCeilingPriority() {
		return boundsRef.get().maxCeilingPriority();
	}

	/** Returns maximum process execution duration.
	 * @return maximum process execution duration. */
	public static int getMaxExecutionTime() {
		return boundsRef.get().maxExecutionTime();
	}

	/** Returns maximum resource multiplicity.
	 * @return maximum resource multiplicity. */
	public static int getMaxMultiplicity() {
		return boundsRef.get().maxMultiplicity();
	}

	/** Returns maximum process base priority.
	 * @return maximum process base priority. */
	public static int getMaxPriority() {
		return boundsRef.get().maxPriority();
	}

	/** Returns maximum configured processes.
	 * @return maximum configured processes. */
	public static int getMaxProcessesNumber() {
		return boundsRef.get().maxProcessesNumber();
	}

	/** Returns maximum quantum in ticks.
	 * @return maximum quantum in ticks. */
	public static int getMaxQuantum() {
		return boundsRef.get().maxQuantum();
	}

	/** Returns maximum configured resources.
	 * @return maximum configured resources. */
	public static int getMaxResourcesNumber() {
		return boundsRef.get().maxResourcesNumber();
	}

	/** Returns minimum ICPP ceiling priority.
	 * @return minimum ICPP ceiling priority. */
	public static int getMinCeilingPriority() {
		return boundsRef.get().minCeilingPriority();
	}

	/** Returns minimum process base priority.
	 * @return minimum process base priority. */
	public static int getMinPriority() {
		return boundsRef.get().minPriority();
	}

	/** Returns maximum configured resource accesses.
	 * @return maximum configured resource accesses. */
	public static int getMaxAccessesNumber() {
		return boundsRef.get().maxAccessesNumber();
	}

	/** Returns maximum multilevel feedback queue levels.
	 * @return maximum multilevel feedback queue levels. */
	public static int getMaxLevelInMFpolicies() {
		return boundsRef.get().maxLevelInMFpolicies();
	}

	/** Returns maximum simulation length in ticks.
	 * @return maximum simulation length in ticks. */
	public static int getMaxLengthSimulation() {
		return boundsRef.get().maxLengthSimulation();
	}

	/** Returns configured UI language name.
	 * @return configured UI language name. */
	public static String getLanguage() {
		return language;
	}

	/** Returns configured UI theme name.
	 * @return configured UI theme name. */
	public static String getTheme() {
		return theme;
	}

	/** Returns whether colorblind-safe palette mode is enabled.
	 * @return {@code true} when colorblind-safe palette is enabled */
	public static boolean isColorblindPalette() {
		return colorblindPalette;
	}

	/** Returns configured look-and-feel identifier.
	 * @return configured look-and-feel identifier. */
	public static String getLookAndFeel() {
		return laf;
	}

	static String getLastErrorField() {
		return lastErrorField;
	}

	private static final int MAX_RECENT_FILES = 8;

	/**
	 * Returns recently opened or saved scenario file paths (newest first), filtered to files
	 * that still exist on disk.
	 *
	 * @return list of existing recent scenario paths (at most 8 entries)
	 */
	public static List<Path> getRecentFiles() {
		Path store = getUserConfigDirectory().resolve("recent.txt");
		List<Path> result = new ArrayList<Path>();
		if (!Files.isRegularFile(store)) {
			return result;
		}
		try {
			for (String line : Files.readAllLines(store, StandardCharsets.UTF_8)) {
				String trimmed = line.trim();
				if (trimmed.isEmpty()) {
					continue;
				}
				Path p = Paths.get(trimmed);
				if (Files.isRegularFile(p) && !result.contains(p)) {
					result.add(p);
					if (result.size() >= MAX_RECENT_FILES) {
						break;
					}
				}
			}
		} catch (IOException ex) {
			LOG.log(System.Logger.Level.DEBUG, "Unable to read recent files list: {0}", ex.getMessage());
		}
		return result;
	}

	/**
	 * Prepends {@code file} to the persisted recent scenarios list under {@code ~/.config/rainbow/recent.txt}.
	 *
	 * @param file scenario YAML path to record
	 */
	public static void addRecentFile(Path file) {
		if (file == null) {
			return;
		}
		Path abs = file.toAbsolutePath().normalize();
		List<Path> current = getRecentFiles();
		List<String> updated = new ArrayList<String>(MAX_RECENT_FILES);
		updated.add(abs.toString());
		for (Path p : current) {
			if (!p.equals(abs) && updated.size() < MAX_RECENT_FILES) {
				updated.add(p.toString());
			}
		}
		Path store = getUserConfigDirectory().resolve("recent.txt");
		try {
			Files.createDirectories(store.getParent());
			Files.write(store, updated, StandardCharsets.UTF_8);
		} catch (IOException ex) {
			LOG.log(System.Logger.Level.DEBUG, "Unable to save recent files list: {0}", ex.getMessage());
		}
	}
}
