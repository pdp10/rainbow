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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedList;
import java.util.ListIterator;
import org.rainbow.data.Request;

/**
 * Shared ordered blocked-queue base implementation maintaining FIFO stability
 * among equal-key waiters while ordering by a subclass-provided comparator.
 */
public abstract class AbstractOrderedAssign implements AssignmentPolicy {

	private static final long serialVersionUID = -5200L;

	/** Ordered blocked queue. */
	protected final LinkedList<Request> requestsQueue = new LinkedList<Request>();

	/** Creates an empty ordered blocked queue. */
	protected AbstractOrderedAssign() {
	}

	/**
	 * Comparator defining wakeup precedence (strictly negative values precede existing entries).
	 *
	 * @return ordering comparator
	 */
	protected abstract Comparator<Request> requestComparator();

	@Override
	public void insert(Request request) {
		if (request == null) {
			return;
		}
		Comparator<Request> cmp = requestComparator();
		ListIterator<Request> it = requestsQueue.listIterator();
		while (it.hasNext()) {
			if (cmp.compare(request, it.next()) < 0) {
				requestsQueue.add(it.previousIndex(), request);
				return;
			}
		}
		requestsQueue.addLast(request);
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
		return new ArrayList<Request>(requestsQueue);
	}
}
