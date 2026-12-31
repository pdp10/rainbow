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
package org.rainbow.fx;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import org.rainbow.config.RainbowConfig;
import org.rainbow.data.Configuration;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;
import org.rainbow.language.Language;
import org.rainbow.scheduler.SchedulingPolicyType;

/**
 * JavaFX-free helper encapsulating conditional event-stepping filters, playback speed
 * clamping, dropped-file YAML lookup, and policy-tooltip text formatting for {@link RainbowFXApp}.
 */
public final class SimulationEventMatcher {

	private SimulationEventMatcher() {
	}

	/**
	 * Evaluates whether transitioning from {@code prev} to {@code curr} satisfies {@code filter}.
	 *
	 * @param filter active event filter
	 * @param prev   previous state snapshot (may be {@code null})
	 * @param curr   current state snapshot
	 * @return {@code true} if the event matches {@code filter}
	 */
	public static boolean matches(SimulationEventFilter filter, State prev, State curr) {
		if (curr == null || filter == null) {
			return false;
		}
		return switch (filter) {
			case DEADLOCK -> curr.isDeadlock();
			case ICPP_VIOLATION -> curr.isCeilingPriorityViolation();
			case PRIORITY_BOOST -> curr.isPriorityInversion() && (prev == null || !prev.isPriorityInversion());
			case DEADLINE_MISS -> curr.isDeadlineMissed() && (prev == null || !prev.isDeadlineMissed());
			case ANY -> curr.isDeadlock()
					|| curr.isCeilingPriorityViolation()
					|| (curr.isPriorityInversion() && (prev == null || !prev.isPriorityInversion()))
					|| (curr.isDeadlineMissed() && (prev == null || !prev.isDeadlineMissed()))
					|| (prev != null && !runningSignature(prev).equals(runningSignature(curr)));
		};
	}

	/**
	 * Produces a deterministic signature string identifying the running process(es) across cores.
	 *
	 * @param state state snapshot (may be {@code null})
	 * @return running-process signature string
	 */
	public static String runningSignature(State state) {
		if (state == null) {
			return "-";
		}
		List<SimulatedProcess> multi = state.getRunningProcesses();
		if (!multi.isEmpty()) {
			StringBuilder sb = new StringBuilder();
			for (SimulatedProcess p : multi) {
				sb.append(p != null ? p.getName() : "-").append(',');
			}
			return sb.toString();
		}
		SimulatedProcess single = state.getRunning();
		return single != null ? single.getName() : "-";
	}

	/**
	 * Returns the first regular {@code .yaml} or {@code .yml} file in {@code files}, or {@code null}.
	 *
	 * @param files candidate dropped files
	 * @return first matching YAML file, or {@code null}
	 */
	public static File findFirstYamlFile(List<File> files) {
		if (files == null) {
			return null;
		}
		for (File f : files) {
			if (f == null) {
				continue;
			}
			String name = f.getName().toLowerCase(Locale.ROOT);
			if (f.isFile() && (name.endsWith(".yaml") || name.endsWith(".yml"))) {
				return f;
			}
		}
		return null;
	}

	/**
	 * Clamps a requested auto-play step interval in seconds into {@code [0.05, 10.0]},
	 * falling back to {@code 0.5} seconds when {@code value} is {@code null} or below {@code 0.05}.
	 *
	 * @param value requested step interval in seconds
	 * @return safe clamped interval in seconds
	 */
	public static double clampPlayIntervalSeconds(Double value) {
		if (value == null || value.isNaN() || value.doubleValue() < 0.05) {
			return 0.5;
		}
		return Math.min(10.0, Math.max(0.05, value.doubleValue()));
	}

