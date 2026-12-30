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

import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import org.rainbow.data.Request;

/**
 * Microsoft Windows <b>Slim Reader/Writer (SRW) Lock</b> fair alternating assignment policy.
 * <p>
 * Supports concurrent shared ({@code READ}) holders and exclusive ({@code WRITE}) holders
 * with FIFO queue ordering and alternating reader-batch / writer handoff on release so
 * neither readers nor writers suffer starvation under sustained contention.
 */
public class WindowsSRWLockAssign extends AbstractRWAssign {

	private static final long serialVersionUID = -5210L;

	private static final Comparator<Request> FIFO_ORDER = (a, b) -> 0;

	/** Tracks whether the previous grant/release served readers (to alternate fairly with writers). */
	private boolean lastGrantedReaders = false;

	/** Counts shared readers explicitly woken by {@link #extractOnRelease} awaiting acquisition. */
	private int pendingWokenReaders = 0;

	/** Creates a Windows SRW Lock fair alternating blocked queue. */
	public WindowsSRWLockAssign() {
	}

	@Override
	protected Comparator<Request> requestComparator() {
		return FIFO_ORDER;
	}

	@Override
	public boolean canAcquireShared(int activeReaders, int activeWriters) {
		if (activeWriters > 0) {
			return false;
		}
		if (pendingWokenReaders > 0) {
			pendingWokenReaders--;
			lastGrantedReaders = true;
			return true;
		}
		if (!hasQueuedWriter()) {
			lastGrantedReaders = true;
			return true;
		}
		return false;
	}

	@Override
	public List<Request> extractOnRelease(int activeReaders, int activeWriters) {
		if (activeWriters > 0 || requestsQueue.isEmpty()) {
			return Collections.emptyList();
		}
		boolean writerWaiting = hasQueuedWriter();
		if (activeReaders > 0) {
			if (!writerWaiting) {
				List<Request> readers = extractAllShared();
				if (!readers.isEmpty()) {
					lastGrantedReaders = true;
					pendingWokenReaders += readers.size();
				}
				return readers;
			}
			return Collections.emptyList();
		}
		// Lock is completely free (activeReaders == 0 && activeWriters == 0): alternate fairly.
		if (lastGrantedReaders && writerWaiting) {
			Request writer = extractFirstWriter();
			if (writer != null) {
				lastGrantedReaders = false;
				return List.of(writer);
			}
		}
		List<Request> readers = extractAllShared();
		if (!readers.isEmpty()) {
			lastGrantedReaders = true;
			pendingWokenReaders += readers.size();
			return readers;
		}
		Request writer = extractFirstWriter();
		if (writer != null) {
			lastGrantedReaders = false;
			return List.of(writer);
		}
		return Collections.emptyList();
	}

	@Override
	public String toString() {
		return "Windows SRW Lock (Fair RW)";
	}
}
