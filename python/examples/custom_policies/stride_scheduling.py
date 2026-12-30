"""Waldspurger & Weihl Stride Scheduling (deterministic proportional-share) for Rainbow."""

from typing import Any

type ProcessInfo = dict[str, Any]
type ContextInfo = dict[str, Any]

PASS: dict[str, int] = {}
STRIDE_NUMERATOR = 10000


def policy_name() -> str:
    return "Stride Scheduling (Python)"


def _tickets(proc: ProcessInfo) -> int:
    return max(1, int(proc["activePriority"]) + 51)


def select_next(ready: list[ProcessInfo], tick: int, context: ContextInfo) -> tuple[int, str]:
    for proc in ready:
        PASS.setdefault(proc["name"], 0)
    best_idx = min(range(len(ready)), key=lambda i: (PASS[ready[i]["name"]], ready[i]["id"]))
    chosen = ready[best_idx]
    PASS[chosen["name"]] += STRIDE_NUMERATOR // _tickets(chosen)
    return best_idx, f"Stride picked {chosen['name']} (pass={PASS[chosen['name']]})"


def should_preempt(
    candidate: ProcessInfo,
    running: ProcessInfo,
    tick: int,
    context: ContextInfo,
) -> bool:
    return int(candidate["activePriority"]) > int(running["activePriority"])
