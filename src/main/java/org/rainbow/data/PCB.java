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
 * File: PCB.java
 * Package: org.rainbow.data
 * Author: Michele Perin, Piero Dalle Pezze
 * Date: 31/01/2006
 * Version: 1.2
 * 
 * Modifies:
 * v.1.2 (31/01/2007): English translation. Java6 compatible. (Piero Dalle Pezze)
 * v.1.1 (01/02/2006): Class codify.
 * v.1.0 (31/01/2006): Class documentation.
 */

package org.rainbow.data;

import java.util.*;

/**
 * This class represents a process control block (PCB), that stores all dynamic
 * data of a process.
 * 
 * @author Michele Perin
 * @author Piero Dalle Pezze
 * @version 1.2
 */
public class PCB {

	/**
	 * The refered process.
	 */
	private SimulatedProcess process;

	/**
	 * It returns the process associated to this PCB.
	 * 
	 * @return the process associated to this PCB.
	 */
	public SimulatedProcess getSimulatedProcess() {
		return process;
	}

	/**
	 * The actual executed time of the process.
	 */
	private int executedTime = 0;

	/**
	 * It returns the executed time of the process.
	 * 
	 * @return the executed time of the process.
	 */
	public int getExecutedTime() {
		return executedTime;
	}

	/**
	 * The execution remaining time of the process.
	 */
	private int remainingTime;

	/**
	 * It returns the execution remaining time of the process.
	 * 
	 * @return the execution remainig time of the process. If the process has
	 *         finished its execution, it returns 0.
	 */
	public int getRemainingTime() {
		return remainingTime;
	}

	/**
	 * It increases the time executed by the process of a value specified in
	 * time variable.
	 * 
	 * @param time
	 *            the value to increase.
	 */
	public void increaseExecutedTime(int time) {
		executedTime = executedTime + time;
		remainingTime = remainingTime - time;
		/*
		 * It decreases the remaining time of the access to the resources used
		 * by the process.
		 */
		for (int i = 0; i < usedResources.size(); i++) {
			(usedResources.get(i)).decreaseRemainingTime(time);
		}
	}

	/**
	 * It creates an instance of PCB.
	 * 
	 * @param process
	 *            The process associates to this PCB.
	 */
	public PCB(SimulatedProcess process) {
		this.process = process;
		remainingTime = process.getExecutionTime();
		activePriority = process.getInitialPriority();
		schedulingClass = process.getSchedulingClass();
	}

	/**
	 * The next resource requested.
	 */
	private Resource resource = null;

	/**
	 * It store the access duration to the above resource.
	 */
	private Integer accessDuration = null;

	/** Lock acquisition mode for the next requested resource. */
	private AccessMode accessMode = AccessMode.EXCLUSIVE;

	/** Scaled virtual runtime for Linux CFS / EEVDF scheduling. */
	private long virtualRuntime = 0L;

	/** Virtual deadline used by Linux EEVDF scheduling. */
	private long virtualDeadline = 0L;

	/** Effective scheduling class resolved for this PCB. */
	private SchedulingClass schedulingClass = SchedulingClass.AUTO;

	/**
	 * A list of dynamic uses of resources wanted.
	 */
	private LinkedList<UseResource> usedResources = new LinkedList<UseResource>();

	/**
	 * It returns the list of the resource actually used by the process.
	 * 
	 * @return a stack of resources currently used by the process.
	 */
	public LinkedList<Resource> getUsedResources() {
		LinkedList<Resource> resourcesStack = new LinkedList<Resource>();
		/*
		 * Extract and add only the Resource.
		 */
		for (int i = 0; i < usedResources.size(); i++) {
			resourcesStack.push(usedResources.get(i).getResource());
		}
		return resourcesStack;
	}

	/**
	 * This store the next resource that the process need to access.
	 */
	private int nextRequest = 0;

	/**
	 * It returns the reference to the next resource at a point of the process
	 * execution. If there is not any resource, it returns null.
	 * 
	 * @return the next resource if it exists. null otherwise.
	 */
	public Resource getResource() {
		if (resource != null) {
			return resource;
		}
		/*
		 * I get the next access (nextRequest mantain this value) I control if
		 * now is the time to access to that resource.
		 */
		ArrayList<Access> accessesList = process.getAccessesList();
		if (nextRequest < accessesList.size()
				&& (accessesList.get(nextRequest)).getRequestTime() == executedTime) {
			Access access = accessesList.get(nextRequest);
			resource = access.getResource();
			accessDuration = Integer.valueOf(access.getDuration());
			accessMode = access.getMode();
			return resource;
		}
		/* No next request */
		return null;
	}

