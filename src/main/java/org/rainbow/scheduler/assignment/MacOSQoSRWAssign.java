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
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import org.rainbow.data.AccessMode;
import org.rainbow.data.Request;

/**
 * Apple macOS XNU <b>QoS-Ordered Reader/Writer Lock</b> ({@code lck_rw} / {@code pthread_rwlock})
 * assignment policy.
 * <p>
 * Orders waiting readers and writers by effective macOS QoS tier and active priority.
 * Prevents low-QoS readers from starving higher-QoS writers, and upon release wakes either
 * the highest-QoS exclusive writer (once all active readers finish) or all waiting shared
 * readers that outrank or match the highest queued writer.
 */
public class MacOSQoSRWAssign extends AbstractRWAssign {

	private static final long serialVersionUID = -5212L;

	private static final Comparator<Request> QOS_PRIO_ORDER = (a, b) -> {
		int cmp = Integer.compare(MacOSUnfairLockAssign.qosRank(a), MacOSUnfairLockAssign.qosRank(b));
		if (cmp != 0) {
			return cmp;
		}
		return Integer.compare(b.getPriority(), a.getPriority());
	};

	/** Counts shared readers explicitly woken ahead of lower-QoS writers awaiting acquisition. */
	private int pendingWokenReaders = 0;

	/** Creates a macOS XNU QoS Reader/Writer blocked queue. */
	public MacOSQoSRWAssign() {
	}

	@Override
	protected Comparator<Request> requestComparator() {
		return QOS_PRIO_ORDER;
	}

	@Override
	public boolean canAcquireShared(int activeReaders, int activeWriters) {
		if (activeWriters > 0) {
			return false;
		}
		if (pendingWokenReaders > 0) {
			pendingWokenReaders--;
			return true;
		}
		return !hasQueuedWriter();
	}

	@Override
	public List<Request> extractOnRelease(int activeReaders, int activeWriters) {
		if (activeWriters > 0 || requestsQueue.isEmpty()) {
			return Collections.emptyList();
		}
		Request head = requestsQueue.getFirst();
		if (head.getMode() == AccessMode.EXCLUSIVE) {
			if (activeReaders == 0) {
				requestsQueue.removeFirst();
				return List.of(head);
			}
			return Collections.emptyList();
		}
		// Head is a SHARED reader: wake all queued shared readers ahead of the first exclusive writer.
		List<Request> woken = new ArrayList<Request>();
		Iterator<Request> it = requestsQueue.iterator();
		while (it.hasNext()) {
			Request req = it.next();
			if (req.getMode() == AccessMode.EXCLUSIVE) {
				break;
			}
			it.remove();
			woken.add(req);
		}
		pendingWokenReaders += woken.size();
		return woken;
	}

	@Override
	public String toString() {
		return "macOS XNU QoS RW Lock";
	}
}
