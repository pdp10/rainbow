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
package org.rainbow.scheduler;

import java.util.Arrays;
import java.util.LinkedList;
import java.util.List;
import java.util.Objects;
import org.rainbow.data.PCB;
import org.rainbow.data.ResourceAttribution;
import org.rainbow.data.State;

/**
 * Stateless helper assembling SMP decision-reason explanations and run-length merging
 * equivalent consecutive {@link State} intervals for {@link RainbowSmpScheduler}.
 */
final class SmpStateHistory {

	private SmpStateHistory() {
	}

	static String buildDecisionReason(
			String schedulingPolicyName,
			PCB[] cores,
			PCB[] pendingCorePcb,
			int[] coreOverheadTicks,
			List<String> stepNotes,
			boolean boostFlag,
			boolean violationFlag,
			String policyNote) {
		StringBuilder sb = new StringBuilder();
		if (stepNotes != null && !stepNotes.isEmpty()) {
			sb.append(String.join("; ", stepNotes));
		}
		StringBuilder runningDesc = new StringBuilder();
		for (int c = 0; c < cores.length; c++) {
			if (cores[c] != null) {
				if (!runningDesc.isEmpty()) {
					runningDesc.append(", ");
				}
				runningDesc.append("C").append(c).append(':').append(cores[c].getSimulatedProcess().getName());
			} else if (coreOverheadTicks[c] > 0 && pendingCorePcb[c] != null) {
				if (!runningDesc.isEmpty()) {
					runningDesc.append(", ");
				}
				runningDesc.append("C").append(c).append(":overhead(")
						.append(pendingCorePcb[c].getSimulatedProcess().getName()).append(')');
			}
		}
		if (!runningDesc.isEmpty()) {
			if (!sb.isEmpty()) {
				sb.append(" | ");
			}
			sb.append(schedulingPolicyName).append(" SMP -> ").append(runningDesc);
		} else if (sb.isEmpty()) {
			sb.append("SMP cores idle");
		}
		if (violationFlag) {
			sb.append(" | ICPP violation");
		} else if (boostFlag) {
			sb.append(" | Lock priority boost active");
		}
		if (policyNote != null && !policyNote.isEmpty()) {
			sb.append(" | ").append(policyNote);
		}
		return sb.toString();
	}

	static void appendMergedState(LinkedList<State> history, State candidate) {
		if (history.isEmpty()) {
			history.add(candidate);
			return;
		}
		State last = history.getLast();
		if (statesEquivalent(last, candidate)) {
			State merged = new State(last.getDuration() + candidate.getDuration());
			merged.setRunningProcesses(last.getRunningProcesses());
			merged.setReady(last.getReady());
			merged.setAttributedResources(last.getAttributedResources());
			merged.setBlocked(last.getBlockedQueues());
			merged.setTerminated(last.getTerminated());
			merged.setActivePriorities(last.getActivePriorities());
			merged.setDeadlock(last.isDeadlock());
			merged.setCeilingPriorityViolation(last.isCeilingPriorityViolation());
			merged.setPriorityInversion(last.isPriorityInversion());
			merged.setDeadlineMissed(last.isDeadlineMissed());
			merged.setDecisionReason(last.getDecisionReason());
			history.set(history.size() - 1, merged);
		} else {
			history.add(candidate);
		}
	}

	static boolean statesEquivalent(State a, State b) {
		return a.isDeadlock() == b.isDeadlock()
				&& a.isCeilingPriorityViolation() == b.isCeilingPriorityViolation()
				&& a.isPriorityInversion() == b.isPriorityInversion()
				&& a.isDeadlineMissed() == b.isDeadlineMissed()
				&& Objects.equals(a.getDecisionReason(), b.getDecisionReason())
				&& Arrays.equals(a.getRunningProcesses().toArray(), b.getRunningProcesses().toArray())
				&& Objects.equals(a.getReady(), b.getReady())
				&& Objects.equals(a.getTerminated(), b.getTerminated())
				&& Objects.equals(a.getActivePriorities(), b.getActivePriorities())
				&& attributionNamesEqual(a.getAttributedResources(), b.getAttributedResources())
				&& attributionNamesEqual(a.getBlockedQueues(), b.getBlockedQueues());
	}

	private static boolean attributionNamesEqual(
			List<ResourceAttribution> l1,
			List<ResourceAttribution> l2) {
		if (l1 == l2) {
			return true;
		}
		if (l1 == null || l2 == null || l1.size() != l2.size()) {
			return false;
		}
		for (int i = 0; i < l1.size(); i++) {
			if (!Objects.equals(l1.get(i).getResource(), l2.get(i).getResource())
					|| !Objects.equals(l1.get(i).getProcessList(), l2.get(i).getProcessList())) {
				return false;
			}
		}
		return true;
	}
}
