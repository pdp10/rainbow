/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006. E-mail: piero.dallepezze@gmail.com
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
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
 */
package org.rainbow.scheduler;

import java.util.*;
import org.rainbow.data.*;
import org.rainbow.simulation.*;

/**
 * Discrete-event scheduler managing process activation, resource requests,
 * resource releases, and process termination.
 *
 * @author Piero Dalle Pezze
 */
public class RainbowScheduler extends Scheduler {

	protected int[] eventTable = new int[4];

	protected static final int EVENT_ACTIVATE_PROCESS = 0;
	protected static final int EVENT_REQUEST_RESOURCE = 1;
	protected static final int EVENT_RELEASE_RESOURCE = 2;
	protected static final int EVENT_TERMINATE_PROCESS = 3;

	protected int nextEventTime = 0;

	class ProcessDispatcher implements ProcessDispatcherInterface {

		@Override
		public State increaseSchedulerTime(int time) {
			if (time < 1 || time > nextEventTime) {
				time = 1;
			}
			currentPcb.increaseExecutedTime(time);
			State state = computeState(time);
			currentTime += time;
			for (int i = 0; i < eventTable.length; i++) {
				if (eventTable[i] > 0) {
					eventTable[i] -= time;
				}
			}
			return state;
		}

		@Override
		public PCB getCurrentPcb() {
			return currentPcb;
		}

		@Override
		public int getCurrentTime() {
			return currentTime;
		}

		@Override
		public HashMap<Integer, PCB> getPcbTable() {
			return pcbTable;
		}

		@Override
		public void preemptCurrentPcb() {
			resetProcessEvents();
			currentPcb = null;
		}

		@Override
		public void removeCurrentPcb() {
			if (eventTable[EVENT_TERMINATE_PROCESS] == 0) {
				handleProcessTerminationEvent();
			}
			if (eventTable[EVENT_RELEASE_RESOURCE] == 0) {
				releaseResource(currentPcb);
			}
			resetProcessEvents();
			currentPcb = null;
		}
	}

	public RainbowScheduler(Configuration configuration) {
		super(configuration);
		resetProcessEvents();
		if (createdProcesses.size() > 0) {
			eventTable[EVENT_ACTIVATE_PROCESS] = createdProcesses.getFirst().getActivationTime();
		} else {
			eventTable[EVENT_ACTIVATE_PROCESS] = -1;
		}
		setProcessDispatcherInterface(new ProcessDispatcher());
	}

	protected void resetProcessEvents() {
		eventTable[EVENT_REQUEST_RESOURCE] = -1;
		eventTable[EVENT_RELEASE_RESOURCE] = -1;
		eventTable[EVENT_TERMINATE_PROCESS] = -1;
	}

	protected void setProcessEvents() {
		eventTable[EVENT_REQUEST_RESOURCE] = currentPcb.nextRequestTime();
		eventTable[EVENT_RELEASE_RESOURCE] = currentPcb.firstReleaseTime();
		eventTable[EVENT_TERMINATE_PROCESS] = currentPcb.getRemainingTime();
	}

	protected int nextEventTime() {
		eventTable[EVENT_REQUEST_RESOURCE] = currentPcb.nextRequestTime();
		eventTable[EVENT_RELEASE_RESOURCE] = currentPcb.firstReleaseTime();
		eventTable[EVENT_TERMINATE_PROCESS] = currentPcb.getRemainingTime();
		int min = eventTable[EVENT_TERMINATE_PROCESS];
		for (int i = 0; i < eventTable.length - 1; i++) {
			if (eventTable[i] > 0 && eventTable[i] < min) {
				min = eventTable[i];
			}
		}
		return min;
	}

