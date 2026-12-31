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

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import org.rainbow.data.ResourceAttribution;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.SimulationTrace;
import org.rainbow.data.State;

/**
 * Pure JavaFX-free aggregation, hit-testing, and tooltip formatting logic for
 * {@link RunningGraphPane}'s time-bucketed Heatmap mode.
 */
public final class GanttHeatmapModel {

	/** Process count threshold above which Heatmap mode is recommended automatically. */
	public static final int AUTO_HEATMAP_PROCESS_THRESHOLD = 100;

	/** Trace tick count threshold above which Heatmap mode is recommended automatically. */
	public static final int AUTO_HEATMAP_TICK_THRESHOLD = 10_000;

	private GanttHeatmapModel() {
	}

	/**
	 * Determines whether a workload is large enough that Heatmap mode should be enabled
	 * automatically on load using the default thresholds ({@value #AUTO_HEATMAP_PROCESS_THRESHOLD}
	 * processes or {@value #AUTO_HEATMAP_TICK_THRESHOLD} ticks).
	 *
	 * @param processCount number of configured/effective processes
	 * @param totalTicks   total duration of the trace in ticks
	 * @return {@code true} when either default threshold is exceeded
	 */
	public static boolean shouldAutoEnableHeatmap(int processCount, int totalTicks) {
		return shouldAutoEnableHeatmap(
				processCount, totalTicks, AUTO_HEATMAP_PROCESS_THRESHOLD, AUTO_HEATMAP_TICK_THRESHOLD);
	}

	/**
	 * Determines whether Heatmap mode should auto-enable given user-configured thresholds
	 * (a threshold of {@code 0} disables that criterion).
	 *
	 * @param processCount     number of configured/effective processes
	 * @param totalTicks       total trace duration in ticks
	 * @param processThreshold max processes before auto-Heatmap ({@code <= 0} disables)
	 * @param tickThreshold    max ticks before auto-Heatmap ({@code <= 0} disables)
	 * @return {@code true} when either active threshold is exceeded
	 */
	public static boolean shouldAutoEnableHeatmap(
			int processCount, int totalTicks, int processThreshold, int tickThreshold) {
		boolean overProcs = (processThreshold > 0) && (processCount > processThreshold);
		boolean overTicks = (tickThreshold > 0) && (totalTicks > tickThreshold);
		return overProcs || overTicks;
	}

	/**
	 * Aggregates a compressed {@link SimulationTrace} directly into {@code bucketCount}
	 * uniform time buckets in {@code O(K + B)} time without expanding individual ticks.
	 *
	 * @param trace       immutable simulation trace
	 * @param bucketCount target number of horizontal buckets ({@code >= 1})
	 * @return immutable list of {@link GanttHeatmapBucket} entries (empty if trace is {@code null})
	 */
	public static List<GanttHeatmapBucket> buildBuckets(SimulationTrace trace, int bucketCount) {
		if (trace == null || trace.getTotalDuration() <= 0 || bucketCount <= 0) {
			return List.of();
		}
		int totalTicks = trace.getTotalDuration();
		int cores = Math.max(1, trace.getEffectiveConfiguration().getCpuCores());
		int buckets = Math.max(1, Math.min(bucketCount, totalTicks));
		int[] bStart = new int[buckets];
		int[] bEnd = new int[buckets];
		computeBucketBoundaries(totalTicks, buckets, bStart, bEnd);

		long[][] coreBusy = new long[buckets][cores];
		long[] readySum = new long[buckets];
		int[] readyMax = new int[buckets];
		long[] blockedSum = new long[buckets];
		int[] blockedMax = new int[buckets];
		long[] boostTicks = new long[buckets];
		int[] deadlineMiss = new int[buckets];
		boolean[] deadlock = new boolean[buckets];

		int intervalCount = trace.getIntervalCount();
		int bIdx = 0;
		for (int i = 0; i < intervalCount; i++) {
			State st = trace.getInterval(i);
			int runStart = trace.getIntervalStartTick(i);
			int runEnd = trace.getIntervalEndTick(i);
			bIdx = accumulateRun(st, runStart, runEnd, cores, buckets, bIdx,
					bStart, bEnd, coreBusy, readySum, readyMax, blockedSum, blockedMax,
					boostTicks, deadlineMiss, deadlock);
		}
		return finalizeBuckets(buckets, cores, bStart, bEnd, coreBusy,
				readySum, readyMax, blockedSum, blockedMax, boostTicks, deadlineMiss, deadlock);
	}

