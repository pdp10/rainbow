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
 * File: Scheduler.java
 * Package: org.rainbow.scheduler
 * Author: Piero Dalle Pezze
 * Date: 29/01/2006
 * Version: 1.4
 *
 * Modifies:
 * v1.6 (13/11/2014): Added iterators.
 * v1.5 (10/11/2014): Transformed into an abstract class to enable the extension of additional Schedulers
 *                    different from the default RainbowScheduler.
 * v1.4 (04/06/2007): Corrections in terminatePCBCurrent and removePCBCurrent.
                      It tests before the termination then the release of resources.
 * v1.3 (31/01/2007): English translation. Java6 compatible.
 * v1.2 (05/02/2006): Class testing.
 * v1.1 (30/01/2006): Class codify.
 * v1.0 (29/01/2006): Class documentation.
 */
package org.rainbow.scheduler;

import java.util.*;

import org.rainbow.config.RainbowConfig;
import org.rainbow.config.SystemBounds;
import org.rainbow.data.*;
import org.rainbow.scheduler.assignment.AssignmentPolicy;
import org.rainbow.scheduler.assignment.AssignmentPolicyType;

/**
 * Abstract discrete-event scheduler coordinating process activation, resource
 * requests, resource releases, and process termination across simulation ticks.
 * The core event categories are:
 * <ol>
 * <li>Process activation.</li>
 * <li>Request of a new resource.</li>
 * <li>Release of a resource.</li>
 * <li>Process termination.</li>
 * </ol>
 *
 * @author Piero Dalle Pezze
 */
public abstract class Scheduler {

	/**
	 * It maintains for each resource, its blocked processes.
	 */
	protected HashMap<Resource, AssignmentPolicy> assignment = null;

	/**
	 * It maintains for each resource, processes that can access it.
	 */
	protected HashMap<Resource, LinkedList<PCB>> currentAttribution = null;

	/**
	 * Sparse set of resources that may currently have one or more active holders.
	 * Lazily pruned during snapshot creation so {@link #createStateBuilder(int)} scales
	 * with actively held locks rather than total configured resources.
	 */
	protected final Set<Resource> activeHeldResources = new LinkedHashSet<>();

	/**
	 * Sparse set of non-preemptive resources that may currently have one or more blocked waiters.
	 * Lazily pruned during snapshot creation.
	 */
	protected final Set<Resource> activeBlockedResources = new LinkedHashSet<>();

	/** Structural-sharing cache of immutable held-resource attributions keyed by resource. */
	private final Map<Resource, ResourceAttribution> liveHeldAttrs = new LinkedHashMap<>();

	/** Resources whose held attribution changed since the previous state snapshot. */
	private final Set<Resource> dirtyHeldResources = new LinkedHashSet<>();

	/** Last immutable held-resource snapshot list (reused zero-copy when {@link #dirtyHeldResources} is empty). */
	private List<ResourceAttribution> cachedHeldSnapshot = List.of();

	/** Structural-sharing cache of immutable blocked-queue attributions keyed by resource. */
	private final Map<Resource, ResourceAttribution> liveBlockedAttrs = new LinkedHashMap<>();

	/** Resources whose blocked queue changed since the previous state snapshot. */
	private final Set<Resource> dirtyBlockedResources = new LinkedHashSet<>();

	/** Last immutable blocked-queue snapshot list (reused zero-copy when {@link #dirtyBlockedResources} is empty). */
	private List<ResourceAttribution> cachedBlockedSnapshot = List.of();

	/**
	 * The process that is executing at the current time.
	 */
	protected PCB currentPcb = null;

	/**
	 * The scheduling algorithm to use.
	 */
	protected SchedulingPolicy schedulingPolicy = null;

	/**
	 * The list of created processes sorted by activation time increasing. Next,
	 * they will be activated.
	 */
	protected LinkedList<SimulatedProcess> createdProcesses = null;

