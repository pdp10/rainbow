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
 * Minimal test double implementing {@link ProcessDispatcherInterface} for direct
 * unit testing of scheduling policy hooks.
 */
final class StubProcessDispatcher implements ProcessDispatcherInterface {

	private final HashMap<Integer, PCB> table;
	PCB current;
	int time;

	StubProcessDispatcher(HashMap<Integer, PCB> table) {
		this.table = table;
	}

	@Override
	public State increaseSchedulerTime(int t) {
		time += t;
		return State.ofDuration(t);
	}

	@Override
	public PCB getCurrentPcb() {
		return current;
	}

	@Override
	public int getCurrentTime() {
		return time;
	}

	@Override
	public HashMap<Integer, PCB> getPcbTable() {
		return table;
	}

	@Override
	public void preemptCurrentPcb() {
		current = null;
	}

	@Override
	public void removeCurrentPcb() {
		current = null;
	}
}