	/**
	 * Aggregates a tick-ordered {@link List} of {@link State} snapshots into {@code bucketCount}
	 * uniform time buckets in a single streaming pass with run-length reference skipping
	 * ({@code st == prev}).
	 *
	 * @param stateTimeline tick-ordered state list (may be an {@code O(1)}-memory expanded trace view)
	 * @param coreCount     number of configured CPU cores ({@code >= 1})
	 * @param bucketCount   target number of horizontal buckets ({@code >= 1})
	 * @return immutable list of {@link GanttHeatmapBucket} entries (empty if input is empty/invalid)
	 */
	public static List<GanttHeatmapBucket> buildBuckets(
			List<State> stateTimeline, int coreCount, int bucketCount) {
		if (stateTimeline == null || stateTimeline.isEmpty() || bucketCount <= 0) {
			return List.of();
		}
		int totalTicks = stateTimeline.size();
		int cores = Math.max(1, coreCount);
		int buckets = Math.max(1, Math.min(bucketCount, totalTicks));
		int[] bStart = new int[buckets];
		int[] bEnd = new int[buckets];
		computeBucketBoundaries(totalTicks, buckets, bStart, bEnd);

		long[][] coreBusy = new long[buckets][cores];
		long[] readySum = new long[buckets];
		int[] readyMax = new int[buckets];
		long[] blockedSum = new long[buckets];
		int[] blockedMax = new int[buckets];
		long[] boostTicks = new long[buckets];
		int[] deadlineMiss = new int[buckets];
		boolean[] deadlock = new boolean[buckets];

		Iterator<State> it = stateTimeline.iterator();
		State runState = it.next();
		int runStart = 0;
		int tick = 1;
		int bIdx = 0;
		while (it.hasNext()) {
			State next = it.next();
			if (next != runState) {
				bIdx = accumulateRun(runState, runStart, tick, cores, buckets, bIdx,
						bStart, bEnd, coreBusy, readySum, readyMax, blockedSum, blockedMax,
						boostTicks, deadlineMiss, deadlock);
				runState = next;
				runStart = tick;
			}
			tick++;
		}
		accumulateRun(runState, runStart, totalTicks, cores, buckets, bIdx,
				bStart, bEnd, coreBusy, readySum, readyMax, blockedSum, blockedMax,
				boostTicks, deadlineMiss, deadlock);

		return finalizeBuckets(buckets, cores, bStart, bEnd, coreBusy,
				readySum, readyMax, blockedSum, blockedMax, boostTicks, deadlineMiss, deadlock);
	}

	/**
	 * Maps a canvas X coordinate to a bucket index in {@code [0, bucketCount - 1]},
	 * or {@code -1} if outside the plot area.
	 *
	 * @param mx          mouse X coordinate in canvas pixels
	 * @param leftMargin  left gutter width in pixels
	 * @param plotWidth   active heatmap plot width in pixels
	 * @param bucketCount number of rendered buckets
	 * @return bucket index or {@code -1}
	 */
	public static int bucketIndexFromX(double mx, double leftMargin, double plotWidth, int bucketCount) {
		if (bucketCount <= 0 || plotWidth <= 0.0 || mx < leftMargin || mx >= leftMargin + plotWidth) {
			return -1;
		}
		double frac = (mx - leftMargin) / plotWidth;
		int idx = (int) Math.floor(frac * bucketCount);
		return Math.max(0, Math.min(bucketCount - 1, idx));
	}