	/**
	 * The list of terminated processes.
	 */
	protected ArrayList<SimulatedProcess> terminatedProcesses;

	/** Append-only chunk table backing zero-copy {@link ImmutablePrefixList} terminated snapshots. */
	private Object[][] terminatedChunks = new Object[1][];

	/** Cached immutable terminated prefix snapshot reused across states when no new process terminated. */
	private List<SimulatedProcess> cachedTerminatedSnapshot = Collections.emptyList();

	/**
	 * The list of the available resources when this class is instanced.
	 */
	protected ArrayList<Resource> availableResources = null;

	/**
	 * The process table. Each entry is a pcb, so an activated process.
	 */
	protected HashMap<Integer, PCB> pcbTable = null;

	/**
	 * The current time. This is the representation of the CPU clock.
	 */
	protected int currentTime = 0;

	/** The effective configuration simulated by this scheduler instance. */
	protected final Configuration configuration;

	/** Configured single/SMP context-switch penalty in ticks ({@code 0} disables). */
	protected final int contextSwitchCost;

	/** Configured SMP cross-core migration penalty in ticks ({@code 0} disables). */
	protected final int migrationCost;

	/** Display name of the configured CPU scheduling policy. */
	protected final String schedulingPolicyName;

	/** Whether at least one configured process specifies an explicit deadline. */
	protected final boolean hasAnyExplicitDeadline;

	/**
	 * This interface must be implemented in a scheduler extending this
	 * scheduler.
	 */
	protected ProcessDispatcherInterface dispatcher = null;

	/**
	 * It creates a Scheduler instance.
	 *
	 * @param configuration
	 *            The user configuration.
	 */
	public Scheduler(Configuration configuration) {
		if (configuration == null) {
			throw new IllegalArgumentException("configuration must not be null");
		}

		this.configuration = configuration;
		this.contextSwitchCost = configuration.getContextSwitchCost();
		this.migrationCost = configuration.getMigrationCost();
		this.schedulingPolicyName = (configuration.getSchedulingPolicy() != null)
				? configuration.getSchedulingPolicy()
				: "";

		SystemBounds bounds = RainbowConfig.getBounds();
		schedulingPolicy = PolicyFactory.createSchedulingPolicy(configuration, bounds);
		AssignmentPolicyType assignmentType = AssignmentPolicyType.fromName(
				configuration.getAssignmentPolicy());

		/* PROCESSES SETTING */
		ArrayList<SimulatedProcess> processes = configuration.getProcesses();

		if (processes == null) {
			processes = new ArrayList<>();
		}

		/* sorting by activation time increasing (stable O(P log P)) */
		ArrayList<SimulatedProcess> sorted = new ArrayList<>(processes);
		sorted.sort(Comparator.comparingInt(SimulatedProcess::getActivationTime));
		createdProcesses = new LinkedList<>(sorted);
		boolean anyDeadline = false;
		for (SimulatedProcess proc : sorted) {
			if (proc != null && proc.hasExplicitDeadline()) {
				anyDeadline = true;
				break;
			}
		}
		this.hasAnyExplicitDeadline = anyDeadline;
		pcbTable = new HashMap<>(createdProcesses.size());
		terminatedProcesses = new ArrayList<>(
				createdProcesses.size());

		/* RESOURCES SETTING */
		ArrayList<Resource> configResources = configuration.getResources();
		availableResources = (configResources == null)
				? new ArrayList<Resource>()
				: new ArrayList<Resource>(configResources);
		// Setting of the capacity
		assignment = new HashMap<>(
				availableResources.size());
		currentAttribution = new HashMap<Resource, LinkedList<PCB>>(
				availableResources.size());
		Resource resource = null;
		// Adds resources
		long seed = configuration.getRandomSeed();
		int resourceIndex = 0;
		Iterator<Resource> itAvailableResources = availableResources.iterator();
		while (itAvailableResources.hasNext()) {
			resource = itAvailableResources.next();
			currentAttribution.put(resource, new LinkedList<PCB>());
			if (!(resource instanceof PreemptiveResource)) {
				assignment.put(resource, assignmentType.create(seed + resourceIndex));
				resourceIndex++;
			}
		}

	}

