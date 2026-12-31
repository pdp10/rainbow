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
package org.rainbow.data;

import java.util.AbstractList;
import java.util.Arrays;
import java.util.Objects;
import java.util.RandomAccess;

/**
 * Unmodifiable, structurally shared {@link RandomAccess} list view over the first {@code size}
 * elements of an append-only array of fixed-size chunks. Enables {@code O(1)}-space immutable
 * {@code terminated} process snapshots across tens of thousands of {@link State} transitions
 * without copying growing prefix lists.
 *
 * @param <E> element type
 */
public final class ImmutablePrefixList<E> extends AbstractList<E> implements RandomAccess {

	/** Number of elements stored per fixed-size backing chunk (power of two for bit-shift indexing). */
	public static final int CHUNK_SHIFT = 8;

	/** Chunk capacity ({@code 1 << CHUNK_SHIFT} = 256). */
	public static final int CHUNK_SIZE = 1 << CHUNK_SHIFT;

	private static final int CHUNK_MASK = CHUNK_SIZE - 1;

	private final Object[][] chunks;
	private final int size;

	/**
	 * Creates an immutable prefix view covering indices {@code [0, size)} across {@code chunks}.
	 * Only the required chunk-table prefix is copied; callers must treat written element slots
	 * within {@code [0, size)} as permanently immutable (append-only).
	 *
	 * @param chunks append-only array of {@value #CHUNK_SIZE}-element chunks
	 * @param size   number of valid elements in this prefix snapshot ({@code >= 0})
	 */
	public ImmutablePrefixList(Object[][] chunks, int size) {
		if (size < 0) {
			throw new IllegalArgumentException("size must be >= 0, got " + size);
		}
		if (size == 0) {
			this.chunks = new Object[0][];
			this.size = 0;
			return;
		}
		int neededChunks = ((size - 1) >>> CHUNK_SHIFT) + 1;
		if (chunks == null || chunks.length < neededChunks) {
			throw new IllegalArgumentException("chunks must contain at least " + neededChunks + " chunk(s)");
		}
		this.chunks = Arrays.copyOf(chunks, neededChunks);
		this.size = size;
	}

	@Override
	@SuppressWarnings("unchecked")
	public E get(int index) {
		Objects.checkIndex(index, size);
		return (E) chunks[index >>> CHUNK_SHIFT][index & CHUNK_MASK];
	}

	@Override
	public int size() {
		return size;
	}

	@Override
	public boolean equals(Object o) {
		if (o == this) {
			return true;
		}
		if (o instanceof ImmutablePrefixList<?> other) {
			if (this.size != other.size) {
				return false;
			}
			if (this.size == 0) {
				return true;
			}
			// Fast path: structurally shared append-only snapshots from the same run share chunk arrays
			int lastChunk = this.chunks.length - 1;
			if (this.chunks[0] == other.chunks[0] && this.chunks[lastChunk] == other.chunks[lastChunk]) {
				return true;
			}
		}
		return super.equals(o);
	}

	@Override
	public int hashCode() {
		return super.hashCode();
	}
}
