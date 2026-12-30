"""Deterministic Ticket / Lottery Scheduling policy for Rainbow."""

import random
from typing import Any

type ProcessInfo = dict[str, Any]
type ContextInfo = dict[str, Any]

RNG = random.Random(42)


def policy_name() -> str:
    return "Lottery Scheduling (Python)"


def select_next(ready: list[ProcessInfo], tick: int, context: ContextInfo) -> int | tuple[int, str]:
    tickets = [max(1, int(proc["activePriority"]) + 51) for proc in ready]
    total = sum(tickets)
    draw = RNG.randint(1, total)
    acc = 0
    for idx, t in enumerate(tickets):
        acc += t
        if draw <= acc:
            return idx, f"Lottery ticket {draw}/{total} -> {ready[idx]['name']}"
    return 0
