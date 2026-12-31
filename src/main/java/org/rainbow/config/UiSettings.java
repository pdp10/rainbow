/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */
package org.rainbow.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/**
 * Persistent cross-platform GUI visualization and workspace preferences integrated into
 * Rainbow's unified user configuration YAML ({@link RainbowConfig}):
 * <ul>
 * <li>Linux / Unix: {@code ~/.local/rainbow/config.yaml}</li>
 * <li>macOS: {@code ~/Library/Application Support/Rainbow/config.yaml}</li>
 * <li>Windows: {@code %APPDATA%\Rainbow\config.yaml}</li>
 * </ul>
 * <p>
 * Automatically migrates legacy {@code settings.json} files when present and remains
 * backward-compatible with standalone JSON {@link #load(Path)} / {@link #save(Path)}.
 */
public final class UiSettings {

	private static final System.Logger LOG = System.getLogger(UiSettings.class.getName());

	// Window, directory & top chrome
	private String lastDirectory = "";
	private boolean policyBarVisible = true;
	private double windowWidth = 1240.0;
	private double windowHeight = 820.0;

	// Gantt timeline options
	private boolean ganttShowReadyOverlay = true;
	private boolean ganttShowBlockedOverlay = true;
	private boolean ganttShowDeadlines = true;
	private boolean ganttShowTickCursor = true;
	private boolean ganttShowGridLines = true;
	private boolean ganttShowBlockLabels = true;
	private boolean ganttShowHandoffs = true;
	private boolean ganttShowPreemptions = true;
	private RowDensity ganttRowDensity = RowDensity.NORMAL;
	private double ganttZoom = 1.0;
	private int ganttAutoHeatmapProcesses = 100;
	private int ganttAutoHeatmapTicks = 10_000;

	// Resource Allocation Graph options
	private RagViewMode ragViewMode = RagViewMode.CARDS;
	private boolean ragHideUninvolvedProcesses = true;
	private boolean ragShowPriorityBadges = true;
	private boolean ragShowAccessModes = true;
	private boolean ragShowResourceMeta = true;
	private int ragAutoProfilerResources = 50;

	// Statistics pane options
	private StatsColumnPreset statsColumnPreset = StatsColumnPreset.FULL;
	private StatsDefaultTab statsDefaultTab = StatsDefaultTab.AUTO_ON_ALERTS;
	private boolean statsShowWaitSeries = true;
	private boolean statsShowResponseSeries = true;
	private boolean statsShowTurnaroundSeries = true;

	// Event log options
	private boolean eventLogHideIdleTicks = false;
	private boolean eventLogAutoFollow = true;

	/** Creates a {@link UiSettings} instance initialized with defaults. */
	public UiSettings() {
	}

	/**
	 * Returns an independent deep copy of this settings instance.
	 *
	 * @return copied {@link UiSettings}
	 */
	public UiSettings copy() {
		UiSettings c = new UiSettings();
		c.lastDirectory = this.lastDirectory;
		c.policyBarVisible = this.policyBarVisible;
		c.windowWidth = this.windowWidth;
		c.windowHeight = this.windowHeight;
		c.ganttShowReadyOverlay = this.ganttShowReadyOverlay;
		c.ganttShowBlockedOverlay = this.ganttShowBlockedOverlay;
		c.ganttShowDeadlines = this.ganttShowDeadlines;
		c.ganttShowTickCursor = this.ganttShowTickCursor;
		c.ganttShowGridLines = this.ganttShowGridLines;
		c.ganttShowBlockLabels = this.ganttShowBlockLabels;
		c.ganttShowHandoffs = this.ganttShowHandoffs;
		c.ganttShowPreemptions = this.ganttShowPreemptions;
		c.ganttRowDensity = this.ganttRowDensity;
		c.ganttZoom = this.ganttZoom;
		c.ganttAutoHeatmapProcesses = this.ganttAutoHeatmapProcesses;
		c.ganttAutoHeatmapTicks = this.ganttAutoHeatmapTicks;
		c.ragViewMode = this.ragViewMode;
		c.ragHideUninvolvedProcesses = this.ragHideUninvolvedProcesses;
		c.ragShowPriorityBadges = this.ragShowPriorityBadges;
		c.ragShowAccessModes = this.ragShowAccessModes;
		c.ragShowResourceMeta = this.ragShowResourceMeta;
		c.ragAutoProfilerResources = this.ragAutoProfilerResources;
		c.statsColumnPreset = this.statsColumnPreset;
		c.statsDefaultTab = this.statsDefaultTab;
		c.statsShowWaitSeries = this.statsShowWaitSeries;
		c.statsShowResponseSeries = this.statsShowResponseSeries;
		c.statsShowTurnaroundSeries = this.statsShowTurnaroundSeries;
		c.eventLogHideIdleTicks = this.eventLogHideIdleTicks;
		c.eventLogAutoFollow = this.eventLogAutoFollow;
		return c;
	}

