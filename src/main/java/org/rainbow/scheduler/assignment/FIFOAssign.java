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
import java.util.LinkedList;
import java.util.List;
import org.rainbow.data.AccessMode;
import org.rainbow.data.Request;

/**
 * First In First Out (FIFO) resource assignment policy.
 * Grants waiting requests strictly in arrival order while batching consecutive shared readers.
 */
public class FIFOAssign implements AssignmentPolicy {

	/** Queue of blocked requests in FIFO order. */
	private final LinkedList<Request> requestsQueue = new LinkedList<>();

	/**
	 * Creates a FIFO assignment queue.
	 */
	public FIFOAssign() {
	}

	@Override
	public void insert(Request request) {
		if (request != null) {
			requestsQueue.add(request);
		}
	}

	@Override
	public Request extract() {
		return requestsQueue.isEmpty() ? null : requestsQueue.removeFirst();
	}

	@Override
	public List<Request> extractOnRelease(int activeReaders, int activeWriters) {
		if (activeWriters > 0 || requestsQueue.isEmpty()) {
			return Collections.emptyList();
		}
		if (activeReaders == 0 && requestsQueue.getFirst().getMode() == AccessMode.EXCLUSIVE) {
			return List.of(requestsQueue.removeFirst());
		}
		if (requestsQueue.getFirst().getMode() == AccessMode.SHARED) {
			List<Request> woken = new ArrayList<>();
			while (!requestsQueue.isEmpty() && requestsQueue.getFirst().getMode() == AccessMode.SHARED) {
				woken.add(requestsQueue.removeFirst());
			}
			return woken;
		}
		return Collections.emptyList();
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
		return "First In First Out";
	}
}