	/**
	 * Formats a detailed hover tooltip for {@code bucket}.
	 *
	 * @param bucket            hovered heatmap bucket
	 * @param totalBuckets      total number of buckets displayed
	 * @param totalTraceTicks   total trace duration in ticks
	 * @return formatted multi-line tooltip text, or empty string if {@code bucket} is {@code null}
	 */
	public static String formatBucketTooltip(
			GanttHeatmapBucket bucket, int totalBuckets, int totalTraceTicks) {
		if (bucket == null) {
			return "";
		}
		StringBuilder sb = new StringBuilder(220);
		sb.append(String.format(Locale.ROOT,
				"Window: t%d \u2013 t%d (%d tick%s)%n",
				bucket.startTick(), bucket.endTick() - 1,
				bucket.spanTicks(), bucket.spanTicks() == 1 ? "" : "s"));
		sb.append(String.format(Locale.ROOT,
				"Aggregate CPU Busy: %.1f%%%n",
				bucket.averageCoreUtilization() * 100.0));
		List<Double> cores = bucket.coreUtilization();
		int shownCores = Math.min(cores.size(), 8);
		for (int c = 0; c < shownCores; c++) {
			sb.append(String.format(Locale.ROOT, "  Core %d: %.1f%%%n", c, cores.get(c).doubleValue() * 100.0));
		}
		if (cores.size() > shownCores) {
			sb.append("  ... and ").append(cores.size() - shownCores).append(" more cores\n");
		}
		sb.append(String.format(Locale.ROOT,
				"Ready Queue: avg %.1f (peak %d)%n",
				bucket.avgReadyCount(), bucket.maxReadyCount()));
		sb.append(String.format(Locale.ROOT,
				"Lock Blocked: avg %.1f (peak %d)%n",
				bucket.avgBlockedCount(), bucket.maxBlockedCount()));
		if (bucket.boostFraction() > 0.0 || bucket.deadlineMissTicks() > 0 || bucket.deadlockPresent()) {
			sb.append("Alerts:");
			if (bucket.boostFraction() > 0.0) {
				sb.append(String.format(Locale.ROOT, " Boost %.0f%%", bucket.boostFraction() * 100.0));
			}
			if (bucket.deadlineMissTicks() > 0) {
				sb.append(" DeadlineMiss(").append(bucket.deadlineMissTicks()).append("t)");
			}
			if (bucket.deadlockPresent()) {
				sb.append(" DEADLOCK");
			}
			sb.append('\n');
		}
		sb.append(String.format(Locale.ROOT,
				"Scale: %d buckets across %d ticks%nClick to seek \u00B7 Double-click to inspect [%d..%d) in Gantt lanes",
				Math.max(1, totalBuckets), Math.max(1, totalTraceTicks),
				bucket.startTick(), bucket.endTick()));
		return sb.toString();
	}

	private static void computeBucketBoundaries(int totalTicks, int buckets, int[] bStart, int[] bEnd) {
		for (int b = 0; b < buckets; b++) {
			bStart[b] = (int) (((long) b * totalTicks) / buckets);
			bEnd[b] = (int) (((long) (b + 1) * totalTicks) / buckets);
			if (bEnd[b] <= bStart[b]) {
				bEnd[b] = Math.min(totalTicks, bStart[b] + 1);
			}
		}
		bEnd[buckets - 1] = totalTicks;
	}

