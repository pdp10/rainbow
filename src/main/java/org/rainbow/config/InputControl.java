/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006. E-mail: piero.dallepezze@gmail.com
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
 *
 * You should have received a copy of the GNU General Public License along
 * with this program; if not, write to the Free Software Foundation, Inc.,
 * 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301 USA.
 *
 *
 * File: InputControl.java
 * Package: org.rainbow.config
 * Author: Dalle Pezze Piero
 * Date: 28/02/2007
 * Version: 1.0
 *
 * Modifies:
 *  - v.1.0 (28/02/2007): Code and documentation.
 */
package org.rainbow.config;

/**
 * Utility class for validating user-supplied simulation configuration values
 * against the active bounds defined in {@link RainbowConfig}.
 *
 * @author Piero Dalle Pezze
 */
public final class InputControl {

	private InputControl() {
	}

	/**
	 * Validates process parameters against the configured bounds.
	 *
	 * @param activationTime process activation time string
	 * @param executionTime  process execution time string
	 * @param priority       process base priority string
	 * @return {@code true} if any value is non-numeric or out of range
	 */
	public static boolean isProcessWrong(String activationTime,
			String executionTime, String priority) {
		boolean wrong = false;
		try {
			int activationTimeInt = Integer.parseInt(activationTime);
			int executionTimeInt = Integer.parseInt(executionTime);
			int priorityInt = Integer.parseInt(priority);
			if (activationTimeInt < 0
					|| activationTimeInt > RainbowConfig.getMaxActivationTime()) {
				wrong = true;
			}
			if (executionTimeInt < 1
					|| executionTimeInt > RainbowConfig.getMaxExecutionTime()) {
				wrong = true;
			}
			if (priorityInt < RainbowConfig.getMinPriority()
					|| priorityInt > RainbowConfig.getMaxPriority()) {
				wrong = true;
			}
		} catch (NumberFormatException e) {
			wrong = true;
		}
		return wrong;
	}

	/**
	 * Validates preemptive resource parameters.
	 *
	 * @param multiplicity resource multiplicity string
	 * @return {@code true} if the multiplicity is non-numeric or out of range
	 */
	public static boolean isPreemptiveResourceWrong(String multiplicity) {
		boolean wrong = false;
		try {
			int multiplicityInt = Integer.parseInt(multiplicity);
			if (multiplicityInt < 1
					|| multiplicityInt > RainbowConfig.getMaxMultiplicity()) {
				wrong = true;
			}
		} catch (NumberFormatException e) {
			wrong = true;
		}
		return wrong;
	}

	/**
	 * Validates non-preemptive resource parameters.
	 *
	 * @param multiplicity    resource multiplicity string
	 * @param ceilingPriority ICPP ceiling priority string
	 * @return {@code true} if any value is non-numeric or out of range
	 */
	public static boolean isNoPreemptiveResourceWrong(String multiplicity,
			String ceilingPriority) {
		if (isPreemptiveResourceWrong(multiplicity)) {
			return true;
		}
		boolean wrong = false;
		try {
			int ceilingPriorityInt = Integer.parseInt(ceilingPriority);
			if (ceilingPriorityInt < RainbowConfig.getMinCeilingPriority()
					|| ceilingPriorityInt > RainbowConfig
							.getMaxCeilingPriority()) {
				wrong = true;
			}
		} catch (NumberFormatException e) {
			wrong = true;
		}
		return wrong;
	}

	/**
	 * Validates a resource access specification relative to its owning process.
	 *
	 * @param activationTime  owning process activation time string
	 * @param executionTime   owning process execution time string
	 * @param requestTime     relative request tick within execution
	 * @param requestDuration access duration in ticks
	 * @return {@code true} if any value is non-numeric or out of bounds
	 */
	public static boolean isAccessWrong(String activationTime,
			String executionTime, String requestTime, String requestDuration) {
		boolean wrong = false;
		try {
			int activationTimeInt = Integer.parseInt(activationTime);
			int executionTimeInt = Integer.parseInt(executionTime);
			int requestTimeInt = Integer.parseInt(requestTime);
			int requestDurationInt = Integer.parseInt(requestDuration);
			if (activationTimeInt < 0
					|| activationTimeInt > RainbowConfig.getMaxActivationTime()) {
				wrong = true;
			}
			if (executionTimeInt < 1
					|| executionTimeInt > RainbowConfig.getMaxExecutionTime()) {
				wrong = true;
			}
			if (requestTimeInt < 0 || requestTimeInt > executionTimeInt - 1) {
				wrong = true;
			}
			if (requestDurationInt < 1
					|| requestDurationInt > executionTimeInt - requestTimeInt) {
				wrong = true;
			}
		} catch (NumberFormatException e) {
			wrong = true;
		}
		return wrong;
	}

