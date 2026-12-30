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
import java.util.Locale;
import java.util.Map;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/**
 * Persistent cross-platform GUI visualization and workspace preferences stored as JSON:
 * <ul>
 * <li>Linux / Unix: {@code ~/.local/rainbow/settings.json}</li>
 * <li>macOS: {@code ~/Library/Application Support/Rainbow/settings.json}</li>
 * <li>Windows: {@code %APPDATA%\Rainbow\settings.json}</li>
 * </ul>
 */
public final class UiSettings {

	/** Row height density preset for the Gantt timeline. */
	public enum RowDensity {
		/** Compact 20px rows fitting many processes cleanly. */
		COMPACT(20.0),
		/** Balanced 28px default rows. */
		NORMAL(28.0),
		/** Spacious 36px rows for presentations and small workloads. */
		SPACIOUS(36.0);

		private final double rowHeight;

		RowDensity(double rowHeight) {
			this.rowHeight = rowHeight;
		}

		/** Returns row height in logical pixels.
		 * @return row height in pixels */
		public double rowHeight() {
			return rowHeight;
		}

		/** Parses a density token safely, defaulting to {@link #NORMAL}.
		 * @param raw string value
		 * @return parsed {@link RowDensity} */
		public static RowDensity fromName(String raw) {
			if (raw == null || raw.isBlank()) {
				return NORMAL;
			}
			try {
				return RowDensity.valueOf(raw.trim().toUpperCase(Locale.ROOT));
			} catch (IllegalArgumentException ignored) {
				return NORMAL;
			}
		}
	}

	/** Column visibility preset for the Statistics per-process table. */
	public enum StatsColumnPreset {
		/** All 9 analytics columns (Response, Ready/Blocked Wait, Turnaround, Slowdown, CPU %, Preemptions, Deadline). */
		FULL,
		/** Classic OS teaching columns (Name, Response, Ready Wait, Turnaround, CPU %). */
		BASIC,
		/** Real-Time / SLO focus (Name, Response, Blocked Wait, Preemptions, Deadline Margin). */
		REALTIME;

		/** Parses a preset token safely, defaulting to {@link #FULL}.
		 * @param raw string value
		 * @return parsed {@link StatsColumnPreset} */
		public static StatsColumnPreset fromName(String raw) {
			if (raw == null || raw.isBlank()) {
				return FULL;
			}
			try {
				return StatsColumnPreset.valueOf(raw.trim().toUpperCase(Locale.ROOT));
			} catch (IllegalArgumentException ignored) {
				return FULL;
			}
		}
	}

	/** Presentation mode for the Resource Allocation Graph view. */
	public enum RagViewMode {
		/** Adaptive auto-fit bipartite Resource-Process diagram with Bézier arrows. */
		GRAPH,
		/** Compact lock-centric contention cards showing holders and ordered wait queues. */
		CARDS;

		/**
		 * Parses a mode token safely, defaulting to {@link #CARDS}.
		 *
		 * @param raw string value
		 * @return parsed {@link RagViewMode}
		 */
		public static RagViewMode fromName(String raw) {
			if (raw == null || raw.isBlank()) {
				return CARDS;
			}
			try {
				return RagViewMode.valueOf(raw.trim().toUpperCase(Locale.ROOT));
			} catch (IllegalArgumentException ignored) {
				return CARDS;
			}
		}
	}

	private static final System.Logger LOG = System.getLogger(UiSettings.class.getName());

	// Window & top chrome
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

	// Resource Allocation Graph options
	private RagViewMode ragViewMode = RagViewMode.CARDS;
	private boolean ragHideUninvolvedProcesses = true;
	private boolean ragShowPriorityBadges = true;
	private boolean ragShowAccessModes = true;
	private boolean ragShowResourceMeta = true;

	// Statistics pane options
	private boolean statsShowKpiStrip = true;
	private StatsColumnPreset statsColumnPreset = StatsColumnPreset.FULL;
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
	 * Resolves the OS-appropriate user settings file path for the current runtime environment.
	 *
	 * @return path to {@code settings.json}
	 */
	public static Path resolveSettingsPath() {
		return resolveSettingsPath(
				System.getProperty("os.name", "linux"),
				System.getProperty("user.home", "."),
				System.getenv("APPDATA"));
	}