	/**
	 * Resolves the OS-appropriate unified user configuration file path ({@code config.yaml}).
	 *
	 * @return path to {@code config.yaml}
	 */
	public static Path resolveSettingsPath() {
		return resolveSettingsPath(
				System.getProperty("os.name", "linux"),
				System.getProperty("user.home", "."),
				System.getenv("APPDATA"));
	}

	/**
	 * Resolves the OS-appropriate unified user configuration path from explicit environment
	 * parameters (package-testable).
	 *
	 * @param osName   operating system name string
	 * @param userHome user home directory path
	 * @param appData  Windows {@code APPDATA} environment variable (may be {@code null})
	 * @return resolved {@code config.yaml} path
	 */
	public static Path resolveSettingsPath(String osName, String userHome, String appData) {
		return RainbowConfig.resolveUserConfigDirectory(osName, userHome, appData).resolve("config.yaml");
	}

	/**
	 * Resolves the legacy JSON {@code settings.json} path used prior to v4.19.23 for migration.
	 *
	 * @param osName   operating system name string
	 * @param userHome user home directory path
	 * @param appData  Windows {@code APPDATA} environment variable (may be {@code null})
	 * @return legacy {@code settings.json} path
	 */
	public static Path resolveLegacyJsonPath(String osName, String userHome, String appData) {
		return RainbowConfig.resolveUserConfigDirectory(osName, userHome, appData).resolve("settings.json");
	}

	/**
	 * Loads GUI settings from the active unified {@link RainbowConfig} (which automatically
	 * reads {@code config.yaml} and migrates legacy {@code settings.json} if needed).
	 *
	 * @return loaded or default {@link UiSettings}
	 */
	public static UiSettings loadDefault() {
		return RainbowConfig.getUiSettings();
	}

	/**
	 * Loads GUI settings from {@code path} (supporting both unified YAML {@code config.yaml}
	 * and legacy JSON {@code settings.json}), returning defaults gracefully when absent or malformed.
	 *
	 * @param path configuration file path
	 * @return loaded or default {@link UiSettings}
	 */
	@SuppressWarnings("unchecked")
	public static UiSettings load(Path path) {
		UiSettings s = new UiSettings();
		if (path == null || !Files.isRegularFile(path)) {
			return s;
		}
		try {
			String raw = Files.readString(path, StandardCharsets.UTF_8);
			LoaderOptions opts = new LoaderOptions();
			opts.setAllowDuplicateKeys(false);
			Object parsed = new Yaml(new SafeConstructor(opts)).load(raw);
			if (!(parsed instanceof Map<?, ?> map)) {
				return s;
			}
			Map<String, Object> root = (Map<String, Object>) map;
			if (root.get("ui") instanceof Map<?, ?> uiSection) {
				return fromYamlUiMap((Map<String, Object>) uiSection);
			}
			return fromLegacyJsonMap(root);
		} catch (IOException | RuntimeException ex) {
			LOG.log(System.Logger.Level.WARNING, "Ignoring unreadable GUI settings at {0}: {1}", path, ex.getMessage());
		}
		return s;
	}

