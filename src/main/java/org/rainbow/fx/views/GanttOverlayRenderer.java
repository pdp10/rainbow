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

import java.text.DecimalFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;

/**
 * Stateless JavaFX canvas layer renderer for {@link RunningGraphPane} drawing execution blocks,
 * ready/blocked wait bands, preemption triangles, lock-handoff arrows, deadline markers,
 * and Perfetto-style drag-measurement selection windows.
 */
final class GanttOverlayRenderer {

	private static final DecimalFormat FMT = new DecimalFormat("0.0");

	private GanttOverlayRenderer() {
	}

	static void drawExecutionBlock(
			GraphicsContext gc,
			GanttViewport vp,
			int row,
			int start,
			int end,
			Color barColor,
			String label,
			boolean showBlockLabels) {
		if (end < vp.firstTick() || start > vp.lastTick()) {
			return;
		}
		double y = vp.contentTop() + (vp.rows() - 1 - row) * vp.rowHeight() - vp.scrollY() + 3;
		double h = Math.max(8, vp.rowHeight() - 6);
		if (y + h < vp.topMargin() || y > vp.plotBottom()) {
			return;
		}
		double x = vp.leftMargin() + start * vp.tickWidth() - vp.scrollX() + 1;
		double w = (end - start) * vp.tickWidth() - 2;

		gc.setFill(barColor);
		gc.fillRoundRect(x, y, Math.max(4, w), h, 6, 6);
		gc.setStroke(barColor.darker());
		gc.setLineWidth(1);
		gc.strokeRoundRect(x, y, Math.max(4, w), h, 6, 6);

		if (showBlockLabels && label != null && w >= 22 && h >= 14) {
			gc.setFill(Color.WHITE);
			gc.setFont(Font.font("SansSerif", FontWeight.BOLD, 10));
			int maxChars = Math.max(2, (int) ((w - 8) / 6.2));
			gc.fillText(GanttTooltipFormatter.truncate(label, maxChars), x + 4, y + h * 0.72);
		}
	}

	static void drawWaitOverlays(
			GraphicsContext gc,
			GanttViewport vp,
			List<State> stateTimeline,
			List<SimulatedProcess> processModels,
			boolean showReady,
			boolean showBlocked) {
		int maxStateTick = Math.min(vp.lastTick(), stateTimeline.size());
		if (stateTimeline.isEmpty() || vp.firstTick() >= maxStateTick) {
			return;
		}
		Color readyBand = vp.darkMode() ? Color.rgb(175, 175, 180, 0.20) : Color.rgb(148, 163, 184, 0.28);
		Color blockedBand = vp.darkMode() ? Color.rgb(245, 158, 11, 0.32) : Color.rgb(245, 158, 11, 0.30);

		int minVisVisual = Math.max(0,
				(int) Math.floor((vp.topMargin() + vp.scrollY() - vp.contentTop()) / vp.rowHeight()) - 1);
		int maxVisVisual = Math.min(vp.rows() - 1,
				(int) Math.ceil((vp.plotBottom() + vp.scrollY() - vp.contentTop()) / vp.rowHeight()) + 1);
		int minRow = Math.max(0, vp.rows() - 1 - maxVisVisual);
		int maxRow = Math.min(processModels.size() - 1, vp.rows() - 1 - minVisVisual);
		if (minRow > maxRow) {
			return;
		}

		State prevSt = null;
		Set<Integer> readyIds = Set.of();
		Set<Integer> blockedIds = Set.of();

		for (int t = Math.max(0, vp.firstTick()); t < maxStateTick; t++) {
			State st = stateTimeline.get(t);
			if (st == null) {
				continue;
			}
			if (st != prevSt) {
				readyIds = GanttTimelineModel.collectIds(st.getReady());
				blockedIds = GanttTimelineModel.collectBlockedIds(st);
				prevSt = st;
			}
			double x = vp.leftMargin() + t * vp.tickWidth() - vp.scrollX() + 1;
			double w = Math.max(2, vp.tickWidth() - 2);

			for (int r = minRow; r <= maxRow; r++) {
				int pid = processModels.get(r).getId();
				boolean isBlocked = showBlocked && blockedIds.contains(pid);
				boolean isReady = showReady && !blockedIds.contains(pid) && readyIds.contains(pid);
				if (!isBlocked && !isReady) {
					continue;
				}
				double y = vp.contentTop() + (vp.rows() - 1 - r) * vp.rowHeight() - vp.scrollY() + vp.rowHeight() * 0.28;
				double h = Math.max(4, vp.rowHeight() * 0.44);
				if (y + h < vp.topMargin() || y > vp.plotBottom()) {
					continue;
				}
				gc.setFill(isBlocked ? blockedBand : readyBand);
				gc.fillRect(x, y, w, h);
			}
		}
	}