	/**
	 * Resolves the OS-appropriate settings path from explicit environment parameters (package-testable).
	 *
	 * @param osName   operating system name string
	 * @param userHome user home directory path
	 * @param appData  Windows {@code APPDATA} environment variable (may be {@code null})
	 * @return resolved {@code settings.json} path
	 */
	public static Path resolveSettingsPath(String osName, String userHome, String appData) {
		String os = (osName != null ? osName : "").toLowerCase(Locale.ROOT);
		String home = (userHome != null && !userHome.isBlank()) ? userHome : ".";
		if (os.contains("win")) {
			if (appData != null && !appData.isBlank()) {
				return Paths.get(appData, "Rainbow", "settings.json");
			}
			return Paths.get(home, "AppData", "Roaming", "Rainbow", "settings.json");
		}
		if (os.contains("mac") || os.contains("darwin")) {
			return Paths.get(home, "Library", "Application Support", "Rainbow", "settings.json");
		}
		return Paths.get(home, ".local", "rainbow", "settings.json");
	}

	/**
	 * Loads GUI settings from the default platform path, returning defaults if missing or invalid.
	 *
	 * @return loaded or default {@link UiSettings}
	 */
	public static UiSettings loadDefault() {
		return load(resolveSettingsPath());
	}

	/**
	 * Loads GUI settings from {@code path}, returning defaults gracefully when absent or malformed.
	 *
	 * @param path JSON settings file path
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
			// Migrate pre-1.1 settings files where GRAPH was the initial default to CARDS
			if (rawRagMode == null || "1.0".equals(ver)) {
				s.setRagViewMode(RagViewMode.CARDS);
			} else {
				s.setRagViewMode(RagViewMode.fromName(rawRagMode));
			}
			// Migrate pre-1.2 settings files so Hide Idle Items defaults to true
			if ("1.0".equals(ver) || "1.1".equals(ver)) {
				s.setRagHideUninvolvedProcesses(true);
			} else {
				s.setRagHideUninvolvedProcesses(boolVal(root, "ragHideUninvolvedProcesses", s.ragHideUninvolvedProcesses));
			}
			s.setRagShowPriorityBadges(boolVal(root, "ragShowPriorityBadges", s.ragShowPriorityBadges));
			s.setRagShowAccessModes(boolVal(root, "ragShowAccessModes", s.ragShowAccessModes));
			s.setRagShowResourceMeta(boolVal(root, "ragShowResourceMeta", s.ragShowResourceMeta));

			s.setStatsShowKpiStrip(boolVal(root, "statsShowKpiStrip", s.statsShowKpiStrip));
			s.setStatsColumnPreset(StatsColumnPreset.fromName(strVal(root, "statsColumnPreset")));
			s.setStatsShowWaitSeries(boolVal(root, "statsShowWaitSeries", s.statsShowWaitSeries));
			s.setStatsShowResponseSeries(boolVal(root, "statsShowResponseSeries", s.statsShowResponseSeries));
			s.setStatsShowTurnaroundSeries(boolVal(root, "statsShowTurnaroundSeries", s.statsShowTurnaroundSeries));

			s.setEventLogHideIdleTicks(boolVal(root, "eventLogHideIdleTicks", s.eventLogHideIdleTicks));
			s.setEventLogAutoFollow(boolVal(root, "eventLogAutoFollow", s.eventLogAutoFollow));
		} catch (IOException | RuntimeException ex) {
			LOG.log(System.Logger.Level.WARNING, "Ignoring unreadable GUI settings at {0}: {1}", path, ex.getMessage());
		}
		return s;
	}

	/**
	 * Saves this settings snapshot quietly to the default platform {@code settings.json} path.
	 */
	public void saveDefaultQuietly() {
		try {
			save(resolveSettingsPath());
		} catch (IOException ex) {
			LOG.log(System.Logger.Level.DEBUG, "Unable to save GUI settings: {0}", ex.getMessage());
		}
	}

