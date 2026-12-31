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

import java.util.List;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;

/**
 * Canvas renderer for {@link RunningGraphPane}'s Heatmap mode, visualizing per-core CPU
 * utilization density, ready-queue pressure, lock-blocked contention, and protocol/deadline/deadlock
 * alert strips across long or high-process-count simulations with zoom and horizontal panning.
 */
final class GanttHeatmapRenderer {

	static final double LEGEND_HEIGHT = 24.0;
	static final double AXIS_HEIGHT = 24.0;

	private GanttHeatmapRenderer() {
	}

	/**
	 * Renders the heatmap overview onto {@code gc}, supporting zoom ({@code contentW >= plotW})
	 * and horizontal scrolling ({@code scrollX}).
	 *
	 * @param gc            canvas graphics context
	 * @param buckets       pre-binned heatmap buckets
	 * @param coreCount     number of configured CPU cores
	 * @param totalTicks    total trace duration in ticks
	 * @param currentTick   active playback cursor tick
	 * @param hoveredBucket currently hovered bucket index, or {@code -1}
	 * @param leftMargin    left label gutter width in pixels
	 * @param contentW      total zoomed heatmap width in pixels
	 * @param scrollX       horizontal scroll offset in pixels
	 * @param canvasW       canvas width in pixels
	 * @param canvasH       canvas height in pixels
	 * @param darkMode      {@code true} for dark palette, {@code false} for light palette
	 */
	static void render(
			GraphicsContext gc,
			List<GanttHeatmapBucket> buckets,
			int coreCount,
			int totalTicks,
			int currentTick,
			int hoveredBucket,
			double leftMargin,
			double contentW,
			double scrollX,
			double canvasW,
			double canvasH,
			boolean darkMode) {
		Color textColor = darkMode ? Color.web("#e5e5e7") : Color.web("#0f172a");
		Color mutedColor = darkMode ? Color.web("#98989d") : Color.web("#475569");
		Color gridColor = darkMode ? Color.web("#333335") : Color.web("#cbd5e1");

		double plotLeft = leftMargin;
		double plotW = Math.max(40.0, canvasW - plotLeft - 14.0);
		double effectiveContentW = Math.max(plotW, contentW);
		double plotTop = LEGEND_HEIGHT + 6.0;
		double plotBottom = Math.max(plotTop + 40.0, canvasH - AXIS_HEIGHT);
		double plotH = plotBottom - plotTop;

		drawLegend(gc, plotLeft, plotW, textColor, mutedColor, darkMode);

		if (buckets == null || buckets.isEmpty()) {
			gc.setFont(Font.font("SansSerif", 12));
			gc.setFill(mutedColor);
			gc.fillText("No trace states to aggregate.", plotLeft + 12, plotTop + 24);
			return;
		}

		double peakReady = 1.0;
		double peakBlocked = 1.0;
		for (GanttHeatmapBucket b : buckets) {
			if (b.avgReadyCount() > peakReady) {
				peakReady = b.avgReadyCount();
			}
			if (b.avgBlockedCount() > peakBlocked) {
				peakBlocked = b.avgBlockedCount();
			}
		}

		int cores = Math.max(1, coreCount);
		int totalRows = cores + 3; // per-core rows + Ready + Blocked + Alerts
		double rowGap = 3.0;
		double rowH = Math.max(10.0, Math.min(30.0, (plotH - rowGap * (totalRows - 1)) / totalRows));
		double usedH = totalRows * rowH + (totalRows - 1) * rowGap;
		double startY = plotTop + Math.max(0.0, (plotH - usedH) * 0.35);

		Font labelFont = Font.font("SansSerif", FontWeight.SEMI_BOLD, Math.min(11.5, Math.max(9.0, rowH * 0.55)));
		double cellW = effectiveContentW / buckets.size();
		int firstVis = Math.max(0, (int) Math.floor(scrollX / cellW) - 1);
		int lastVis = Math.min(buckets.size() - 1, (int) Math.ceil((scrollX + plotW) / cellW) + 1);

		// Draw left row labels (unclipped)
		gc.setFont(labelFont);
		gc.setFill(textColor);
		for (int c = 0; c < cores; c++) {
			double y = startY + c * (rowH + rowGap);
			gc.fillText("Core " + c, 10, y + rowH * 0.72);
		}
		double readyY = startY + cores * (rowH + rowGap);
		double blockedY = startY + (cores + 1) * (rowH + rowGap);
		double alertY = startY + (cores + 2) * (rowH + rowGap);
		gc.fillText("Ready Queue", 10, readyY + rowH * 0.72);
		gc.fillText("Lock Blocked", 10, blockedY + rowH * 0.72);
		gc.fillText("Alerts", 10, alertY + rowH * 0.72);

		// Clip heatmap strips to the visible plot viewport
		gc.save();
		gc.beginPath();
		gc.rect(plotLeft, startY - 3, plotW, usedH + 6);
		gc.clip();

		for (int c = 0; c < cores; c++) {
			double y = startY + c * (rowH + rowGap);
			for (int i = firstVis; i <= lastVis; i++) {
				GanttHeatmapBucket b = buckets.get(i);
				double u = c < b.coreUtilization().size() ? b.coreUtilization().get(c).doubleValue() : 0.0;
				gc.setFill(cpuUtilizationColor(u, darkMode));
				double x = plotLeft + i * cellW - scrollX;
				gc.fillRect(x, y, Math.max(1.0, cellW + 0.35), rowH);
			}
		}

		for (int i = firstVis; i <= lastVis; i++) {
			double ratio = Math.min(1.0, buckets.get(i).avgReadyCount() / peakReady);
			gc.setFill(readyPressureColor(ratio, darkMode));
			gc.fillRect(plotLeft + i * cellW - scrollX, readyY, Math.max(1.0, cellW + 0.35), rowH);
		}

		for (int i = firstVis; i <= lastVis; i++) {
			double ratio = Math.min(1.0, buckets.get(i).avgBlockedCount() / peakBlocked);
			gc.setFill(blockedContentionColor(ratio, darkMode));
			gc.fillRect(plotLeft + i * cellW - scrollX, blockedY, Math.max(1.0, cellW + 0.35), rowH);
		}

		Color emptyCell = darkMode ? Color.web("#252526") : Color.web("#f1f5f9");
		for (int i = firstVis; i <= lastVis; i++) {
			GanttHeatmapBucket b = buckets.get(i);
			Color c = emptyCell;
			if (b.deadlockPresent()) {
				c = Color.web("#dc2626");
			} else if (b.deadlineMissTicks() > 0) {
				c = Color.web("#ea580c");
			} else if (b.boostFraction() > 0.0) {
				c = Color.web("#9333ea", 0.35 + 0.65 * b.boostFraction());
			}
			gc.setFill(c);
			gc.fillRect(plotLeft + i * cellW - scrollX, alertY, Math.max(1.0, cellW + 0.35), rowH);
		}

		if (hoveredBucket >= 0 && hoveredBucket < buckets.size()) {
			double hx = plotLeft + hoveredBucket * cellW - scrollX;
			gc.setStroke(darkMode ? Color.web("#f8fafc", 0.85) : Color.web("#0f172a", 0.85));
			gc.setLineWidth(1.4);
			gc.strokeRect(hx, startY - 1, Math.max(2.0, cellW), usedH + 2);
		}

		if (totalTicks > 0 && currentTick >= 0) {
			double frac = Math.max(0.0, Math.min(1.0, (double) currentTick / totalTicks));
			double cx = plotLeft + frac * effectiveContentW - scrollX;
			gc.setStroke(Color.web("#ef4444"));
			gc.setLineWidth(1.6);
			gc.strokeLine(cx, startY - 2, cx, startY + usedH + 2);
		}

		gc.restore();

		// Draw crisp borders around each strip in the viewport
		gc.setStroke(gridColor);
		gc.setLineWidth(0.6);
		for (int c = 0; c < cores; c++) {
			gc.strokeRect(plotLeft, startY + c * (rowH + rowGap), plotW, rowH);
		}
		gc.strokeRect(plotLeft, readyY, plotW, rowH);
		gc.strokeRect(plotLeft, blockedY, plotW, rowH);
		gc.strokeRect(plotLeft, alertY, plotW, rowH);

		// Plain numeric X-axis labels (consistent with By Process / By Core views)
		drawAxis(gc, plotLeft, plotW, effectiveContentW, scrollX, startY + usedH + 4, totalTicks, mutedColor, gridColor);
	}

