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
import java.util.List;
import org.rainbow.data.AccessMode;
import org.rainbow.data.Request;

/**
 * Common contract implemented by all resource assignment (blocked-queue) policies.
 */
public interface AssignmentPolicy {

	/**
	 * Returns a snapshot of the requests currently waiting in the blocked queue.
	 *
	 * @return ordered list of waiting requests
	 */
	ArrayList<Request> getRequestsQueue();

	/**
	 * Inserts a resource request into the blocked queue.
	 *
	 * @param request request to insert
	 */
	void insert(Request request);

	/**
	 * Removes and returns the next eligible request from the blocked queue.
	 *
	 * @return next request, or {@code null} if the queue is empty
	 */
	Request extract();

	/**
	 * Returns the number of requests waiting in the blocked queue.
	 *
	 * @return blocked queue size
	 */
	int size();

	/**
	 * Checks whether a shared ({@link AccessMode#SHARED} / read) acquisition is permitted immediately
	 * given the number of active readers and writers holding the resource.
	 *
	 * @param activeReaders number of concurrent shared holders currently holding the resource
	 * @param activeWriters number of exclusive holders currently holding the resource
	 * @return {@code true} if the shared request can be granted immediately
	 */
	default boolean canAcquireShared(int activeReaders, int activeWriters) {
		return activeWriters == 0;
	}

	/**
	 * Extracts all eligible waiting requests to wake up when a resource holder releases its lock.
	 *
	 * @param activeReaders remaining active shared holders after release
	 * @param activeWriters remaining active exclusive holders after release
	 * @return ordered list of woken requests (empty if none are eligible)
	 */
	default List<Request> extractOnRelease(int activeReaders, int activeWriters) {
		if (activeReaders > 0 || activeWriters > 0) {
			return Collections.emptyList();
		}
		Request next = extract();
		return (next != null) ? List.of(next) : Collections.emptyList();
	}

	/**
	 * Updates a queued request's priority when Priority Inheritance elevates the blocked owner.
	 *
	 * @param processId   process identifier matching {@link Request#getId()}
	 * @param newPriority updated active priority
	 */
	default void refreshPriority(Integer processId, int newPriority) {
	}

	/**
	 * Returns {@code true} if granting a non-preemptive resource unit requires a global Banker
	 * safety check before allocation (and global safe-waiter re-evaluation on release).
	 *
	 * @return {@code true} for deadlock-avoidance policies such as Banker's Algorithm
	 */
	default boolean requiresSafetyCheck() {
		return false;
	}

	/**
	 * Returns {@code true} if a younger requester blocking on a non-preemptive resource held by
	 * an older process must roll back its already-held locks (Wait-Die deadlock prevention).
	 *
	 * @return {@code true} for Wait-Die policies
	 */
	default boolean usesWaitDieRollback() {
		return false;
	}

	/**
	 * Removes a specific queued request without altering the remainder of the blocked queue
	 * (used by safety-checked deadlock-avoidance policies when waking a safe waiter).
	 *
	 * @param request queued request to remove
	 * @return {@code true} if the request was present and removed
	 */
	default boolean removeRequest(Request request) {
		return false;
	}
}
