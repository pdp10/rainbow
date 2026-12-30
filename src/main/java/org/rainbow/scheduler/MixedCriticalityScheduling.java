/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */
package org.rainbow.scheduler;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedList;
import org.rainbow.data.PCB;
import org.rainbow.data.SchedulingClass;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;

/**
 * <b>Adaptive Mixed-Criticality Fixed-Priority (Vestal / AMC HI/LO)</b> scheduler
 * for ISO 26262 automotive (ASIL-D + ASIL-B) and DO-178C avionics (DAL-A + DAL-C)
 * mixed-criticality SoCs.
 * <p>
 * Classifies tasks as High-Criticality ({@code RT_HI_CRIT} or priority {@code >= 15})
 * or Low-Criticality ({@code RT_LO_CRIT} or priority {@code < 15}). In normal
 * <b>LO-CRIT mode</b>, all tasks compete by active priority. If any {@code HI-CRIT} task
 * exceeds its nominal LO-mode {@code runtime} budget (requiring extra WCET cycles), the
 * scheduler transitions immediately into <b>HI-CRIT mode</b>, giving all {@code HI-CRIT} tasks
 * strict preemptive dominance and shedding {@code LO-CRIT} tasks until all ready
 * {@code HI-CRIT} work completes and the system recovers safely to LO-CRIT mode.
 */
public class MixedCriticalityScheduling implements Interactive, Preemptive {

	private static final long serialVersionUID = -5118L;

	private final LinkedList<PCB> readyQueue = new LinkedList<PCB>();
	private ProcessDispatcherInterface dispatcher;
	private boolean highCriticalityMode = false;
	private String statusNote = "LO-CRIT mode";

	private final Comparator<PCB> mcOrder = (a, b) -> {
		if (highCriticalityMode) {
			boolean aHi = isHighCriticality(a);
			boolean bHi = isHighCriticality(b);
			if (aHi != bHi) {
				return aHi ? -1 : 1;
			}
		}
		int cmp = Integer.compare(b.getActivePriority(), a.getActivePriority());
		if (cmp != 0) {
			return cmp;
		}
		cmp = Integer.compare(
				a.getSimulatedProcess().getEffectiveAbsoluteDeadline(),
				b.getSimulatedProcess().getEffectiveAbsoluteDeadline());
		if (cmp != 0) {
			return cmp;
		}
		return Integer.compare(a.getSimulatedProcess().getId(), b.getSimulatedProcess().getId());
	};

	/** Creates a Mixed-Criticality Fixed-Priority (HI/LO) scheduler instance. */
	public MixedCriticalityScheduling() {
	}

	@Override
	public void setProcessDispatcherInterface(ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
	}

	/**
	 * Returns whether {@code pcb} is classified as High-Criticality ({@code HI-CRIT}).
	 *
	 * @param pcb process control block
	 * @return {@code true} if high-criticality
	 */
	public static boolean isHighCriticality(PCB pcb) {
		SchedulingClass cls = pcb.getSchedulingClass();
		return switch (cls) {
		case RT_HI_CRIT, RT_PARTITION_A, DEADLINE, MAC_TIME_CONSTRAINT, WIN_REALTIME -> true;
		case RT_LO_CRIT, RT_PARTITION_C, BATCH, IDLE, WIN_ECOQOS, MAC_UTILITY, MAC_BACKGROUND -> false;
		default -> pcb.getSimulatedProcess().getInitialPriority() >= 15;
		};
	}

	/**
	 * Returns whether the scheduler is currently operating in High-Criticality mode.
	 *
	 * @return {@code true} in HI-CRIT mode
	 */
	public boolean isHighCriticalityMode() {
		return highCriticalityMode;
	}

	private boolean hasReadyHighCriticality() {
		for (PCB p : readyQueue) {
			if (isHighCriticality(p)) {
				return true;
			}
		}
		return false;
	}

