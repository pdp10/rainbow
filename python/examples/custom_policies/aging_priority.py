"""Preemptive Priority Scheduling with Linear Anti-Starvation Aging for Rainbow."""


def policy_name() -> str:
    return "Aging Priority (Python)"


def _effective_prio(proc: dict, tick: int) -> int:
    since = proc.get("readySinceTick", -1)
    waited = max(0, tick - since) if since >= 0 else 0
    return int(proc["activePriority"]) + (waited // 2)


def select_next(ready: list[dict], tick: int, context: dict):
    best = max(range(len(ready)), key=lambda i: (_effective_prio(ready[i], tick), -i))
    eff = _effective_prio(ready[best], tick)
    return best, f"Aging effective prio={eff}"


def should_preempt(candidate: dict, running: dict, tick: int, context: dict) -> bool:
    return _effective_prio(candidate, tick) > int(running["activePriority"])


def time_slice(running: dict, default_slice: int, tick: int, context: dict) -> int:
    return max(1, int(default_slice))