	/**
	 * Set the dispatcher allowing a scheduling policy interact with the
	 * scheduler. This method must be called in the constructor of any inherited
	 * Scheduler if a dispatcher is re-implemented.
	 *
	 * @param dispatcher
	 *            A dispatcher instance, implemented within an instance of
	 *            Scheduler.
	 */
	protected void setProcessDispatcherInterface(
			ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
		/* Associate the process dispatcher to the scheduling policy. */
		schedulingPolicy.setProcessDispatcherInterface(dispatcher);
	}

	/**
	 * This is the core of the discrete simulation of processes. An execution
	 * terminates when there are only blocked and terminated processes or when the
	 * configured simulation tick cap is reached. Every process is extracted using
	 * the configured scheduling policy, and execution is bounded by the earliest
	 * upcoming scheduler event.
	 *
	 * @return immutable, compressed {@link SimulationTrace} of the completed run
	 */
	public abstract SimulationTrace run();

	/**
	 * Creates an immutable {@link State} snapshot capturing the current scheduler state.
	 *
	 * @param duration the duration of the state
	 * @return immutable {@link State} snapshot
	 */
	protected State computeState(int duration) {
		return createStateBuilder(duration).build();
	}

	/**
	 * Records {@code process} as terminated in both {@link #terminatedProcesses} and the
	 * append-only chunk buffer backing zero-copy {@link ImmutablePrefixList} snapshots.
	 *
	 * @param process terminated process
	 */
	protected void recordTerminatedProcess(SimulatedProcess process) {
		if (process == null) {
			return;
		}
		int idx = terminatedProcesses.size();
		terminatedProcesses.add(process);
		int chunkIdx = idx >>> ImmutablePrefixList.CHUNK_SHIFT;
		int offset = idx & (ImmutablePrefixList.CHUNK_SIZE - 1);
		if (chunkIdx >= terminatedChunks.length) {
			terminatedChunks = Arrays.copyOf(terminatedChunks, Math.max(chunkIdx + 1, terminatedChunks.length * 2));
		}
		if (terminatedChunks[chunkIdx] == null) {
			terminatedChunks[chunkIdx] = new Object[ImmutablePrefixList.CHUNK_SIZE];
		}
		terminatedChunks[chunkIdx][offset] = process;
	}

	private List<SimulatedProcess> snapshotTerminatedProcesses() {
		int count = terminatedProcesses.size();
		if (count == 0) {
			return Collections.emptyList();
		}
		if (cachedTerminatedSnapshot.size() == count) {
			return cachedTerminatedSnapshot;
		}
		int neededChunks = ((count - 1) >>> ImmutablePrefixList.CHUNK_SHIFT) + 1;
		// Defensive fallback if a custom subclass mutated terminatedProcesses directly
		if (neededChunks > terminatedChunks.length || terminatedChunks[neededChunks - 1] == null) {
			cachedTerminatedSnapshot = List.copyOf(terminatedProcesses);
		} else {
			cachedTerminatedSnapshot = new ImmutablePrefixList<>(terminatedChunks, count);
		}
		return cachedTerminatedSnapshot;
	}

	/**
	 * Marks {@code resource}'s held-attribution snapshot as dirty so only changed locks
	 * are rebuilt into immutable {@link ResourceAttribution} entries on the next state.
	 *
	 * @param resource resource whose holder set changed
	 */
	protected void markHeldResourceDirty(Resource resource) {
		if (resource != null) {
			dirtyHeldResources.add(resource);
		}
	}

	/**
	 * Marks {@code resource}'s blocked-queue snapshot as dirty so only changed wait queues
	 * are rebuilt into immutable {@link ResourceAttribution} entries on the next state.
	 *
	 * @param resource resource whose blocked wait queue changed
	 */
	protected void markBlockedResourceDirty(Resource resource) {
		if (resource != null) {
			dirtyBlockedResources.add(resource);
		}
	}

