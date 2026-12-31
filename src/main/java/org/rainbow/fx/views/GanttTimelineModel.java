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
package org.rainbow.fx.views;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.rainbow.data.ResourceAttribution;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;

/**
 * JavaFX-free timeline geometry, hit-testing, execution-lookup, and drag-selection
 * analytics helper supporting {@link RunningGraphPane}.
 */
public final class GanttTimelineModel {

	/**
	 * Summary metrics computed over a selected Gantt timeline window {@code [startTick..endTick)}.
	 *
	 * @param startTick       inclusive start tick of the selection
	 * @param endTick         exclusive end tick of the selection
	 * @param duration        span in ticks ({@code endTick - startTick})
	 * @param cpuBusyPercent  average CPU utilization percentage across configured cores in the window
	 * @param contextSwitches number of per-core process switches observed within the window
	 */
	public record SelectionSummary(
			int startTick,
			int endTick,
			int duration,
			double cpuBusyPercent,
			int contextSwitches) {
	}

	private GanttTimelineModel() {
	}

	/**
	 * Converts a canvas X coordinate to a 0-based tick index.
	 *
	 * @param mx         pointer X coordinate in canvas pixels
	 * @param leftMargin width of the left label gutter in pixels
	 * @param scrollX    horizontal scroll offset in pixels
	 * @param tickWidth  pixels per simulation tick (must be positive)
	 * @return 0-based tick index (may be negative if left of the plot origin)
	 */
	public static int pixelXToTick(double mx, double leftMargin, double scrollX, double tickWidth) {
		if (tickWidth <= 0) {
			return 0;
		}
		return (int) Math.floor((mx - leftMargin + scrollX) / tickWidth);
	}

	/**
	 * Converts a canvas Y coordinate to a 0-based process lane index (bottom-to-top ordering).
	 *
	 * @param my         pointer Y coordinate in canvas pixels
	 * @param contentTop top Y pixel coordinate of the rendered lane block
	 * @param scrollY    vertical scroll offset in pixels
	 * @param rowHeight  lane height in pixels (must be positive)
	 * @param totalRows  number of process rows
	 * @return valid process row index, or {@code -1} if outside range
	 */
	public static int processRowFromY(double my, double contentTop, double scrollY,
			double rowHeight, int totalRows) {
		if (rowHeight <= 0 || totalRows <= 0) {
			return -1;
		}
		int visualRow = (int) Math.floor((my - contentTop + scrollY) / rowHeight);
		int procRow = totalRows - 1 - visualRow;
		return (procRow >= 0 && procRow < totalRows) ? procRow : -1;
	}

	/**
	 * Converts a canvas Y coordinate to a 0-based SMP core lane index (top-to-bottom ordering).
	 *
	 * @param my         pointer Y coordinate in canvas pixels
	 * @param contentTop top Y pixel coordinate of the rendered lane block
	 * @param scrollY    vertical scroll offset in pixels
	 * @param rowHeight  lane height in pixels (must be positive)
	 * @param coreCount  number of configured CPU cores
	 * @return valid core index, or {@code -1} if outside range
	 */
	public static int coreRowFromY(double my, double contentTop, double scrollY,
			double rowHeight, int coreCount) {
		if (rowHeight <= 0 || coreCount <= 0) {
			return -1;
		}
		int visualRow = (int) Math.floor((my - contentTop + scrollY) / rowHeight);
		return (visualRow >= 0 && visualRow < coreCount) ? visualRow : -1;
	}

