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

import java.util.IdentityHashMap;
import java.util.Map;
import org.rainbow.data.PCB;
import org.rainbow.data.SchedulingClass;

/**
 * Microsoft Windows 11 Workstation <b>Foreground / EcoQoS</b> scheduler.
 * <p>
 * Extends the 32-level Windows NT priority dispatcher with modern Windows 11 client
 * scheduling behaviors:
 * <ul>
 * <li><b>Real-Time ({@code WIN_REALTIME} / prio {@code >= 16})</b>: Strictly preempts
 *     variable, foreground, and EcoQoS threads.</li>
 * <li><b>Foreground ({@code WIN_FOREGROUND})</b>: Receives Workstation {@code 3x} quantum
 *     boost and {@code +1} interactive priority responsiveness within the variable band.</li>
 * <li><b>Normal ({@code WIN_NORMAL} / {@code AUTO})</b>: Standard NT variable quantum with
 *     wakeup boost and step-down decay.</li>
 * <li><b>EcoQoS / Efficiency Mode ({@code WIN_ECOQOS} / {@code IDLE} / {@code BATCH})</b>:
 *     Throttled to a low variable ceiling ({@code <= 4}) with compact {@code 1x} quanta,
 *     yielding preferentially to foreground and normal interactive workloads (and pairing
 *     with {@code cpuAffinity} to model Intel Thread Director E-core placement).</li>
 * </ul>
 */
public class Windows11ForegroundEcoQoSScheduling extends WindowsNTPriorityScheduling {

	private static final long serialVersionUID = -5111L;

	/** Maximum base variable priority for EcoQoS background efficiency threads. */
	public static final int ECOQOS_PRIORITY_CAP = 4;

	private final Map<PCB, Boolean> initializedClass = new IdentityHashMap<PCB, Boolean>();

	/**
	 * Creates a Windows 11 Foreground / EcoQoS scheduler with the given base quantum.
	 *
	 * @param timeSlice base quantum in ticks
	 */
	public Windows11ForegroundEcoQoSScheduling(int timeSlice) {
		super(timeSlice);
	}

	private boolean isForeground(PCB pcb) {
		return pcb.getSchedulingClass() == SchedulingClass.WIN_FOREGROUND;
	}

	private boolean isEcoQoS(PCB pcb) {
		SchedulingClass cls = pcb.getSchedulingClass();
		return cls == SchedulingClass.WIN_ECOQOS
				|| cls == SchedulingClass.IDLE
				|| cls == SchedulingClass.BATCH;
	}

	private void applyInitialClassAdjustment(PCB pcb) {
		if (Boolean.TRUE.equals(initializedClass.get(pcb))) {
			return;
		}
		initializedClass.put(pcb, Boolean.TRUE);
		if (isRealTime(pcb)) {
			return;
		}
		int init = pcb.getSimulatedProcess().getInitialPriority();
		if (isForeground(pcb)) {
			int fgPrio = Math.min(NT_VARIABLE_MAX, Math.max(pcb.getActivePriority(), init + 1));
			pcb.setActivePriority(fgPrio);
		} else if (isEcoQoS(pcb)) {
			int ecoPrio = Math.min(init, ECOQOS_PRIORITY_CAP);
			if (pcb.getActivePriority() <= init) {
				pcb.setActivePriority(ecoPrio);
			}
		}
	}

	@Override
	protected int decayFloor(PCB pcb) {
		int init = pcb.getSimulatedProcess().getInitialPriority();
		if (isForeground(pcb)) {
			return Math.min(NT_VARIABLE_MAX, init + 1);
		}
		if (isEcoQoS(pcb)) {
			return Math.min(init, ECOQOS_PRIORITY_CAP);
		}
		return init;
	}

	@Override
	protected boolean isVariableBand(PCB pcb) {
		if (isEcoQoS(pcb)) {
			return false;
		}
		return super.isVariableBand(pcb);
	}

	@Override
	public int sliceFor(PCB pcb, int defaultSlice) {
		int base = Math.max(1, defaultSlice);
		if (isForeground(pcb)) {
			return base * 3;
		}
		if (isEcoQoS(pcb)) {
			return base;
		}
		return super.sliceFor(pcb, base);
	}

	@Override
	public void insert(PCB ready) {
		if (ready == null) {
			return;
		}
		applyInitialClassAdjustment(ready);
		super.insert(ready);
	}

	@Override
	public void onWakeup(PCB pcb) {
		if (pcb == null) {
			return;
		}
		applyInitialClassAdjustment(pcb);
		super.onWakeup(pcb);
	}

	@Override
	public String toString() {
		return "Windows 11 Foreground / EcoQoS";
	}
}
