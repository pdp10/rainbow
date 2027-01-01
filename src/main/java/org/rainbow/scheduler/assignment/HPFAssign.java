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
import java.util.ListIterator;
import org.rainbow.data.Request;

/**
 * Highest Priority First (HPF) resource assignment policy.
 * Always extracts the waiting request with the highest priority (FIFO within equal priority).
 */
public class HPFAssign implements AssignmentPolicy {

	/** Queue of blocked requests sorted by priority descending. */
	private final LinkedList<Request> requestsQueue = new LinkedList<>();

	/**
	 * Creates a Highest Priority First assignment queue.
	 */
	public HPFAssign() {
	}

	@Override
	public void insert(Request request) {
		if (request == null) {
			return;
		}
		ListIterator<Request> it = requestsQueue.listIterator();
		while (it.hasNext()) {
			if (request.getPriority() > it.next().getPriority()) {
				requestsQueue.add(it.previousIndex(), request);
				return;
			}
		}
		requestsQueue.add(request);
	}

	@Override
	public Request extract() {
		return requestsQueue.isEmpty() ? null : requestsQueue.removeFirst();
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
		return "Highest Priority First";
	}
}