	/**
	 * Populates a {@link UiSettings} instance from the {@code ui:} section of a unified YAML config.
	 *
	 * @param uiMap parsed {@code ui:} map
	 * @return populated {@link UiSettings}
	 */
	@SuppressWarnings("unchecked")
	public static UiSettings fromYamlUiMap(Map<String, Object> uiMap) {
		UiSettings s = new UiSettings();
		if (uiMap == null) {
			return s;
		}
		String dir = strVal(uiMap, "last_directory");
		if (dir != null) {
			s.setLastDirectory(dir);
		}
		s.setPolicyBarVisible(boolVal(uiMap, "policy_bar_visible", s.policyBarVisible));
		s.setWindowWidth(doubleVal(uiMap, "window_width", s.windowWidth));
		s.setWindowHeight(doubleVal(uiMap, "window_height", s.windowHeight));

		if (uiMap.get("gantt") instanceof Map<?, ?> rawGantt) {
			Map<String, Object> g = (Map<String, Object>) rawGantt;
			s.setGanttShowReadyOverlay(boolVal(g, "show_ready_overlay", s.ganttShowReadyOverlay));
			s.setGanttShowBlockedOverlay(boolVal(g, "show_blocked_overlay", s.ganttShowBlockedOverlay));
			s.setGanttShowDeadlines(boolVal(g, "show_deadlines", s.ganttShowDeadlines));
			s.setGanttShowTickCursor(boolVal(g, "show_tick_cursor", s.ganttShowTickCursor));
			s.setGanttShowGridLines(boolVal(g, "show_grid_lines", s.ganttShowGridLines));
			s.setGanttShowBlockLabels(boolVal(g, "show_block_labels", s.ganttShowBlockLabels));
			s.setGanttShowHandoffs(boolVal(g, "show_handoffs", s.ganttShowHandoffs));
			s.setGanttShowPreemptions(boolVal(g, "show_preemptions", s.ganttShowPreemptions));
			String density = strVal(g, "row_density");
			if (density != null) {
				s.setGanttRowDensity(RowDensity.fromName(density));
			}
			s.setGanttZoom(doubleVal(g, "zoom", s.ganttZoom));
			s.setGanttAutoHeatmapProcesses(intVal(g, "auto_heatmap_processes", s.ganttAutoHeatmapProcesses));
			s.setGanttAutoHeatmapTicks(intVal(g, "auto_heatmap_ticks", s.ganttAutoHeatmapTicks));
		}

		if (uiMap.get("rag") instanceof Map<?, ?> rawRag) {
			Map<String, Object> r = (Map<String, Object>) rawRag;
			String mode = strVal(r, "view_mode");
			if (mode != null) {
				s.setRagViewMode(RagViewMode.fromName(mode));
			}
			s.setRagHideUninvolvedProcesses(boolVal(r, "hide_uninvolved_processes", s.ragHideUninvolvedProcesses));
			s.setRagShowPriorityBadges(boolVal(r, "show_priority_badges", s.ragShowPriorityBadges));
			s.setRagShowAccessModes(boolVal(r, "show_access_modes", s.ragShowAccessModes));
			s.setRagShowResourceMeta(boolVal(r, "show_resource_meta", s.ragShowResourceMeta));
			s.setRagAutoProfilerResources(intVal(r, "auto_profiler_resources", s.ragAutoProfilerResources));
		}

		if (uiMap.get("statistics") instanceof Map<?, ?> rawStats) {
			Map<String, Object> st = (Map<String, Object>) rawStats;
			String preset = strVal(st, "column_preset");
			if (preset != null) {
				s.setStatsColumnPreset(StatsColumnPreset.fromName(preset));
			}
			String defaultTab = strVal(st, "default_tab");
			if (defaultTab != null) {
				s.setStatsDefaultTab(StatsDefaultTab.fromName(defaultTab));
			}
			s.setStatsShowWaitSeries(boolVal(st, "show_wait_series", s.statsShowWaitSeries));
			s.setStatsShowResponseSeries(boolVal(st, "show_response_series", s.statsShowResponseSeries));
			s.setStatsShowTurnaroundSeries(boolVal(st, "show_turnaround_series", s.statsShowTurnaroundSeries));
		}

		if (uiMap.get("event_log") instanceof Map<?, ?> rawLog) {
			Map<String, Object> el = (Map<String, Object>) rawLog;
			s.setEventLogHideIdleTicks(boolVal(el, "hide_idle_ticks", s.eventLogHideIdleTicks));
			s.setEventLogAutoFollow(boolVal(el, "auto_follow", s.eventLogAutoFollow));
		}
		return s;
	}

