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

/**
 * Immutable snapshot of system-wide simulation bounds and limits.
 *
 * @param maxProcessesNumber   maximum allowed processes per configuration
 * @param maxResourcesNumber   maximum allowed resources per configuration
 * @param maxAccessesNumber    maximum allowed resource accesses per configuration
 * @param maxActivationTime    maximum process activation time in ticks
 * @param maxExecutionTime     maximum process execution duration in ticks
 * @param minPriority          minimum base process priority
 * @param maxPriority          maximum base process priority
 * @param minCeilingPriority   minimum ICPP resource ceiling priority
 * @param maxCeilingPriority   maximum ICPP resource ceiling priority
 * @param maxMultiplicity      maximum resource unit multiplicity
 * @param maxQuantum           maximum time slice quantum in ticks
 * @param maxLevelInMFpolicies number of multilevel feedback queues
 * @param maxLengthSimulation  maximum total simulation duration in ticks
 */
public record SystemBounds(
		int maxProcessesNumber,
		int maxResourcesNumber,
		int maxAccessesNumber,
		int maxActivationTime,
		int maxExecutionTime,
		int minPriority,
		int maxPriority,
		int minCeilingPriority,
		int maxCeilingPriority,
		int maxMultiplicity,
		int maxQuantum,
		int maxLevelInMFpolicies,
		int maxLengthSimulation) {

	/** Default simulation duration cap in ticks (1,000,000 ticks). */
	public static final int DEFAULT_MAX_LENGTH_SIMULATION = 1_000_000;

	/** Maximum admissible process activation time bound ({@code DEFAULT_MAX_LENGTH_SIMULATION - 3}). */
	public static final int MAX_ACTIVATION_TIME_LIMIT = DEFAULT_MAX_LENGTH_SIMULATION - 3;

	/** Maximum admissible process execution time bound ({@code DEFAULT_MAX_LENGTH_SIMULATION - 2}). */
	public static final int MAX_EXECUTION_TIME_LIMIT = DEFAULT_MAX_LENGTH_SIMULATION - 2;

	/** Maximum admissible configured processes cap. */
	public static final int MAX_PROCESSES_LIMIT = 50_000;

	/** Maximum admissible configured resources cap. */
	public static final int MAX_RESOURCES_LIMIT = 50_000;

	/** Maximum admissible configured resource accesses cap. */
	public static final int MAX_ACCESSES_LIMIT = 100_000;

	/** Maximum admissible resource multiplicity cap. */
	public static final int MAX_MULTIPLICITY_LIMIT = 1_000;

	/** Maximum admissible scheduler time-slice quantum cap. */
	public static final int MAX_QUANTUM_LIMIT = 1_000;

	/**
	 * Returns default system bounds matching Rainbow's factory configuration.
	 *
	 * @return default {@link SystemBounds} instance
	 */
	public static SystemBounds defaults() {
		return new SystemBounds(
				10_000, 10_000, 50_000, MAX_ACTIVATION_TIME_LIMIT, MAX_EXECUTION_TIME_LIMIT,
				-50, 50, 0, 99,
				256, 500, 10,
				DEFAULT_MAX_LENGTH_SIMULATION);
	}

	/**
	 * Validates all fields against Rainbow's admissible configuration limits.
	 *
	 * @return the configuration key name of the first out-of-range field, or {@code null} if all values are valid
	 */
	public String findFirstInvalidField() {
		if (maxProcessesNumber <= 0 || maxProcessesNumber > MAX_PROCESSES_LIMIT) {
			return "max_number_processes";
		}
		if (maxResourcesNumber <= 0 || maxResourcesNumber > MAX_RESOURCES_LIMIT) {
			return "max_number_resources";
		}
		if (maxAccessesNumber <= 0 || maxAccessesNumber > MAX_ACCESSES_LIMIT) {
			return "max_number_accesses";
		}
		if (maxActivationTime <= 0 || maxActivationTime > MAX_ACTIVATION_TIME_LIMIT) {
			return "max_activation_time";
		}
		if (maxExecutionTime <= 0 || maxExecutionTime > MAX_EXECUTION_TIME_LIMIT) {
			return "max_execution_time";
		}
		if (minPriority <= -200 || minPriority > 0) {
			return "min_priority";
		}
		if (maxPriority <= 0 || maxPriority > 200) {
			return "max_priority";
		}
		if (minCeilingPriority <= -200 || minCeilingPriority > 0) {
			return "min_ceiling_priority";
		}
		if (maxCeilingPriority <= 0 || maxCeilingPriority > 200) {
			return "max_ceiling_priority";
		}
		if (maxMultiplicity <= 0 || maxMultiplicity > MAX_MULTIPLICITY_LIMIT) {
			return "max_multiplicity";
		}
		if (maxQuantum <= 0 || maxQuantum > MAX_QUANTUM_LIMIT) {
			return "max_quantum";
		}
		if (maxLevelInMFpolicies <= 0 || maxLevelInMFpolicies > 100) {
			return "number_levels_MF_policies";
		}
		if (maxLengthSimulation <= 0 || maxLengthSimulation > DEFAULT_MAX_LENGTH_SIMULATION) {
			return "max_length_simulation";
		}
		return null;
	}
}
