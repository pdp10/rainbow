"""Waldspurger & Weihl Stride Scheduling (deterministic proportional-share) for Rainbow."""

PASS: dict[str, int] = {}
STRIDE_NUMERATOR = 10000


def policy_name() -> str:
    return "Stride Scheduling (Python)"


def _tickets(proc: dict) -> int:
    return max(1, int(proc["activePriority"]) + 51)


def select_next(ready: list[dict], tick: int, context: dict):
    for proc in ready:
        PASS.setdefault(proc["name"], 0)
    best_idx = min(range(len(ready)), key=lambda i: (PASS[ready[i]["name"]], ready[i]["id"]))
    chosen = ready[best_idx]
    PASS[chosen["name"]] += STRIDE_NUMERATOR // _tickets(chosen)
    return best_idx, f"Stride picked {chosen['name']} (pass={PASS[chosen['name']]})"


def should_preempt(candidate: dict, running: dict, tick: int, context: dict) -> bool:
    return candidate["activePriority"] > running["activePriority"]
