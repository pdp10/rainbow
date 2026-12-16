package org.rainbow.fx;

import javafx.scene.paint.Color;

/**
 * Generates distinct, readable colors for processes in charts and diagrams.
 */
public final class ProcessColorPalette {

	private static final Color[] PALETTE = {
			Color.web("#2563eb"),
			Color.web("#059669"),
			Color.web("#d97706"),
			Color.web("#dc2626"),
			Color.web("#7c3aed"),
			Color.web("#0891b2"),
			Color.web("#db2777"),
			Color.web("#65a30d"),
			Color.web("#ea580c"),
			Color.web("#4f46e5")
	};

	private ProcessColorPalette() {
	}

	public static Color colorForIndex(int zeroBasedIndex, int totalCount) {
		if (zeroBasedIndex < 0) {
			return Color.GRAY;
		}
		if (zeroBasedIndex < PALETTE.length) {
			return PALETTE[zeroBasedIndex];
		}
		double hue = (360.0 * zeroBasedIndex) / Math.max(1, totalCount);
		return Color.hsb(hue, 0.72, 0.85);
	}
}
