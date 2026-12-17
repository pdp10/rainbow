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

import java.util.ArrayList;

/**
 * Expands periodic process templates ({@code period > 0}) into concrete scheduled job
 * releases up to {@link Configuration#getPeriodicHorizon()} ticks without mutating
 * the caller's source configuration.
 */
public final class PeriodicWorkloadExpander {

	private PeriodicWorkloadExpander() {
	}

	/**
	 * Returns an expanded copy of {@code source} when {@code periodicHorizon > 0} and at least
	 * one process specifies {@code period > 0}; otherwise returns {@code source} unchanged.
	 *
	 * @param source original configuration
	 * @return expanded configuration or {@code source} when no periodic expansion applies
	 */
	public static Configuration expandIfPeriodic(Configuration source) {
		if (source == null || source.getPeriodicHorizon() <= 0 || source.getProcesses() == null) {
			return source;
		}
		boolean hasPeriodic = false;
		for (SimulatedProcess p : source.getProcesses()) {
			if (p.getPeriod() > 0) {
				hasPeriodic = true;
				break;
			}
		}
		if (!hasPeriodic) {
			return source;
		}

		int horizon = source.getPeriodicHorizon();
		ArrayList<SimulatedProcess> expanded = new ArrayList<SimulatedProcess>();
		int nextId = 1;
		for (SimulatedProcess template : source.getProcesses()) {
			if (template.getPeriod() <= 0) {
				SimulatedProcess clone = cloneInstance(nextId++, template.getName(),
						template.getActivationTime(), template);
				expanded.add(clone);
				continue;
			}
			int releaseIndex = 1;
			for (int at = template.getActivationTime(); at < horizon; at += template.getPeriod()) {
				String jobName = (releaseIndex == 1 && at + template.getPeriod() >= horizon)
						? template.getName()
						: template.getName() + "#" + releaseIndex;
				expanded.add(cloneInstance(nextId++, jobName, at, template));
				releaseIndex++;
			}
		}

		Configuration copy = source.copyWith(
				source.getSchedulingPolicy(),
				source.getAssignmentPolicy(),
				source.getConcurrencyProtocol(),
				source.getCpuCores());
		copy.setProcesses(expanded);
		return copy;
	}

	private static SimulatedProcess cloneInstance(int id, String name, int activationTime,
			SimulatedProcess template) {
		int exec = template.getExecutionTime();
		if (template.getRuntimeBudget() > 0 && template.getPeriod() > 0
				&& template.getRuntimeBudget() < exec) {
			exec = template.getRuntimeBudget();
		}
		SimulatedProcess proc = new SimulatedProcess(
				id, name, activationTime, exec, template.getInitialPriority());
		proc.setSchedulingClass(template.getSchedulingClass());
		proc.setRelativeDeadline(template.getRelativeDeadline());
		proc.setPeriod(template.getPeriod());
		proc.setRuntimeBudget(template.getRuntimeBudget());
		proc.setCpuAffinity(template.getCpuAffinity());
		for (Access acc : template.getAccessesList()) {
			if (acc.getRequestTime() < exec) {
				int dur = Math.min(acc.getDuration(), exec - acc.getRequestTime());
				if (dur >= 1) {
					proc.addNewAccessRequest(acc.getResource(), acc.getRequestTime(), dur, acc.getMode());
				}
			}
		}
		return proc;
	}
}
