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

import org.rainbow.data.AccessMode;
import org.rainbow.data.Resource;
import org.rainbow.data.SimulatedProcess;

/**
 * Mutable row model pairing a {@link SimulatedProcess} with one {@link Resource}
 * access request inside {@link ConfigurationDialog}.
 */
public final class ConfigurationAccessEntry {

	SimulatedProcess process;
	Resource resource;
	int requestTime;
	int duration;
	AccessMode mode;

	ConfigurationAccessEntry(SimulatedProcess process, Resource resource, int requestTime, int duration, AccessMode mode) {
		this.process = process;
		this.resource = resource;
		this.requestTime = requestTime;
		this.duration = duration;
		this.mode = (mode != null) ? mode : AccessMode.EXCLUSIVE;
	}
}