	private List<ResourceAttribution> snapshotHeldResources() {
		if (dirtyHeldResources.isEmpty()) {
			return cachedHeldSnapshot;
		}
		for (Resource resource : dirtyHeldResources) {
			LinkedList<PCB> attributedPcbs = currentAttribution.get(resource);
			if (attributedPcbs == null || attributedPcbs.isEmpty()) {
				liveHeldAttrs.remove(resource);
				activeHeldResources.remove(resource);
				continue;
			}
			activeHeldResources.add(resource);
			ArrayList<SimulatedProcess> processQueue = new ArrayList<>(attributedPcbs.size());
			ArrayList<AccessMode> heldModes = new ArrayList<>(attributedPcbs.size());
			for (PCB attributed : attributedPcbs) {
				processQueue.add(attributed.getSimulatedProcess());
				AccessMode mode = AccessMode.EXCLUSIVE;
				for (UseResource use : attributed.getActiveResourceUses()) {
					if (resource.equals(use.getResource())) {
						mode = use.getMode();
						break;
					}
				}
				heldModes.add(mode);
			}
			liveHeldAttrs.put(resource, new ResourceAttribution(resource, processQueue, heldModes));
		}
		dirtyHeldResources.clear();
		cachedHeldSnapshot = liveHeldAttrs.isEmpty() ? List.of() : List.copyOf(liveHeldAttrs.values());
		return cachedHeldSnapshot;
	}

	private List<ResourceAttribution> snapshotBlockedResources() {
		if (dirtyBlockedResources.isEmpty()) {
			return cachedBlockedSnapshot;
		}
		for (Resource resource : dirtyBlockedResources) {
			AssignmentPolicy policy = assignment.get(resource);
			if (policy == null || policy.size() <= 0) {
				liveBlockedAttrs.remove(resource);
				activeBlockedResources.remove(resource);
				continue;
			}
			ArrayList<Request> requests = policy.getRequestsQueue();
			ArrayList<SimulatedProcess> waitingProcesses = new ArrayList<>(requests.size());
			ArrayList<AccessMode> blockedModes = new ArrayList<>(requests.size());
			for (Request req : requests) {
				PCB waiting = pcbTable.get(req.getId());
				if (waiting != null) {
					waitingProcesses.add(waiting.getSimulatedProcess());
					blockedModes.add(req.getMode());
				}
			}
			if (waitingProcesses.isEmpty()) {
				liveBlockedAttrs.remove(resource);
				activeBlockedResources.remove(resource);
			} else {
				activeBlockedResources.add(resource);
				liveBlockedAttrs.put(resource, new ResourceAttribution(resource, waitingProcesses, blockedModes));
			}
		}
		dirtyBlockedResources.clear();
		cachedBlockedSnapshot = liveBlockedAttrs.isEmpty() ? List.of() : List.copyOf(liveBlockedAttrs.values());
		return cachedBlockedSnapshot;
	}