	private static void drawLegend(
			GraphicsContext gc, double plotLeft, double plotW, Color textColor, Color mutedColor, boolean darkMode) {
		gc.setFont(Font.font("SansSerif", FontWeight.SEMI_BOLD, 10.5));
		gc.setFill(mutedColor);
		double x = plotLeft;
		double y = 15.0;
		gc.fillText("CPU:", x, y);
		x += 30;
		int swatches = 6;
		for (int i = 0; i < swatches; i++) {
			double u = i / (double) (swatches - 1);
			gc.setFill(cpuUtilizationColor(u, darkMode));
			gc.fillRect(x + i * 11, 6, 10, 10);
		}
		x += swatches * 11 + 6;
		gc.setFill(mutedColor);
		gc.fillText("0\u2013100%", x, y);
		x += 48;

		if (x + 230 < plotLeft + plotW) {
			gc.setFill(readyPressureColor(0.8, darkMode));
			gc.fillRect(x, 6, 10, 10);
			gc.setFill(mutedColor);
			gc.fillText("Ready", x + 14, y);
			x += 58;

			gc.setFill(blockedContentionColor(0.8, darkMode));
			gc.fillRect(x, 6, 10, 10);
			gc.setFill(mutedColor);
			gc.fillText("Blocked", x + 14, y);
			x += 66;

			gc.setFill(Color.web("#9333ea"));
			gc.fillRect(x, 6, 8, 10);
			gc.setFill(Color.web("#ea580c"));
			gc.fillRect(x + 9, 6, 8, 10);
			gc.setFill(Color.web("#dc2626"));
			gc.fillRect(x + 18, 6, 8, 10);
			gc.setFill(textColor);
			gc.fillText("Boost / Miss / Deadlock", x + 30, y);
		}
	}