	private void checkBudgetOverrun(PCB running) {
		if (running == null || !isHighCriticality(running) || running.getRemainingTime() <= 0) {
			return;
		}
		int budget = running.getSimulatedProcess().getRuntimeBudget();
		if (budget > 0 && running.getExecutedTime() >= budget && !highCriticalityMode) {
			highCriticalityMode = true;
			statusNote = "HI-CRIT MODE (overrun by " + running.getSimulatedProcess().getName()
					+ " > budget " + budget + "; LO-CRIT shed)";
			readyQueue.sort(mcOrder);
		}
	}

	private void checkRecoveryToLowMode(PCB running) {
		if (!highCriticalityMode) {
			return;
		}
		boolean activeHi = (running != null && running.getRemainingTime() > 0 && isHighCriticality(running));
		if (!activeHi && !hasReadyHighCriticality()) {
			highCriticalityMode = false;
			statusNote = "LO-CRIT mode (recovered after HI-CRIT completion)";
			readyQueue.sort(mcOrder);
		}
	}

	@Override
	public boolean shouldPreempt(PCB candidate, PCB running) {
		if (highCriticalityMode) {
			boolean cHi = isHighCriticality(candidate);
			boolean rHi = isHighCriticality(running);
			if (cHi != rHi) {
				return cHi;
			}
		}
		return candidate.getActivePriority() > running.getActivePriority();
	}

	@Override
	public boolean isHigherUrgency(PCB candidate, PCB running) {
		return shouldPreempt(candidate, running);
	}

	@Override
	public void insert(PCB ready) {
		if (ready == null) {
			return;
		}
		PCB running = (dispatcher != null) ? dispatcher.getCurrentPcb() : null;
		if (running != null && shouldPreempt(ready, running) && dispatcher.canPreemptCurrent(ready)) {
			dispatcher.preemptCurrentPcb();
			readyQueue.addFirst(running);
		}
		readyQueue.addLast(ready);
		readyQueue.sort(mcOrder);
	}

	@Override
	public PCB extract() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		checkRecoveryToLowMode(null);
		readyQueue.sort(mcOrder);
		return readyQueue.removeFirst();
	}

	@Override
	public PCB peekReady() {
		if (readyQueue.isEmpty()) {
			return null;
		}
		readyQueue.sort(mcOrder);
		return readyQueue.getFirst();
	}

	@Override
	public void refreshPriority(PCB pcb, int oldPriority) {
		if (pcb != null && readyQueue.contains(pcb)) {
			readyQueue.sort(mcOrder);
		}
	}

	@Override
	public void onCoreTick(PCB running, int currentTime) {
		checkBudgetOverrun(running);
	}

	@Override
	public State execute(int time) {
		PCB running = dispatcher.getCurrentPcb();
		int executionTime = time;
		if (isHighCriticality(running)) {
			int budget = running.getSimulatedProcess().getRuntimeBudget();
			if (budget > 0 && running.getExecutedTime() < budget
					&& running.getSimulatedProcess().getExecutionTime() > budget) {
				executionTime = Math.min(executionTime, budget - running.getExecutedTime());
			}
		}
		State state = dispatcher.increaseSchedulerTime(executionTime);
		checkBudgetOverrun(running);
		checkRecoveryToLowMode(running.getRemainingTime() > 0 ? running : null);
		return state;
	}

	@Override
	public String getStatusNote() {
		return statusNote;
	}

	@Override
	public int size() {
		return readyQueue.size();
	}

	@Override
	public ArrayList<SimulatedProcess> getReadyQueue() {
		readyQueue.sort(mcOrder);
		ArrayList<SimulatedProcess> ready = new ArrayList<SimulatedProcess>(readyQueue.size());
		for (PCB p : readyQueue) {
			ready.add(p.getSimulatedProcess());
		}
		return ready;
	}

	@Override
	public String toString() {
		return "Mixed-Criticality FP (HI/LO)";
	}
}
