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
 *
 * You should have received a copy of the GNU General Public License along
 * with this program; if not, write to the Free Software Foundation, Inc.,
 * 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301 USA.
 */
package org.rainbow.data;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.RandomAccess;

/**
 * Immutable, run-length-compressed simulation trace serving as Rainbow's read-only MVC
 * data contract between trace producers (discrete-event schedulers or external YAML replay
 * importers) and downstream consumers (playback controllers, statistics, diagnostics,
 * exporters, and JavaFX views).
 * <p>
 * Internally stores non-empty compressed {@link State} intervals together with a cumulative
 * end-tick index supporting {@code O(log K)} random tick lookup and an {@code O(1)}-memory
 * {@link #expandAllTicks()} random-access view scaling comfortably up to 1,000,000 ticks.
 */
public final class SimulationTrace {

	private final Configuration configuration;
	private final Configuration effectiveConfiguration;
	private final List<State> intervals;
	private final int[] intervalEndTicks;
	private final int totalDuration;
	private final boolean replayed;
	private final String sourceLabel;

	private SimulationTrace(
			Configuration configuration,
			Configuration effectiveConfiguration,
			List<State> intervals,
			boolean replayed,
			String sourceLabel) {
		if (configuration == null) {
			throw new IllegalArgumentException("configuration must not be null");
		}
		if (effectiveConfiguration == null) {
			throw new IllegalArgumentException("effectiveConfiguration must not be null");
		}
		if (intervals == null || intervals.isEmpty()) {
			throw new IllegalArgumentException("intervals must not be null or empty");
		}
		List<State> copy = new ArrayList<>(intervals.size());
		int[] ends = new int[intervals.size()];
		int cumulative = 0;
		for (int i = 0; i < intervals.size(); i++) {
			State state = intervals.get(i);
			if (state == null) {
				throw new IllegalArgumentException("interval state at index " + i + " must not be null");
			}
			int dur = state.getDuration();
			if (dur < 1) {
				throw new IllegalArgumentException("interval duration must be >= 1, got " + dur);
			}
			try {
				cumulative = Math.addExact(cumulative, dur);
			} catch (ArithmeticException ex) {
				throw new IllegalArgumentException("total trace duration overflows int", ex);
			}
			copy.add(state);
			ends[i] = cumulative;
		}
		this.configuration = configuration;
		this.effectiveConfiguration = effectiveConfiguration;
		this.intervals = List.copyOf(copy);
		this.intervalEndTicks = ends;
		this.totalDuration = cumulative;
		this.replayed = replayed;
		this.sourceLabel = (sourceLabel != null) ? sourceLabel : "";
	}

	/**
	 * Creates an immutable trace produced by a live scheduler run where input and effective
	 * configurations are identical.
	 *
	 * @param effectiveConfiguration simulated configuration
	 * @param intervals              ordered non-empty list of immutable {@link State} intervals
	 * @return immutable {@link SimulationTrace}
	 */
	public static SimulationTrace of(Configuration effectiveConfiguration, List<State> intervals) {
		return new SimulationTrace(effectiveConfiguration, effectiveConfiguration, intervals, false, "");
	}

	/**
	 * Creates an immutable trace produced by a live scheduler run, preserving both the original
	 * input configuration (e.g., periodic templates) and the expanded effective configuration.
	 *
	 * @param configuration          original input configuration
	 * @param effectiveConfiguration expanded configuration simulated by the scheduler
	 * @param intervals              ordered non-empty list of immutable {@link State} intervals
	 * @return immutable {@link SimulationTrace}
	 */
	public static SimulationTrace of(
			Configuration configuration,
			Configuration effectiveConfiguration,
			List<State> intervals) {
		return new SimulationTrace(configuration, effectiveConfiguration, intervals, false, "");
	}