	protected void activate() {
		while (eventTable[EVENT_ACTIVATE_PROCESS] == 0) {
			SimulatedProcess process = createdProcesses.removeFirst();
			PCB newPcb = new PCB(process);
			pcbTable.put(process.getId(), newPcb);
			schedulingPolicy.insert(newPcb);

			if (createdProcesses.size() > 0) {
				eventTable[EVENT_ACTIVATE_PROCESS] =
						createdProcesses.getFirst().getActivationTime() - currentTime;
			} else {
				eventTable[EVENT_ACTIVATE_PROCESS] = -1;
			}
		}
	}

	protected void increaseCurrentTime() {
		currentTime++;
		if (eventTable[EVENT_ACTIVATE_PROCESS] > 0) {
			eventTable[EVENT_ACTIVATE_PROCESS]--;
		}
	}

	protected void increaseCurrentTime(int time) {
		currentTime += time;
		if (eventTable[EVENT_ACTIVATE_PROCESS] > 0) {
			eventTable[EVENT_ACTIVATE_PROCESS] -= time;
		}
	}

	protected void handleProcessActivationEvent(LinkedList<State> history) {
		if (schedulingPolicy.size() == 0 && currentPcb == null
				&& eventTable[EVENT_ACTIVATE_PROCESS] > 0) {
			int idleDuration = eventTable[EVENT_ACTIVATE_PROCESS];
			increaseCurrentTime(idleDuration);
			history.add(computeState(idleDuration));
		}
		if (eventTable[EVENT_ACTIVATE_PROCESS] == 0) {
			activate();
		}
	}

	protected void handleProcessExtractionEvent() {
		if (currentPcb == null) {
			currentPcb = schedulingPolicy.extract();
			if (currentPcb == null) {
				return;
			}
			LinkedList<Resource> preemptiveResources = currentPcb.getPreemptiveResources();
			if (preemptiveResources != null) {
				while (!preemptiveResources.isEmpty()) {
					attributePreemptiveResource(preemptiveResources.pop());
				}
			}
			setProcessEvents();
		}
		if (eventTable[EVENT_REQUEST_RESOURCE] == 0) {
			Resource resource = currentPcb.getResource();
			if (resource == null) {
				eventTable[EVENT_REQUEST_RESOURCE] = -1;
			} else if (allocate(resource)) {
				eventTable[EVENT_REQUEST_RESOURCE] = currentPcb.nextRequestTime();
			} else {
				assignment.get(resource).insert(new Request(currentPcb));
				currentPcb = null;
				resetProcessEvents();
			}
		}
	}

	protected void handleSchedulerAdvancementEvent(LinkedList<State> history) {
		if (currentPcb != null) {
			nextEventTime = nextEventTime();
			history.add(schedulingPolicy.execute(nextEventTime));
		} else {
			increaseCurrentTime();
			history.add(computeState(1));
		}
	}

	protected void handleProcessTerminationEvent() {
		if (eventTable[EVENT_TERMINATE_PROCESS] == 0) {
			PCB terminated = currentPcb;
			currentPcb = null;
			resetProcessEvents();
			releaseAllResources(terminated);
			pcbTable.remove(terminated.getSimulatedProcess().getId());
			terminatedProcesses.add(terminated.getSimulatedProcess());
		}
	}

	protected void handleResourceReleaseEvent() {
		if (eventTable[EVENT_RELEASE_RESOURCE] == 0) {
			eventTable[EVENT_RELEASE_RESOURCE] = currentPcb.firstReleaseTime();
			releaseResource(currentPcb);
		}
	}

	@Override
	public LinkedList<State> run() {
		LinkedList<State> history = new LinkedList<State>();
		while (schedulingPolicy.size() > 0 || eventTable[EVENT_ACTIVATE_PROCESS] > -1
				|| currentPcb != null) {
			handleProcessActivationEvent(history);
			handleProcessExtractionEvent();
			handleSchedulerAdvancementEvent(history);
			handleProcessTerminationEvent();
			handleResourceReleaseEvent();
		}
		State finalState = computeState(1);
		if (pcbTable.size() > 0) {
			finalState.setDeadlock(true);
		}
		history.add(finalState);
		return history;
	}
}
