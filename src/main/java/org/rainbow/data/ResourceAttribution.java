/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006. E-mail: piero.dallepezze@gmail.com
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
 *
 *
 * File: ResourceAttribution.java
 * Package: org.rainbow.data
 * Author: Piero Dalle Pezze
 * Date: 04/02/2006
 * Version: 1.3
 */
package org.rainbow.data;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Immutable snapshot relation between a {@link Resource} and the ordered list of
 * {@link SimulatedProcess} instances holding or waiting on it, together with
 * per-process lock acquisition modes.
 *
 * @author Piero Dalle Pezze
 * @version 1.3
 */
public class ResourceAttribution {

	/**
	 * Unmodifiable list of processes holding or waiting on {@link #resource}.
	 */
	private final List<SimulatedProcess> processList;

	/**
	 * The resource associated with {@link #processList}.
	 */
	private final Resource resource;

	/** Unmodifiable parallel lock modes aligned with {@link #processList}. */
	private final List<AccessMode> accessModes;

	/**
	 * Creates a resource-process attribution snapshot defaulting all lock modes to exclusive.
	 *
	 * @param resource    contended or held resource
	 * @param processList processes holding or waiting on {@code resource}
	 */
	public ResourceAttribution(Resource resource, List<SimulatedProcess> processList) {
		this(resource, processList, Collections.emptyList());
	}

	/**
	 * Creates a resource-process attribution snapshot including per-process lock acquisition modes.
	 *
	 * @param resource    contended or held resource
	 * @param processList processes holding or waiting on {@code resource}
	 * @param accessModes acquisition modes aligned with {@code processList}
	 */
	public ResourceAttribution(Resource resource, List<SimulatedProcess> processList,
			List<AccessMode> accessModes) {
		this.resource = resource;
		this.processList = (processList != null && !processList.isEmpty())
				? Collections.unmodifiableList(new ArrayList<SimulatedProcess>(processList))
				: Collections.emptyList();
		this.accessModes = (accessModes != null && !accessModes.isEmpty())
				? Collections.unmodifiableList(new ArrayList<AccessMode>(accessModes))
				: Collections.emptyList();
	}

	/**
	 * Returns the acquisition mode for the process at {@code index}, defaulting to {@link AccessMode#EXCLUSIVE}.
	 *
	 * @param index index into {@link #getProcessList()}
	 * @return lock acquisition mode
	 */
	public AccessMode getModeAt(int index) {
		if (index >= 0 && index < accessModes.size() && accessModes.get(index) != null) {
			return accessModes.get(index);
		}
		return AccessMode.EXCLUSIVE;
	}

	/**
	 * Returns the unmodifiable list of lock acquisition modes aligned with {@link #getProcessList()}.
	 *
	 * @return unmodifiable list of acquisition modes (never {@code null})
	 */
	public List<AccessMode> getAccessModes() {
		return accessModes;
	}

	/**
	 * Returns the unmodifiable list of processes associated with this resource.
	 *
	 * @return unmodifiable list of processes (never {@code null})
	 */
	public List<SimulatedProcess> getProcessList() {
		return processList;
	}

	/**
	 * Returns the associated resource.
	 *
	 * @return the resource
	 */
	public Resource getResource() {
		return resource;
	}
}