	/**
	 * Populates a {@link StateBuilder} capturing the current scheduler queues, resource
	 * attributions, active priorities, and deadline status without finalizing the snapshot.
	 * Subclasses such as {@link RainbowSmpScheduler} can customize SMP fields before calling
	 * {@link StateBuilder#build()} once.
	 *
	 * @param duration the duration of the state
	 * @return populated {@link StateBuilder}
	 */
	protected StateBuilder createStateBuilder(int duration) {
		SimulatedProcess runningProcess = (currentPcb != null)
				? currentPcb.getSimulatedProcess()
				: null;
		StateBuilder builder = State.builder(duration)
				.running(runningProcess)
				.ready(schedulingPolicy.getReadyQueue())
				.terminated(snapshotTerminatedProcesses());
		// Sparse activePriorities: only record processes whose active priority differs from base priority
		if (pcbTable != null && !pcbTable.isEmpty()) {
			Map<Integer, Integer> prioMap = null;
			for (Map.Entry<Integer, PCB> e : pcbTable.entrySet()) {
				PCB pcb = e.getValue();
				int activePrio = pcb.getActivePriority();
				if (activePrio != pcb.getSimulatedProcess().getInitialPriority()) {
					if (prioMap == null) {
						prioMap = new HashMap<>();
					}
					prioMap.put(e.getKey(), Integer.valueOf(activePrio));
				}
			}
			if (prioMap != null) {
				builder.activePriorities(prioMap);
			}
		}
		List<ResourceAttribution> attribution = snapshotHeldResources();
		List<ResourceAttribution> blockedQueues = snapshotBlockedResources();
		int checkEndTick = (currentPcb != null) ? (currentTime + duration) : currentTime;
		return builder
				.attributedResources(attribution)
				.blocked(blockedQueues)
				.deadlineMissed(hasMissedExplicitDeadline(checkEndTick))
				.decisionReason(buildDefaultDecisionReason(runningProcess));
	}

	/** Checks whether any active PCB has passed an explicit configured deadline at {@code endTick}.
	 * @param endTick simulation tick at the end of the state interval
	 * @return {@code true} if an explicit deadline was exceeded */
	protected boolean hasMissedExplicitDeadline(int endTick) {
		if (!hasAnyExplicitDeadline || pcbTable == null || pcbTable.isEmpty()) {
			return false;
		}
		for (PCB p : pcbTable.values()) {
			SimulatedProcess sp = p.getSimulatedProcess();
			if (sp != null && sp.hasExplicitDeadline() && endTick > sp.getEffectiveAbsoluteDeadline()) {
				return true;
			}
		}
		return false;
	}

	private String buildDefaultDecisionReason(SimulatedProcess runningProcess) {
		String note = (schedulingPolicy != null) ? schedulingPolicy.getStatusNote() : "";
		String base;
		if (runningProcess != null) {
			String reason = schedulingPolicyName + " -> " + runningProcess.getName()
					+ " (prio " + currentPcb.getActivePriority();
			if (currentPcb.getActivePriority() > runningProcess.getInitialPriority()) {
				reason += ", boosted from " + runningProcess.getInitialPriority();
			} else if (currentPcb.getActivePriority() < runningProcess.getInitialPriority()) {
				reason += ", decayed from " + runningProcess.getInitialPriority();
			}
			base = reason + ")";
		} else {
			base = (schedulingPolicy != null && schedulingPolicy.size() > 0)
					? schedulingPolicyName + " awaiting dispatch"
					: "CPU idle (no ready processes)";
		}
		return (note != null && !note.isEmpty()) ? (base + " | " + note) : base;
	}

