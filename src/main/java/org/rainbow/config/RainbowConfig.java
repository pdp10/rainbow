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

import java.io.File;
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
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.rainbow.language.Language;
import org.rainbow.language.LanguageItem;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/**
 * Global configuration facade backed by an atomic {@link SystemBounds} snapshot,
 * unified {@link UiSettings}, and user-scoped YAML persistence conforming to
 * {@code schemas/rainbow-system-config.schema.json}:
 * <ul>
 * <li>Linux / Unix: {@code ~/.local/rainbow/config.yaml}</li>
 * <li>macOS: {@code ~/Library/Application Support/Rainbow/config.yaml}</li>
 * <li>Windows: {@code %APPDATA%\Rainbow\config.yaml}</li>
 * </ul>
 * <p>
 * The bundled {@code config/config.yaml} is treated strictly as a read-only factory
 * defaults template and is never overwritten at runtime.
 *
 * @author Piero Dalle Pezze
 */
public final class RainbowConfig {

	/** Semantic version of the Rainbow application. */
	public static final String APPLICATION_VERSION = "4.19.35";

	/** Default window title and configured application name. */
	public static final String DEFAULT_APPLICATION_NAME = "Rainbow " + APPLICATION_VERSION;

	private static final System.Logger LOG = System.getLogger(RainbowConfig.class.getName());
	private static final String SCHEMA_VERSION = "2.0";
	private static final String RELATIVE_CONFIG_PATH = "config/config.yaml";

	private static final Set<String> ROOT_KEYS = Set.of("version", "application_name", "bounds", "ui");
	private static final Set<String> UI_KEYS = Set.of(
			"language", "theme", "look_and_feel", "colorblind_palette",
			"last_directory", "policy_bar_visible", "window_width", "window_height",
			"gantt", "rag", "statistics", "event_log");

	private static final AtomicReference<SystemBounds> boundsRef =
			new AtomicReference<>(SystemBounds.defaults());
	private static final AtomicReference<UiSettings> uiSettingsRef =
			new AtomicReference<>(new UiSettings());

	private static volatile Path userConfigPathOverride = null;
	private static volatile String applicationName = DEFAULT_APPLICATION_NAME;
	private static volatile String language = Language.getLanguages()[0].getName();
	private static volatile String theme = "Light";
	private static volatile boolean colorblindPalette = false;
	private static volatile String lastErrorField = "";

	private RainbowConfig() {
	}

	/**
	 * Overrides the target user {@code config.yaml} path (primarily for isolated unit testing).
	 * Pass {@code null} to restore standard platform path resolution.
	 *
	 * @param overridePath explicit config YAML path, or {@code null} for default
	 */
	public static void setUserConfigPathOverride(Path overridePath) {
		userConfigPathOverride = overridePath;
	}

	/**
	 * Resolves the OS-appropriate user data/configuration directory from explicit environment parameters.
	 *
	 * @param osName   operating system name
	 * @param userHome user home directory
	 * @param appData  Windows {@code APPDATA} environment variable (may be {@code null})
	 * @return platform user directory for Rainbow
	 */
	public static Path resolveUserConfigDirectory(String osName, String userHome, String appData) {
		String os = (osName != null ? osName : "").toLowerCase(Locale.ROOT);
		String home = (userHome != null && !userHome.isBlank()) ? userHome : ".";
		if (os.contains("win")) {
			if (appData != null && !appData.isBlank()) {
				return Paths.get(appData, "Rainbow");
			}
			return Paths.get(home, "AppData", "Roaming", "Rainbow");
		}
		if (os.contains("mac") || os.contains("darwin")) {
			return Paths.get(home, "Library", "Application Support", "Rainbow");
		}
		return Paths.get(home, ".local", "rainbow");
	}

	/**
	 * Returns the OS-appropriate user configuration directory
	 * ({@code ~/.local/rainbow} on Linux, {@code ~/Library/Application Support/Rainbow} on macOS,
	 * {@code %APPDATA%\Rainbow} on Windows).
	 *
	 * @return path to user configuration directory
	 */
	public static Path getUserConfigDirectory() {
		Path override = userConfigPathOverride;
		if (override != null && override.getParent() != null) {
			return override.getParent();
		}
		return resolveUserConfigDirectory(
				System.getProperty("os.name", "linux"),
				System.getProperty("user.home", "."),
				System.getenv("APPDATA"));
	}

	/**
	 * Returns the active user configuration YAML file path ({@code config.yaml}).
	 *
	 * @return user-scoped {@code config.yaml} path
	 */
	public static Path getUserConfigPath() {
		Path override = userConfigPathOverride;
		return (override != null) ? override : getUserConfigDirectory().resolve("config.yaml");
	}

