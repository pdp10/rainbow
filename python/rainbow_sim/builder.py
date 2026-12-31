"""Fluent scenario builder & workload generators producing schema-valid Rainbow v2.0 YAML."""

import json
import os
import random
from collections.abc import Sequence
from pathlib import Path
from typing import Any, Self

type PathInput = str | os.PathLike[str]


def _dump_yaml(doc: dict[str, Any]) -> str:
    """Serialize a Rainbow v2.0 configuration dict to clean block YAML (falls back to JSON if PyYAML absent)."""
    try:
        import yaml

        return (
            "# yaml-language-server: $schema=../schemas/rainbow-configuration.schema.json\n"
            + yaml.safe_dump(doc, sort_keys=False, default_flow_style=False, allow_unicode=True)
        )
    except ImportError:
        return json.dumps(doc, indent=2) + "\n"


class ScenarioBuilder:
    """Fluent builder for constructing, saving, and simulating Rainbow v2.0 scenarios in Python."""

    def __init__(
        self,
        scheduling_policy: str = "Round Robin",
        assignment_policy: str = "First In First Out",
        time_slice: int = 2,
        *,
        concurrency_protocol: str = "NONE",
        cpu_cores: int = 1,
        periodic_horizon: int = 0,
        context_switch_cost: int = 0,
        migration_cost: int = 0,
        random_seed: int | None = None,
        title: str = "",
        category: str = "",
        description: str = "",
    ) -> None:
        self.scheduling_policy = scheduling_policy
        self.assignment_policy = assignment_policy
        self.time_slice = max(1, int(time_slice))
        self.concurrency_protocol = concurrency_protocol
        self.cpu_cores = max(1, min(16, int(cpu_cores)))
        self.periodic_horizon = max(0, int(periodic_horizon))
        self.context_switch_cost = max(0, int(context_switch_cost))
        self.migration_cost = max(0, int(migration_cost))
        self.random_seed = int(random_seed) if random_seed is not None else None
        self.title = title
        self.category = category
        self.description = description
        self._processes: list[dict[str, Any]] = []
        self._resources: list[dict[str, Any]] = []
        self._accesses: list[dict[str, Any]] = []

    def add_process(
        self,
        name: str,
        activation_time: int,
        execution_time: int,
        base_priority: int = 0,
        *,
        scheduling_class: str | None = None,
        deadline: int | None = None,
        period: int | None = None,
        runtime: int | None = None,
        cpu_affinity: Sequence[int] | None = None,
    ) -> Self:
        """Append a process to the scenario."""
        proc: dict[str, Any] = {
            "name": name,
            "activationTime": int(activation_time),
            "executionTime": int(execution_time),
            "basePriority": int(base_priority),
        }
        if scheduling_class:
            proc["schedulingClass"] = scheduling_class
        if deadline is not None and deadline > 0:
            proc["deadline"] = int(deadline)
        if period is not None and period > 0:
            proc["period"] = int(period)
        if runtime is not None and runtime > 0:
            proc["runtime"] = int(runtime)
        if cpu_affinity:
            proc["cpuAffinity"] = [int(c) for c in cpu_affinity]
        self._processes.append(proc)
        return self

    def add_resource(
        self,
        name: str,
        *,
        preemptive: bool = False,
        multiplicity: int = 1,
        ceiling_priority: int = 10,
    ) -> Self:
        """Append a preemptive or non-preemptive shared resource."""
        res: dict[str, Any] = {
            "name": name,
            "preemptive": bool(preemptive),
            "multiplicity": max(1, int(multiplicity)),
        }
        if not preemptive:
            res["ceilingPriority"] = int(ceiling_priority)
        self._resources.append(res)
        return self

    def add_access(
        self,
        process_name: str,
        resource_name: str,
        request_time: int,
        request_duration: int,
        *,
        mode: str = "WRITE",
    ) -> Self:
        """Append a resource access request for an existing process and resource."""
        acc: dict[str, Any] = {
            "processName": process_name,
            "resourceName": resource_name,
            "requestTime": int(request_time),
            "requestDuration": int(request_duration),
        }
        if mode and mode.upper() != "WRITE":
            acc["mode"] = mode.upper()
        self._accesses.append(acc)
        return self

    def to_dict(self) -> dict[str, Any]:
        """Return a schema-valid Rainbow v2.0 configuration dictionary."""
        doc: dict[str, Any] = {"version": "2.0"}
        if self.title or self.category or self.description:
            meta: dict[str, str] = {}
            if self.title:
                meta["title"] = self.title
            if self.category:
                meta["category"] = self.category
            if self.description:
                meta["description"] = self.description
            doc["metadata"] = meta
        doc["schedulingPolicy"] = self.scheduling_policy
        doc["assignmentPolicy"] = self.assignment_policy
        doc["timeSlice"] = self.time_slice
        doc["concurrencyProtocol"] = self.concurrency_protocol
        if self.cpu_cores > 1:
            doc["cpuCores"] = self.cpu_cores
        if self.periodic_horizon > 0:
            doc["periodicHorizon"] = self.periodic_horizon
        if self.context_switch_cost > 0:
            doc["contextSwitchCost"] = self.context_switch_cost
        if self.migration_cost > 0:
            doc["migrationCost"] = self.migration_cost
        if self.random_seed is not None:
            doc["randomSeed"] = self.random_seed
        doc["processes"] = list(self._processes)
        doc["resources"] = list(self._resources)
        doc["accesses"] = list(self._accesses)
        return doc

    def save_yaml(self, path: PathInput) -> Path:
        """Write this scenario as a Rainbow v2.0 YAML file directly openable in the Rainbow GUI."""
        out = Path(path).expanduser().resolve()
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_text(_dump_yaml(self.to_dict()), encoding="utf-8")
        return out

    @classmethod
    def uunifast_periodic(
        cls,
        periods: Sequence[int],
        target_utilization: float = 0.80,
        *,
        horizon: int = 30,
        seed: int = 42,
        scheduling_policy: str = "Rate-Monotonic (RMS)",
        title: str = "Generated Periodic Real-Time Workload",
    ) -> Self:
        """Generate a periodic real-time workload with UUniFast utilization splitting."""
        if not periods:
            raise ValueError("periods must contain at least one positive integer period (>= 2)")
        if any(int(p) < 2 for p in periods):
            raise ValueError("every period must be >= 2 ticks")
        if target_utilization <= 0:
            raise ValueError("target_utilization must be positive")
        if horizon <= 0:
            raise ValueError("horizon must be positive")
        rng = random.Random(seed)
        builder = cls(
            scheduling_policy=scheduling_policy,
            assignment_policy="EDF (Earliest Deadline First)",
            time_slice=1,
            periodic_horizon=horizon,
            title=title,
            category="Python Generated",
        )
        weights = [rng.uniform(0.2, 1.0) for _ in periods]
        w_sum = sum(weights)
        for idx, (period, w) in enumerate(zip(periods, weights, strict=True)):
            exec_time = max(1, min(period - 1, round(period * target_utilization * (w / w_sum))))
            builder.add_process(
                name=f"Task{idx + 1}",
                activation_time=0,
                execution_time=exec_time,
                base_priority=max(1, 30 - idx * 5),
                scheduling_class="RT_HI_CRIT",
                period=period,
                deadline=period,
            )
        return builder
