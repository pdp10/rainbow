/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006. E-mail: piero.dallepezze@gmail.com
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 *
 * File: Id.java
 * Package: org.rainbow.data
 * Author: Michele Perin, Dalle Pezze Piero
 */

package org.rainbow.data;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Thread-safe process identifier generator supporting global sequential IDs when
 * explicit IDs are not supplied by the caller.
 *
 * @author Michele Perin
 * @author Dalle Pezze Piero
 */
public final class Id {

	private static final AtomicInteger COUNTER = new AtomicInteger(0);

	private Id() {
	}

	/**
	 * Generates and returns the next unique process identifier.
	 *
	 * @return newly incremented identifier
	 */
	public static int nextId() {
		return COUNTER.incrementAndGet();
	}

	/**
	 * Sets the underlying counter value.
	 *
	 * @param id new counter value
	 */
	public static void setCurrentId(int id) {
		COUNTER.set(id);
	}

	/**
	 * Returns the most recently generated identifier value.
	 *
	 * @return current counter value
	 */
	public static int getCurrentId() {
		return COUNTER.get();
	}

	/**
	 * Decrements the counter by one.
	 */
	public static void decrementId() {
		COUNTER.decrementAndGet();
	}

	/**
	 * Resets the counter to zero.
	 */
	public static void resetCounter() {
		COUNTER.set(0);
	}
}