	/**
	 * Writes all UI visualization settings into the {@code ui:} YAML map section.
	 *
	 * @param uiMap target mutable {@code ui:} section map
	 */
	public void writeToYamlUiMap(Map<String, Object> uiMap) {
		if (uiMap == null) {
			return;
		}
		if (lastDirectory != null && !lastDirectory.isBlank()) {
			uiMap.put("last_directory", lastDirectory);
		}
		uiMap.put("policy_bar_visible", Boolean.valueOf(policyBarVisible));
		uiMap.put("window_width", Double.valueOf(Math.round(windowWidth * 10.0) / 10.0));
		uiMap.put("window_height", Double.valueOf(Math.round(windowHeight * 10.0) / 10.0));

		Map<String, Object> gantt = new LinkedHashMap<>();
		gantt.put("show_ready_overlay", Boolean.valueOf(ganttShowReadyOverlay));
		gantt.put("show_blocked_overlay", Boolean.valueOf(ganttShowBlockedOverlay));
		gantt.put("show_deadlines", Boolean.valueOf(ganttShowDeadlines));
		gantt.put("show_tick_cursor", Boolean.valueOf(ganttShowTickCursor));
		gantt.put("show_grid_lines", Boolean.valueOf(ganttShowGridLines));
		gantt.put("show_block_labels", Boolean.valueOf(ganttShowBlockLabels));
		gantt.put("show_handoffs", Boolean.valueOf(ganttShowHandoffs));
		gantt.put("show_preemptions", Boolean.valueOf(ganttShowPreemptions));
		gantt.put("row_density", ganttRowDensity.name());
		gantt.put("zoom", Double.valueOf(Math.round(ganttZoom * 1000.0) / 1000.0));
		gantt.put("auto_heatmap_processes", Integer.valueOf(ganttAutoHeatmapProcesses));
		gantt.put("auto_heatmap_ticks", Integer.valueOf(ganttAutoHeatmapTicks));
		uiMap.put("gantt", gantt);

		Map<String, Object> rag = new LinkedHashMap<>();
		rag.put("view_mode", ragViewMode.name());
		rag.put("hide_uninvolved_processes", Boolean.valueOf(ragHideUninvolvedProcesses));
		rag.put("show_priority_badges", Boolean.valueOf(ragShowPriorityBadges));
		rag.put("show_access_modes", Boolean.valueOf(ragShowAccessModes));
		rag.put("show_resource_meta", Boolean.valueOf(ragShowResourceMeta));
		rag.put("auto_profiler_resources", Integer.valueOf(ragAutoProfilerResources));
		uiMap.put("rag", rag);

		Map<String, Object> stats = new LinkedHashMap<>();
		stats.put("column_preset", statsColumnPreset.name());
		stats.put("default_tab", statsDefaultTab.name());
		stats.put("show_wait_series", Boolean.valueOf(statsShowWaitSeries));
		stats.put("show_response_series", Boolean.valueOf(statsShowResponseSeries));
		stats.put("show_turnaround_series", Boolean.valueOf(statsShowTurnaroundSeries));
		uiMap.put("statistics", stats);

		Map<String, Object> log = new LinkedHashMap<>();
		log.put("hide_idle_ticks", Boolean.valueOf(eventLogHideIdleTicks));
		log.put("auto_follow", Boolean.valueOf(eventLogAutoFollow));
		uiMap.put("event_log", log);
	}

	private static UiSettings fromLegacyJsonMap(Map<String, Object> root) {
		UiSettings s = new UiSettings();
		String dir = strVal(root, "lastDirectory");
		if (dir != null) {
			s.setLastDirectory(dir);
		}
		s.setPolicyBarVisible(boolVal(root, "policyBarVisible", s.policyBarVisible));
		s.setWindowWidth(doubleVal(root, "windowWidth", s.windowWidth));
		s.setWindowHeight(doubleVal(root, "windowHeight", s.windowHeight));

		s.setGanttShowReadyOverlay(boolVal(root, "ganttShowReadyOverlay", s.ganttShowReadyOverlay));
		s.setGanttShowBlockedOverlay(boolVal(root, "ganttShowBlockedOverlay", s.ganttShowBlockedOverlay));
		s.setGanttShowDeadlines(boolVal(root, "ganttShowDeadlines", s.ganttShowDeadlines));
		s.setGanttShowTickCursor(boolVal(root, "ganttShowTickCursor", s.ganttShowTickCursor));
		s.setGanttShowGridLines(boolVal(root, "ganttShowGridLines", s.ganttShowGridLines));
		s.setGanttShowBlockLabels(boolVal(root, "ganttShowBlockLabels", s.ganttShowBlockLabels));
		s.setGanttShowHandoffs(boolVal(root, "ganttShowHandoffs", s.ganttShowHandoffs));
		s.setGanttShowPreemptions(boolVal(root, "ganttShowPreemptions", s.ganttShowPreemptions));
		s.setGanttRowDensity(RowDensity.fromName(strVal(root, "ganttRowDensity")));
		s.setGanttZoom(doubleVal(root, "ganttZoom", s.ganttZoom));

		String ver = strVal(root, "version");
		String rawRagMode = strVal(root, "ragViewMode");
		if (rawRagMode == null || "1.0".equals(ver)) {
			s.setRagViewMode(RagViewMode.CARDS);
		} else {
			s.setRagViewMode(RagViewMode.fromName(rawRagMode));
		}
		if ("1.0".equals(ver) || "1.1".equals(ver)) {
			s.setRagHideUninvolvedProcesses(true);
		} else {
			s.setRagHideUninvolvedProcesses(boolVal(root, "ragHideUninvolvedProcesses", s.ragHideUninvolvedProcesses));
		}
		s.setRagShowPriorityBadges(boolVal(root, "ragShowPriorityBadges", s.ragShowPriorityBadges));
		s.setRagShowAccessModes(boolVal(root, "ragShowAccessModes", s.ragShowAccessModes));
		s.setRagShowResourceMeta(boolVal(root, "ragShowResourceMeta", s.ragShowResourceMeta));

		s.setStatsColumnPreset(StatsColumnPreset.fromName(strVal(root, "statsColumnPreset")));
		s.setStatsDefaultTab(StatsDefaultTab.fromName(strVal(root, "statsDefaultTab")));
		s.setStatsShowWaitSeries(boolVal(root, "statsShowWaitSeries", s.statsShowWaitSeries));
		s.setStatsShowResponseSeries(boolVal(root, "statsShowResponseSeries", s.statsShowResponseSeries));
		s.setStatsShowTurnaroundSeries(boolVal(root, "statsShowTurnaroundSeries", s.statsShowTurnaroundSeries));

		s.setEventLogHideIdleTicks(boolVal(root, "eventLogHideIdleTicks", s.eventLogHideIdleTicks));
		s.setEventLogAutoFollow(boolVal(root, "eventLogAutoFollow", s.eventLogAutoFollow));
		return s;
	}