	/**
	 * Writes this settings snapshot as formatted UTF-8 JSON to {@code path}.
	 *
	 * @param path destination JSON file path
	 * @throws IOException              if writing fails
	 * @throws IllegalArgumentException if {@code path} is {@code null}
	 */
	public void save(Path path) throws IOException {
		if (path == null) {
			throw new IllegalArgumentException("path must not be null");
		}
		if (path.getParent() != null) {
			Files.createDirectories(path.getParent());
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
		sb.append("  \"statsShowKpiStrip\": ").append(statsShowKpiStrip).append(",\n");
		sb.append("  \"statsColumnPreset\": \"").append(statsColumnPreset.name()).append("\",\n");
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

	private static String strVal(Map<String, Object> map, String key) {
		Object v = map.get(key);
		return (v instanceof String s) ? s : null;
	}

	/**
	 * Returns whether the Quick Policy toolbar is visible.
	 *
	 * @return {@code true} if visible
	 */
	public boolean isPolicyBarVisible() { return policyBarVisible; }

	/**
	 * Sets whether the Quick Policy toolbar is visible.
	 *
	 * @param v visibility flag
	 */
	public void setPolicyBarVisible(boolean v) { this.policyBarVisible = v; }

	/**
	 * Returns persisted window width clamped to sensible bounds.
	 *
	 * @return width in pixels
	 */
	public double getWindowWidth() { return windowWidth; }

	/**
	 * Sets window width clamped to {@code [960, 3840]}.
	 *
	 * @param w width in pixels
	 */
	public void setWindowWidth(double w) { this.windowWidth = Math.max(960.0, Math.min(3840.0, w)); }

	/**
	 * Returns persisted window height clamped to sensible bounds.
	 *
	 * @return height in pixels
	 */
	public double getWindowHeight() { return windowHeight; }

	/**
	 * Sets window height clamped to {@code [640, 2160]}.
	 *
	 * @param h height in pixels
	 */
	public void setWindowHeight(double h) { this.windowHeight = Math.max(640.0, Math.min(2160.0, h)); }

	/**
	 * Returns whether ready-queue wait bands are rendered on the Gantt chart.
	 *
	 * @return {@code true} if enabled
	 */
	public boolean isGanttShowReadyOverlay() { return ganttShowReadyOverlay; }

	/**
	 * Sets whether ready-queue wait bands are rendered on the Gantt chart.
	 *
	 * @param v flag
	 */
	public void setGanttShowReadyOverlay(boolean v) { this.ganttShowReadyOverlay = v; }

	/**
	 * Returns whether lock-blocked wait bands are rendered on the Gantt chart.
	 *
	 * @return {@code true} if enabled
	 */
	public boolean isGanttShowBlockedOverlay() { return ganttShowBlockedOverlay; }

	/**
	 * Sets whether lock-blocked wait bands are rendered on the Gantt chart.
	 *
	 * @param v flag
	 */
	public void setGanttShowBlockedOverlay(boolean v) { this.ganttShowBlockedOverlay = v; }

	/**
	 * Returns whether deadline markers are rendered on the Gantt chart.
	 *
	 * @return {@code true} if enabled
	 */
	public boolean isGanttShowDeadlines() { return ganttShowDeadlines; }

	/**
	 * Sets whether deadline markers are rendered on the Gantt chart.
	 *
	 * @param v flag
	 */
	public void setGanttShowDeadlines(boolean v) { this.ganttShowDeadlines = v; }

	/**
	 * Returns whether the active tick vertical playhead is rendered.
	 *
	 * @return {@code true} if enabled
	 */
	public boolean isGanttShowTickCursor() { return ganttShowTickCursor; }

	/**
	 * Sets whether the active tick vertical playhead is rendered.
	 *
	 * @param v flag
	 */
	public void setGanttShowTickCursor(boolean v) { this.ganttShowTickCursor = v; }

	/**
	 * Returns whether background grid lines are rendered on the Gantt chart.
	 *
	 * @return {@code true} if enabled
	 */
	public boolean isGanttShowGridLines() { return ganttShowGridLines; }

	/**
	 * Sets whether background grid lines are rendered on the Gantt chart.
	 *
	 * @param v flag
	 */
	public void setGanttShowGridLines(boolean v) { this.ganttShowGridLines = v; }

	/**
	 * Returns whether inline core/process text labels are drawn inside Gantt bars.
	 *
	 * @return {@code true} if enabled
	 */
	public boolean isGanttShowBlockLabels() { return ganttShowBlockLabels; }

	/**
	 * Sets whether inline core/process text labels are drawn inside Gantt bars.
	 *
	 * @param v flag
	 */
	public void setGanttShowBlockLabels(boolean v) { this.ganttShowBlockLabels = v; }

	/**
	 * Returns whether lock-handoff dependency arrows are rendered on the Execution timeline.
	 *
	 * @return {@code true} if enabled
	 */
	public boolean isGanttShowHandoffs() { return ganttShowHandoffs; }

	/**
	 * Sets whether lock-handoff dependency arrows are rendered on the Execution timeline.
	 *
	 * @param v flag
	 */
	public void setGanttShowHandoffs(boolean v) { this.ganttShowHandoffs = v; }

	/**
	 * Returns whether involuntary preemption tick markers are rendered on the Execution timeline.
	 *
	 * @return {@code true} if enabled
	 */
	public boolean isGanttShowPreemptions() { return ganttShowPreemptions; }

	/**
	 * Sets whether involuntary preemption tick markers are rendered on the Execution timeline.
	 *
	 * @param v flag
	 */
	public void setGanttShowPreemptions(boolean v) { this.ganttShowPreemptions = v; }

	/**
	 * Returns Gantt row density preset.
	 *
	 * @return {@link RowDensity}
	 */
	public RowDensity getGanttRowDensity() { return ganttRowDensity; }

	/**
	 * Sets Gantt row density preset.
	 *
	 * @param d density preset
	 */
	public void setGanttRowDensity(RowDensity d) { this.ganttRowDensity = (d != null) ? d : RowDensity.NORMAL; }

	/**
	 * Returns Gantt zoom scale factor ({@code 0.6..2.5}).
	 *
	 * @return zoom factor
	 */
	public double getGanttZoom() { return ganttZoom; }

	/**
	 * Sets Gantt zoom scale factor clamped to {@code [0.6, 2.5]}.
	 *
	 * @param z zoom factor
	 */
	public void setGanttZoom(double z) { this.ganttZoom = Math.max(0.6, Math.min(2.5, z)); }

	/**
	 * Returns the preferred presentation mode for the Resource Allocation Graph pane.
	 *
	 * @return {@link RagViewMode}
	 */
	public RagViewMode getRagViewMode() { return ragViewMode; }

	/**
	 * Sets the preferred presentation mode for the Resource Allocation Graph pane.
	 *
	 * @param mode presentation mode
	 */
	public void setRagViewMode(RagViewMode mode) { this.ragViewMode = (mode != null) ? mode : RagViewMode.CARDS; }

	/**
	 * Returns whether uninvolved processes are hidden in the RAG diagram.
	 *
	 * @return {@code true} if enabled
	 */
	public boolean isRagHideUninvolvedProcesses() { return ragHideUninvolvedProcesses; }

	/**
	 * Sets whether uninvolved processes are hidden in the RAG diagram.
	 *
	 * @param v flag
	 */
	public void setRagHideUninvolvedProcesses(boolean v) { this.ragHideUninvolvedProcesses = v; }

	/**
	 * Returns whether dynamic priority boost badges are shown on RAG process cards.
	 *
	 * @return {@code true} if enabled
	 */
	public boolean isRagShowPriorityBadges() { return ragShowPriorityBadges; }

	/**
	 * Sets whether dynamic priority boost badges are shown on RAG process cards.
	 *
	 * @param v flag
	 */
	public void setRagShowPriorityBadges(boolean v) { this.ragShowPriorityBadges = v; }

	/**
	 * Returns whether READ/WRITE mode tags are shown on RAG edges.
	 *
	 * @return {@code true} if enabled
	 */
	public boolean isRagShowAccessModes() { return ragShowAccessModes; }

	/**
	 * Sets whether READ/WRITE mode tags are shown on RAG edges.
	 *
	 * @param v flag
	 */
	public void setRagShowAccessModes(boolean v) { this.ragShowAccessModes = v; }

	/**
	 * Returns whether resource multiplicity/ceiling subtitles are shown in RAG.
	 *
	 * @return {@code true} if enabled
	 */
	public boolean isRagShowResourceMeta() { return ragShowResourceMeta; }

	/**
	 * Sets whether resource multiplicity/ceiling subtitles are shown in RAG.
	 *
	 * @param v flag
	 */
	public void setRagShowResourceMeta(boolean v) { this.ragShowResourceMeta = v; }

	/**
	 * Returns whether the top KPI summary strip is visible in Statistics.
	 *
	 * @return {@code true} if enabled
	 */
	public boolean isStatsShowKpiStrip() { return statsShowKpiStrip; }

	/**
	 * Sets whether the top KPI summary strip is visible in Statistics.
	 *
	 * @param v flag
	 */
	public void setStatsShowKpiStrip(boolean v) { this.statsShowKpiStrip = v; }

	/**
	 * Returns active Statistics table column preset.
	 *
	 * @return {@link StatsColumnPreset}
	 */
	public StatsColumnPreset getStatsColumnPreset() { return statsColumnPreset; }

	/**
	 * Sets active Statistics table column preset.
	 *
	 * @param p column preset
	 */
	public void setStatsColumnPreset(StatsColumnPreset p) { this.statsColumnPreset = (p != null) ? p : StatsColumnPreset.FULL; }

	/**
	 * Returns whether Waiting Time bars are displayed in the Statistics chart.
	 *
	 * @return {@code true} if enabled
	 */
	public boolean isStatsShowWaitSeries() { return statsShowWaitSeries; }

	/**
	 * Sets whether Waiting Time bars are displayed in the Statistics chart.
	 *
	 * @param v flag
	 */
	public void setStatsShowWaitSeries(boolean v) { this.statsShowWaitSeries = v; }

	/**
	 * Returns whether Response Time bars are displayed in the Statistics chart.
	 *
	 * @return {@code true} if enabled
	 */
	public boolean isStatsShowResponseSeries() { return statsShowResponseSeries; }

	/**
	 * Sets whether Response Time bars are displayed in the Statistics chart.
	 *
	 * @param v flag
	 */
	public void setStatsShowResponseSeries(boolean v) { this.statsShowResponseSeries = v; }

	/**
	 * Returns whether Turnaround Time bars are displayed in the Statistics chart.
	 *
	 * @return {@code true} if enabled
	 */
	public boolean isStatsShowTurnaroundSeries() { return statsShowTurnaroundSeries; }

	/**
	 * Sets whether Turnaround Time bars are displayed in the Statistics chart.
	 *
	 * @param v flag
	 */
	public void setStatsShowTurnaroundSeries(boolean v) { this.statsShowTurnaroundSeries = v; }

	/**
	 * Returns whether idle ticks are hidden in the Event Log.
	 *
	 * @return {@code true} if enabled
	 */
	public boolean isEventLogHideIdleTicks() { return eventLogHideIdleTicks; }

	/**
	 * Sets whether idle ticks are hidden in the Event Log.
	 *
	 * @param v flag
	 */
	public void setEventLogHideIdleTicks(boolean v) { this.eventLogHideIdleTicks = v; }

	/**
	 * Returns whether Event Log selection automatically follows the simulation playhead.
	 *
	 * @return {@code true} if enabled
	 */
	public boolean isEventLogAutoFollow() { return eventLogAutoFollow; }

	/**
	 * Sets whether Event Log selection automatically follows the simulation playhead.
	 *
	 * @param v flag
	 */
	public void setEventLogAutoFollow(boolean v) { this.eventLogAutoFollow = v; }
}