	/**
	 * Formats the rich scheduling-policy tooltip combining the active policy description,
	 * scenario metadata, and current-tick decision explainer note.
	 *
	 * @param configuration      active configuration (may be {@code null})
	 * @param fallbackPolicyName fallback policy name when {@code configuration} is unset
	 * @param lastDecisionReason current tick decision explanation (may be {@code null} or blank)
	 * @return formatted tooltip text
	 */
	public static String buildPolicyTooltipText(
			Configuration configuration,
			String fallbackPolicyName,
			String lastDecisionReason) {
		String policyName = (configuration != null && configuration.getSchedulingPolicy() != null)
				? configuration.getSchedulingPolicy()
				: fallbackPolicyName;
		if (policyName == null || policyName.isBlank()) {
			return Language.getSchedulingPolicy();
		}
		SchedulingPolicyType type = SchedulingPolicyType.fromName(policyName);
		StringBuilder sb = new StringBuilder();
		sb.append(policyName).append('\n').append(type.getDescription());
		if (configuration != null) {
			boolean hasTitle = !configuration.getTitle().isBlank();
			boolean hasDesc = !configuration.getDescription().isBlank();
			boolean hasCat = !configuration.getCategory().isBlank();
			if (hasTitle || hasDesc) {
				sb.append("\n\n");
				if (hasCat) {
					sb.append('[').append(configuration.getCategory()).append("] ");
				}
				if (hasTitle) {
					sb.append(configuration.getTitle());
				}
				if (hasDesc) {
					if (hasTitle || hasCat) {
						sb.append('\n');
					}
					sb.append(configuration.getDescription());
				}
			}
		}
		if (lastDecisionReason != null && !lastDecisionReason.isBlank()) {
			sb.append("\n\nCurrent tick: ").append(lastDecisionReason);
		}
		return sb.toString();
	}

	/**
	 * Formats the main application window title displaying the application name alongside
	 * the loaded configuration file path (abbreviating the user's home prefix to {@code ~}),
	 * or a fallback scenario title when the active configuration has not been saved to disk.
	 *
	 * @param appName       application name (e.g., {@code "Rainbow 4.19.29"})
	 * @param loadedFile    loaded or saved YAML file (may be {@code null})
	 * @param fallbackTitle scenario title when no file path is associated (may be {@code null})
	 * @param userHome      current user's home directory path (may be {@code null})
	 * @return formatted window title string
	 */
	public static String formatWindowTitle(
			String appName, File loadedFile, String fallbackTitle, String userHome) {
		String base = (appName != null && !appName.isBlank())
				? appName.trim()
				: RainbowConfig.DEFAULT_APPLICATION_NAME;
		if (loadedFile != null) {
			String abs = loadedFile.toPath().toAbsolutePath().normalize().toString();
			String display = abbreviateHome(abs, userHome);
			return base + " \u00B7 " + display;
		}
		if (fallbackTitle != null && !fallbackTitle.isBlank()) {
			return base + " \u00B7 " + fallbackTitle.trim();
		}
		return base;
	}

	/** Default maximum characters shown inline on the bottom status bar before ellipsis truncation. */
	public static final int DEFAULT_MAX_STATUS_CHARS = 96;

	/**
	 * Truncates a status-bar message cleanly to at most {@code maxChars} characters (collapsing
	 * line breaks to spaces and appending an ellipsis when truncated) while preserving the full
	 * string for hover tooltips.
	 *
	 * @param message  raw status message (may be {@code null})
	 * @param maxChars maximum inline character length ({@code >= 4})
	 * @return single-line truncated status string (never {@code null})
	 */
	public static String truncateStatusText(String message, int maxChars) {
		if (message == null || message.isBlank()) {
			return "";
		}
		String singleLine = message.replace('\r', ' ').replace('\n', ' ').trim();
		int limit = Math.max(4, maxChars);
		if (singleLine.length() <= limit) {
			return singleLine;
		}
		return singleLine.substring(0, limit - 1).trim() + "\u2026";
	}

	private static String abbreviateHome(String absolutePath, String userHome) {
		if (absolutePath == null || userHome == null || userHome.isBlank()) {
			return absolutePath;
		}
		String home = Path.of(userHome).toAbsolutePath().normalize().toString();
		if (absolutePath.equals(home)) {
			return "~";
		}
		String prefix = home.endsWith(File.separator) ? home : home + File.separator;
		if (absolutePath.startsWith(prefix)) {
			return "~" + File.separator + absolutePath.substring(prefix.length());
		}
		return absolutePath;
	}
}
