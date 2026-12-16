/*
 * Rainbow - A simulator for process scheduling algorithms
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
 * (at your option) any later version.
 */

package org.rainbow.scheduler.assignment;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Supported resource assignment policies for waking processes blocked on non-preemptive resources.
 */
public enum AssignmentPolicyType {

	/** First In First Out wake-up order. */
	FIFO("First In First Out") {
		@Override
		public AssignmentPolicy create() {
			return new FIFOAssign();
		}
	},
	/** Uniform random wake-up selection. */
	RANDOM("Random") {
		@Override
		public AssignmentPolicy create() {
			return new RandomAssign();
		}
	},
	/** Highest active priority wake-up order with FIFO tie-breaking. */
	HIGHEST_PRIORITY_FIRST("Highest Priority First") {
		@Override
		public AssignmentPolicy create() {
			return new HPFAssign();
		}
	};

	private static final Map<String, AssignmentPolicyType> BY_NAME = new LinkedHashMap<>();

	static {
		for (AssignmentPolicyType type : values()) {
			BY_NAME.put(type.displayName, type);
		}
	}

	private final String displayName;

	AssignmentPolicyType(String displayName) {
		this.displayName = displayName;
	}

	/**
	 * Returns the canonical policy name stored in XML configurations.
	 *
	 * @return display/XML name
	 */
	public String getDisplayName() {
		return displayName;
	}

	/**
	 * Instantiates a fresh {@link AssignmentPolicy} queue implementation.
	 *
	 * @return new policy instance
	 */
	public abstract AssignmentPolicy create();

	/**
	 * Resolves a policy name to its enum constant, defaulting to {@link #FIFO} when unknown.
	 *
	 * @param name policy name string
	 * @return matching {@link AssignmentPolicyType}, or {@link #FIFO} if {@code null} or unrecognized
	 */
	public static AssignmentPolicyType fromName(String name) {
		if (name == null) {
			return FIFO;
		}
		return BY_NAME.getOrDefault(name, FIFO);
	}
}
