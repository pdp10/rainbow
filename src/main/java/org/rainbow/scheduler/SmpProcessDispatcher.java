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

import java.util.HashMap;
import org.rainbow.data.PCB;
import org.rainbow.data.State;

/**
 * Dispatcher callback bridge connecting a {@link SchedulingPolicy} to a multi-core
 * {@link RainbowSmpScheduler} kernel.
 */
final class SmpProcessDispatcher implements ProcessDispatcherInterface {

	private final RainbowSmpScheduler scheduler;

	SmpProcessDispatcher(RainbowSmpScheduler scheduler) {
		this.scheduler = scheduler;
	}

	@Override
	public State increaseSchedulerTime(int time) {
		return scheduler.advanceSmpTime(time);
	}

	@Override
	public PCB getCurrentPcb() {
		return scheduler.selectCurrentVictimPcb();
	}

	@Override
	public int getCurrentTime() {
		return scheduler.currentTime;
	}

	@Override
	public HashMap<Integer, PCB> getPcbTable() {
		return scheduler.pcbTable;
	}

	@Override
	public void preemptCurrentPcb() {
		scheduler.preemptLastVictimCore();
	}

	@Override
	public void removeCurrentPcb() {
		scheduler.preemptLastVictimCore();
	}

	@Override
	public boolean canPreemptCurrent(PCB candidate) {
		return scheduler.canPreemptLastVictimCore(candidate);
	}
}
