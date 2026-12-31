/*
 * Rainbow - A simulator for process scheduling algorithms
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */
package org.rainbow.fx.util;

import javafx.scene.paint.Color;

/**
 * Generates distinct, readable colors for processes in charts and diagrams,
 * supporting both the default high-contrast palette and an Okabe-Ito
 * colorblind-safe palette.
 */
public final class ProcessColorPalette {

	private static final Color[] DEFAULT_PALETTE = {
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

	private static final Color[] OKABE_ITO_PALETTE = {
			Color.web("#0072b2"),
			Color.web("#e69f00"),
			Color.web("#009e73"),
			Color.web("#cc79a7"),
			Color.web("#56b4e9"),
			Color.web("#d55e00"),
			Color.web("#332288"),
			Color.web("#117733"),
			Color.web("#882255"),
			Color.web("#999933")
	};

	private static volatile boolean colorblindMode = false;

	private ProcessColorPalette() {
	}

	/**
	 * Enables or disables the Okabe-Ito colorblind-safe process palette.
	 *
	 * @param enabled {@code true} to use colorblind-safe colors
	 */
	public static void setColorblindMode(boolean enabled) {
		colorblindMode = enabled;
	}

	/**
	 * Returns whether the Okabe-Ito colorblind-safe palette is active.
	 *
	 * @return {@code true} when colorblind-safe mode is active
	 */
	public static boolean isColorblindMode() {
		return colorblindMode;
	}

	/**
	 * Returns a deterministic high-contrast color for the specified process index.
	 *
	 * @param zeroBasedIndex process index in the configuration ({@code < 0} yields gray)
	 * @param totalCount     total number of configured processes (used for HSB spread beyond base palette)
	 * @return resolved JavaFX {@link Color}
	 */
	public static Color colorForIndex(int zeroBasedIndex, int totalCount) {
		if (zeroBasedIndex < 0) {
			return Color.GRAY;
		}
		Color[] active = colorblindMode ? OKABE_ITO_PALETTE : DEFAULT_PALETTE;
		if (zeroBasedIndex < active.length) {
			return active[zeroBasedIndex];
		}
		double hue = (360.0 * zeroBasedIndex) / Math.max(1, totalCount);
		return Color.hsb(hue, colorblindMode ? 0.65 : 0.72, 0.82);
	}
}