	/**
	 * Computes CPU busy percentage and context switches across a drag-selected tick window.
	 *
	 * @param startTick       inclusive start tick
	 * @param endTick         exclusive end tick
	 * @param configuredCores number of CPU cores (clamped to at least 1)
	 * @param timeline        single-core per-tick process row array
	 * @param multiCoreRows   SMP per-tick core-to-process row table
	 * @return computed selection metrics summary
	 */
	public static SelectionSummary computeSelectionMetrics(
			int startTick,
			int endTick,
			int configuredCores,
			int[] timeline,
			List<int[]> multiCoreRows) {
		int start = Math.max(0, startTick);
		int end = Math.max(start, endTick);
		int span = end - start;
		int cores = Math.max(1, configuredCores);
		int busy = 0;
		int switches = 0;
		int[] prevOwners = new int[cores];
		for (int c = 0; c < cores; c++) {
			prevOwners[c] = -1;
		}
		for (int t = start; t < end; t++) {
			for (int c = 0; c < cores; c++) {
				int proc = procForCoreAtTick(c, t, cores, timeline, multiCoreRows);
				if (proc >= 0) {
					busy++;
					if (prevOwners[c] >= 0 && prevOwners[c] != proc) {
						switches++;
					}
					prevOwners[c] = proc;
				}
			}
		}
		double utilPct = (span > 0) ? (100.0 * busy / (span * cores)) : 0.0;
		return new SelectionSummary(start, end, span, utilPct, switches);
	}

	/**
	 * Returns the process row index executing on {@code core} at {@code tick}, or {@code -1} if idle.
	 *
	 * @param core            0-based CPU core index
	 * @param tick            0-based simulation tick
	 * @param configuredCores number of configured cores
	 * @param timeline        single-core per-tick row array
	 * @param multiCoreRows   multi-core per-tick row table
	 * @return executing process row index, or {@code -1}
	 */
	public static int procForCoreAtTick(int core, int tick, int configuredCores,
			int[] timeline, List<int[]> multiCoreRows) {
		if (configuredCores > 1 && multiCoreRows != null && !multiCoreRows.isEmpty()) {
			if (tick < 0 || tick >= multiCoreRows.size()) {
				return -1;
			}
			int[] slots = multiCoreRows.get(tick);
			return (slots != null && core >= 0 && core < slots.length) ? slots[core] : -1;
		}
		return (core == 0 && timeline != null && tick >= 0 && tick < timeline.length) ? timeline[tick] : -1;
	}

	/**
	 * Returns the SMP core index running {@code row} at {@code tick}, or {@code -1} if not running.
	 *
	 * @param row           0-based process row index
	 * @param tick          0-based simulation tick
	 * @param multiCoreRows multi-core per-tick row table
	 * @return core index, or {@code -1}
	 */
	public static int coreForRowAtTick(int row, int tick, List<int[]> multiCoreRows) {
		if (multiCoreRows == null || tick < 0 || tick >= multiCoreRows.size()) {
			return -1;
		}
		int[] slots = multiCoreRows.get(tick);
		if (slots == null) {
			return -1;
		}
		for (int c = 0; c < slots.length; c++) {
			if (slots[c] == row) {
				return c;
			}
		}
		return -1;
	}

	/**
	 * Returns whether process lane {@code row} was executing on any core at {@code tick}.
	 *
	 * @param row             0-based process row index
	 * @param tick            0-based simulation tick
	 * @param configuredCores configured CPU core count
	 * @param timeline        single-core per-tick row array
	 * @param multiCoreRows   multi-core per-tick row table
	 * @return {@code true} if the process was running at {@code tick}
	 */
	public static boolean wasRowRunningAtTick(int row, int tick, int configuredCores,
			int[] timeline, List<int[]> multiCoreRows) {
		if (tick < 0) {
			return false;
		}
		if (configuredCores > 1 && multiCoreRows != null && !multiCoreRows.isEmpty()) {
			return coreForRowAtTick(row, tick, multiCoreRows) >= 0;
		}
		return timeline != null && tick < timeline.length && timeline[tick] == row;
	}

	/**
	 * Counts cumulative executed ticks for {@code row} over {@code [0..upToTickExclusive)}.
	 *
	 * @param row               0-based process row index
	 * @param upToTickExclusive exclusive upper tick bound
	 * @param configuredCores   configured CPU core count
	 * @param timeline          single-core per-tick row array
	 * @param multiCoreRows     multi-core per-tick row table
	 * @return executed tick count
	 */
	public static int executedTicksForRow(int row, int upToTickExclusive, int configuredCores,
			int[] timeline, List<int[]> multiCoreRows) {
		if (row < 0 || upToTickExclusive <= 0) {
			return 0;
		}
		int count = 0;
		if (configuredCores > 1 && multiCoreRows != null && !multiCoreRows.isEmpty()) {
			int limit = Math.min(upToTickExclusive, multiCoreRows.size());
			for (int t = 0; t < limit; t++) {
				if (coreForRowAtTick(row, t, multiCoreRows) >= 0) {
					count++;
				}
			}
		} else if (timeline != null) {
			int limit = Math.min(upToTickExclusive, timeline.length);
			for (int t = 0; t < limit; t++) {
				if (timeline[t] == row) {
					count++;
				}
			}
		}
		return count;
	}

