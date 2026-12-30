/*
 * Rainbow - A simulator for process scheduling algorithms
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */

package org.rainbow.scheduler;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Type-safe registry of all supported CPU scheduling policies, their ICPP and
 * time-sharing capabilities, and factory instantiation.
 */
public enum SchedulingPolicyType {

	/** First In First Out non-preemptive batch scheduler. */
	FIFO("First In First Out", true, false, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new FIFO();
		}
	},
	/** Shortest Job First non-preemptive scheduler. */
	SJF("Shortest Job First", true, false, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new SJF();
		}
	},
	/** Shortest Remaining Time First preemptive scheduler. */
	SRTF("Shortest Remaining Time First", false, false, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new SRTF();
		}
	},
	/** Round Robin time-sharing scheduler. */
	ROUND_ROBIN("Round Robin", false, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new RoundRobin(timeSlice);
		}
	},
	/** Priority Round Robin time-sharing scheduler. */
	PRIORITY_ROUND_ROBIN("Priority Round Robin", true, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new PriorityRoundRobin(timeSlice, minPrio, maxPrio);
		}
	},
	/** Preemptive on Priority Round Robin scheduler. */
	PREEMPTIVE_PRIORITY_ROUND_ROBIN("Preemptive on Priority Round Robin", true, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new PreemptiveOnPriorityRoundRobin(timeSlice, minPrio, maxPrio);
		}
	},
	/** Linux-inspired virtual-runtime / priority round-robin scheduler. */
	LINUX("Linux", false, true, false) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new LinuxScheduling(timeSlice, minPrio, maxPrio);
		}
	},
	/** UNIX-inspired priority-decay round-robin scheduler. */
	UNIX("UNIX", false, true, false) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new UNIXScheduling(timeSlice, minPrio, maxPrio);
		}
	},
	/** Highest Priority First non-preemptive scheduler. */
	HPF("Highest Priority First", true, false, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new HPF(minPrio, maxPrio);
		}
	},
	/** Preemptive Highest Priority First scheduler. */
	PREEMPTIVE_HPF("Preemptive Highest Priority First", true, false, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new PreemptiveHPF(minPrio, maxPrio);
		}
	},
	/** Highest Response Ratio Next non-preemptive scheduler. */
	HRRN("Highest Remaining Ratio First", true, false, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new HRRN();
		}
	},
	/** Multilevel Feedback scheduler. */
	MF("Multilevel Feedback", false, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new MF(timeSlice, mfLevels);
		}
	},
	/** Preemptive Multilevel Feedback scheduler. */
	PREEMPTIVE_MF("Preemptive Multilevel Feedback", false, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new PreemptiveMF(timeSlice, mfLevels);
		}
	},
	/** Multilevel Feedback with Dynamic Quantum scheduler. */
	MFDQ("Multilevel Feedback Dynamic Quantum", false, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new MFDQ(timeSlice, mfLevels);
		}
	},
	/** Preemptive Multilevel Feedback with Dynamic Quantum scheduler. */
	PREEMPTIVE_MFDQ("Preemptive Multilevel Feedback Dynamic Quantum", false, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new PreemptiveMFDQ(timeSlice, mfLevels);
		}
	},
	/** Linux Completely Fair Scheduler (SCHED_OTHER). */
	LINUX_CFS("Linux CFS (SCHED_OTHER)", false, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new LinuxCFSScheduling(timeSlice);
		}
	},
	/** Linux Earliest Eligible Virtual Deadline First scheduler (SCHED_OTHER 6.6+). */
	LINUX_EEVDF("Linux EEVDF (SCHED_OTHER 6.6+)", false, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new LinuxEEVDFScheduling(timeSlice);
		}
	},
	/** Linux Real-Time FIFO fixed-priority preemptive scheduler (SCHED_FIFO). */
	LINUX_RT_FIFO("Linux SCHED_FIFO (Real-Time)", true, false, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new LinuxRealTimeFIFO(minPrio, maxPrio);
		}
	},
	/** Linux Real-Time Round-Robin fixed-priority preemptive scheduler (SCHED_RR). */
	LINUX_RT_RR("Linux SCHED_RR (Real-Time)", true, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new LinuxRealTimeRR(timeSlice, minPrio, maxPrio);
		}
	},
	/** Linux Earliest Deadline First scheduler (SCHED_DEADLINE). */
	LINUX_DEADLINE("Linux SCHED_DEADLINE (EDF)", true, false, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new LinuxDeadlineScheduling();
		}
	},
	/** Unified multi-band Linux kernel scheduler (DEADLINE > RT > CFS Fair > IDLE). */
	LINUX_UNIFIED("Linux Unified (RT + CFS)", true, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new LinuxUnifiedScheduling(timeSlice);
		}
	},
	/** Microsoft Windows NT 32-level Variable + Real-Time priority dispatcher with Balance Set Manager. */
	WINDOWS_NT_PRIORITY("Windows NT Priority (32-Level)", true, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new WindowsNTPriorityScheduling(timeSlice);
		}
	},
	/** Microsoft Windows 11 Workstation Foreground quantum boost + EcoQoS Efficiency Mode scheduler. */
	WINDOWS_11_FOREGROUND_ECOQOS("Windows 11 Foreground / EcoQoS", true, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new Windows11ForegroundEcoQoSScheduling(timeSlice);
		}
	},
	/** Apple macOS XNU Mach Timeshare scheduler with CPU-usage priority decay. */
	MACOS_XNU_TIMESHARE("macOS XNU Mach Timeshare", true, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new MacOSXnuTimeshareScheduling(timeSlice, minPrio);
		}
	},
	/** Apple macOS QoS Unified (XNU Clutch / Grand Central Dispatch) scheduler. */
	MACOS_QOS_UNIFIED("macOS QoS Unified (XNU Clutch)", true, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new MacOSQoSUnifiedScheduling(timeSlice);
		}
	},
	/** Hard real-time Rate-Monotonic Scheduling (RMS / RMA, shorter period = higher priority). */
	RATE_MONOTONIC("Rate-Monotonic (RMS)", true, false, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new RateMonotonicScheduling();
		}
	},
	/** Hard real-time Deadline-Monotonic Scheduling (DMS, shorter relative deadline = higher priority). */
	DEADLINE_MONOTONIC("Deadline-Monotonic (DMS)", true, false, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new DeadlineMonotonicScheduling();
		}
	},
	/** Dynamic real-time Least Laxity First (LLF / Least Slack Time) scheduler. */
	LEAST_LAXITY_FIRST("Least Laxity First (LLF)", true, false, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new LeastLaxityFirstScheduling();
		}
	},
	/** Safety-critical ARINC 653 Partitioned Time-Triggered (TDMA) temporal-isolation scheduler. */
	ARINC_653_PARTITIONED("ARINC 653 Partitioned (TDMA)", true, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new Arinc653PartitionedScheduling(timeSlice);
		}
	},
	/** Adaptive Mixed-Criticality Fixed-Priority (HI/LO mode-switch) scheduler. */
	MIXED_CRITICALITY_FP("Mixed-Criticality FP (HI/LO)", true, false, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new MixedCriticalityScheduling();
		}
	},
	/** AI GPU cluster Tiresias Least-Attained Service (LAS) scheduler. */
	AI_TIRESIAS_LAS("AI Tiresias (Least-Attained Service)", true, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new TiresiasLASScheduling(timeSlice);
		}
	},
	/** AI LLM continuous batching scheduler with chunked prefill and decode-first TPOT protection. */
	AI_LLM_CONTINUOUS_BATCHING("AI LLM Continuous Batching (Chunked Prefill)", true, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new LLMContinuousBatchingScheduling(timeSlice);
		}
	},
	/** AI SLO-aware ML inference scheduler (Clockwork / EDF with infeasible-job deferral). */
	AI_SLO_AWARE_INFERENCE("AI SLO-Aware Inference (Clockwork)", true, false, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new SLOAwareInferenceScheduling();
		}
	},
	/** AI distributed training Gang Co-Scheduling policy (Slurm / Volcano / DDP). */
	AI_GANG_COSCHEDULING("AI Gang Co-Scheduling (Distributed Training)", true, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new GangCoScheduling(timeSlice);
		}
	},
	/** User-authored custom scheduling policy executed via a local Python 3 bridge. */
	CUSTOM_PYTHON("Custom Policy (Python)", true, true, false) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new PythonScriptScheduling(timeSlice, "", "");
		}
	};

	private static final Map<String, SchedulingPolicyType> BY_NAME = new LinkedHashMap<>();

	static {
		for (SchedulingPolicyType type : values()) {
			BY_NAME.put(type.displayName, type);
		}
	}

	private final String displayName;
	private final boolean icppSupported;
	private final boolean timeSharing;
	private final boolean userSelectable;

	SchedulingPolicyType(String displayName, boolean icppSupported,
			boolean timeSharing, boolean userSelectable) {
		this.displayName = displayName;
		this.icppSupported = icppSupported;
		this.timeSharing = timeSharing;
		this.userSelectable = userSelectable;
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
	 * Indicates whether ICPP can be paired with this scheduling policy.
	 *
	 * @return {@code true} if compatible with ICPP
	 */
	public boolean isIcppSupported() {
		return icppSupported;
	}

	/**
	 * Indicates whether this policy consumes a configured time slice quantum.
	 *
	 * @return {@code true} if time-sliced
	 */
	public boolean isTimeSharing() {
		return timeSharing;
	}

	/**
	 * Indicates whether this policy is exposed in standard UI policy selectors.
	 *
	 * @return {@code true} if user-selectable
	 */
	public boolean isUserSelectable() {
		return userSelectable;
	}

	/**
	 * Instantiates a fresh {@link SchedulingPolicy} configured with the supplied parameters.
	 *
	 * @param timeSlice time quantum in ticks (for time-sharing policies)
	 * @param minPrio   minimum base priority
	 * @param maxPrio   maximum base priority
	 * @param mfLevels  number of multilevel feedback queues
	 * @return concrete scheduling policy instance
	 */
	public abstract SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels);

	/**
	 * Resolves a policy name to its enum constant, defaulting to {@link #FIFO} when unknown.
	 *
	 * @param name policy name string
	 * @return matching {@link SchedulingPolicyType}, or {@link #FIFO} if {@code null} or unrecognized
	 */
	public static SchedulingPolicyType fromName(String name) {
		if (name == null) {
			return FIFO;
		}
		return BY_NAME.getOrDefault(name, FIFO);
	}
}
