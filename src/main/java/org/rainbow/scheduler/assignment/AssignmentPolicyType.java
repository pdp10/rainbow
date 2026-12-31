/*
 * Rainbow - A simulator for process scheduling algorithms
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */

package org.rainbow.scheduler.assignment;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Supported resource assignment policies for waking processes blocked on non-preemptive resources.
 */
public enum AssignmentPolicyType {

	/** First In First Out wake-up order. */
	FIFO("First In First Out") {
		@Override
		public AssignmentPolicy create() {
			return new FIFOAssign();
		}
	},
	/** Uniform random wake-up selection. */
	RANDOM("Random") {
		@Override
		public AssignmentPolicy create() {
			return new RandomAssign();
		}

		@Override
		public AssignmentPolicy create(long randomSeed) {
			return new RandomAssign(randomSeed);
		}
	},
	/** Highest active priority wake-up order with FIFO tie-breaking. */
	HIGHEST_PRIORITY_FIRST("Highest Priority First") {
		@Override
		public AssignmentPolicy create() {
			return new HPFAssign();
		}
	},
	/** CFS-fair wakeup prioritizing lowest executed CPU time and virtual runtime. */
	CFS_FAIR("CFS Fair (Lowest Executed Time)") {
		@Override
		public AssignmentPolicy create() {
			return new CFSAssign();
		}
	},
	/** Shortest-Remaining-Time-First wakeup mitigating lock convoys. */
	SRTF("Shortest Remaining Time First") {
		@Override
		public AssignmentPolicy create() {
			return new SRTFAssign();
		}
	},
	/** Reader-preferring concurrent-read / exclusive-write policy. */
	READER_PREFERRING_RW("Reader-Preferring RW") {
		@Override
		public AssignmentPolicy create() {
			return new ReaderPreferringRWAssign();
		}
	},
	/** Linux rw_semaphore writer-preferring policy preventing writer starvation. */
	WRITER_PREFERRING_RW("Writer-Preferring RW") {
		@Override
		public AssignmentPolicy create() {
			return new WriterPreferringRWAssign();
		}
	},
	/** Windows Slim Reader/Writer (SRW) Lock fair alternating RW policy. */
	WINDOWS_SRW_LOCK("Windows SRW Lock (Fair RW)") {
		@Override
		public AssignmentPolicy create() {
			return new WindowsSRWLockAssign();
		}
	},
	/** Apple macOS os_unfair_lock priority/QoS anti-convoy wakeup policy. */
	MACOS_UNFAIR_LOCK("macOS os_unfair_lock (QoS)") {
		@Override
		public AssignmentPolicy create() {
			return new MacOSUnfairLockAssign();
		}
	},
	/** Apple macOS XNU QoS-ordered Reader/Writer lock policy. */
	MACOS_QOS_RW("macOS XNU QoS RW Lock") {
		@Override
		public AssignmentPolicy create() {
			return new MacOSQoSRWAssign();
		}
	},
	/** Real-time Earliest Deadline First resource wakeup policy. */
	EDF("EDF (Earliest Deadline First)") {
		@Override
		public AssignmentPolicy create() {
			return new EDFAssign();
		}
	},
	/** AI cluster Dominant Resource Fairness (DRF) multi-resource fair-sharing wakeup policy. */
	AI_DRF("AI Dominant Resource Fairness (DRF)") {
		@Override
		public AssignmentPolicy create() {
			return new DominantResourceFairnessAssign();
		}
	},
	/** Dijkstra's Banker's Algorithm deadlock-avoidance policy checking safe states before granting locks. */
	BANKERS_AVOIDANCE("Banker's Algorithm (Deadlock Avoidance)") {
		@Override
		public AssignmentPolicy create() {
			return new BankersAssign();
		}
	},
	/** Starvation-free Aging Priority lock wakeup policy boosting bypassed waiters. */
	AGING_PRIORITY("Aging Priority (Starvation-Free)") {
		@Override
		public AssignmentPolicy create() {
			return new AgingPriorityAssign();
		}
	},
	/** Rosenkrantz Wait-Die timestamp deadlock-prevention policy (older waits, younger rolls back). */
	WAIT_DIE("Wait-Die (Deadlock Prevention)") {
		@Override
		public AssignmentPolicy create() {
			return new WaitDieAssign();
		}
	},
	/** Probabilistic proportional-share Lottery Ticket lock wakeup policy. */
	LOTTERY("Lottery Ticket (Proportional-Share)") {
		@Override
		public AssignmentPolicy create() {
			return new LotteryAssign();
		}

		@Override
		public AssignmentPolicy create(long randomSeed) {
			return new LotteryAssign(randomSeed);
		}
	},
	/** Stochastic Power of Two Choices (P2C) lock wakeup policy sampling two waiters at random. */
	POWER_OF_TWO_CHOICES("Power of Two Choices (P2C)") {
		@Override
		public AssignmentPolicy create() {
			return new PowerOfTwoChoicesAssign();
		}

		@Override
		public AssignmentPolicy create(long randomSeed) {
			return new PowerOfTwoChoicesAssign(randomSeed);
		}
	};

	private static final Map<String, AssignmentPolicyType> BY_NAME = new LinkedHashMap<>();

	static {
		for (AssignmentPolicyType type : values()) {
			BY_NAME.put(type.displayName, type);
		}
	}

	private final String displayName;

	AssignmentPolicyType(String displayName) {
		this.displayName = displayName;
	}

	/**
	 * Returns the canonical policy name stored in YAML configurations.
	 *
	 * @return display/YAML name
	 */
	public String getDisplayName() {
		return displayName;
	}

	/**
	 * Instantiates a fresh {@link AssignmentPolicy} queue implementation.
	 *
	 * @return new policy instance
	 */
	public abstract AssignmentPolicy create();

	/**
	 * Instantiates a fresh {@link AssignmentPolicy} with an explicit deterministic PRNG seed
	 * for stochastic wakeup policies (deterministic policies ignore {@code randomSeed}).
	 *
	 * @param randomSeed deterministic PRNG seed
	 * @return new policy instance
	 */
	public AssignmentPolicy create(long randomSeed) {
		return create();
	}

	/**
	 * Resolves a policy name to its enum constant, defaulting to {@link #FIFO} when unknown.
	 *
	 * @param name policy name string
	 * @return matching {@link AssignmentPolicyType}, or {@link #FIFO} if {@code null} or unrecognized
	 */
	public static AssignmentPolicyType fromName(String name) {
		if (name == null) {
			return FIFO;
		}
		return BY_NAME.getOrDefault(name, FIFO);
	}

	/**
	 * Returns whether {@code name} matches a registered resource assignment policy display name.
	 *
	 * @param name candidate policy display name
	 * @return {@code true} if recognized
	 */
	public static boolean isKnownDisplayName(String name) {
		return name != null && BY_NAME.containsKey(name);
	}

	/**
	 * Returns the canonical display names of all registered resource assignment policies.
	 *
	 * @return array of assignment policy display names
	 */
	public static String[] displayNames() {
		return java.util.Arrays.stream(values())
				.map(AssignmentPolicyType::getDisplayName)
				.toArray(String[]::new);
	}
}