	private static Path legacyLinuxConfigPath() {
		String home = System.getProperty("user.home", ".");
		return Paths.get(home, ".config", "rainbow", "config.yaml");
	}

	private static Path resolveReadPath() {
		Path userFile = getUserConfigPath();
		if (Files.isRegularFile(userFile)) {
			return userFile;
		}
		if (userConfigPathOverride == null) {
			Path legacyFile = legacyLinuxConfigPath();
			if (Files.isRegularFile(legacyFile)) {
				return legacyFile;
			}
		}
		Path bundledTemplate = Paths.get(RELATIVE_CONFIG_PATH);
		if (Files.isRegularFile(bundledTemplate)) {
			return bundledTemplate;
		}
		return userFile;
	}

	private static Path resolveWritePath() {
		return getUserConfigPath();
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
			boolean parsedColorblind = uiMap.get("colorblind_palette") instanceof Boolean b && b;
			boolean hasUnifiedUi = uiMap.containsKey("gantt")
					|| uiMap.containsKey("rag")
					|| uiMap.containsKey("statistics")
					|| uiMap.containsKey("event_log")
					|| uiMap.containsKey("policy_bar_visible")
					|| uiMap.containsKey("last_directory");
			UiSettings parsedUi = UiSettings.fromYamlUiMap(uiMap);
			if (!hasUnifiedUi) {
				Path legacyJson = getUserConfigDirectory().resolve("settings.json");
				if (Files.isRegularFile(legacyJson)) {
					parsedUi = UiSettings.load(legacyJson);
				}
			}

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

			applicationName = parsedName.startsWith("Rainbow ")
					? DEFAULT_APPLICATION_NAME
					: parsedName;
			boundsRef.set(candidate);
			language = parsedLang;
			theme = parsedTheme;
			colorblindPalette = parsedColorblind;
			uiSettingsRef.set(parsedUi);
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
		return true;
	}

	private static Map<String, Object> requireMap(Object raw, String context) {
		if (!(raw instanceof Map<?, ?> map)) {
			throw new IllegalArgumentException("Expected mapping in " + context);
		}
		Map<String, Object> out = new LinkedHashMap<>();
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
		uiSettingsRef.set(new UiSettings());
		language = Language.getLanguages()[0].getName();
		theme = "Light";
		colorblindPalette = false;
		LOG.log(System.Logger.Level.INFO, "Restored default Rainbow configuration.");
	}

	/**
	 * Restores built-in factory defaults for bounds, appearance, and UI preferences,
	 * persisting the reset configuration to the user-scoped {@code config.yaml}.
	 *
	 * @return {@code true} if saved cleanly
	 */
	public static boolean restoreFactoryDefaults() {
		setDefaultRainbowConfig();
		return saveConfiguration();
	}

	/**
	 * Returns a defensive copy of the active unified {@link UiSettings}.
	 *
	 * @return active {@link UiSettings} snapshot
	 */
	public static UiSettings getUiSettings() {
		return uiSettingsRef.get().copy();
	}

	/**
	 * Updates and persists the {@code ui} visualization preferences into user {@code config.yaml}.
	 *
	 * @param settings updated UI settings snapshot (ignored if {@code null})
	 * @return {@code true} if saved successfully
	 */
	public static boolean saveUiSettings(UiSettings settings) {
		if (settings == null) {
			return false;
		}
		uiSettingsRef.set(settings.copy());
		return saveConfiguration();
	}

	/**
	 * Atomically validates and saves all user preferences (bounds, language, theme,
	 * colorblind palette, and UI view settings) into the unified user {@code config.yaml}.
	 *
	 * @param candidateBounds    validated simulation bounds
	 * @param newLanguage        selected language name
	 * @param newTheme           selected theme ({@code Light}, {@code Dark}, or {@code System})
	 * @param newColorblind      colorblind-safe Okabe-Ito palette toggle
	 * @param newUiSettings      updated visualization and directory settings
	 * @return {@code null} on success, or the name of the invalid bounds field if validation failed
	 */
	public static String saveAllPreferences(
			SystemBounds candidateBounds,
			String newLanguage,
			String newTheme,
			boolean newColorblind,
			UiSettings newUiSettings) {
		if (candidateBounds == null) {
			return "bounds";
		}
		String invalid = candidateBounds.findFirstInvalidField();
		if (invalid != null) {
			lastErrorField = invalid;
			return invalid;
		}
		boundsRef.set(candidateBounds);
		if (newLanguage != null && !newLanguage.isBlank()) {
			language = newLanguage;
			validateLanguage();
		}
		if (newTheme != null && !newTheme.isBlank()) {
			theme = newTheme;
			validateTheme();
		}
		colorblindPalette = newColorblind;
		if (newUiSettings != null) {
			uiSettingsRef.set(newUiSettings.copy());
		}
		saveConfiguration();
		return null;
	}