	/**
	 * Returns the lock acquisition mode ({@link AccessMode#SHARED} or {@link AccessMode#EXCLUSIVE})
	 * for the resource currently being requested by this process.
	 *
	 * @return pending request access mode
	 */
	public AccessMode getPendingAccessMode() {
		if (resource != null) {
			return accessMode != null ? accessMode : AccessMode.EXCLUSIVE;
		}
		ArrayList<Access> accessesList = process.getAccessesList();
		if (nextRequest < accessesList.size()) {
			return accessesList.get(nextRequest).getMode();
		}
		return AccessMode.EXCLUSIVE;
	}

	/**
	 * Returns active {@link UseResource} entries currently held by this process.
	 *
	 * @return snapshot list of active resource uses
	 */
	public List<UseResource> getActiveResourceUses() {
		return new ArrayList<UseResource>(usedResources);
	}

	/**
	 * Signal to the PCB that the resource is given to the process.
	 */
	public void markResourceAttributed() {
		if (resource != null && accessDuration != null) {
			usedResources.add(new UseResource(resource, accessDuration.intValue(), accessMode));
		}
		resource = null;
		accessDuration = null;
		accessMode = AccessMode.EXCLUSIVE;
		nextRequest++;
	}

	/**
	 * Rolls back all currently held non-preemptive resources for Wait-Die deadlock prevention,
	 * rewinding this process's execution checkpoint and access cursor to the earliest rolled-back
	 * lock acquisition so it can cleanly re-acquire its locks after waiting.
	 *
	 * @return list of released non-preemptive resources (empty if none were held)
	 */
	public List<Resource> rollbackHeldNonPreemptiveResources() {
		List<Resource> held = new ArrayList<Resource>();
		for (UseResource u : usedResources) {
			if (u.getResource() instanceof NoPreemptiveResource) {
				held.add(u.getResource());
			}
		}
		if (held.isEmpty()) {
			return held;
		}
		ArrayList<Access> accessesList = process.getAccessesList();
		int minIdx = nextRequest;
		int rollbackTime = executedTime;
		for (int i = 0; i < Math.min(nextRequest, accessesList.size()); i++) {
			Access acc = accessesList.get(i);
			if (acc != null && held.contains(acc.getResource())
					&& acc.getRequestTime() + acc.getDuration() > executedTime) {
				if (acc.getRequestTime() < rollbackTime || i < minIdx) {
					rollbackTime = Math.min(rollbackTime, acc.getRequestTime());
					minIdx = Math.min(minIdx, i);
				}
			}
		}
		if (minIdx >= accessesList.size()) {
			minIdx = 0;
			rollbackTime = 0;
		}
		usedResources.removeIf(u -> u.getResource() instanceof NoPreemptiveResource);
		executedTime = Math.max(0, rollbackTime);
		remainingTime = Math.max(1, process.getExecutionTime() - executedTime);
		nextRequest = Math.max(0, minIdx);
		resource = null;
		accessDuration = null;
		accessMode = AccessMode.EXCLUSIVE;
		return held;
	}

	/**
	 * It returns the resources that is released.
	 * 
	 * @return a stack of resources.
	 */
	public Resource getReleasedResource() {
		Resource r = null;
		boolean found = false;
		// Extract the resource with remainingTime = 0
		for (int i = 0; i < usedResources.size() && !found; i++) {
			if (usedResources.get(i).getRemainingTime() == 0) {
				r = usedResources.remove(i).getResource();
				found = true;
			}
		}
		return r;
	}

	/**
	 * It returns the stack of the preemptive resources.
	 * 
	 * @return a stack of resources.
	 */
	public LinkedList<Resource> getPreemptiveResources() {
		LinkedList<Resource> preemptiveResourcesStack = new LinkedList<Resource>();
		for (int i = 0; i < usedResources.size(); i++) {
			if (usedResources.get(i).getResource() instanceof PreemptiveResource) {
				preemptiveResourcesStack.push(usedResources.get(i)
						.getResource());
			}
		}
		return preemptiveResourcesStack;
	}

	/**
	 * It returns true if they are associated to processes having the same id,
	 * false otherwise.
	 * 
	 * @param pcb
	 *            the second pcb.
	 * @return true if they are associated to processes having the same id,
	 *         false otherwise.
	 */
	public boolean equals(Object pcb) {
		if (pcb instanceof PCB) {
			PCB pcb1 = (PCB) pcb;
			return Objects.equals(process, pcb1.process);
		}
		return false;
	}

	@Override
	public int hashCode() {
		return Objects.hashCode(process);
	}