	static void drawPreemptionMarkers(
			GraphicsContext gc,
			GanttViewport vp,
			List<State> stateTimeline,
			List<SimulatedProcess> processModels,
			int configuredCores,
			int[] timeline,
			List<int[]> multiCoreRows,
			int maxExecutedTicks) {
		if (stateTimeline.size() < 2) {
			return;
		}
		int maxT = Math.min(vp.lastTick(), Math.min(maxExecutedTicks, stateTimeline.size()) - 1);
		int minT = Math.max(1, vp.firstTick());
		Color markerColor = vp.darkMode() ? Color.web("#fbbf24") : Color.web("#d97706");

		int minVisVisual = Math.max(0,
				(int) Math.floor((vp.topMargin() + vp.scrollY() - vp.contentTop()) / vp.rowHeight()) - 1);
		int maxVisVisual = Math.min(vp.rows() - 1,
				(int) Math.ceil((vp.plotBottom() + vp.scrollY() - vp.contentTop()) / vp.rowHeight()) + 1);
		int minRow = Math.max(0, vp.rows() - 1 - maxVisVisual);
		int maxRow = Math.min(processModels.size() - 1, vp.rows() - 1 - minVisVisual);
		if (minRow > maxRow) {
			return;
		}

		for (int t = minT; t <= maxT; t++) {
			State curr = stateTimeline.get(t);
			if (curr == null || curr == stateTimeline.get(t - 1)) {
				continue;
			}
			Set<Integer> readyNow = GanttTimelineModel.collectIds(curr.getReady());
			if (readyNow.isEmpty()) {
				continue;
			}
			double x = vp.leftMargin() + t * vp.tickWidth() - vp.scrollX();
			for (int r = minRow; r <= maxRow; r++) {
				boolean wasRunning = GanttTimelineModel.wasRowRunningAtTick(r, t - 1, configuredCores, timeline, multiCoreRows);
				boolean nowRunning = GanttTimelineModel.wasRowRunningAtTick(r, t, configuredCores, timeline, multiCoreRows);
				if (!wasRunning || nowRunning) {
					continue;
				}
				if (!readyNow.contains(processModels.get(r).getId())) {
					continue;
				}
				double y = vp.contentTop() + (vp.rows() - 1 - r) * vp.rowHeight() - vp.scrollY() + 2;
				if (y + 8 < vp.topMargin() || y > vp.plotBottom()) {
					continue;
				}
				gc.setFill(markerColor);
				double[] xs = { x - 3.5, x + 3.5, x };
				double[] ys = { y, y, y + 6.0 };
				gc.fillPolygon(xs, ys, 3);
			}
		}
	}

