/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */
package org.rainbow.scheduler.assignment;

import java.util.Comparator;
import org.rainbow.data.Request;

/**
 * CFS-fair resource wakeup policy waking the blocked process with the lowest
 * accumulated CPU execution time and virtual runtime, breaking ties FIFO.
 */
public class CFSAssign extends AbstractOrderedAssign {

	private static final long serialVersionUID = -5202L;

	private static final Comparator<Request> FAIR_ORDER = (a, b) -> {
		int cmp = Long.compare(a.getVirtualRuntime(), b.getVirtualRuntime());
		if (cmp != 0) {
			return cmp;
		}
		return Integer.compare(a.getExecutedTime(), b.getExecutedTime());
	};

	/** Creates a CFS-fair blocked queue. */
	public CFSAssign() {
	}

	@Override
	protected Comparator<Request> requestComparator() {
		return FAIR_ORDER;
	}

	@Override
	public String toString() {
		return "CFS Fair (Lowest Executed Time)";
	}
}
