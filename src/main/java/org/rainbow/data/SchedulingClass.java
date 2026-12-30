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
 * Per-process OS scheduling class / QoS tier / criticality metadata used by
 * Linux, Windows, macOS, and safety-critical real-time schedulers.
 */
public enum SchedulingClass {

	/** Derives class automatically from policy or priority range. */
	AUTO("Auto"),
	/** Standard fair-sharing interactive task ({@code SCHED_OTHER} / CFS / EEVDF). */
	OTHER("SCHED_OTHER"),
	/** CPU-intensive throughput task ({@code SCHED_BATCH}). */
	BATCH("SCHED_BATCH"),
	/** Low-priority background task running only when nothing else is runnable ({@code SCHED_IDLE}). */
	IDLE("SCHED_IDLE"),
	/** Real-time FIFO fixed-priority task ({@code SCHED_FIFO}). */
	FIFO("SCHED_FIFO"),
	/** Real-time Round-Robin fixed-priority task ({@code SCHED_RR}). */
	RR("SCHED_RR"),
	/** Earliest-Deadline-First task ({@code SCHED_DEADLINE}). */
	DEADLINE("SCHED_DEADLINE"),
	/** Windows NT Real-Time priority band (levels 16..31). */
	WIN_REALTIME("WIN_REALTIME"),
	/** Windows 11 Foreground / Interactive workstation class (boosted quantum). */
	WIN_FOREGROUND("WIN_FOREGROUND"),
	/** Windows NT standard Variable priority band (levels 1..15). */
	WIN_NORMAL("WIN_NORMAL"),
	/** Windows 11 EcoQoS / Efficiency Mode throttled background class. */
	WIN_ECOQOS("WIN_ECOQOS"),
	/** macOS XNU {@code THREAD_TIME_CONSTRAINT_POLICY} real-time deadline class. */
	MAC_TIME_CONSTRAINT("MAC_TIME_CONSTRAINT"),
	/** macOS Grand Central Dispatch User-Interactive QoS tier. */
	MAC_USER_INTERACTIVE("MAC_USER_INTERACTIVE"),
	/** macOS Grand Central Dispatch User-Initiated QoS tier. */
	MAC_USER_INITIATED("MAC_USER_INITIATED"),
	/** macOS Grand Central Dispatch Utility QoS tier. */
	MAC_UTILITY("MAC_UTILITY"),
	/** macOS Grand Central Dispatch Background / Maintenance QoS tier. */
	MAC_BACKGROUND("MAC_BACKGROUND"),
	/** High-criticality real-time task (DO-178C DAL-A / ISO 26262 ASIL-D / IEC 61508 SIL-4). */
	RT_HI_CRIT("RT_HI_CRIT"),
	/** Low-criticality real-time task shed during criticality mode switches. */
	RT_LO_CRIT("RT_LO_CRIT"),
	/** ARINC 653 Partition A (primary safety-critical control partition). */
	RT_PARTITION_A("RT_PARTITION_A"),
	/** ARINC 653 Partition B (secondary guidance / actuation partition). */
	RT_PARTITION_B("RT_PARTITION_B"),
	/** ARINC 653 Partition C (telemetry / diagnostics / maintenance partition). */
	RT_PARTITION_C("RT_PARTITION_C"),
	/** AI/LLM latency-sensitive token decode phase (TPOT SLA). */
	AI_DECODE("AI_DECODE"),
	/** AI/LLM compute-heavy prompt prefill / ingestion phase (TTFT SLA). */
	AI_PREFILL("AI_PREFILL"),
	/** AI throughput-oriented training, fine-tuning, or distributed worker task. */
	AI_TRAIN("AI_TRAIN");

	private final String displayName;

	SchedulingClass(String displayName) {
		this.displayName = displayName;
	}

	/**
	 * Returns the canonical Linux scheduling class label (for example {@code SCHED_OTHER}).
	 *
	 * @return display and YAML label
	 */
	public String getDisplayName() {
		return displayName;
	}

	/**
	 * Parses a scheduling class name or enum identifier, defaulting to {@link #AUTO}.
	 *
	 * @param value scheduling class string
	 * @return resolved {@link SchedulingClass}
	 */
	public static SchedulingClass fromName(String value) {
		if (value == null || value.isBlank()) {
			return AUTO;
		}
		String upper = value.trim().toUpperCase(Locale.ROOT);
		if (upper.startsWith("SCHED_")) {
			upper = upper.substring("SCHED_".length());
		}
		for (SchedulingClass sc : values()) {
			if (sc.name().equals(upper) || sc.displayName.equalsIgnoreCase(value.trim())) {
				return sc;
			}
		}
		return AUTO;
	}

	@Override
	public String toString() {
		return displayName;
	}
}