	/* RESOURCE ALLOCATION */
	/**
	 * Attempts to allocate {@code resource} (and any ready preemptive resources) to {@link #currentPcb}.
	 *
	 * @param resource requested resource
	 * @return {@code true} if the resource was granted, {@code false} if unavailable
	 */
	protected boolean allocate(Resource resource) {
		boolean allocated = false;
		LinkedList<PCB> attributedPcbs = currentAttribution.get(resource);
		if (resource instanceof PreemptiveResource) {
			if (resource.getMultiplicity() > attributedPcbs.size()) {
				attributedPcbs.addFirst(currentPcb);
				allocated = true;
			} else {
				attributedPcbs.removeFirst();
				attributedPcbs.addFirst(currentPcb);
				allocated = true;
			}
		} else {
			int[] counts = countHoldersByMode(resource, attributedPcbs);
			AccessMode reqMode = currentPcb.getPendingAccessMode();
			AssignmentPolicy policy = assignment.get(resource);
			if (reqMode == AccessMode.SHARED) {
				boolean allowShared = (policy == null)
						? (counts[1] == 0)
						: policy.canAcquireShared(counts[0], counts[1]);
				if (allowShared && (policy == null || !policy.requiresSafetyCheck() || isSafeAfterGrant(currentPcb, resource))) {
					attributedPcbs.addFirst(currentPcb);
					allocated = true;
				}
			} else if (counts[0] == 0 && resource.getMultiplicity() > attributedPcbs.size()) {
				if (policy == null || !policy.requiresSafetyCheck() || isSafeAfterGrant(currentPcb, resource)) {
					attributedPcbs.addFirst(currentPcb);
					allocated = true;
				}
			}
		}
		if (allocated) {
			activeHeldResources.add(resource);
			markHeldResourceDirty(resource);
			currentPcb.markResourceAttributed();
			LinkedList<Resource> preemptiveResources = currentPcb.getPreemptiveResources();
			if (preemptiveResources != null) {
				while (!preemptiveResources.isEmpty()) {
					attributePreemptiveResource(preemptiveResources.pop());
				}
			}
			return true;
		}
		AssignmentPolicy blockingPolicy = assignment.get(resource);
		if (resource instanceof NoPreemptiveResource
				&& blockingPolicy != null && blockingPolicy.usesWaitDieRollback()
				&& isYoungerThanAnyHolder(currentPcb, attributedPcbs)) {
			// Wait-Die: younger requester aborts/rolls back its held locks so no circular wait can form
			List<Resource> rolledBack = currentPcb.rollbackHeldNonPreemptiveResources();
			for (Resource heldRes : rolledBack) {
				LinkedList<PCB> holders = currentAttribution.get(heldRes);
				if (holders != null) {
					holders.remove(currentPcb);
				}
				markHeldResourceDirty(heldRes);
				signalNextWaitingProcess(heldRes);
			}
		}
		return false;
	}

	/**
	 * Returns {@code true} if {@code requester} is younger (later activation time, or higher PID on ties)
	 * than at least one current holder in {@code holders}, triggering Wait-Die rollback.
	 *
	 * @param requester requesting process control block
	 * @param holders   current resource holders
	 * @return {@code true} if requester is younger than any holder
	 */
	protected boolean isYoungerThanAnyHolder(PCB requester, LinkedList<PCB> holders) {
		if (requester == null || holders == null || holders.isEmpty()) {
			return false;
		}
		int reqAct = requester.getSimulatedProcess().getActivationTime();
		int reqId = requester.getSimulatedProcess().getId();
		for (PCB holder : holders) {
			if (holder == null || holder == requester) {
				continue;
			}
			int hAct = holder.getSimulatedProcess().getActivationTime();
			int hId = holder.getSimulatedProcess().getId();
			if (hAct < reqAct || (hAct == reqAct && hId < reqId)) {
				return true;
			}
		}
		return false;
	}

	/** Counts active shared readers ([0]) and exclusive writers ([1]) currently holding {@code resource}. */
	private int[] countHoldersByMode(Resource resource, LinkedList<PCB> attributedPcbs) {
		int readers = 0;
		int writers = 0;
		if (attributedPcbs != null) {
			for (PCB holder : attributedPcbs) {
				AccessMode heldMode = AccessMode.EXCLUSIVE;
				for (UseResource use : holder.getActiveResourceUses()) {
					if (resource.equals(use.getResource())) {
						heldMode = use.getMode();
						break;
					}
				}
				if (heldMode == AccessMode.SHARED) {
					readers++;
				} else {
					writers++;
				}
			}
		}
		return new int[] { readers, writers };
	}

	/**
	 * Hook invoked immediately before a unblocked process is re-inserted into the ready queue.
	 *
	 * @param woken unblocked process control block
	 */
	protected void onProcessWoken(PCB woken) {
	}

	/**
	 * Registers {@code resource} in {@link #activeBlockedResources} when a process blocks on it.
	 *
	 * @param resource contended non-preemptive resource
	 */
	protected void trackBlockedResource(Resource resource) {
		if (resource != null) {
			activeBlockedResources.add(resource);
			markBlockedResourceDirty(resource);
		}
	}