	/**
	 * Saves this settings snapshot quietly into Rainbow's unified user {@code config.yaml}.
	 */
	public void saveDefaultQuietly() {
		RainbowConfig.saveUiSettings(this);
	}

	/**
	 * Writes this settings snapshot as formatted UTF-8 JSON to {@code path}
	 * (retained for standalone file export and backward compatibility).
	 *
	 * @param path destination file path
	 * @throws IOException              if writing fails
	 * @throws IllegalArgumentException if {@code path} is {@code null}
	 */
	public void save(Path path) throws IOException {
		if (path == null) {
			throw new IllegalArgumentException("path must not be null");
		}
		Path parent = path.getParent();
		if (parent != null) {
			Files.createDirectories(parent);
		}
		Files.writeString(path, toJson(), StandardCharsets.UTF_8);
	}

	/**
	 * Serializes this settings object as pretty-printed JSON.
	 *
	 * @return JSON string
	 */
	public String toJson() {
		StringBuilder sb = new StringBuilder(512);
		sb.append("{\n");
		sb.append("  \"version\": \"1.2\",\n");
		if (lastDirectory != null && !lastDirectory.isBlank()) {
			sb.append("  \"lastDirectory\": \"").append(lastDirectory.replace("\\", "\\\\").replace("\"", "\\\"")).append("\",\n");
		}
		sb.append("  \"policyBarVisible\": ").append(policyBarVisible).append(",\n");
		sb.append(String.format(Locale.ROOT, "  \"windowWidth\": %.1f,%n", windowWidth));
		sb.append(String.format(Locale.ROOT, "  \"windowHeight\": %.1f,%n", windowHeight));
		sb.append("  \"ganttShowReadyOverlay\": ").append(ganttShowReadyOverlay).append(",\n");
		sb.append("  \"ganttShowBlockedOverlay\": ").append(ganttShowBlockedOverlay).append(",\n");
		sb.append("  \"ganttShowDeadlines\": ").append(ganttShowDeadlines).append(",\n");
		sb.append("  \"ganttShowTickCursor\": ").append(ganttShowTickCursor).append(",\n");
		sb.append("  \"ganttShowGridLines\": ").append(ganttShowGridLines).append(",\n");
		sb.append("  \"ganttShowBlockLabels\": ").append(ganttShowBlockLabels).append(",\n");
		sb.append("  \"ganttShowHandoffs\": ").append(ganttShowHandoffs).append(",\n");
		sb.append("  \"ganttShowPreemptions\": ").append(ganttShowPreemptions).append(",\n");
		sb.append("  \"ganttRowDensity\": \"").append(ganttRowDensity.name()).append("\",\n");
		sb.append(String.format(Locale.ROOT, "  \"ganttZoom\": %.3f,%n", ganttZoom));
		sb.append("  \"ragViewMode\": \"").append(ragViewMode.name()).append("\",\n");
		sb.append("  \"ragHideUninvolvedProcesses\": ").append(ragHideUninvolvedProcesses).append(",\n");
		sb.append("  \"ragShowPriorityBadges\": ").append(ragShowPriorityBadges).append(",\n");
		sb.append("  \"ragShowAccessModes\": ").append(ragShowAccessModes).append(",\n");
		sb.append("  \"ragShowResourceMeta\": ").append(ragShowResourceMeta).append(",\n");
		sb.append("  \"statsColumnPreset\": \"").append(statsColumnPreset.name()).append("\",\n");
		sb.append("  \"statsDefaultTab\": \"").append(statsDefaultTab.name()).append("\",\n");
		sb.append("  \"statsShowWaitSeries\": ").append(statsShowWaitSeries).append(",\n");
		sb.append("  \"statsShowResponseSeries\": ").append(statsShowResponseSeries).append(",\n");
		sb.append("  \"statsShowTurnaroundSeries\": ").append(statsShowTurnaroundSeries).append(",\n");
		sb.append("  \"eventLogHideIdleTicks\": ").append(eventLogHideIdleTicks).append(",\n");
		sb.append("  \"eventLogAutoFollow\": ").append(eventLogAutoFollow).append("\n");
		sb.append("}\n");
		return sb.toString();
	}

