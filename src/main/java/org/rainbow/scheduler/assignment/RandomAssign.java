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
 * File: RandomAssign.java
 * Package: org.rainbow.scheduler.assignment
 * Author: Dalle Pezze Piero
 * Date: 03/02/2006
 * Version: 1.1
 *
 * Modifies:
 *  - v.1.2 (13/11/2014): Added iterators.
 *  - v.1.1 (31/01/2007): English translation. Java6 compatible. (Piero Dalle Pezze)
 *  - v.1.0 (03/02/2006): Codify and documentation.
 */
package org.rainbow.scheduler.assignment;

import java.util.*;

import org.rainbow.data.*;

/**
 * This class implements a Random assignment policy.
 *
 * @author Dalle Pezze Piero
 * @version 1.2
 */
public class RandomAssign implements AssignmentPolicy {

	/**
	 * The queue of request processes.
	 */
	protected LinkedList<Request> requestQueue;

	/**
	 * The random generator.
	 */
	protected Random random;

	/**
	 * It creates the random queue with the default deterministic seed.
	 */
	public RandomAssign() {
		this(Configuration.DEFAULT_RANDOM_SEED);
	}

	/**
	 * Creates the random queue with an explicit PRNG seed.
	 *
	 * @param seed deterministic PRNG seed
	 */
	public RandomAssign(long seed) {
		this.requestQueue = new LinkedList<>();
		this.random = new Random(seed);
	}

	/**
	 * It inserts the request of the process in tail of the queue.
	 *
	 * @param request
	 *            The request of the process.
	 */
	@Override
	public void insert(Request request) {
		if (request != null) {
			requestQueue.addLast(request);
		}
	}

	/**
	 * It extracts in a random way a request of resource.
	 *
	 * @return a process.
	 */
	@Override
	public Request extract() {
		if (size() > 0) {
			return requestQueue.remove(random.nextInt(size()));
		}
		return null;
	}

	@Override
	public void refreshPriority(Integer processId, int newPriority) {
		if (processId == null) {
			return;
		}
		for (Request req : requestQueue) {
			if (Objects.equals(req.getId(), processId)) {
				req.setPriority(newPriority);
			}
		}
	}

	@Override
	public boolean removeRequest(Request request) {
		return request != null && requestQueue.remove(request);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public int size() {
		return requestQueue.size();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public ArrayList<Request> getRequestsQueue() {
		ArrayList<Request> requests = new ArrayList<>(requestQueue.size());
		Iterator<Request> itRequestQueue = requestQueue.iterator();
		while (itRequestQueue.hasNext()) {
			requests.add(itRequestQueue.next());
		}
		return requests;
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public String toString() {
		return "Random";
	}
}