	private static int accumulateRun(
			State st,
			int runStart,
			int runEnd,
			int cores,
			int buckets,
			int startBucketIdx,
			int[] bStart,
			int[] bEnd,
			long[][] coreBusy,
			long[] readySum,
			int[] readyMax,
			long[] blockedSum,
			int[] blockedMax,
			long[] boostTicks,
			int[] deadlineMiss,
			boolean[] deadlock) {
		if (st == null || runEnd <= runStart) {
			return startBucketIdx;
		}
		boolean[] busy = new boolean[cores];
		List<SimulatedProcess> perCore = st.getRunningProcesses();
		if (perCore.size() > 1) {
			int limit = Math.min(cores, perCore.size());
			for (int c = 0; c < limit; c++) {
				busy[c] = (perCore.get(c) != null);
			}
		} else {
			busy[0] = (st.getRunning() != null);
		}
		int ready = countRealReady(st.getReady());
		int blocked = countBlocked(st.getBlockedQueues());
		boolean boosted = st.isPriorityInversion() || st.isCeilingPriorityViolation();
		boolean missed = st.isDeadlineMissed();
		boolean dead = st.isDeadlock();

		int b = startBucketIdx;
		while (b < buckets && bEnd[b] <= runStart) {
			b++;
		}
		int cursor = b;
		while (cursor < buckets && bStart[cursor] < runEnd) {
			int overlapStart = Math.max(runStart, bStart[cursor]);
			int overlapEnd = Math.min(runEnd, bEnd[cursor]);
			int overlap = overlapEnd - overlapStart;
			if (overlap > 0) {
				for (int c = 0; c < cores; c++) {
					if (busy[c]) {
						coreBusy[cursor][c] += overlap;
					}
				}
				readySum[cursor] += (long) ready * overlap;
				if (ready > readyMax[cursor]) {
					readyMax[cursor] = ready;
				}
				blockedSum[cursor] += (long) blocked * overlap;
				if (blocked > blockedMax[cursor]) {
					blockedMax[cursor] = blocked;
				}
				if (boosted) {
					boostTicks[cursor] += overlap;
				}
				if (missed) {
					deadlineMiss[cursor] += overlap;
				}
				if (dead) {
					deadlock[cursor] = true;
				}
			}
			if (bEnd[cursor] <= runEnd) {
				cursor++;
			} else {
				break;
			}
		}
		return Math.min(cursor, buckets - 1);
	}

	private static List<GanttHeatmapBucket> finalizeBuckets(
			int buckets,
			int cores,
			int[] bStart,
			int[] bEnd,
			long[][] coreBusy,
			long[] readySum,
			int[] readyMax,
			long[] blockedSum,
			int[] blockedMax,
			long[] boostTicks,
			int[] deadlineMiss,
			boolean[] deadlock) {
		List<GanttHeatmapBucket> result = new ArrayList<>(buckets);
		for (int b = 0; b < buckets; b++) {
			int span = Math.max(1, bEnd[b] - bStart[b]);
			List<Double> utils = new ArrayList<>(cores);
			for (int c = 0; c < cores; c++) {
				double u = Math.max(0.0, Math.min(1.0, (double) coreBusy[b][c] / span));
				utils.add(Double.valueOf(u));
			}
			result.add(new GanttHeatmapBucket(
					bStart[b],
					bEnd[b],
					utils,
					(double) readySum[b] / span,
					readyMax[b],
					(double) blockedSum[b] / span,
					blockedMax[b],
					Math.max(0.0, Math.min(1.0, (double) boostTicks[b] / span)),
					deadlineMiss[b],
					deadlock[b]));
		}
		return List.copyOf(result);
	}

	private static int countRealReady(List<SimulatedProcess> ready) {
		int count = 0;
		for (SimulatedProcess p : ready) {
			if (p != null && p.getActivationTime() != -1) {
				count++;
			}
		}
		return count;
	}

	private static int countBlocked(List<ResourceAttribution> blockedQueues) {
		int count = 0;
		for (ResourceAttribution ra : blockedQueues) {
			if (ra != null && ra.getProcessList() != null) {
				count += ra.getProcessList().size();
			}
		}
		return count;
	}
}
