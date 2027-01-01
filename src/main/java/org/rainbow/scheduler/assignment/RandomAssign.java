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
import java.util.LinkedList;
import java.util.Objects;
import java.util.Random;
import org.rainbow.data.Configuration;
import org.rainbow.data.Request;

/**
 * Random resource assignment policy.
 * Selects a waiting request uniformly at random using a deterministic seed.
 */
public class RandomAssign implements AssignmentPolicy {

	/** Queue of blocked requests. */
	private final LinkedList<Request> requestQueue = new LinkedList<>();
	/** Random number generator for request selection. */
	private final Random random;

	/**
	 * Creates a random assignment queue with the default deterministic seed.
	 */
	public RandomAssign() {
		this(Configuration.DEFAULT_RANDOM_SEED);
	}

	/**
	 * Creates a random assignment queue with an explicit PRNG seed.
	 *
	 * @param seed deterministic PRNG seed
	 */
	public RandomAssign(long seed) {
		this.random = new Random(seed);
	}

	@Override
	public void insert(Request request) {
		if (request != null) {
			requestQueue.addLast(request);
		}
	}

	@Override
	public Request extract() {
		return requestQueue.isEmpty() ? null : requestQueue.remove(random.nextInt(size()));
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
		return "Random";
	}
}
