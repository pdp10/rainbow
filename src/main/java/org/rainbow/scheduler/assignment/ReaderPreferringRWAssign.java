/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
 * (at your option) any later version.
 */
package org.rainbow.scheduler.assignment;

import java.util.Collections;
import java.util.List;
import org.rainbow.data.Request;

/**
 * Reader-preferring reader/writer assignment policy ({@code pthread_rwlock} reader-first):
 * permits concurrent shared read acquisitions whenever no exclusive writer holds the lock
 * (even if writers are waiting) and wakes all waiting readers together upon writer release.
 */
public class ReaderPreferringRWAssign extends AbstractRWAssign {

	private static final long serialVersionUID = -5204L;

	/** Creates a reader-preferring RW blocked queue. */
	public ReaderPreferringRWAssign() {
	}

	@Override
	public boolean canAcquireShared(int activeReaders, int activeWriters) {
		return activeWriters == 0;
	}

	@Override
	public List<Request> extractOnRelease(int activeReaders, int activeWriters) {
		if (activeWriters > 0 || requestsQueue.isEmpty()) {
			return Collections.emptyList();
		}
		List<Request> wokenReaders = extractAllShared();
		if (!wokenReaders.isEmpty()) {
			return wokenReaders;
		}
		if (activeReaders == 0) {
			Request writer = extractFirstWriter();
			if (writer != null) {
				return List.of(writer);
			}
		}
		return Collections.emptyList();
	}

	@Override
	public String toString() {
		return "Reader-Preferring RW";
	}
}