	static void drawLockHandoffArrows(
			GraphicsContext gc,
			GanttViewport vp,
			List<State> stateTimeline,
			List<String> processNames,
			Map<Integer, Integer> idToRow,
			String highlightedProcessName) {
		if (stateTimeline.size() < 2) {
			return;
		}
		int maxT = Math.min(vp.lastTick(), stateTimeline.size() - 1);
		int minT = Math.max(1, vp.firstTick());
		int drawn = 0;
		final int maxArrowsPerFrame = 80;

		for (int t = minT; t <= maxT && drawn < maxArrowsPerFrame; t++) {
			State prev = stateTimeline.get(t - 1);
			State curr = stateTimeline.get(t);
			if (prev == null || curr == null) {
				continue;
			}
			Map<String, Set<Integer>> prevHolders = GanttTimelineModel.mapResourceProcessIds(prev.getAttributedResources());
			Map<String, Set<Integer>> currHolders = GanttTimelineModel.mapResourceProcessIds(curr.getAttributedResources());
			Map<String, Set<Integer>> prevBlocked = GanttTimelineModel.mapResourceProcessIds(prev.getBlockedQueues());

			double x = vp.leftMargin() + t * vp.tickWidth() - vp.scrollX();
			for (Map.Entry<String, Set<Integer>> be : prevBlocked.entrySet()) {
				String resName = be.getKey();
				Set<Integer> nowHeld = currHolders.get(resName);
				Set<Integer> wasHeld = prevHolders.get(resName);
				if (nowHeld == null || wasHeld == null) {
					continue;
				}
				for (Integer waiterId : be.getValue()) {
					if (!nowHeld.contains(waiterId)) {
						continue;
					}
					Integer toRow = idToRow.get(waiterId);
					if (toRow == null) {
						continue;
					}
					for (Integer oldHolderId : wasHeld) {
						if (oldHolderId.equals(waiterId) || nowHeld.contains(oldHolderId)) {
							continue;
						}
						Integer fromRow = idToRow.get(oldHolderId);
						if (fromRow == null) {
							continue;
						}
						double y1 = vp.contentTop() + (vp.rows() - 1 - fromRow) * vp.rowHeight()
								- vp.scrollY() + vp.rowHeight() * 0.5;
						double y2 = vp.contentTop() + (vp.rows() - 1 - toRow) * vp.rowHeight()
								- vp.scrollY() + vp.rowHeight() * 0.5;
						if ((y1 < vp.topMargin() && y2 < vp.topMargin())
								|| (y1 > vp.plotBottom() && y2 > vp.plotBottom())) {
							continue;
						}
						boolean relevant = (highlightedProcessName == null)
								|| highlightedProcessName.equals(processNames.get(fromRow))
								|| highlightedProcessName.equals(processNames.get(toRow));
						Color arrowColor = vp.darkMode()
								? Color.rgb(45, 212, 191, relevant ? 0.85 : 0.22)
								: Color.rgb(13, 148, 136, relevant ? 0.85 : 0.22);
						double ctrlX = x + Math.min(18.0, Math.max(8.0, vp.tickWidth() * 0.55));
						double midY = (y1 + y2) * 0.5;

						gc.save();
						gc.setStroke(arrowColor);
						gc.setLineWidth(1.4);
						gc.beginPath();
						gc.moveTo(x, y1);
						gc.quadraticCurveTo(ctrlX, midY, x, y2);
						gc.stroke();

						double dir = (y2 >= y1) ? 1.0 : -1.0;
						gc.setFill(arrowColor);
						gc.fillPolygon(
								new double[] { x, x - 3.5, x + 3.5 },
								new double[] { y2, y2 - dir * 5.5, y2 - dir * 5.5 },
								3);
						gc.restore();
						drawn++;
						break;
					}
				}
			}
		}
	}

