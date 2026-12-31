/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006. E-mail: piero.dallepezze@gmail.com
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License along
 * with this program; if not, write to the Free Software Foundation, Inc.,
 * 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301 USA.
 *
 *
 * File: AssignmentPolicy.java
 * Package: org.rainbow.scheduler.assignment
 * Author: Marin Pier Giorgio, Dalle Pezze Piero
 * Date: 03/02/2006
 * Version: 1.1
 * 
 * Modifies:
 *  - v.1.1 (31/01/2007): English translation. Java6 compatible. (Piero Dalle Pezze)
 *  - v.1.0 (03/02/2006): Codify and documentation.
 */
package org.rainbow.scheduler.assignment;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.rainbow.data.*;

/**
 * This is the interface of a generic assignment policy.
 * 
 * @author Marin Pier Giorgio
 * @author Dalle Pezze Piero
 * @version 1.1
 */
public interface AssignmentPolicy  {

	/**
	 * It returns the blocked queue.
	 * 
	 * @return the blocked queue.
	 */
	public ArrayList<Request> getRequestsQueue();

	/**
	 * It adds the request of a process in the queue.
	 * 
	 * @param request
	 *            the request of the process to add.
	 */
	public void insert(Request request);

	/**
	 * It extract a request of a process from the queue.
	 * 
	 * @return the request extracted.
	 */
	public Request extract();

	/**
	 * It returns the number of elements in the structure.
	 * 
	 * @return the size of the structure.
	 */
	public int size();

	/**
	 * Checks whether a shared ({@link AccessMode#SHARED} / read) acquisition is permitted immediately
	 * given the number of active readers and writers holding the resource.
	 *
	 * @param activeReaders number of concurrent shared holders currently holding the resource
	 * @param activeWriters number of exclusive holders currently holding the resource
	 * @return {@code true} if the shared request can be granted immediately
	 */
	public default boolean canAcquireShared(int activeReaders, int activeWriters) {
		return activeWriters == 0;
	}

	/**
	 * Extracts all eligible waiting requests to wake up when a resource holder releases its lock.
	 *
	 * @param activeReaders remaining active shared holders after release
	 * @param activeWriters remaining active exclusive holders after release
	 * @return ordered list of woken requests (empty if none are eligible)
	 */
	public default List<Request> extractOnRelease(int activeReaders, int activeWriters) {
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
	public default void refreshPriority(Integer processId, int newPriority) {
	}

	/**
	 * Returns {@code true} if granting a non-preemptive resource unit requires a global Banker
	 * safety check before allocation (and global safe-waiter re-evaluation on release).
	 *
	 * @return {@code true} for deadlock-avoidance policies such as Banker's Algorithm
	 */
	public default boolean requiresSafetyCheck() {
		return false;
	}

	/**
	 * Returns {@code true} if a younger requester blocking on a non-preemptive resource held by
	 * an older process must roll back its already-held locks (Wait-Die deadlock prevention).
	 *
	 * @return {@code true} for Wait-Die policies
	 */
	public default boolean usesWaitDieRollback() {
		return false;
	}

	/**
	 * Removes a specific queued request without altering the remainder of the blocked queue
	 * (used by safety-checked deadlock-avoidance policies when waking a safe waiter).
	 *
	 * @param request queued request to remove
	 * @return {@code true} if the request was present and removed
	 */
	public default boolean removeRequest(Request request) {
		return false;
	}

}