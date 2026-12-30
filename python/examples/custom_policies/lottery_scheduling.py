"""Deterministic Ticket / Lottery Scheduling policy for Rainbow."""

import random

RNG = random.Random(42)


def policy_name() -> str:
    return "Lottery Scheduling (Python)"


def select_next(ready: list[dict], tick: int, context: dict):
    tickets = [max(1, int(proc["activePriority"]) + 51) for proc in ready]
    total = sum(tickets)
    draw = RNG.randint(1, total)
    acc = 0
    for idx, t in enumerate(tickets):
        acc += t
        if draw <= acc:
            return idx, f"Lottery ticket {draw}/{total} -> {ready[idx]['name']}"
    return 0
