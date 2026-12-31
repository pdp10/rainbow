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

import java.util.function.Supplier;
import org.rainbow.language.Language;

/**
 * Filter categories used by conditional "Step to Next Event" navigation in
 * {@link SimulationEventMatcher} and {@link RainbowFXApp}.
 */
public enum SimulationEventFilter {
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

	SimulationEventFilter(Supplier<String> labelSupplier) {
		this.labelSupplier = labelSupplier;
	}

	@Override
	public String toString() {
		return labelSupplier.get();
	}
}
