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
package org.rainbow.fx.dialogs;

import java.util.function.Supplier;
import org.rainbow.data.Configuration;

/**
 * Interactive case-study lesson definition presented inside {@link GuidedLabsDialog}.
 */
record GuidedLabLesson(
		String title,
		String subtitle,
		String objective,
		String predictionPrompt,
		String answerExplanation,
		String baselineLabel,
		Supplier<Configuration> baselineFactory,
		String remedyLabel,
		Supplier<Configuration> remedyFactory,
		String takeaway) {
}