	private static boolean boolVal(Map<String, Object> map, String key, boolean fallback) {
		Object v = map.get(key);
		return (v instanceof Boolean b) ? b.booleanValue() : fallback;
	}

	private static double doubleVal(Map<String, Object> map, String key, double fallback) {
		Object v = map.get(key);
		return (v instanceof Number n && Double.isFinite(n.doubleValue())) ? n.doubleValue() : fallback;
	}

	private static int intVal(Map<String, Object> map, String key, int fallback) {
		Object v = map.get(key);
		return (v instanceof Number n) ? n.intValue() : fallback;
	}

	private static String strVal(Map<String, Object> map, String key) {
		Object v = map.get(key);
		return (v instanceof String s) ? s : null;
	}

	/**
	 * Returns the remembered user directory for Open/Save/Export dialogs (empty means user home).
	 *
	 * @return remembered directory path or empty string
	 */
	public String getLastDirectory() { return lastDirectory; }

	/**
	 * Sets the remembered user directory for Open/Save/Export dialogs.
	 *
	 * @param dir directory path (blank clears back to user home default)
	 */
	public void setLastDirectory(String dir) {
		this.lastDirectory = (dir != null) ? dir.trim() : "";
	}

	/**
	 * Resolves the active initial directory for user file dialogs, falling back to
	 * {@code user.home} when {@link #lastDirectory} is unset or no longer exists.
	 *
	 * @return existing directory path
	 */
	public Path resolveEffectiveDirectory() {
		if (lastDirectory != null && !lastDirectory.isBlank()) {
			Path candidate = Paths.get(lastDirectory);
			if (Files.isDirectory(candidate)) {
				return candidate;
			}
		}
		Path home = Paths.get(System.getProperty("user.home", "."));
		return Files.isDirectory(home) ? home : Paths.get(".").toAbsolutePath().normalize();
	}

	/** Returns whether the Quick Policy toolbar is visible.
	 * @return {@code true} if visible */
	public boolean isPolicyBarVisible() { return policyBarVisible; }

	/** Sets whether the Quick Policy toolbar is visible.
	 * @param v visibility flag */
	public void setPolicyBarVisible(boolean v) { this.policyBarVisible = v; }

	/** Returns persisted window width clamped to sensible bounds.
	 * @return width in pixels */
	public double getWindowWidth() { return windowWidth; }

	/** Sets window width clamped to {@code [960, 3840]}.
	 * @param w width in pixels */
	public void setWindowWidth(double w) { this.windowWidth = Math.max(960.0, Math.min(3840.0, w)); }

	/** Returns persisted window height clamped to sensible bounds.
	 * @return height in pixels */
	public double getWindowHeight() { return windowHeight; }

	/** Sets window height clamped to {@code [640, 2160]}.
	 * @param h height in pixels */
	public void setWindowHeight(double h) { this.windowHeight = Math.max(640.0, Math.min(2160.0, h)); }

	/** Returns whether ready-queue wait bands are rendered on the Gantt chart.
	 * @return {@code true} if enabled */
	public boolean isGanttShowReadyOverlay() { return ganttShowReadyOverlay; }

	/** Sets whether ready-queue wait bands are rendered on the Gantt chart.
	 * @param v flag */
	public void setGanttShowReadyOverlay(boolean v) { this.ganttShowReadyOverlay = v; }

	/** Returns whether lock-blocked wait bands are rendered on the Gantt chart.
	 * @return {@code true} if enabled */
	public boolean isGanttShowBlockedOverlay() { return ganttShowBlockedOverlay; }

	/** Sets whether lock-blocked wait bands are rendered on the Gantt chart.
	 * @param v flag */
	public void setGanttShowBlockedOverlay(boolean v) { this.ganttShowBlockedOverlay = v; }

	/** Returns whether deadline markers are rendered on the Gantt chart.
	 * @return {@code true} if enabled */
	public boolean isGanttShowDeadlines() { return ganttShowDeadlines; }

	/** Sets whether deadline markers are rendered on the Gantt chart.
	 * @param v flag */
	public void setGanttShowDeadlines(boolean v) { this.ganttShowDeadlines = v; }

	/** Returns whether the active tick vertical playhead is rendered.
	 * @return {@code true} if enabled */
	public boolean isGanttShowTickCursor() { return ganttShowTickCursor; }

