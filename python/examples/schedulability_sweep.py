#!/usr/bin/env python3
"""Example: High-throughput RMS vs DMS vs EDF vs LLF schedulability sweep via rainbow_sim.

Demonstrates how to run randomized real-time parameter sweeps from Python using Rainbow's
single-JVM ``--batch-stdin`` mode and optionally plot utilization vs deadline-compliance curves.
"""

import random
import sys
import time
from pathlib import Path
from typing import Any

# Allow running directly without pip install
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from rainbow_sim import RainbowClient  # noqa: E402


POLICIES: list[str] = [
    "Rate-Monotonic (RMS)",
    "Deadline-Monotonic (DMS)",
    "Linux SCHED_DEADLINE (EDF)",
    "Least Laxity First (LLF)",
]


def generate_periodic_workload(rng: random.Random, target_util: float) -> dict[str, Any]:
    """Create a 3-task periodic real-time taskset targeting approximately ``target_util``."""
    periods = [6, 10, 15]
    # Split utilization across the 3 tasks using UUniFast-style weights
    weights = [rng.uniform(0.2, 1.0) for _ in periods]
    w_sum = sum(weights)
    processes: list[dict[str, Any]] = []
    for idx, (period, w) in enumerate(zip(periods, weights, strict=True)):
        exec_time = max(1, min(period - 1, round(period * target_util * (w / w_sum))))
        deadline = max(exec_time, period - rng.randint(0, max(0, (period - exec_time) // 2)))
        processes.append(
            {
                "name": f"Task{idx + 1}",
                "activationTime": 0,
                "executionTime": exec_time,
                "basePriority": 20 - idx * 5,
                "schedulingClass": "RT_HI_CRIT",
                "period": period,
                "deadline": deadline,
            }
        )
    return {
        "version": "2.0",
        "schedulingPolicy": "Rate-Monotonic (RMS)",
        "assignmentPolicy": "EDF (Earliest Deadline First)",
        "timeSlice": 1,
        "concurrencyProtocol": "NONE",
        "periodicHorizon": 30,
        "processes": processes,
        "resources": [],
        "accesses": [],
    }


def main() -> None:
    rng = random.Random(42)
    util_levels = [0.65, 0.75, 0.85, 0.95]
    trials_per_level = 25

    t0 = time.perf_counter()
    summary: dict[float, dict[str, int]] = {u: {p: 0 for p in POLICIES} for u in util_levels}

    with RainbowClient() as client:
        for util in util_levels:
            requests: list[dict[str, Any]] = []
            meta: list[str] = []
            for _ in range(trials_per_level):
                scen = generate_periodic_workload(rng, util)
                for pol in POLICIES:
                    requests.append({"scenario": scen, "scheduling": pol})
                    meta.append(pol)
            responses = client.batch_run(requests)
            for pol, resp in zip(meta, responses, strict=True):
                if resp["deadlinesTotal"] > 0 and resp["deadlinesMet"] == resp["deadlinesTotal"]:
                    summary[util][pol] += 1

    elapsed = time.perf_counter() - t0
    total_runs = len(util_levels) * trials_per_level * len(POLICIES)
    print(f"Completed {total_runs} simulations in {elapsed:.2f}s ({total_runs / elapsed:.0f} sims/sec)\n")
    header = f"{'Target U':<10} " + " ".join(f"{p[:22]:>23}" for p in POLICIES)
    print(header)
    print("-" * len(header))
    for util in util_levels:
        row = f"{util:<10.2f} " + " ".join(
            f"{100.0 * summary[util][p] / trials_per_level:22.1f}%" for p in POLICIES
        )
        print(row)


if __name__ == "__main__":
    main()
