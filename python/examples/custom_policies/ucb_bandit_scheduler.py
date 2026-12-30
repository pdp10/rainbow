"""UCB1 Online Multi-Armed Bandit adaptive scheduler for Rainbow.

Demonstrates how an online reinforcement-learning / bandit policy can be prototyped
in ~40 lines of pure Python (zero ML dependencies) and benchmarked directly against
Rainbow's built-in OS, RTOS, and AI cluster schedulers.

Each runnable process is treated as an arm whose empirical reward favors:
- Urgent remaining work / tight deadlines (short completion payoff)
- Waiting age bonus (starvation prevention)
- UCB1 exploration term sqrt(2 * ln(N) / n_i) balancing exploration vs. exploitation
"""

import math

pulls = {}
total_pulls = 0


def policy_name():
    return "UCB1 Online Bandit (Adaptive RL)"


def select_next(ready, tick, ctx):
    global total_pulls
    total_pulls += 1
    best_idx = 0
    best_score = -1e18

    for idx, p in enumerate(ready):
        pid = p["id"]
        n_i = pulls.get(pid, 0)
        wait_age = max(0, tick - p.get("readySinceTick", tick))
        rem = max(1, p.get("remainingTime", 1))
        prio = p.get("activePriority", 0)

        # Immediate empirical utility: fast completion + priority + anti-starvation age
        exploitation = (2.0 / rem) + (0.15 * prio) + (0.25 * wait_age)
        # UCB1 exploration bonus for under-sampled jobs
        exploration = math.sqrt(2.0 * math.log(total_pulls + 1.0) / (n_i + 1.0))
        score = exploitation + exploration

        if score > best_score:
            best_score = score
            best_idx = idx

    chosen = ready[best_idx]
    pulls[chosen["id"]] = pulls.get(chosen["id"], 0) + 1
    return (
        best_idx,
        f"UCB1 picked {chosen['name']} (score={best_score:.2f}, pulls={pulls[chosen['id']]})",
    )


def should_preempt(candidate, running, tick, ctx):
    # Preempt immediately if a brand-new job with strictly higher priority arrives
    return pulls.get(candidate["id"], 0) == 0 and candidate["activePriority"] > running["activePriority"]


def time_slice(running, default_slice, tick, ctx):
    return max(1, default_slice)