	/** Sets whether the active tick vertical playhead is rendered.
	 * @param v flag */
	public void setGanttShowTickCursor(boolean v) { this.ganttShowTickCursor = v; }

	/** Returns whether background grid lines are rendered on the Gantt chart.
	 * @return {@code true} if enabled */
	public boolean isGanttShowGridLines() { return ganttShowGridLines; }

	/** Sets whether background grid lines are rendered on the Gantt chart.
	 * @param v flag */
	public void setGanttShowGridLines(boolean v) { this.ganttShowGridLines = v; }

	/** Returns whether inline core/process text labels are drawn inside Gantt bars.
	 * @return {@code true} if enabled */
	public boolean isGanttShowBlockLabels() { return ganttShowBlockLabels; }

	/** Sets whether inline core/process text labels are drawn inside Gantt bars.
	 * @param v flag */
	public void setGanttShowBlockLabels(boolean v) { this.ganttShowBlockLabels = v; }

	/** Returns whether lock-handoff dependency arrows are rendered on the Execution timeline.
	 * @return {@code true} if enabled */
	public boolean isGanttShowHandoffs() { return ganttShowHandoffs; }

	/** Sets whether lock-handoff dependency arrows are rendered on the Execution timeline.
	 * @param v flag */
	public void setGanttShowHandoffs(boolean v) { this.ganttShowHandoffs = v; }

	/** Returns whether involuntary preemption tick markers are rendered on the Execution timeline.
	 * @return {@code true} if enabled */
	public boolean isGanttShowPreemptions() { return ganttShowPreemptions; }

	/** Sets whether involuntary preemption tick markers are rendered on the Execution timeline.
	 * @param v flag */
	public void setGanttShowPreemptions(boolean v) { this.ganttShowPreemptions = v; }

	/** Returns Gantt row density preset.
	 * @return {@link RowDensity} */
	public RowDensity getGanttRowDensity() { return ganttRowDensity; }

	/** Sets Gantt row density preset.
	 * @param d density preset */
	public void setGanttRowDensity(RowDensity d) { this.ganttRowDensity = (d != null) ? d : RowDensity.NORMAL; }

	/** Returns Gantt zoom scale factor ({@code 0.6..2.5}).
	 * @return zoom factor */
	public double getGanttZoom() { return ganttZoom; }

	/** Sets Gantt zoom scale factor clamped to {@code [0.6, 2.5]}.
	 * @param z zoom factor */
	public void setGanttZoom(double z) { this.ganttZoom = Math.max(0.6, Math.min(2.5, z)); }

	/** Returns process-count threshold above which Heatmap auto-activates ({@code 0} = disabled).
	 * @return process threshold */
	public int getGanttAutoHeatmapProcesses() { return ganttAutoHeatmapProcesses; }

	/** Sets process-count threshold for auto-Heatmap clamped to {@code [0, 50_000]}.
	 * @param n threshold ({@code 0} disables process-count auto-switch) */
	public void setGanttAutoHeatmapProcesses(int n) {
		this.ganttAutoHeatmapProcesses = Math.max(0, Math.min(SystemBounds.MAX_PROCESSES_LIMIT, n));
	}

	/** Returns tick-count threshold above which Heatmap auto-activates ({@code 0} = disabled).
	 * @return tick threshold */
	public int getGanttAutoHeatmapTicks() { return ganttAutoHeatmapTicks; }

	/** Sets tick-count threshold for auto-Heatmap clamped to {@code [0, 1_000_000]}.
	 * @param n threshold ({@code 0} disables tick-count auto-switch) */
	public void setGanttAutoHeatmapTicks(int n) {
		this.ganttAutoHeatmapTicks = Math.max(0, Math.min(SystemBounds.DEFAULT_MAX_LENGTH_SIMULATION, n));
	}

	/** Returns the preferred presentation mode for the Resource Allocation Graph pane.
	 * @return {@link RagViewMode} */
	public RagViewMode getRagViewMode() { return ragViewMode; }

	/** Sets the preferred presentation mode for the Resource Allocation Graph pane.
	 * @param mode presentation mode */
	public void setRagViewMode(RagViewMode mode) { this.ragViewMode = (mode != null) ? mode : RagViewMode.CARDS; }

	/** Returns whether uninvolved processes are hidden in the RAG diagram.
	 * @return {@code true} if enabled */
	public boolean isRagHideUninvolvedProcesses() { return ragHideUninvolvedProcesses; }

	/** Sets whether uninvolved processes are hidden in the RAG diagram.
	 * @param v flag */
	public void setRagHideUninvolvedProcesses(boolean v) { this.ragHideUninvolvedProcesses = v; }