	/**
	 * Returns the completion tick for {@code proc} if it has terminated in {@code stateTimeline},
	 * or {@code -1} if still incomplete.
	 *
	 * @param row             0-based process row index
	 * @param proc            process metadata
	 * @param configuredCores configured CPU core count
	 * @param timeline        single-core per-tick row array
	 * @param multiCoreRows   multi-core per-tick row table
	 * @param stateTimeline   recorded state snapshots
	 * @return 1-based completion tick, or {@code -1} if not terminated
	 */
	public static int findCompletionTick(int row, SimulatedProcess proc, int configuredCores,
			int[] timeline, List<int[]> multiCoreRows, List<State> stateTimeline) {
		if (proc == null || stateTimeline == null || stateTimeline.isEmpty()) {
			return -1;
		}
		int lastActive = -1;
		if (configuredCores > 1 && multiCoreRows != null && !multiCoreRows.isEmpty()) {
			for (int t = 0; t < multiCoreRows.size(); t++) {
				if (coreForRowAtTick(row, t, multiCoreRows) >= 0) {
					lastActive = t + 1;
				}
			}
		} else if (timeline != null) {
			for (int t = 0; t < timeline.length; t++) {
				if (timeline[t] == row) {
					lastActive = t + 1;
				}
			}
		}
		if (lastActive < 0 || lastActive - 1 >= stateTimeline.size()) {
			return -1;
		}
		State lastState = stateTimeline.get(stateTimeline.size() - 1);
		if (lastState != null) {
			for (SimulatedProcess term : lastState.getTerminated()) {
				if (term != null && Objects.equals(term.getId(), proc.getId())) {
					return lastActive;
				}
			}
		}
		return -1;
	}

	/**
	 * Collects non-null process identifiers from {@code list}.
	 *
	 * @param list process list (may be {@code null})
	 * @return set of process IDs
	 */
	public static Set<Integer> collectIds(List<SimulatedProcess> list) {
		Set<Integer> ids = new HashSet<>();
		if (list != null) {
			for (SimulatedProcess p : list) {
				if (p != null) {
					ids.add(p.getId());
				}
			}
		}
		return ids;
	}

	/**
	 * Collects identifiers of all processes blocked on any resource in {@code st}.
	 *
	 * @param st state snapshot (may be {@code null})
	 * @return set of blocked process IDs
	 */
	public static Set<Integer> collectBlockedIds(State st) {
		Set<Integer> ids = new HashSet<>();
		if (st != null && st.getBlockedQueues() != null) {
			for (ResourceAttribution ra : st.getBlockedQueues()) {
				if (ra != null && ra.getProcessList() != null) {
					for (SimulatedProcess p : ra.getProcessList()) {
						if (p != null) {
							ids.add(p.getId());
						}
					}
				}
			}
		}
		return ids;
	}

	/**
	 * Groups process IDs by resource name for a list of resource attributions or blocked queues.
	 *
	 * @param list list of {@link ResourceAttribution} snapshots
	 * @return map from resource name to associated process IDs
	 */
	public static Map<String, Set<Integer>> mapResourceProcessIds(List<ResourceAttribution> list) {
		Map<String, Set<Integer>> map = new HashMap<>();
		if (list != null) {
			for (ResourceAttribution ra : list) {
				if (ra != null && ra.getResource() != null && ra.getProcessList() != null) {
					Set<Integer> ids = map.computeIfAbsent(ra.getResource().getName(), k -> new HashSet<>());
					for (SimulatedProcess p : ra.getProcessList()) {
						if (p != null) {
							ids.add(p.getId());
						}
					}
				}
			}
		}
		return map;
	}
}