	/**
	 * Attributes an available or preemptible {@link Resource} to {@link #currentPcb}.
	 *
	 * @param resource preemptive resource to attribute
	 */
	protected void attributePreemptiveResource(Resource resource) {
		LinkedList<PCB> attributedPcbs = currentAttribution.get(resource);
		if (attributedPcbs.contains(currentPcb)) {
			activeHeldResources.add(resource);
			markHeldResourceDirty(resource);
			return;
		}
		if (resource.getMultiplicity() > attributedPcbs.size()) {
			attributedPcbs.addFirst(currentPcb);
		} else {
			attributedPcbs.removeFirst();
			attributedPcbs.addFirst(currentPcb);
		}
		activeHeldResources.add(resource);
		markHeldResourceDirty(resource);
	}

	/**
	 * Wakes the next process waiting on a non-preemptive resource, if any.
	 *
	 * @param resource released non-preemptive resource
	 */
	protected void signalNextWaitingProcess(Resource resource) {
		if (!(resource instanceof NoPreemptiveResource)) {
			return;
		}
		AssignmentPolicy policy = assignment.get(resource);
		if (policy == null) {
			return;
		}
		if (policy.requiresSafetyCheck()) {
			wakeSafeBankerWaiters();
			return;
		}
		LinkedList<PCB> attributedPcbs = currentAttribution.get(resource);
		int[] counts = countHoldersByMode(resource, attributedPcbs);
		List<Request> wokenRequests = policy.extractOnRelease(counts[0], counts[1]);
		if (!wokenRequests.isEmpty()) {
			markBlockedResourceDirty(resource);
		}
		for (Request nextRequest : wokenRequests) {
			PCB waiting = pcbTable.get(nextRequest.getId());
			if (waiting != null) {
				onProcessWoken(waiting);
				schedulingPolicy.onWakeup(waiting);
			}
		}
	}

	/**
	 * Runs Dijkstra's Banker's Safety Algorithm to verify whether tentatively granting
	 * {@code requested} to {@code requester} preserves at least one safe completion sequence
	 * for all currently active processes.
	 *
	 * @param requester process requesting a non-preemptive resource unit
	 * @param requested target non-preemptive resource
	 * @return {@code true} if the post-grant state is safe, {@code false} if unsafe
	 */
	protected boolean isSafeAfterGrant(PCB requester, Resource requested) {
		if (requester == null || requested == null || availableResources == null || pcbTable == null) {
			return true;
		}
		List<Resource> npRes = new ArrayList<>();
		Map<Resource, Integer> resIdx = new HashMap<>();
		for (Resource r : availableResources) {
			if (r instanceof NoPreemptiveResource) {
				resIdx.put(r, npRes.size());
				npRes.add(r);
			}
		}
		Integer reqResIdxObj = resIdx.get(requested);
		if (reqResIdxObj == null || npRes.isEmpty()) {
			return true;
		}
		int reqResIdx = reqResIdxObj.intValue();
		int m = npRes.size();

		List<PCB> active = new ArrayList<>();
		for (PCB p : pcbTable.values()) {
			if (p != null && p.getRemainingTime() > 0) {
				active.add(p);
			}
		}
		if (!active.contains(requester)) {
			active.add(requester);
		}
		int n = active.size();

		int[] work = new int[m];
		for (int j = 0; j < m; j++) {
			LinkedList<PCB> holders = currentAttribution.get(npRes.get(j));
			int used = (holders != null) ? holders.size() : 0;
			work[j] = Math.max(0, npRes.get(j).getMultiplicity() - used);
		}
		if (work[reqResIdx] <= 0) {
			return false;
		}
		work[reqResIdx]--;

		int[][] alloc = new int[n][m];
		int[][] need = new int[n][m];
		for (int i = 0; i < n; i++) {
			PCB p = active.get(i);
			boolean isReq = (p == requester);
			for (int j = 0; j < m; j++) {
				LinkedList<PCB> holders = currentAttribution.get(npRes.get(j));
				if (holders != null && holders.contains(p)) {
					alloc[i][j] = 1;
				}
			}
			if (isReq) {
				alloc[i][reqResIdx] = Math.max(1, alloc[i][reqResIdx]);
			}
			SimulatedProcess sp = p.getSimulatedProcess();
			if (sp != null && sp.getAccessesList() != null) {
				int execNow = p.getExecutedTime();
				for (Access acc : sp.getAccessesList()) {
					if (acc == null || acc.getResource() == null) {
						continue;
					}
					Integer jObj = resIdx.get(acc.getResource());
					if (jObj == null) {
						continue;
					}
					int j = jObj.intValue();
					// Remaining future or pending ungranted request
					if (acc.getRequestTime() >= execNow && alloc[i][j] == 0) {
						if (isReq && j == reqResIdx && acc.getRequestTime() == execNow) {
							continue;
						}
						need[i][j] = 1;
					}
				}
			}
		}

		boolean[] finished = new boolean[n];
		boolean progress = true;
		while (progress) {
			progress = false;
			for (int i = 0; i < n; i++) {
				if (finished[i]) {
					continue;
				}
				boolean canFinish = true;
				for (int j = 0; j < m; j++) {
					if (need[i][j] > work[j]) {
						canFinish = false;
						break;
					}
				}
				if (canFinish) {
					finished[i] = true;
					progress = true;
					for (int j = 0; j < m; j++) {
						work[j] += alloc[i][j];
					}
				}
			}
		}
		for (boolean f : finished) {
			if (!f) {
				return false;
			}
		}
		return true;
	}

