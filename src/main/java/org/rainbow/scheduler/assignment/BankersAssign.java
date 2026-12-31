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
 * <b>Banker's Algorithm (Deadlock Avoidance)</b> resource assignment policy (Edsger Dijkstra, 1965).
 * <p>
 * Pairs FIFO blocked-queue storage with a global Banker safety check executed by
 * {@link org.rainbow.scheduler.Scheduler} before granting any non-preemptive resource unit:
 * a request is granted only if the resulting allocation leaves a safe completion sequence
 * for all active processes; unsafe grants are deferred until prior holders release locks,
 * preventing circular deadlocks such as Dining Philosophers automatically.
 */
public class BankersAssign implements AssignmentPolicy {

	private final LinkedList<Request> requestsQueue = new LinkedList<>();

	/** Creates a Banker's Algorithm deadlock-avoidance assignment policy. */
	public BankersAssign() {
	}

	@Override
	public void insert(Request request) {
		if (request != null) {
			requestsQueue.addLast(request);
		}
	}

	@Override
	public Request extract() {
		return requestsQueue.isEmpty() ? null : requestsQueue.removeFirst();
	}

	@Override
	public boolean requiresSafetyCheck() {
		return true;
	}

	/**
	 * Removes a specific request from the blocked queue once the scheduler verifies its grant is safe.
	 *
	 * @param request queued request to remove
	 * @return {@code true} if removed
	 */
	@Override
	public boolean removeRequest(Request request) {
		return requestsQueue.remove(request);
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
		return "Banker's Algorithm (Deadlock Avoidance)";
	}
}
