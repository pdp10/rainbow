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
	/** Unified multi-band Linux kernel scheduler (DEADLINE &gt; RT &gt; CFS Fair &gt; IDLE). */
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
	/** FreeBSD ULE interactive score scheduler (sleep/run ratio interactivity band + timeshare decay). */
	FREEBSD_ULE("FreeBSD ULE (Interactive)", true, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new FreeBSDULEScheduling(timeSlice);
		}
	},
	/** Tanenbaum's MINIX 3 microkernel 16-level strict-priority round-robin scheduler with balance ticks. */
	MINIX3_MICROKERNEL("MINIX 3 Microkernel (16-Level)", true, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new Minix3Scheduling(timeSlice);
		}
	},
	/** Deterministic proportional-share Stride Scheduling (Waldspurger &amp; Weihl). */
	STRIDE_SCHEDULING("Stride Scheduling (Proportional Share)", true, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new StrideScheduling(timeSlice);
		}
	},
	/** Probabilistic proportional-share Lottery Scheduling (Waldspurger &amp; Weihl). */
	LOTTERY_SCHEDULING("Lottery Scheduling (Proportional Share)", true, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new LotteryScheduling(timeSlice);
		}

		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels, long randomSeed) {
			return new LotteryScheduling(timeSlice, randomSeed);
		}
	},
	/** Multi-tenant cloud and I/O Weighted Fair Queuing / Deficit Round Robin (WFQ / DRR). */
	WEIGHTED_FAIR_QUEUING("Weighted Fair Queuing (WFQ / DRR)", true, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new WeightedFairQueuingScheduling(timeSlice);
		}
	},
	/** Real-Time Deferrable Server reserving periodic capacity for urgent aperiodic events. */
	RT_DEFERRABLE_SERVER("Real-Time Deferrable Server", true, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new DeferrableServerScheduling(timeSlice);
		}
	},
	/** Stallings Virtual Round Robin returning unblocked I/O processes to a priority auxiliary queue. */
	VIRTUAL_ROUND_ROBIN("Virtual Round Robin (VRR)", true, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new VirtualRoundRobinScheduling(timeSlice);
		}
	},
	/** Tanenbaum / Unix Fair-Share scheduler dividing CPU equally across user/tenant groups. */
	FAIR_SHARE("Fair-Share Scheduling (Group-Fair)", true, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new FairShareScheduling(timeSlice);
		}
	},
	/** Tanenbaum Guaranteed Scheduling dispatching the process with lowest actual/entitled CPU ratio. */
	GUARANTEED_SCHEDULING("Guaranteed Scheduling (Entitled Ratio)", true, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new GuaranteedScheduling(timeSlice);
		}
	},
	/** Arpaci-Dusseau OSTEP MLFQ with anti-gaming allotment accounting and Rule 5 periodic boost. */
	OSTEP_MLFQ_BOOST("MLFQ with Periodic Boost (OSTEP)", true, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new OstepMlfqScheduling(timeSlice, mfLevels);
		}
	},
	/** Silberschatz Highest Priority First with dynamic wait-time aging preventing starvation. */
	HPF_AGING("HPF with Aging (Starvation-Free)", true, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new AgingHPFScheduling(timeSlice, minPrio, maxPrio);
		}
	},
	/** POSIX SCHED_SPORADIC real-time server scheduling per-consumption replenishments. */
	RT_SPORADIC_SERVER("Real-Time Sporadic Server (POSIX)", true, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new SporadicServerScheduling(timeSlice);
		}
	},
	/** Abeni &amp; Buttazzo Constant Bandwidth Server (EDF-CBS) enforcing temporal isolation on overruns. */
	RT_CBS("Constant Bandwidth Server (EDF-CBS)", true, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new ConstantBandwidthServerScheduling(timeSlice);
		}
	},
	/** Mitzenmacher Power of Two Random Choices (P2C) stochastic O(1) shortest-remaining dispatch. */
	STOCHASTIC_P2C("Power of Two Choices (P2C)", true, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new PowerOfTwoChoicesScheduling(timeSlice);
		}

		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels, long randomSeed) {
			return new PowerOfTwoChoicesScheduling(timeSlice, randomSeed);
		}
	},
	/** Boltzmann / Softmax probabilistic priority scheduler preventing deterministic starvation. */
	STOCHASTIC_SOFTMAX("Softmax Probabilistic Priority (Boltzmann)", true, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new SoftmaxPriorityScheduling(timeSlice);
		}

		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels, long randomSeed) {
			return new SoftmaxPriorityScheduling(timeSlice, randomSeed);
		}
	},
	/** Stochastic Epsilon-Greedy adaptive scheduler balancing shortest-remaining exploitation with random exploration. */
	STOCHASTIC_EPSILON_GREEDY("Epsilon-Greedy Adaptive (Stochastic)", true, true, true) {
		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels) {
			return new EpsilonGreedyScheduling(timeSlice);
		}

		@Override
		public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels, long randomSeed) {
			return new EpsilonGreedyScheduling(timeSlice, randomSeed);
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
	 * Returns a concise human-readable description of this scheduling policy's algorithm and behavior.
	 *
	 * @return non-empty policy description
	 */
	public String getDescription() {
		return switch (this) {
		case FIFO -> "Non-preemptive First-In First-Out queue dispatching processes strictly in arrival order.";
		case SJF -> "Non-preemptive Shortest Job First selecting the ready process with the smallest total CPU burst.";
		case SRTF -> "Preemptive Shortest Remaining Time First always running the process with minimal remaining execution time.";
		case ROUND_ROBIN -> "Time-sharing Round Robin rotating ready processes after each fixed time slice (quantum).";
		case PRIORITY_ROUND_ROBIN -> "Non-preemptive priority-ordered Round Robin cycling processes within the highest priority level.";
		case PREEMPTIVE_PRIORITY_ROUND_ROBIN -> "Preemptive priority Round Robin immediately preempting lower-priority processes when higher-priority work arrives.";
		case HPF -> "Non-preemptive Highest Priority First dispatching the ready process with the highest numeric priority.";
		case PREEMPTIVE_HPF -> "Preemptive Highest Priority First immediately switching to any newly ready higher-priority process.";
		case HRRN -> "Non-preemptive Highest Response Ratio Next balancing waiting time against execution time to prevent starvation.";
		case MF -> "Non-preemptive Multilevel Feedback Queue demoting CPU-bound processes across priority queues.";
		case PREEMPTIVE_MF -> "Preemptive Multilevel Feedback Queue demoting processes across priority tiers while preempting lower tiers.";
		case MFDQ -> "Multilevel Feedback Queue with exponentially increasing dynamic quanta at lower priority levels.";
		case PREEMPTIVE_MFDQ -> "Preemptive Multilevel Feedback Queue with dynamic per-level quanta.";
		case LINUX_CFS -> "Linux Completely Fair Scheduler (SCHED_OTHER) minimizing virtual runtime weighted by nice/priority.";
		case LINUX_EEVDF -> "Linux 6.6+ Earliest Eligible Virtual Deadline First balancing fair lag eligibility with short-slice virtual deadlines.";
		case LINUX_RT_FIFO -> "Linux Real-Time SCHED_FIFO running highest-priority real-time tasks until completion, blocking, or preemption.";
		case LINUX_RT_RR -> "Linux Real-Time SCHED_RR adding round-robin time-slicing among equal-priority real-time tasks.";
		case LINUX_DEADLINE -> "Linux SCHED_DEADLINE (Earliest Deadline First) prioritizing the active task with the earliest absolute deadline.";
		case LINUX_UNIFIED -> "Unified Linux multi-class hierarchy: SCHED_DEADLINE > Real-Time (FIFO/RR) > CFS Fair > SCHED_IDLE.";
		case WINDOWS_NT_PRIORITY -> "Microsoft Windows NT 32-level fixed real-time (16–31) + dynamic variable (1–15) priority dispatcher with Balance Set Manager.";
		case WINDOWS_11_FOREGROUND_ECOQOS -> "Windows 11 workstation policy giving foreground threads boosted quanta and throttling EcoQoS Efficiency Mode tasks.";
		case MACOS_XNU_TIMESHARE -> "Apple macOS XNU Mach timeshare scheduler dynamically decaying priority as recent CPU usage grows.";
		case MACOS_QOS_UNIFIED -> "Apple macOS XNU Clutch / GCD QoS scheduler prioritizing User-Interactive > User-Initiated > Utility > Background bands.";
		case RATE_MONOTONIC -> "Hard real-time Rate-Monotonic Scheduling (RMS) assigning higher fixed priority to shorter-period periodic tasks.";
		case DEADLINE_MONOTONIC -> "Hard real-time Deadline-Monotonic Scheduling (DMS) assigning higher fixed priority to shorter relative deadlines.";
		case LEAST_LAXITY_FIRST -> "Dynamic real-time Least Laxity First (LLF) prioritizing the task with the smallest remaining slack before its deadline.";
		case ARINC_653_PARTITIONED -> "Safety-critical ARINC 653 time-triggered TDMA partitioning enforcing strict temporal isolation across criticality partitions.";
		case MIXED_CRITICALITY_FP -> "Adaptive Mixed-Criticality (HI/LO) fixed-priority scheduler shedding LO-criticality tasks on HI overrun/pressure.";
		case AI_TIRESIAS_LAS -> "AI GPU cluster Tiresias (Least-Attained Service) prioritizing jobs with minimal attained GPU time without knowing job lengths.";
		case AI_LLM_CONTINUOUS_BATCHING -> "vLLM / Sarathi-Serve style continuous batching protecting latency-sensitive AI_DECODE tokens with chunked AI_PREFILL.";
		case AI_SLO_AWARE_INFERENCE -> "Clockwork-style SLO-aware ML inference running EDF over feasible requests while deferring infeasible overload.";
		case AI_GANG_COSCHEDULING -> "Distributed AI training Gang Co-Scheduling launching sibling worker ranks together across SMP cores.";
		case FREEBSD_ULE -> "FreeBSD ULE scheduler computing a sleep/run interactivity score so interactive & I/O threads preempt heavy CPU batch jobs.";
		case MINIX3_MICROKERNEL -> "Tanenbaum's MINIX 3 16-level strict-priority microkernel scheduler with quantum demotion and periodic sched-server balance boosts.";
		case STRIDE_SCHEDULING -> "Deterministic proportional-share Stride Scheduling advancing pass += (100000 / tickets) for exact CPU share accuracy.";
		case LOTTERY_SCHEDULING -> "Probabilistic proportional-share Lottery Scheduling drawing winning tickets each quantum (deterministic seed).";
		case WEIGHTED_FAIR_QUEUING -> "Weighted Fair Queuing / Deficit Round Robin (WFQ / DRR) allocating starvation-free weighted quantum budgets per round.";
		case RT_DEFERRABLE_SERVER -> "Real-Time Deferrable Server serving urgent aperiodic events from a bounded periodic capacity budget while protecting hard real-time tasks.";
		case VIRTUAL_ROUND_ROBIN -> "Stallings Virtual Round Robin (VRR) routing I/O-unblocked processes to a high-priority auxiliary queue for their leftover unused quantum.";
		case FAIR_SHARE -> "Fair-Share (Group-Fair) scheduler dividing CPU equally across user/tenant groups (prefix before _/-/#) rather than per individual process.";
		case GUARANTEED_SCHEDULING -> "Tanenbaum Guaranteed Scheduling tracking each process's actual-to-entitled CPU ratio (1/N share) and dispatching the most under-served task.";
		case OSTEP_MLFQ_BOOST -> "OSTEP Multilevel Feedback Queue with anti-gaming level allotment (Rule 4) and periodic global priority boost to Q0 (Rule 5) preventing starvation.";
		case HPF_AGING -> "Silberschatz starvation-free Highest Priority First boosting waiting processes' effective priority over time until they run.";
		case RT_SPORADIC_SERVER -> "POSIX SCHED_SPORADIC real-time server replenishing each consumed aperiodic chunk exactly T_s ticks later to preserve the full RMS bound.";
		case RT_CBS -> "Constant Bandwidth Server (EDF-CBS) postponing a task's server deadline d += T on budget overrun to isolate well-behaved real-time tasks.";
		case STOCHASTIC_P2C -> "Mitzenmacher Power of Two Random Choices (P2C) sampling two ready processes at random and running the shorter/higher-priority one in O(1) time.";
		case STOCHASTIC_SOFTMAX -> "Softmax / Boltzmann probabilistic priority scheduler sampling proportionally to exp(0.25 * priority) to prevent strict-priority starvation.";
		case STOCHASTIC_EPSILON_GREEDY -> "Stochastic Epsilon-Greedy adaptive scheduler exploiting shortest remaining time (85%) while exploring uniformly at random (15%).";
		case CUSTOM_PYTHON -> "User-defined custom scheduling policy executed interactively via the local Python 3 bridge.";
		};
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
	 * Instantiates a fresh {@link SchedulingPolicy} with an explicit deterministic PRNG seed
	 * for stochastic policies (deterministic policies ignore {@code randomSeed}).
	 *
	 * @param timeSlice  time quantum in ticks (for time-sharing policies)
	 * @param minPrio    minimum base priority
	 * @param maxPrio    maximum base priority
	 * @param mfLevels   number of multilevel feedback queues
	 * @param randomSeed deterministic PRNG seed for stochastic policies
	 * @return concrete scheduling policy instance
	 */
	public SchedulingPolicy create(int timeSlice, int minPrio, int maxPrio, int mfLevels, long randomSeed) {
		return create(timeSlice, minPrio, maxPrio, mfLevels);
	}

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

	/**
	 * Returns whether {@code name} matches a known user-selectable scheduling policy display name.
	 *
	 * @param name candidate policy display name
	 * @return {@code true} if recognized and user-selectable
	 */
	public static boolean isKnownDisplayName(String name) {
		if (name == null) {
			return false;
		}
		SchedulingPolicyType type = BY_NAME.get(name);
		return type != null && type.isUserSelectable();
	}

	/**
	 * Returns the display names of all user-selectable CPU scheduling policies in registry order.
	 *
	 * @return array of selectable scheduling policy display names
	 */
	public static String[] selectableDisplayNames() {
		return java.util.Arrays.stream(values())
				.filter(SchedulingPolicyType::isUserSelectable)
				.map(SchedulingPolicyType::getDisplayName)
				.toArray(String[]::new);
	}

	/**
	 * Returns the display names of all user-selectable scheduling policies compatible with ICPP.
	 *
	 * @return array of ICPP-compatible scheduling policy display names
	 */
	public static String[] icppDisplayNames() {
		return java.util.Arrays.stream(values())
				.filter(t -> t.isUserSelectable() && t.isIcppSupported())
				.map(SchedulingPolicyType::getDisplayName)
				.toArray(String[]::new);
	}
}