	/**
	 * It returns the time of the next access request.
	 * 
	 * @return the time of the next access request. -1 if there are no requests.
	 */
	public int nextRequestTime() {
		ArrayList<Access> accessesList = process.getAccessesList();
		if (nextRequest < accessesList.size()) {
			return accessesList.get(nextRequest).getRequestTime()
					- executedTime;
		}
		return -1;
	}

	/**
	 * It returns the time of the first resource release.
	 * 
	 * @return the time of the first resource release, if exists. -1 otherwise.
	 */
	public int firstReleaseTime() {
		int tr;
		/*
		 * I search the minimum remaining time of access to the used resources.
		 */
		if (usedResources.size() != 0) {
			tr = usedResources.get(0).getRemainingTime();
			// searching
			for (int i = 1; i < this.usedResources.size(); i++) {
				int temp = usedResources.get(i).getRemainingTime();
				if (temp < tr)
					tr = temp;
			}
		} else
			tr = -1; // no attribuited resource
		return tr;
	}

	/**
	 * The active priority of the process.
	 */
	private int activePriority;

	/**
	 * It returns the active priority of the process.
	 * 
	 * @return The active priority of the process.
	 */
	public int getActivePriority() {
		return activePriority;
	}

	/**
	 * It sets a new priority to the process. This is the method to invoke when
	 * you want to change the priority of the process.
	 * 
	 * @param priority
	 *            The new priority of the process.
	 */
	public void setActivePriority(int priority) {
		activePriority = priority;
	}

	/**
	 * Returns accumulated scaled virtual runtime used by Linux CFS / EEVDF policies.
	 *
	 * @return virtual runtime in scaled ticks
	 */
	public long getVirtualRuntime() {
		return virtualRuntime;
	}

	/**
	 * Sets accumulated scaled virtual runtime.
	 *
	 * @param virtualRuntime updated virtual runtime
	 */
	public void setVirtualRuntime(long virtualRuntime) {
		this.virtualRuntime = Math.max(0L, virtualRuntime);
	}

	/**
	 * Increments virtual runtime by {@code delta}.
	 *
	 * @param delta positive virtual runtime increment
	 */
	public void addVirtualRuntime(long delta) {
		if (delta > 0L) {
			this.virtualRuntime += delta;
		}
	}

	/**
	 * Returns current virtual deadline for Linux EEVDF scheduling.
	 *
	 * @return virtual deadline in scaled ticks
	 */
	public long getVirtualDeadline() {
		return virtualDeadline;
	}

	/**
	 * Sets current virtual deadline for Linux EEVDF scheduling.
	 *
	 * @param virtualDeadline virtual deadline in scaled ticks
	 */
	public void setVirtualDeadline(long virtualDeadline) {
		this.virtualDeadline = virtualDeadline;
	}

	/**
	 * Returns the Linux scheduling class attached to this PCB.
	 *
	 * @return scheduling class
	 */
	public SchedulingClass getSchedulingClass() {
		return schedulingClass != null ? schedulingClass : SchedulingClass.AUTO;
	}

	/** Last 0-based CPU core this PCB ran on ({@code -1} before first dispatch). */
	private int lastCore = -1;

	/** Accumulated CPU usage counter for macOS XNU Mach timeshare decay. */
	private int cpuUsage = 0;

	/** Simulation tick when this PCB entered the ready queue (for starvation / wait-decay tracking). */
	private int readySinceTick = -1;

	/**
	 * Returns the last 0-based CPU core index executed by this process ({@code -1} if never run).
	 *
	 * @return last executed core index or {@code -1}
	 */
	public int getLastCore() {
		return lastCore;
	}

	/**
	 * Records the 0-based CPU core index on which this process most recently executed.
	 *
	 * @param lastCore executed 0-based core index
	 */
	public void setLastCore(int lastCore) {
		this.lastCore = lastCore;
	}

	/**
	 * Returns the accumulated CPU usage counter used by macOS XNU Mach timeshare decay.
	 *
	 * @return non-negative CPU usage counter
	 */
	public int getCpuUsage() {
		return cpuUsage;
	}

	/**
	 * Updates the accumulated CPU usage counter (clamped to {@code >= 0}).
	 *
	 * @param cpuUsage updated CPU usage value
	 */
	public void setCpuUsage(int cpuUsage) {
		this.cpuUsage = Math.max(0, cpuUsage);
	}

	/**
	 * Returns the simulation tick at which this process last entered the ready queue ({@code -1} if unset).
	 *
	 * @return ready-queue entry tick or {@code -1}
	 */
	public int getReadySinceTick() {
		return readySinceTick;
	}

	/**
	 * Records the simulation tick at which this process entered the ready queue.
	 *
	 * @param readySinceTick simulation tick
	 */
	public void setReadySinceTick(int readySinceTick) {
		this.readySinceTick = readySinceTick;
	}

}
