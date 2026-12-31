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

import java.util.function.Supplier;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.StringBinding;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.Property;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.scene.control.Tooltip;
import javafx.util.Duration;

/**
 * Reactive localization helper binding JavaFX text properties to {@link org.rainbow.language.Language}
 * lookups without tearing down or rebuilding windows or dock layouts.
 */
public final class I18n {

	private static final IntegerProperty LOCALE_EPOCH = new SimpleIntegerProperty(0);

	private I18n() {
	}

	/**
	 * Creates a reactive {@link StringBinding} recomputed whenever {@link #refresh()} is called.
	 *
	 * @param supplier translation lookup supplier
	 * @return live string binding
	 */
	public static StringBinding createBinding(Supplier<String> supplier) {
		return Bindings.createStringBinding(supplier::get, LOCALE_EPOCH);
	}

	/**
	 * Binds any JavaFX {@link Property}{@code <String>} (such as label, menu, column,
	 * or axis title properties) to a dynamic {@code Language} lookup.
	 *
	 * @param property target string property
	 * @param supplier translation lookup supplier
	 */
	public static void bind(Property<String> property, Supplier<String> supplier) {
		if (property != null && supplier != null) {
			property.bind(createBinding(supplier));
		}
	}

	/**
	 * Configures a {@link Tooltip} so it stays visible indefinitely until the pointer moves away
	 * instead of auto-dismissing after JavaFX's default 5-second timeout.
	 *
	 * @param tt tooltip to configure
	 * @return the configured {@link Tooltip}
	 */
	public static Tooltip configureTooltip(Tooltip tt) {
		if (tt != null) {
			tt.setShowDelay(Duration.millis(220));
			tt.setShowDuration(Duration.INDEFINITE);
			tt.setHideDelay(Duration.millis(80));
			tt.setWrapText(true);
			tt.setMaxWidth(460);
		}
		return tt;
	}

	/**
	 * Creates a static {@link Tooltip} configured to remain visible until the mouse moves away.
	 *
	 * @param text tooltip text
	 * @return configured {@link Tooltip}
	 */
	public static Tooltip tooltip(String text) {
		return configureTooltip(new Tooltip(text));
	}

	/**
	 * Creates a {@link Tooltip} whose text updates reactively when the language changes
	 * and stays visible until the mouse moves away.
	 *
	 * @param supplier translation lookup supplier
	 * @return bound {@link Tooltip}
	 */
	public static Tooltip tooltip(Supplier<String> supplier) {
		Tooltip tt = configureTooltip(new Tooltip());
		bind(tt.textProperty(), supplier);
		return tt;
	}

	/**
	 * Signals all reactive UI bindings to re-evaluate after a language change.
	 */
	public static void refresh() {
		LOCALE_EPOCH.set(LOCALE_EPOCH.get() + 1);
	}
}