	private static void drawAxis(
			GraphicsContext gc,
			double plotLeft,
			double plotW,
			double contentW,
			double scrollX,
			double axisY,
			int totalTicks,
			Color axisColor,
			Color gridColor) {
		gc.setStroke(gridColor);
		gc.setLineWidth(1.0);
		gc.strokeLine(plotLeft, axisY, plotLeft + plotW, axisY);

		int marks = Math.max(2, Math.min(10, (int) (plotW / 85.0)));
		gc.setFont(Font.font("SansSerif", 10.5));
		gc.setFill(axisColor);
		for (int m = 0; m <= marks; m++) {
			double viewFrac = m / (double) marks;
			double tx = plotLeft + viewFrac * plotW;
			double contentFrac = Math.max(0.0, Math.min(1.0, (scrollX + viewFrac * plotW) / contentW));
			int tickVal = (int) Math.round(contentFrac * Math.max(0, totalTicks - 1));
			gc.strokeLine(tx, axisY, tx, axisY + 4);
			String lbl = String.valueOf(tickVal);
			double offset = (m == marks) ? -Math.max(20, lbl.length() * 6.0) : (m == 0 ? 0 : -12);
			gc.fillText(lbl, tx + offset, axisY + 15);
		}
	}

	static Color cpuUtilizationColor(double u, boolean darkMode) {
		double clamped = Math.max(0.0, Math.min(1.0, u));
		if (clamped <= 0.001) {
			return darkMode ? Color.web("#252526") : Color.web("#f1f5f9");
		}
		if (clamped < 0.5) {
			double t = clamped / 0.5;
			Color low = darkMode ? Color.web("#0f4c5c") : Color.web("#bae6fd");
			Color mid = darkMode ? Color.web("#10b981") : Color.web("#14b8a6");
			return low.interpolate(mid, t);
		}
		double t = (clamped - 0.5) / 0.5;
		Color mid = darkMode ? Color.web("#10b981") : Color.web("#14b8a6");
		Color high = darkMode ? Color.web("#f59e0b") : Color.web("#0284c7");
		return mid.interpolate(high, t);
	}

	static Color readyPressureColor(double ratio, boolean darkMode) {
		double clamped = Math.max(0.0, Math.min(1.0, ratio));
		if (clamped <= 0.001) {
			return darkMode ? Color.web("#252526") : Color.web("#f1f5f9");
		}
		Color low = darkMode ? Color.web("#312e81") : Color.web("#e0e7ff");
		Color high = darkMode ? Color.web("#818cf8") : Color.web("#4f46e5");
		return low.interpolate(high, clamped);
	}

	static Color blockedContentionColor(double ratio, boolean darkMode) {
		double clamped = Math.max(0.0, Math.min(1.0, ratio));
		if (clamped <= 0.001) {
			return darkMode ? Color.web("#252526") : Color.web("#f1f5f9");
		}
		Color low = darkMode ? Color.web("#78350f") : Color.web("#fef3c7");
		Color high = darkMode ? Color.web("#fb923c") : Color.web("#d97706");
		return low.interpolate(high, clamped);
	}
}
