/*
 * Rainbow - A simulator for process scheduling algorithms
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */

package org.rainbow.scheduler;

import org.rainbow.config.RainbowConfig;
import org.rainbow.config.SystemBounds;
import org.rainbow.data.Configuration;
import org.rainbow.scheduler.assignment.AssignmentPolicy;
import org.rainbow.scheduler.assignment.AssignmentPolicyType;

/**
 * Factory and metadata lookup for instantiating CPU scheduling and resource
 * assignment policies without coupling {@link RainbowConfig} to concrete policy classes.
 */
public final class PolicyFactory {

	private PolicyFactory() {
	}

	/**
	 * Creates a {@link SchedulingPolicy} from {@code configuration} using the active {@link SystemBounds}.
	 *
	 * @param configuration simulation configuration (defaults to FIFO when {@code null})
	 * @return newly instantiated {@link SchedulingPolicy}
	 */
	public static SchedulingPolicy createSchedulingPolicy(Configuration configuration) {
		return createSchedulingPolicy(configuration, RainbowConfig.getBounds());
	}

	/**
	 * Creates a {@link SchedulingPolicy} from {@code configuration} and explicit {@code bounds}.
	 *
	 * @param configuration simulation configuration (defaults to FIFO when {@code null})
	 * @param bounds        system priority and queue-depth bounds
	 * @return newly instantiated {@link SchedulingPolicy}
	 */
	public static SchedulingPolicy createSchedulingPolicy(Configuration configuration, SystemBounds bounds) {
		SystemBounds effective = bounds != null ? bounds : SystemBounds.defaults();
		if (configuration == null || configuration.getSchedulingPolicy() == null) {
			return SchedulingPolicyType.FIFO.create(1,
					effective.minPriority(), effective.maxPriority(), effective.maxLevelInMFpolicies());
		}
		SchedulingPolicyType type = SchedulingPolicyType.fromName(configuration.getSchedulingPolicy());
		if (type == SchedulingPolicyType.CUSTOM_PYTHON) {
			return new PythonScriptScheduling(
					configuration.getTimeSlice(),
					configuration.getPythonPolicyLabel(),
					configuration.getPythonPolicySource());
		}
		return type.create(configuration.getTimeSlice(),
				effective.minPriority(), effective.maxPriority(),
				effective.maxLevelInMFpolicies(), configuration.getRandomSeed());
	}

	/**
	 * Creates an {@link AssignmentPolicy} from {@code configuration}.
	 *
	 * @param configuration simulation configuration (defaults to FIFO assignment when {@code null})
	 * @return newly instantiated {@link AssignmentPolicy}
	 */
	public static AssignmentPolicy createAssignmentPolicy(Configuration configuration) {
		if (configuration == null || configuration.getAssignmentPolicy() == null) {
			return AssignmentPolicyType.FIFO.create();
		}
		return AssignmentPolicyType.fromName(configuration.getAssignmentPolicy())
				.create(configuration.getRandomSeed());
	}

	/**
	 * Checks whether the named scheduling policy consumes a time-slice quantum.
	 *
	 * @param policyName scheduling policy display name
	 * @return {@code true} if the policy implements {@link TimeSharing}
	 */
	public static boolean isTimeSharing(String policyName) {
		return SchedulingPolicyType.fromName(policyName).isTimeSharing();
	}
}