	/**
	 * Creates an immutable trace loaded directly from an external replay source (such as an
	 * exported simulation data YAML document) without invoking a scheduler.
	 *
	 * @param configuration          original input configuration embedded in the trace
	 * @param effectiveConfiguration effective configuration matching process/resource references
	 * @param intervals              ordered non-empty list of immutable {@link State} intervals
	 * @param sourceLabel            human-readable source identifier (e.g., filename)
	 * @return immutable replayed {@link SimulationTrace}
	 */
	public static SimulationTrace ofReplayed(
			Configuration configuration,
			Configuration effectiveConfiguration,
			List<State> intervals,
			String sourceLabel) {
		return new SimulationTrace(configuration, effectiveConfiguration, intervals, true, sourceLabel);
	}

	/**
	 * Builds an immutable, run-length-compressed {@link SimulationTrace} from a per-tick or
	 * partially compressed sequence of {@link State} snapshots by merging adjacent equivalent states.
	 *
	 * @param configuration          original input configuration
	 * @param effectiveConfiguration effective configuration matching process/resource references
	 * @param snapshots              ordered non-empty sequence of {@link State} snapshots
	 * @param replayed               {@code true} if loaded from an external replay source
	 * @param sourceLabel            human-readable source identifier (may be {@code null} or empty)
	 * @return run-length-compressed immutable {@link SimulationTrace}
	 */
	public static SimulationTrace fromTickSnapshots(
			Configuration configuration,
			Configuration effectiveConfiguration,
			List<State> snapshots,
			boolean replayed,
			String sourceLabel) {
		if (snapshots == null || snapshots.isEmpty()) {
			throw new IllegalArgumentException("snapshots must not be null or empty");
		}
		List<State> compressed = new ArrayList<>();
		State pending = null;
		int pendingDuration = 0;
		for (int i = 0; i < snapshots.size(); i++) {
			State current = snapshots.get(i);
			if (current == null) {
				throw new IllegalArgumentException("snapshot at index " + i + " must not be null");
			}
			if (pending == null) {
				pending = current;
				pendingDuration = current.getDuration();
			} else if (pending.isEquivalentTo(current)) {
				try {
					pendingDuration = Math.addExact(pendingDuration, current.getDuration());
				} catch (ArithmeticException ex) {
					throw new IllegalArgumentException("compressed interval duration overflows int", ex);
				}
			} else {
				compressed.add(pendingDuration == pending.getDuration()
						? pending
						: pending.toBuilder(pendingDuration).build());
				pending = current;
				pendingDuration = current.getDuration();
			}
		}
		if (pending != null) {
			compressed.add(pendingDuration == pending.getDuration()
					? pending
					: pending.toBuilder(pendingDuration).build());
		}
		return new SimulationTrace(configuration, effectiveConfiguration, compressed, replayed, sourceLabel);
	}

	/**
	 * Returns the original input configuration associated with this trace (unexpanded when
	 * periodic job expansion was applied).
	 *
	 * @return input configuration
	 */
	public Configuration getConfiguration() {
		return configuration;
	}

	/**
	 * Returns the effective configuration whose processes and resources correspond to state snapshots.
	 *
	 * @return effective simulation configuration
	 */
	public Configuration getEffectiveConfiguration() {
		return effectiveConfiguration;
	}

	/**
	 * Returns the unmodifiable list of compressed {@link State} intervals.
	 *
	 * @return unmodifiable list of intervals
	 */
	public List<State> getIntervals() {
		return intervals;
	}

	/**
	 * Returns the number of compressed intervals stored in this trace.
	 *
	 * @return positive interval count
	 */
	public int getIntervalCount() {
		return intervals.size();
	}

	/**
	 * Returns the compressed {@link State} interval at {@code index}.
	 *
	 * @param index 0-based interval index
	 * @return {@link State} at {@code index}
	 */
	public State getInterval(int index) {
		return intervals.get(index);
	}

	/**
	 * Returns the inclusive 0-based start tick of interval {@code index}.
	 *
	 * @param index 0-based interval index
	 * @return inclusive start tick
	 */
	public int getIntervalStartTick(int index) {
		if (index < 0 || index >= intervalEndTicks.length) {
			throw new IndexOutOfBoundsException("Interval index out of range: " + index);
		}
		return (index == 0) ? 0 : intervalEndTicks[index - 1];
	}

