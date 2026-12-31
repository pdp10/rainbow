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

import java.util.List;
import org.rainbow.data.PCB;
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

	static void appendMergedState(List<State> history, State candidate) {
		if (history.isEmpty()) {
			history.add(candidate);
			return;
		}
		int lastIdx = history.size() - 1;
		State last = history.get(lastIdx);
		if (statesEquivalent(last, candidate)) {
			State merged = last.toBuilder(last.getDuration() + candidate.getDuration()).build();
			history.set(lastIdx, merged);
		} else {
			history.add(candidate);
		}
	}

	static boolean statesEquivalent(State a, State b) {
		return a != null && a.isEquivalentTo(b);
	}
}