	private void wakeSafeBankerWaiters() {
		for (Map.Entry<Resource, AssignmentPolicy> entry : assignment.entrySet()) {
			Resource res = entry.getKey();
			AssignmentPolicy policy = entry.getValue();
			if (policy == null || !policy.requiresSafetyCheck()) {
				continue;
			}
			LinkedList<PCB> holders = currentAttribution.get(res);
			int used = (holders != null) ? holders.size() : 0;
			if (used >= res.getMultiplicity()) {
				continue;
			}
			for (Request req : policy.getRequestsQueue()) {
				PCB waiting = pcbTable.get(req.getId());
				if (waiting != null && isSafeAfterGrant(waiting, res)) {
					policy.removeRequest(req);
					markBlockedResourceDirty(res);
					onProcessWoken(waiting);
					schedulingPolicy.onWakeup(waiting);
					break;
				}
			}
		}
	}

	/**
	 * Releases the next scheduled completed resource held by {@code pcb} and signals any waiter.
	 *
	 * @param pcb process releasing a resource
	 */
	protected void releaseResource(PCB pcb) {
		if (pcb == null) {
			return;
		}
		Resource resource = pcb.getReleasedResource();
		if (resource == null) {
			return;
		}
		LinkedList<PCB> attributedList = currentAttribution.get(resource);
		if (attributedList != null) {
			attributedList.remove(pcb);
		}
		markHeldResourceDirty(resource);
		signalNextWaitingProcess(resource);
	}

	/**
	 * Releases all resources currently held by a terminated process.
	 *
	 * @param terminated process control block that just completed execution
	 */
	protected void releaseAllResources(PCB terminated) {
		if (terminated == null) {
			return;
		}
		LinkedList<Resource> usedResources = terminated.getUsedResources();
		if (usedResources != null) {
			while (!usedResources.isEmpty()) {
				Resource resource = usedResources.pop();
				LinkedList<PCB> attributedList = currentAttribution.get(resource);
				if (attributedList != null) {
					attributedList.remove(terminated);
				}
				markHeldResourceDirty(resource);
				signalNextWaitingProcess(resource);
			}
		}
	}

}
