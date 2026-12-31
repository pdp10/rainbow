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
 * Probabilistic proportional-share <b>Lottery Ticket</b> resource assignment policy.
 * <p>
 * Each blocked waiter receives tickets proportional to its active priority
 * ({@code max(1, priority + 51)}). On lock release, a winning ticket is drawn with a
 * seeded PRNG so higher-priority waiters are woken preferentially without starving
 * lower-priority contenders.
 */
public class LotteryAssign implements AssignmentPolicy {

	private final LinkedList<Request> requestQueue = new LinkedList<>();
	private final Random rng;

	/**
	 * Creates a Lottery assignment queue with default deterministic seed.
	 */
	public LotteryAssign() {
		this(Configuration.DEFAULT_RANDOM_SEED);
	}

	/**
	 * Creates a Lottery assignment queue with explicit PRNG seed.
	 *
	 * @param seed deterministic PRNG seed
	 */
	public LotteryAssign(long seed) {
		this.rng = new Random(seed);
	}

	private static int ticketsFor(Request req) {
		return Math.max(1, req.getPriority() + 51);
	}

	@Override
	public void insert(Request request) {
		if (request != null) {
			requestQueue.addLast(request);
		}
	}

	@Override
	public Request extract() {
		if (requestQueue.isEmpty()) {
			return null;
		}
		if (requestQueue.size() == 1) {
			return requestQueue.removeFirst();
		}
		int total = 0;
		for (Request req : requestQueue) {
			total += ticketsFor(req);
		}
		int winning = rng.nextInt(Math.max(1, total));
		int acc = 0;
		for (int i = 0; i < requestQueue.size(); i++) {
			acc += ticketsFor(requestQueue.get(i));
			if (winning < acc) {
				return requestQueue.remove(i);
			}
		}
		return requestQueue.removeFirst();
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
		return "Lottery Ticket (Proportional-Share)";
	}
}