	/**
	 * Resolves the preferred initial directory for user Open, Save, and Export dialogs:
	 * returns the remembered user directory if valid, otherwise the user's home directory
	 * (never Rainbow's bundled {@code examples/} folder).
	 *
	 * @return existing initial directory for file choosers
	 */
	public static File resolveUserDirectory() {
		UiSettings settings = uiSettingsRef.get();
		String saved = settings.getLastDirectory();
		if (saved != null && !saved.isBlank()) {
			Path p = Paths.get(saved).toAbsolutePath().normalize();
			if (Files.isDirectory(p) && !isBundledExamplesDirectory(p)) {
				return p.toFile();
			}
		}
		Path home = Paths.get(System.getProperty("user.home", ".")).toAbsolutePath().normalize();
		if (Files.isDirectory(home)) {
			return home.toFile();
		}
		return Paths.get(".").toAbsolutePath().normalize().toFile();
	}

	/**
	 * Remembers the parent directory of {@code chosenFileOrDir} as the latest user directory
	 * unless it lies inside Rainbow's bundled {@code examples/} or {@code python/examples/} directories.
	 *
	 * @param chosenFileOrDir file or directory chosen by the user
	 */
	public static void rememberUserDirectory(File chosenFileOrDir) {
		if (chosenFileOrDir == null) {
			return;
		}
		File dir = chosenFileOrDir.isDirectory() ? chosenFileOrDir : chosenFileOrDir.getParentFile();
		if (dir == null || !dir.isDirectory()) {
			return;
		}
		Path normalized = dir.toPath().toAbsolutePath().normalize();
		if (isBundledExamplesDirectory(normalized)) {
			return;
		}
		UiSettings updated = uiSettingsRef.get().copy();
		String next = normalized.toString();
		if (!next.equals(updated.getLastDirectory())) {
			updated.setLastDirectory(next);
			uiSettingsRef.set(updated);
			saveConfiguration();
		}
	}

	private static boolean isBundledExamplesDirectory(Path candidate) {
		Path examples = Paths.get("examples").toAbsolutePath().normalize();
		if (candidate.startsWith(examples)) {
			return true;
		}
		Path pyExamples = Paths.get("python", "examples").toAbsolutePath().normalize();
		return candidate.startsWith(pyExamples);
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

	private static boolean validateLanguage() {
		final LanguageItem[] languages = Language.getLanguages();
		for (LanguageItem lang : languages) {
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
	 * Saves the selected language to the active YAML configuration file.
	 *
	 * @param newLanguage language name or native display name
	 * @return {@code true} if saved successfully, {@code false} otherwise
	 */
	public static boolean saveLanguage(String newLanguage) {
		final LanguageItem[] languages = Language.getLanguages();
		boolean found = false;
		if (newLanguage != null) {
			for (LanguageItem lang : languages) {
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

		Map<String, Object> bounds = new LinkedHashMap<>();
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

		Map<String, Object> ui = new LinkedHashMap<>();
		ui.put("language", language);
		ui.put("theme", theme);
		if (colorblindPalette) {
			ui.put("colorblind_palette", Boolean.TRUE);
		}
		uiSettingsRef.get().writeToYamlUiMap(ui);

		Map<String, Object> root = new LinkedHashMap<>();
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
			Path parent = targetPath.getParent();
			if (parent != null) {
				Files.createDirectories(parent);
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
		List<Path> result = new ArrayList<>();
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
		List<String> updated = new ArrayList<>(MAX_RECENT_FILES);
		updated.add(abs.toString());
		for (Path p : current) {
			if (!p.equals(abs) && updated.size() < MAX_RECENT_FILES) {
				updated.add(p.toString());
			}
		}
		Path store = getUserConfigDirectory().resolve("recent.txt");
		try {
			Path parent = store.getParent();
			if (parent != null) {
				Files.createDirectories(parent);
			}
			Files.write(store, updated, StandardCharsets.UTF_8);
		} catch (IOException ex) {
			LOG.log(System.Logger.Level.DEBUG, "Unable to save recent files list: {0}", ex.getMessage());
		}
	}
}
