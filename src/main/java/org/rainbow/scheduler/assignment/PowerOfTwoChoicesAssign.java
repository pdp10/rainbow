/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006-2026 Rainbow Team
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
 */
package org.rainbow.scheduler.assignment;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.Objects;
import java.util.Random;
import org.rainbow.data.Configuration;
import org.rainbow.data.Request;

/**
 * Stochastic <b>Power of Two Choices (P2C)</b> resource assignment policy.
 * <p>
 * On lock release, samples two distinct blocked waiters uniformly at random using a
 * seeded PRNG and grants the lock to the higher-priority candidate (breaking ties by
 * shorter remaining execution time), achieving near-priority wakeup quality in O(1) time.
 */
public class PowerOfTwoChoicesAssign implements AssignmentPolicy {

	private final LinkedList<Request> requestQueue = new LinkedList<>();
	private final Random rng;

	/**
	 * Creates a Power of Two Choices assignment queue with default deterministic seed.
	 */
	public PowerOfTwoChoicesAssign() {
		this(Configuration.DEFAULT_RANDOM_SEED);
	}

	/**
	 * Creates a Power of Two Choices assignment queue with explicit PRNG seed.
	 *
	 * @param seed deterministic PRNG seed
	 */
	public PowerOfTwoChoicesAssign(long seed) {
		this.rng = new Random(seed);
	}

	@Override
	public void insert(Request request) {
		if (request != null) {
			requestQueue.addLast(request);
		}
	}

	@Override
	public Request extract() {
		int n = requestQueue.size();
		if (n == 0) {
			return null;
		}
		if (n == 1) {
			return requestQueue.removeFirst();
		}
		int idxA = rng.nextInt(n);
		int idxB = rng.nextInt(n - 1);
		if (idxB >= idxA) {
			idxB++;
		}
		Request a = requestQueue.get(idxA);
		Request b = requestQueue.get(idxB);
		int prioCmp = Integer.compare(a.getPriority(), b.getPriority());
		boolean pickA = (prioCmp != 0)
				? (prioCmp > 0)
				: (a.getRemainingTime() <= b.getRemainingTime());
		return requestQueue.remove(pickA ? idxA : idxB);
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

	@Override
	public int size() {
		return requestQueue.size();
	}

	@Override
	public ArrayList<Request> getRequestsQueue() {
		return new ArrayList<>(requestQueue);
	}

	@Override
	public String toString() {
		return "Power of Two Choices (P2C)";
	}
}
