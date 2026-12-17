/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */
package org.rainbow.data;

import java.util.Locale;

/**
 * Lock acquisition mode for resource accesses, supporting exclusive mutex/writer
 * semantics and shared reader semantics ({@code rw_semaphore} / {@code rwlock}).
 */
public enum AccessMode {

	/** Exclusive lock acquisition (single writer or counting-semaphore slot). */
	EXCLUSIVE("WRITE"),
	/** Shared lock acquisition allowing concurrent readers when no writer holds the lock. */
	SHARED("READ");

	private final String token;

	AccessMode(String token) {
		this.token = token;
	}

	/**
	 * Returns the canonical token emitted in configuration files and UI tables ({@code WRITE} or {@code READ}).
	 *
	 * @return canonical access mode token
	 */
	public String getToken() {
		return token;
	}

	/**
	 * Parses an access mode string ({@code READ}/{@code SHARED} or {@code WRITE}/{@code EXCLUSIVE}),
	 * defaulting to {@link #EXCLUSIVE}.
	 *
	 * @param value raw mode string
	 * @return resolved {@link AccessMode}
	 */
	public static AccessMode fromName(String value) {
		if (value == null || value.isBlank()) {
			return EXCLUSIVE;
		}
		String upper = value.trim().toUpperCase(Locale.ROOT);
		if ("READ".equals(upper) || "SHARED".equals(upper)) {
			return SHARED;
		}
		return EXCLUSIVE;
	}

	@Override
	public String toString() {
		return token;
	}
}
