# Rainbow Python SDK (`rainbow-sim`)

Thin, zero-dependency Python 3.13+ client wrapping Rainbow's headless Java simulation engine (`--headless`, `--compare`, `--list-policies`, and persistent `--batch-stdin` streaming).

## Requirements

- **Python 3.13+** (zero runtime dependencies; optional `[data]` extra for `pandas`, `matplotlib`, and `pyyaml`)
- **Java 25+** with Rainbow's built runnable JAR (`./mvnw -B package`)

## Quick Start

```bash
# 1. Build Rainbow's runnable JAR (once)
cd ..
./mvnw -B package

# 2. Install the Python wrapper in editable mode (optional)
pip install -e python/

# 3. Run the Python SDK test suite (treating warnings as errors)
python3 -W error -m unittest discover -s python/tests -v

# 4. Run the included RMS/DMS/EDF/LLF schedulability sweep example
python3 python/examples/schedulability_sweep.py
```

## Example Usage

```python
from rainbow_sim import (
    RainbowClient,
    ScenarioBuilder,
    run_scenario,
    compare_policies,
    list_policies,
)

# 1. Inspect all 45 CPU policies, 15 assignment policies, and 6 lock protocols
print(list_policies()["schedulingPolicies"])

# 2. Generate a scenario in Python, save schema-valid YAML (openable in Rainbow GUI), and run it
yaml_path = (
    ScenarioBuilder(scheduling_policy="Round Robin", time_slice=2, title="My Experiment")
    .add_resource("BusMutex", preemptive=False, multiplicity=1, ceiling_priority=20)
    .add_process("Low", 0, 5, base_priority=2)
    .add_process("High", 1, 3, base_priority=20, deadline=8)
    .add_access("Low", "BusMutex", 0, 3)
    .add_access("High", "BusMutex", 0, 2)
    .save_yaml("/tmp/my_experiment.yaml")
)

# 3. Run with a custom Python scheduling policy & benchmark it against all 45 built-in OS policies!
res = run_scenario(
    yaml_path,
    python_policy="python/examples/custom_policies/stride_scheduling.py",
    timeline=True,
)
bench = compare_policies(
    yaml_path,
    mode="cpu",
    python_policy="python/examples/custom_policies/stride_scheduling.py",
)
print(len(bench["results"]), "variants benchmarked")

# High-throughput batch sweeps inside a single persistent JVM
with RainbowClient() as client:
    results = client.batch_run([
        {"file": "examples/windows-nt_wakeup_boost_decay.yaml"},
        {"file": "examples/macos-gcd_qos_clutch_apple_silicon_smp.yaml", "cores": 4},
        {
            "scenario": {
                "version": "2.0",
                "schedulingPolicy": "Rate-Monotonic (RMS)",
                "assignmentPolicy": "First In First Out",
                "timeSlice": 1,
                "periodicHorizon": 24,
                "processes": [
                    {"name": "T1", "activationTime": 0, "executionTime": 2, "basePriority": 10, "period": 6, "deadline": 6},
                    {"name": "T2", "activationTime": 0, "executionTime": 3, "basePriority": 5, "period": 12, "deadline": 12},
                ],
                "resources": [],
                "accesses": [],
            }
        },
    ])
```
