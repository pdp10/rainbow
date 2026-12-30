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
 * Real-time <b>Earliest Deadline First (EDF)</b> resource wakeup policy.
 * <p>
 * Wakes the blocked process with the earliest effective absolute deadline
 * ({@link Request#getAbsoluteDeadline()}), breaking ties by active priority descending and FIFO.
 * Ideal for safety-critical shared buses, sensors, and actuators under EDF, RMS, DMS, and LLF.
 */
public class EDFAssign extends AbstractOrderedAssign {

	private static final long serialVersionUID = -5213L;

	private static final Comparator<Request> EDF_REQUEST_ORDER = (a, b) -> {
		int cmp = Integer.compare(a.getAbsoluteDeadline(), b.getAbsoluteDeadline());
		if (cmp != 0) {
			return cmp;
		}
		return Integer.compare(b.getPriority(), a.getPriority());
	};

	/** Creates an Earliest-Deadline-First resource blocked queue. */
	public EDFAssign() {
	}

	@Override
	protected Comparator<Request> requestComparator() {
		return EDF_REQUEST_ORDER;
	}

	@Override
	public void refreshPriority(Integer processId, int newPriority) {
		if (processId == null) {
			return;
		}
		Request target = null;
		for (Request req : requestsQueue) {
			if (processId.equals(req.getId())) {
				target = req;
				break;
			}
		}
		if (target != null) {
			requestsQueue.remove(target);
			target.setPriority(newPriority);
			insert(target);
		}
	}

	@Override
	public String toString() {
		return "EDF (Earliest Deadline First)";
	}
}
