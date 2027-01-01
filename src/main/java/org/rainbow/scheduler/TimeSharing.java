/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */
package org.rainbow.scheduler;

/**
 * Base class for time-sharing scheduling policies driven by a tick quantum.
 */
public abstract class TimeSharing implements SchedulingPolicy {

	/** Executed tick counter within the current quantum (bounded by {@code <= timeSlice}). */
	private int tick;
	/** Configured time slice (quantum) in ticks. */
	private int timeSlice;

	/**
	 * Creates a time-sharing scheduling policy with the given quantum.
	 *
	 * @param timeSlice time slice in ticks (clamped to at least {@code 1})
	 */
	public TimeSharing(int timeSlice) {
		this.timeSlice = Math.max(1, timeSlice);
	}

	/**
	 * Resets the elapsed tick counter for the current quantum.
	 */
	public void reset() {
		tick = 0;
	}

	/**
	 * Returns the configured time slice (quantum).
	 *
	 * @return time slice in ticks
	 */
	public int getTimeSlice() {
		return timeSlice;
	}

	/**
	 * Updates the configured time slice (quantum).
	 *
	 * @param timeSlice time slice in ticks (clamped to at least {@code 1})
	 */
	public void setTimeSlice(int timeSlice) {
		this.timeSlice = Math.max(1, timeSlice);
	}

	/**
	 * Returns the number of ticks executed within the current quantum.
	 *
	 * @return elapsed tick count
	 */
	public int getTick() {
		return tick;
	}

	/**
	 * Sets the number of ticks executed within the current quantum ({@code <= timeSlice}).
	 *
	 * @param tick executed tick count within the current quantum
	 */
	public void setTick(int tick) {
		this.tick = tick;
	}
}
