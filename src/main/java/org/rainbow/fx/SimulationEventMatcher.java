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
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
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

	/**
	 * Filter categories used by conditional "Step to Next Event" navigation.
	 */
	public enum EventFilter {
		/** Matches any context switch, boost, violation, deadline miss, or deadlock. */
		ANY(Language::getEventAny),
		/** Matches the rising edge of priority inheritance / ceiling / AutoBoost elevation. */
		PRIORITY_BOOST(Language::getEventPriorityBoost),
		/** Matches an ICPP ceiling priority violation. */
		ICPP_VIOLATION(Language::getEventIcppViolation),
		/** Matches the rising edge of an explicit real-time deadline miss. */
		DEADLINE_MISS(Language::getEventDeadlineMiss),
		/** Matches a deadlock state. */
		DEADLOCK(Language::getEventDeadlock);

		private final Supplier<String> labelSupplier;

		EventFilter(Supplier<String> labelSupplier) {
			this.labelSupplier = labelSupplier;
		}

		@Override
		public String toString() {
			return labelSupplier.get();
		}
	}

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
	public static boolean matches(EventFilter filter, State prev, State curr) {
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
}