	/**
	 * Validates a resource request time against the process execution duration.
	 *
	 * @param executionTime process execution time string
	 * @param requestTime   relative request tick string
	 * @return {@code true} if either value is non-numeric or out of bounds
	 */
	public static boolean isRequestTimeWrong(String executionTime,
			String requestTime) {
		boolean wrong = false;
		try {
			int executionTimeInt = Integer.parseInt(executionTime);
			int requestTimeInt = Integer.parseInt(requestTime);
			if (executionTimeInt < 1
					|| executionTimeInt > RainbowConfig.getMaxExecutionTime()) {
				wrong = true;
			}
			if (requestTimeInt < 0 || requestTimeInt > executionTimeInt - 1) {
				wrong = true;
			}
		} catch (NumberFormatException e) {
			wrong = true;
		}
		return wrong;
	}

	/**
	 * Validates a resource access duration against execution and request times.
	 *
	 * @param executionTime   process execution time string
	 * @param requestTime     relative request tick string
	 * @param requestDuration requested hold duration string
	 * @return {@code true} if any value is non-numeric or exceeds remaining execution
	 */
	public static boolean isRequestDurationWrong(String executionTime,
			String requestTime, String requestDuration) {
		boolean wrong = false;
		try {
			int executionTimeInt = Integer.parseInt(executionTime);
			int requestTimeInt = Integer.parseInt(requestTime);
			int requestDurationInt = Integer.parseInt(requestDuration);
			if (executionTimeInt < 1
					|| executionTimeInt > RainbowConfig.getMaxExecutionTime()) {
				wrong = true;
			}
			if (requestTimeInt < 0 || requestTimeInt > executionTimeInt - 1) {
				wrong = true;
			}
			if (requestDurationInt < 1
					|| requestDurationInt > executionTimeInt - requestTimeInt) {
				wrong = true;
			}
		} catch (NumberFormatException e) {
			wrong = true;
		}
		return wrong;
	}

	/**
	 * Checks whether the given scheduling policy name is recognized.
	 *
	 * @param schedulingPolicy scheduling policy display name
	 * @return {@code true} if {@code null} or unrecognized
	 */
	public static boolean isSchedulingPolicyWrong(String schedulingPolicy) {
		if (schedulingPolicy == null) {
			return true;
		}
		String[] schedulingPolicies = RainbowConfig.getSchedulingPolicies();
		boolean notExist = true;
		for (int i = 0; i < schedulingPolicies.length && notExist; i++) {
			if (schedulingPolicy.equals(schedulingPolicies[i])) {
				notExist = false;
			}
		}
		return notExist;
	}

	/**
	 * Checks whether the given resource assignment policy name is recognized.
	 *
	 * @param assignmentPolicy assignment policy display name
	 * @return {@code true} if {@code null} or unrecognized
	 */
	public static boolean isAssignmentPolicyWrong(String assignmentPolicy) {
		if (assignmentPolicy == null) {
			return true;
		}
		String[] assignmentPolicies = RainbowConfig.getAssignmentPolicies();
		boolean notExist = true;
		for (int i = 0; i < assignmentPolicies.length && notExist; i++) {
			if (assignmentPolicy.equals(assignmentPolicies[i])) {
				notExist = false;
			}
		}
		return notExist;
	}

	/**
	 * Validates the time-slice quantum value.
	 *
	 * @param quantum time slice string
	 * @return {@code true} if non-numeric or outside {@code [1, maxQuantum]}
	 */
	public static boolean isQuantumWrong(String quantum) {
		boolean wrong = false;
		try {
			int quantumInt = Integer.parseInt(quantum);
			if (quantumInt < 1 || quantumInt > RainbowConfig.getMaxQuantum()) {
				wrong = true;
			}
		} catch (NumberFormatException e) {
			wrong = true;
		}
		return wrong;
	}

}
