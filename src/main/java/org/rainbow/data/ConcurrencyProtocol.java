/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */
package org.rainbow.data;

import java.util.Locale;

/**
 * Resource synchronization and priority-inversion mitigation protocol used when
 * non-preemptive resources are contended.
 */
public enum ConcurrencyProtocol {

	/** Standard lock acquisition and release with no priority elevation. */
	NONE("None"),
	/** Immediate Ceiling Priority Protocol (PRIO_PROTECT / OSEK PCP). */
	ICPP("ICPP (Priority Ceiling)"),
	/** Dynamic transitive Priority Inheritance (Linux rt_mutex / VxWorks / XNU Turnstile). */
	PRIORITY_INHERITANCE("Linux PI (rt_mutex)"),
	/** Windows 8.1/10/11 NT AutoBoost dynamic elevation capped to variable ceiling 15. */
	WINDOWS_AUTOBOOST("Windows AutoBoost (Var <= 15)"),
	/** Baker's Stack Resource Policy (SRP) supporting EDF, RMS, DMS, and multi-unit locks. */
	SRP("Stack Resource Policy (SRP)"),
	/** Non-Preemptive Critical Section (NPCS / OSEK RES_SCHEDULER / SIL-4 interrupt mask). */
	NPCS("Non-Preemptive Critical Section (NPCS)");

	private final String displayName;

	ConcurrencyProtocol(String displayName) {
		this.displayName = displayName;
	}

	/**
	 * Returns the human-readable protocol name used in configuration UI and YAML/HTML exports.
	 *
	 * @return protocol display label
	 */
	public String getDisplayName() {
		return displayName;
	}

	/**
	 * Parses a protocol name or enum identifier into a {@link ConcurrencyProtocol},
	 * defaulting to {@link #NONE} when {@code null} or unrecognized.
	 *
	 * @param value protocol identifier or display name
	 * @return resolved protocol constant
	 */
	public static ConcurrencyProtocol fromName(String value) {
		if (value == null || value.isBlank()) {
			return NONE;
		}
		String normalized = value.trim().toUpperCase(Locale.ROOT);
		if ("ICPP".equals(normalized) || displayEquals(ICPP, value)) {
			return ICPP;
		}
		if ("PRIORITY_INHERITANCE".equals(normalized) || "PI".equals(normalized)
				|| "RT_MUTEX".equals(normalized) || displayEquals(PRIORITY_INHERITANCE, value)) {
			return PRIORITY_INHERITANCE;
		}
		if ("WINDOWS_AUTOBOOST".equals(normalized) || "AUTOBOOST".equals(normalized)
				|| displayEquals(WINDOWS_AUTOBOOST, value)) {
			return WINDOWS_AUTOBOOST;
		}
		if ("SRP".equals(normalized) || "STACK_RESOURCE_POLICY".equals(normalized)
				|| displayEquals(SRP, value)) {
			return SRP;
		}
		if ("NPCS".equals(normalized) || "NON_PREEMPTIVE_CRITICAL_SECTION".equals(normalized)
				|| displayEquals(NPCS, value)) {
			return NPCS;
		}
		return NONE;
	}

	private static boolean displayEquals(ConcurrencyProtocol protocol, String candidate) {
		return protocol.displayName.equalsIgnoreCase(candidate.trim());
	}

	@Override
	public String toString() {
		return displayName;
	}
}
