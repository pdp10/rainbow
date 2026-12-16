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
 * Writer-preferring Linux {@code rw_semaphore} assignment policy:
 * prevents writer starvation by blocking new incoming shared readers while an exclusive
 * writer is queued, and prioritizes queued exclusive writers upon lock release.
 */
public class WriterPreferringRWAssign extends AbstractRWAssign {

	private static final long serialVersionUID = -5205L;

	/** Creates a writer-preferring RW blocked queue. */
	public WriterPreferringRWAssign() {
	}

	@Override
	public boolean canAcquireShared(int activeReaders, int activeWriters) {
		return activeWriters == 0 && !hasQueuedWriter();
	}

	@Override
	public List<Request> extractOnRelease(int activeReaders, int activeWriters) {
		if (activeWriters > 0 || requestsQueue.isEmpty()) {
			return Collections.emptyList();
		}
		if (hasQueuedWriter()) {
			if (activeReaders == 0) {
				Request writer = extractFirstWriter();
				if (writer != null) {
					return List.of(writer);
				}
			}
			return Collections.emptyList();
		}
		return extractAllShared();
	}

	@Override
	public String toString() {
		return "Writer-Preferring RW";
	}
}
