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
import org.rainbow.data.SchedulingClass;

/**
 * Apple macOS {@code os_unfair_lock} assignment policy (priority / QoS-ordered anti-convoy).
 * <p>
 * Unlike FIFO mutexes that can create lock convoys across heterogeneous QoS threads,
 * {@code os_unfair_lock} wakes the highest effective priority / QoS waiter first and breaks
 * ties by shortest remaining CPU time so latency-critical interactive threads clear locks
 * ahead of background tasks. Pairs with XNU Turnstile Priority Inheritance via
 * {@link #refreshPriority(Integer, int)}.
 */
public class MacOSUnfairLockAssign extends AbstractOrderedAssign {

	private static final long serialVersionUID = -5211L;

	private static final Comparator<Request> UNFAIR_QOS_ORDER = (a, b) -> {
		int cmp = Integer.compare(b.getPriority(), a.getPriority());
		if (cmp != 0) {
			return cmp;
		}
		cmp = Integer.compare(qosRank(a), qosRank(b));
		if (cmp != 0) {
			return cmp;
		}
		return Integer.compare(a.getRemainingTime(), b.getRemainingTime());
	};

	/** Creates a macOS {@code os_unfair_lock} blocked queue. */
	public MacOSUnfairLockAssign() {
	}

	/**
	 * Maps a request's scheduling class and priority to a macOS QoS tier index
	 * ({@code 0 = Time-Constraint} through {@code 5 = Background}, lower = higher urgency).
	 *
	 * @param req blocked resource request
	 * @return QoS tier rank {@code 0..5}
	 */
	static int qosRank(Request req) {
		SchedulingClass cls = req.getSchedulingClass();
		return switch (cls) {
		case MAC_TIME_CONSTRAINT, DEADLINE -> 0;
		case MAC_USER_INTERACTIVE, WIN_REALTIME, FIFO, RR -> 1;
		case MAC_USER_INITIATED, WIN_FOREGROUND -> 2;
		case MAC_UTILITY, BATCH -> 4;
		case MAC_BACKGROUND, IDLE, WIN_ECOQOS -> 5;
		default -> {
			int p = req.getPriority();
			if (p >= 30) {
				yield 0;
			}
			if (p >= 20) {
				yield 1;
			}
			if (p >= 10) {
				yield 2;
			}
			if (p >= 0) {
				yield 3;
			}
			yield (p >= -15) ? 4 : 5;
		}
		};
	}

	@Override
	protected Comparator<Request> requestComparator() {
		return UNFAIR_QOS_ORDER;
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
		return "macOS os_unfair_lock (QoS)";
	}
}
