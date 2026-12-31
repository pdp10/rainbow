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
import org.rainbow.data.ConcurrencyProtocol;
import org.rainbow.data.Configuration;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.SimulationTrace;
import org.rainbow.data.State;
import org.rainbow.language.Language;
import org.rainbow.scheduler.SchedulingPolicyType;
import org.rainbow.scheduler.assignment.AssignmentPolicyType;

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
	 * Finds the next simulation tick strictly after {@code currentTick} whose state transition
	 * satisfies {@code filter}, scanning compressed {@link SimulationTrace} intervals directly
	 * in {@code O(K)} time (safe and instantaneous even on 1,000,000-tick traces).
	 *
	 * @param trace       immutable simulation trace (may be {@code null})
	 * @param currentTick current playback tick ({@code 0..trace.getTotalDuration()})
	 * @param filter      active event filter (defaults to {@link SimulationEventFilter#ANY} if {@code null})
	 * @return target tick ({@code 1..trace.getTotalDuration()}), or {@code 0} if {@code trace} is {@code null}/empty
	 */
	public static int findNextEventTick(
			SimulationTrace trace, int currentTick, SimulationEventFilter filter) {
		if (trace == null || trace.getTotalDuration() <= 0) {
			return 0;
		}
		int totalDuration = trace.getTotalDuration();
		int clamped = Math.max(0, Math.min(currentTick, totalDuration));
		if (clamped >= totalDuration) {
			return totalDuration;
		}
		SimulationEventFilter effectiveFilter = (filter != null) ? filter : SimulationEventFilter.ANY;
		State prev = (clamped > 0) ? trace.getStateAtTick(clamped - 1) : null;

		int intervalCount = trace.getIntervalCount();
		for (int i = 0; i < intervalCount; i++) {
			int start = trace.getIntervalStartTick(i);
			int end = trace.getIntervalEndTick(i);
			if (end <= clamped) {
				continue;
			}
			int firstCheckTick = Math.max(start, clamped);
			State curr = trace.getInterval(i);
			if (matches(effectiveFilter, prev, curr)) {
				return firstCheckTick + 1;
			}
			prev = curr;
		}
		return totalDuration;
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
	 * Formats the clean Scheduling Policy ComboBox tooltip: Row 1 shows the localized
	 * {@code "Scheduling Policy"} header, followed by the selected policy name and description
	 * (excluding current-tick logs and configuration descriptions).
	 *
	 * @param configuration      active configuration (may be {@code null})
	 * @param fallbackPolicyName fallback policy name when {@code configuration} is unset
	 * @return formatted scheduling-policy tooltip text
	 */
	public static String buildSchedulingPolicyTooltip(Configuration configuration, String fallbackPolicyName) {
		String policyName = (configuration != null && configuration.getSchedulingPolicy() != null)
				? configuration.getSchedulingPolicy()
				: fallbackPolicyName;
		if (policyName == null || policyName.isBlank()) {
			return Language.getSchedulingPolicy();
		}
		SchedulingPolicyType type = SchedulingPolicyType.fromName(policyName);
		return Language.getSchedulingPolicy() + "\n" + policyName + ": " + type.getDescription();
	}

	/**
	 * Formats the clean Assignment Policy ComboBox tooltip: Row 1 shows the localized
	 * {@code "Assignment Policy"} header, followed by the selected policy name and description.
	 *
	 * @param configuration      active configuration (may be {@code null})
	 * @param fallbackPolicyName fallback policy name when {@code configuration} is unset
	 * @return formatted assignment-policy tooltip text
	 */
	public static String buildAssignmentPolicyTooltip(Configuration configuration, String fallbackPolicyName) {
		String policyName = (configuration != null && configuration.getAssignmentPolicy() != null)
				? configuration.getAssignmentPolicy()
				: fallbackPolicyName;
		if (policyName == null || policyName.isBlank()) {
			return Language.getAssignmentPolicy();
		}
		AssignmentPolicyType type = AssignmentPolicyType.fromName(policyName);
		return Language.getAssignmentPolicy() + "\n" + policyName + ": " + type.getDescription();
	}

	/**
	 * Formats the clean Lock Protocol ComboBox tooltip: Row 1 shows the localized
	 * {@code "Lock Protocol"} header, followed by the selected protocol name and description.
	 *
	 * @param configuration    active configuration (may be {@code null})
	 * @param fallbackProtocol fallback protocol when {@code configuration} is unset
	 * @return formatted lock-protocol tooltip text
	 */
	public static String buildLockProtocolTooltip(
			Configuration configuration, ConcurrencyProtocol fallbackProtocol) {
		ConcurrencyProtocol protocol = (configuration != null && configuration.getConcurrencyProtocol() != null)
				? configuration.getConcurrencyProtocol()
				: fallbackProtocol;
		if (protocol == null) {
			return Language.getLockProtocol();
		}
		return Language.getLockProtocol() + "\n" + protocol.getDisplayName() + ": " + protocol.getDescription();
	}

	/**
	 * Formats a concise human-readable description of {@code configuration} for the
	 * toolbar {@code (?)} configuration inspector dialog.
	 *
	 * @param configuration active configuration (may be {@code null})
	 * @param loadedFile    optional backing YAML file (may be {@code null})
	 * @return formatted multi-line description
	 */
	public static String buildConfigurationDescription(Configuration configuration, File loadedFile) {
		if (configuration == null) {
			return "No configuration is currently loaded.";
		}
		StringBuilder sb = new StringBuilder(256);
		if (!configuration.getTitle().isBlank()) {
			sb.append(configuration.getTitle());
			if (!configuration.getCategory().isBlank()) {
				sb.append("  [").append(configuration.getCategory()).append(']');
			}
			sb.append("\n\n");
		}
		if (!configuration.getDescription().isBlank()) {
			sb.append(configuration.getDescription()).append("\n\n");
		} else {
			sb.append("No description provided for this configuration.\n\n");
		}
		sb.append("Scheduling Policy: ").append(configuration.getSchedulingPolicy()).append('\n');
		sb.append("Assignment Policy: ").append(configuration.getAssignmentPolicy()).append('\n');
		sb.append("Lock Protocol:     ").append(configuration.getConcurrencyProtocol().getDisplayName()).append('\n');
		sb.append("CPU Cores:         ").append(configuration.getCpuCores())
				.append("  |  Time Slice: ").append(configuration.getTimeSlice()).append('\n');
		sb.append("Processes:         ").append(configuration.getProcesses().size())
				.append("  |  Resources: ").append(configuration.getResources().size());
		if (loadedFile != null) {
			sb.append("\nSource File:       ").append(
					abbreviateHome(loadedFile.toPath().toAbsolutePath().normalize().toString(),
							System.getProperty("user.home")));
		}
		return sb.toString();
	}

	/**
	 * Formats the scheduling-policy tooltip text.
	 *
	 * @param configuration      active configuration (may be {@code null})
	 * @param fallbackPolicyName fallback policy name when {@code configuration} is unset
	 * @param lastDecisionReason unused legacy parameter retained for API compatibility
	 * @return formatted tooltip text
	 */
	public static String buildPolicyTooltipText(
			Configuration configuration,
			String fallbackPolicyName,
			String lastDecisionReason) {
		return buildSchedulingPolicyTooltip(configuration, fallbackPolicyName);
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
			return base + " [" + display + "]";
		}
		if (fallbackTitle != null && !fallbackTitle.isBlank()) {
			return base + " [" + fallbackTitle.trim() + "]";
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

	/**
	 * Determines whether {@code loadedFile} can safely be overwritten in place by
	 * {@code File -> Save Configuration}. Returns {@code false} for unsaved workloads,
	 * replayed simulation-output documents, bundled files inside {@code examplesDir},
	 * or read-only files so those cases cleanly fall back to {@code Save Configuration As...}.
	 *
	 * @param loadedFile               currently associated file (may be {@code null})
	 * @param loadedFromSimulationData {@code true} if the file was loaded as simulation output YAML
	 * @param examplesDir              bundled examples directory to protect from accidental overwrite (may be {@code null})
	 * @return {@code true} if in-place configuration overwrite is safe
	 */
	public static boolean canOverwriteConfigurationFile(
			File loadedFile, boolean loadedFromSimulationData, File examplesDir) {
		if (loadedFile == null || loadedFromSimulationData) {
			return false;
		}
		Path filePath = loadedFile.toPath().toAbsolutePath().normalize();
		if (examplesDir != null) {
			Path examplesPath = examplesDir.toPath().toAbsolutePath().normalize();
			if (filePath.startsWith(examplesPath)) {
				return false;
			}
		}
		return !loadedFile.exists() || loadedFile.canWrite();
	}

	/**
	 * Suggests a clean default filename for Save / Export dialogs based on {@code loadedFile}.
	 *
	 * @param loadedFile   currently loaded file (may be {@code null})
	 * @param suffix       optional suffix appended before the extension (e.g. {@code "-timeline"})
	 * @param extension    target file extension including leading dot (e.g. {@code ".csv"})
	 * @param fallbackBase fallback base name when {@code loadedFile} is {@code null}
	 * @return suggested filename
	 */
	public static String suggestExportFileName(
			File loadedFile, String suffix, String extension, String fallbackBase) {
		String base = (fallbackBase != null && !fallbackBase.isBlank()) ? fallbackBase.trim() : "rainbow";
		if (loadedFile != null) {
			String name = loadedFile.getName();
			if (name != null && !name.isBlank()) {
				String lower = name.toLowerCase(Locale.ROOT);
				if (lower.endsWith(".yaml")) {
					base = name.substring(0, name.length() - 5);
				} else if (lower.endsWith(".yml") || lower.endsWith(".csv") || lower.endsWith(".png")) {
					base = name.substring(0, name.length() - 4);
				} else {
					base = name;
				}
				if (base.isBlank()) {
					base = (fallbackBase != null && !fallbackBase.isBlank()) ? fallbackBase.trim() : "rainbow";
				}
			}
		}
		String safeSuffix = (suffix != null) ? suffix : "";
		String safeExt = (extension != null) ? extension : "";
		return base + safeSuffix + safeExt;
	}

	/**
	 * Removes trailing ellipsis characters ({@code "..."} or {@code "\u2026"}) from a menu label
	 * for cleaner dialog titles and status-bar messages.
	 *
	 * @param label menu label (may be {@code null})
	 * @return trimmed label without trailing ellipsis
	 */
	public static String stripTrailingEllipsis(String label) {
		if (label == null) {
			return "";
		}
		String trimmed = label.trim();
		while (trimmed.endsWith("...") || trimmed.endsWith("\u2026")) {
			if (trimmed.endsWith("...")) {
				trimmed = trimmed.substring(0, trimmed.length() - 3).trim();
			} else {
				trimmed = trimmed.substring(0, trimmed.length() - 1).trim();
			}
		}
		return trimmed;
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