	static void drawDeadlineMarkers(
			GraphicsContext gc,
			GanttViewport vp,
			List<SimulatedProcess> processModels,
			int currentTick,
			int configuredCores,
			int[] timeline,
			List<int[]> multiCoreRows,
			List<State> stateTimeline) {
		for (int r = 0; r < processModels.size(); r++) {
			SimulatedProcess p = processModels.get(r);
			if (!p.hasExplicitDeadline()) {
				continue;
			}
			int deadlineTick = p.getEffectiveAbsoluteDeadline();
			if (deadlineTick < vp.firstTick() || deadlineTick > vp.lastTick()) {
				continue;
			}
			double x = vp.leftMargin() + deadlineTick * vp.tickWidth() - vp.scrollX();
			double y = vp.contentTop() + (vp.rows() - 1 - r) * vp.rowHeight() - vp.scrollY() + 2;
			double h = Math.max(10, vp.rowHeight() - 4);
			if (y + h < vp.topMargin() || y > vp.plotBottom()) {
				continue;
			}

			int completion = GanttTimelineModel.findCompletionTick(
					r, p, configuredCores, timeline, multiCoreRows, stateTimeline);
			boolean missed = (completion > deadlineTick) || (completion < 0 && currentTick > deadlineTick);
			boolean met = (completion >= 0 && completion <= deadlineTick);
			Color markerColor = missed
					? Color.web("#dc2626")
					: (met ? Color.web("#16a34a") : Color.web("#d97706"));

			gc.save();
			gc.setStroke(markerColor);
			gc.setLineWidth(2.0);
			gc.setLineDashes(4, 3);
			gc.strokeLine(x, y, x, y + h);
			gc.restore();

			gc.setFill(markerColor);
			gc.setFont(Font.font("SansSerif", FontWeight.BOLD, 10));
			gc.fillText("D", x + 3, y + 10);
		}
	}

	static void drawSelectionWindow(
			GraphicsContext gc,
			GanttViewport vp,
			int selectionStartTick,
			int selectionEndTick,
			int configuredCores,
			int[] timeline,
			List<int[]> multiCoreRows) {
		double x1 = Math.max(vp.leftMargin(), vp.leftMargin() + selectionStartTick * vp.tickWidth() - vp.scrollX());
		double x2 = Math.min(vp.plotRight(), vp.leftMargin() + selectionEndTick * vp.tickWidth() - vp.scrollX());
		if (x2 <= x1) {
			return;
		}
		gc.setFill(vp.darkMode() ? Color.rgb(53, 132, 228, 0.18) : Color.rgb(37, 99, 235, 0.14));
		gc.fillRect(x1, vp.topMargin(), x2 - x1, vp.plotBottom() - vp.topMargin());
		gc.setStroke(vp.darkMode() ? Color.web("#60a5fa") : Color.web("#2563eb"));
		gc.setLineWidth(1.4);
		gc.strokeLine(x1, vp.topMargin(), x1, vp.plotBottom());
		gc.strokeLine(x2, vp.topMargin(), x2, vp.plotBottom());

		GanttSelectionSummary summary = GanttTimelineModel.computeSelectionMetrics(
				selectionStartTick, selectionEndTick, configuredCores, timeline, multiCoreRows);
		String label = "[" + summary.startTick() + ".." + summary.endTick() + "] (\u0394" + summary.duration()
				+ "t)  \u00B7  CPU " + FMT.format(summary.cpuBusyPercent()) + "%  \u00B7  "
				+ summary.contextSwitches() + " ctx sw";
		Font pillFont = Font.font("SansSerif", FontWeight.BOLD, 11);
		Text probe = new Text(label);
		probe.setFont(pillFont);
		double pillW = probe.getLayoutBounds().getWidth() + 14;
		double pillH = 20;
		double pillX = Math.max(vp.leftMargin() + 4, Math.min(vp.plotRight() - pillW - 4, (x1 + x2 - pillW) * 0.5));
		double pillY = vp.topMargin() + 4;

		gc.setFill(vp.darkMode() ? Color.web("#1e3a5f", 0.94) : Color.web("#1d4ed8", 0.92));
		gc.fillRoundRect(pillX, pillY, pillW, pillH, 6, 6);
		gc.setFill(Color.WHITE);
		gc.setFont(pillFont);
		gc.fillText(label, pillX + 7, pillY + 14);
	}
}