	/** Returns whether dynamic priority boost badges are shown on RAG process cards.
	 * @return {@code true} if enabled */
	public boolean isRagShowPriorityBadges() { return ragShowPriorityBadges; }

	/** Sets whether dynamic priority boost badges are shown on RAG process cards.
	 * @param v flag */
	public void setRagShowPriorityBadges(boolean v) { this.ragShowPriorityBadges = v; }

	/** Returns whether READ/WRITE mode tags are shown on RAG edges.
	 * @return {@code true} if enabled */
	public boolean isRagShowAccessModes() { return ragShowAccessModes; }

	/** Sets whether READ/WRITE mode tags are shown on RAG edges.
	 * @param v flag */
	public void setRagShowAccessModes(boolean v) { this.ragShowAccessModes = v; }

	/** Returns whether resource multiplicity/ceiling subtitles are shown in RAG.
	 * @return {@code true} if enabled */
	public boolean isRagShowResourceMeta() { return ragShowResourceMeta; }

	/** Sets whether resource multiplicity/ceiling subtitles are shown in RAG.
	 * @param v flag */
	public void setRagShowResourceMeta(boolean v) { this.ragShowResourceMeta = v; }

	/** Returns resource-count threshold above which Lock Contention Profiler auto-activates ({@code 0} = disabled).
	 * @return resource threshold */
	public int getRagAutoProfilerResources() { return ragAutoProfilerResources; }

	/** Sets resource-count threshold for auto-Profiler clamped to {@code [0, 50_000]}.
	 * @param n threshold ({@code 0} disables auto-Profiler) */
	public void setRagAutoProfilerResources(int n) {
		this.ragAutoProfilerResources = Math.max(0, Math.min(SystemBounds.MAX_RESOURCES_LIMIT, n));
	}

	/** Returns active Statistics table column preset.
	 * @return {@link StatsColumnPreset} */
	public StatsColumnPreset getStatsColumnPreset() { return statsColumnPreset; }

	/** Sets active Statistics table column preset.
	 * @param p column preset */
	public void setStatsColumnPreset(StatsColumnPreset p) { this.statsColumnPreset = (p != null) ? p : StatsColumnPreset.FULL; }

	/** Returns default Statistics tab strategy on simulation load/completion.
	 * @return {@link StatsDefaultTab} */
	public StatsDefaultTab getStatsDefaultTab() { return statsDefaultTab; }

	/** Sets default Statistics tab strategy on simulation load/completion.
	 * @param t tab strategy */
	public void setStatsDefaultTab(StatsDefaultTab t) {
		this.statsDefaultTab = (t != null) ? t : StatsDefaultTab.AUTO_ON_ALERTS;
	}

	/** Returns whether Waiting Time bars are displayed in the Statistics chart.
	 * @return {@code true} if enabled */
	public boolean isStatsShowWaitSeries() { return statsShowWaitSeries; }

	/** Sets whether Waiting Time bars are displayed in the Statistics chart.
	 * @param v flag */
	public void setStatsShowWaitSeries(boolean v) { this.statsShowWaitSeries = v; }

	/** Returns whether Response Time bars are displayed in the Statistics chart.
	 * @return {@code true} if enabled */
	public boolean isStatsShowResponseSeries() { return statsShowResponseSeries; }

	/** Sets whether Response Time bars are displayed in the Statistics chart.
	 * @param v flag */
	public void setStatsShowResponseSeries(boolean v) { this.statsShowResponseSeries = v; }

	/** Returns whether Turnaround Time bars are displayed in the Statistics chart.
	 * @return {@code true} if enabled */
	public boolean isStatsShowTurnaroundSeries() { return statsShowTurnaroundSeries; }

	/** Sets whether Turnaround Time bars are displayed in the Statistics chart.
	 * @param v flag */
	public void setStatsShowTurnaroundSeries(boolean v) { this.statsShowTurnaroundSeries = v; }

	/** Returns whether idle ticks are hidden in the Event Log.
	 * @return {@code true} if enabled */
	public boolean isEventLogHideIdleTicks() { return eventLogHideIdleTicks; }

	/** Sets whether idle ticks are hidden in the Event Log.
	 * @param v flag */
	public void setEventLogHideIdleTicks(boolean v) { this.eventLogHideIdleTicks = v; }

	/** Returns whether Event Log selection automatically follows the simulation playhead.
	 * @return {@code true} if enabled */
	public boolean isEventLogAutoFollow() { return eventLogAutoFollow; }

	/** Sets whether Event Log selection automatically follows the simulation playhead.
	 * @param v flag */
	public void setEventLogAutoFollow(boolean v) { this.eventLogAutoFollow = v; }
}