	/**
	 * Returns the exclusive end tick of interval {@code index}.
	 *
	 * @param index 0-based interval index
	 * @return exclusive end tick
	 */
	public int getIntervalEndTick(int index) {
		if (index < 0 || index >= intervalEndTicks.length) {
			throw new IndexOutOfBoundsException("Interval index out of range: " + index);
		}
		return intervalEndTicks[index];
	}

	/**
	 * Returns the total duration of this trace in discrete ticks (including the terminal snapshot).
	 *
	 * @return total tick count ({@code >= 1})
	 */
	public int getTotalDuration() {
		return totalDuration;
	}

	/**
	 * Looks up the {@link State} active at 0-based {@code tick} in {@code O(log K)} time.
	 *
	 * @param tick 0-based tick index in {@code [0, getTotalDuration())}
	 * @return immutable {@link State} active at {@code tick}
	 * @throws IndexOutOfBoundsException if {@code tick} is out of range
	 */
	public State getStateAtTick(int tick) {
		if (tick < 0 || tick >= totalDuration) {
			throw new IndexOutOfBoundsException(
					"Tick " + tick + " out of range [0, " + totalDuration + ")");
		}
		int idx = Arrays.binarySearch(intervalEndTicks, tick);
		if (idx >= 0) {
			// intervalEndTicks[idx] is exclusive, so tick starts interval idx + 1
			return intervals.get(idx + 1);
		}
		int insertionPoint = -(idx + 1);
		return intervals.get(insertionPoint);
	}

	/**
	 * Returns the terminal {@link State} snapshot of this trace.
	 *
	 * @return final {@link State}
	 */
	public State getFinalState() {
		return intervals.get(intervals.size() - 1);
	}

	/**
	 * Returns whether the terminal snapshot of this trace is marked as deadlocked.
	 *
	 * @return {@code true} if the simulation ended in deadlock
	 */
	public boolean isDeadlocked() {
		return getFinalState().isDeadlock();
	}

	/**
	 * Returns whether this trace was loaded directly from an external replay source rather
	 * than computed by running a scheduler.
	 *
	 * @return {@code true} if loaded via a replay adapter
	 */
	public boolean isReplayed() {
		return replayed;
	}

	/**
	 * Returns the optional source label for replayed traces (e.g., source filename).
	 *
	 * @return source label (never {@code null}, empty if unspecified)
	 */
	public String getSourceLabel() {
		return sourceLabel;
	}

	/**
	 * Returns an immutable, {@code O(1)}-memory tick-ordered {@link List} view over all
	 * {@link #getTotalDuration()} ticks in this trace without copying state references per tick.
	 *
	 * @return unmodifiable random-access tick-ordered {@link List} of {@link State} snapshots
	 */
	public List<State> expandAllTicks() {
		return new ExpandedTickList(this);
	}

	private static final class ExpandedTickList extends AbstractList<State> implements RandomAccess {

		private final SimulationTrace trace;

		private ExpandedTickList(SimulationTrace trace) {
			this.trace = trace;
		}

		@Override
		public State get(int index) {
			return trace.getStateAtTick(index);
		}

		@Override
		public int size() {
			return trace.totalDuration;
		}

		@Override
		public Iterator<State> iterator() {
			return new Iterator<State>() {
				private int tick = 0;
				private int intervalIdx = 0;

				@Override
				public boolean hasNext() {
					return tick < trace.totalDuration;
				}

				@Override
				public State next() {
					if (tick >= trace.totalDuration) {
						throw new NoSuchElementException();
					}
					while (intervalIdx < trace.intervalEndTicks.length - 1
							&& tick >= trace.intervalEndTicks[intervalIdx]) {
						intervalIdx++;
					}
					tick++;
					return trace.intervals.get(intervalIdx);
				}
			};
		}
	}
}
