/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
 * (at your option) any later version.
 */
package org.rainbow.scheduler.assignment;

import java.util.Comparator;
import org.rainbow.data.Request;

/**
 * Shortest-Remaining-Time-First lock wakeup policy prioritizing requests closest
 * to completing execution, mitigating lock convoys on contended shared resources.
 */
public class SRTFAssign extends AbstractOrderedAssign {

	private static final long serialVersionUID = -5203L;

	private static final Comparator<Request> SRTF_ORDER = (a, b) -> {
		int cmp = Integer.compare(a.getRemainingTime(), b.getRemainingTime());
		if (cmp != 0) {
			return cmp;
		}
		return Integer.compare(b.getPriority(), a.getPriority());
	};

	/** Creates an SRTF blocked queue. */
	public SRTFAssign() {
	}

	@Override
	protected Comparator<Request> requestComparator() {
		return SRTF_ORDER;
	}

	@Override
	public String toString() {
		return "Shortest Remaining Time First";
	}
}
