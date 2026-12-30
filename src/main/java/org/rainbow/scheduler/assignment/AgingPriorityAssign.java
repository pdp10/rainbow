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
import java.util.IdentityHashMap;
import java.util.Map;
import org.rainbow.data.Request;

/**
 * <b>Aging Priority (Starvation-Free)</b> blocked-queue resource assignment policy.
 * <p>
 * Grants contended locks to the waiter with the highest effective priority
 * {@code effectivePriority = activePriority + 2 * bypassedGrants}. Every time another
 * higher-priority request is woken ahead of a waiting request, the remaining waiters
 * accumulate aging credit, guaranteeing bounded wait and eliminating lock starvation.
 */
public class AgingPriorityAssign extends AbstractOrderedAssign {

	private static final long serialVersionUID = -5209L;
	private static final int AGING_STEP = 2;

	private final Map<Request, Integer> ageBonus = new IdentityHashMap<Request, Integer>();

	/** Creates a starvation-free Aging Priority resource assignment policy. */
	public AgingPriorityAssign() {
	}

	private int effectivePriority(Request r) {
		return r.getPriority() + ageBonus.getOrDefault(r, 0);
	}

	@Override
	public void insert(Request request) {
		if (request != null) {
			ageBonus.put(request, 0);
			super.insert(request);
		}
	}

	@Override
	protected Comparator<Request> requestComparator() {
		return (a, b) -> {
			int cmp = Integer.compare(effectivePriority(b), effectivePriority(a));
			if (cmp != 0) {
				return cmp;
			}
			return Integer.compare(b.getPriority(), a.getPriority());
		};
	}

	@Override
	public Request extract() {
		if (requestsQueue.isEmpty()) {
			return null;
		}
		requestsQueue.sort(requestComparator());
		Request granted = requestsQueue.removeFirst();
		ageBonus.remove(granted);
		// Age every remaining waiter so no low-priority request can starve indefinitely
		for (Request waiting : requestsQueue) {
			ageBonus.merge(waiting, AGING_STEP, Integer::sum);
		}
		return granted;
	}

	@Override
	public String toString() {
		return "Aging Priority (Starvation-Free)";
	}
}
