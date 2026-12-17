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
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import org.rainbow.data.AccessMode;
import org.rainbow.data.Request;

/**
 * Shared base for Reader/Writer synchronization policies ({@code rw_semaphore} / {@code rwlock}),
 * ordering waiters by active priority descending (FIFO within equal priority).
 */
public abstract class AbstractRWAssign extends AbstractOrderedAssign {

	private static final long serialVersionUID = -5201L;

	private static final Comparator<Request> PRIO_ORDER =
			(a, b) -> Integer.compare(b.getPriority(), a.getPriority());

	/** Creates an empty reader/writer wait queue. */
	protected AbstractRWAssign() {
	}

	@Override
	protected Comparator<Request> requestComparator() {
		return PRIO_ORDER;
	}

	/**
	 * Indicates whether at least one exclusive writer is waiting in the blocked queue.
	 *
	 * @return {@code true} if an {@link AccessMode#EXCLUSIVE} request is queued
	 */
	protected boolean hasQueuedWriter() {
		for (Request req : requestsQueue) {
			if (req.getMode() == AccessMode.EXCLUSIVE) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Extracts and returns all queued shared read requests in priority-FIFO order.
	 *
	 * @return list of dequeued shared read requests
	 */
	protected List<Request> extractAllShared() {
		List<Request> woken = new ArrayList<Request>();
		Iterator<Request> it = requestsQueue.iterator();
		while (it.hasNext()) {
			Request req = it.next();
			if (req.getMode() == AccessMode.SHARED) {
				it.remove();
				woken.add(req);
			}
		}
		return woken;
	}

	/**
	 * Extracts the highest-priority / oldest queued exclusive writer request, if any.
	 *
	 * @return next queued writer request, or {@code null} if none wait
	 */
	protected Request extractFirstWriter() {
		Iterator<Request> it = requestsQueue.iterator();
		while (it.hasNext()) {
			Request req = it.next();
			if (req.getMode() == AccessMode.EXCLUSIVE) {
				it.remove();
				return req;
			}
		}
		return null;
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
}
