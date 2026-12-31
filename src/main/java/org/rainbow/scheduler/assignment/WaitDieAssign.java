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

import java.util.ArrayList;
import java.util.LinkedList;
import org.rainbow.data.Request;

/**
 * <b>Wait-Die (Timestamp Deadlock Prevention)</b> resource assignment policy
 * (Rosenkrantz, Stearns &amp; Lewis, ACM TODS 1978).
 * <p>
 * Prevents circular wait deadlocks statically using process arrival timestamps (tie-broken by PID):
 * <ul>
 * <li><b>Older requester (Wait)</b>: if an older process requests a resource held by a younger process,
 *     the older process waits in timestamp order (oldest woken first).</li>
 * <li><b>Younger requester (Die / Rollback)</b>: if a younger process requests a resource held by an
 *     older process while holding another lock, {@link org.rainbow.scheduler.Scheduler} forces the
 *     younger process to release its already-held locks and retry later — structurally breaking
 *     Hold-and-Wait / Circular Wait so deadlock can never occur.</li>
 * </ul>
 */
public class WaitDieAssign implements AssignmentPolicy {

	/** Blocked waiters maintained in oldest-timestamp-first order. */
	private final LinkedList<Request> requestsQueue = new LinkedList<>();

	/** Creates a Wait-Die timestamp deadlock-prevention assignment policy. */
	public WaitDieAssign() {
	}

	@Override
	public void insert(Request request) {
		if (request == null) {
			return;
		}
		if (!requestsQueue.contains(request)) {
			requestsQueue.addLast(request);
			// Older processes (smaller PID / earlier arrival) wake first
			requestsQueue.sort((a, b) -> Integer.compare(a.getId(), b.getId()));
		}
	}

	@Override
	public Request extract() {
		return requestsQueue.isEmpty() ? null : requestsQueue.removeFirst();
	}

	@Override
	public boolean usesWaitDieRollback() {
		return true;
	}

	@Override
	public int size() {
		return requestsQueue.size();
	}

	@Override
	public ArrayList<Request> getRequestsQueue() {
		return new ArrayList<>(requestsQueue);
	}

	@Override
	public String toString() {
		return "Wait-Die (Deadlock Prevention)";
	}
}
