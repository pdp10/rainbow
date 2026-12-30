"""Preemptive Priority Scheduling with Linear Anti-Starvation Aging for Rainbow."""

from typing import Any

type ProcessInfo = dict[str, Any]
type ContextInfo = dict[str, Any]


def policy_name() -> str:
    return "Aging Priority (Python)"


def _effective_prio(proc: ProcessInfo, tick: int) -> int:
    since = int(proc.get("readySinceTick", -1))
    waited = max(0, tick - since) if since >= 0 else 0
    return int(proc["activePriority"]) + (waited // 2)


def select_next(ready: list[ProcessInfo], tick: int, context: ContextInfo) -> tuple[int, str]:
    best = max(range(len(ready)), key=lambda i: (_effective_prio(ready[i], tick), -i))
    eff = _effective_prio(ready[best], tick)
    return best, f"Aging effective prio={eff}"


def should_preempt(
    candidate: ProcessInfo,
    running: ProcessInfo,
    tick: int,
    context: ContextInfo,
) -> bool:
    return _effective_prio(candidate, tick) > int(running["activePriority"])


def time_slice(
    running: ProcessInfo,
    default_slice: int,
    tick: int,
    context: ContextInfo,
) -> int:
    return max(1, int(default_slice))
