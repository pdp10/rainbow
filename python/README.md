# Rainbow Python SDK (`rainbow-sim`)

Thin, zero-dependency Python client wrapping Rainbow's headless Java simulation engine (`--headless`, `--compare`, `--list-policies`, and persistent `--batch-stdin` streaming).

## Quick Start

```bash
# 1. Build Rainbow's runnable JAR (once)
cd ..
./mvnw -B package

# 2. Install the Python wrapper in editable mode (optional)
pip install -e python/

# 3. Run the included RMS/DMS/EDF/LLF schedulability sweep example
python3 python/examples/schedulability_sweep.py
```

## Example Usage

```python
from rainbow_sim import RainbowClient, run_scenario, compare_policies, list_policies

# Inspect all 28 CPU policies, 11 assignment policies, and 6 lock protocols
print(list_policies()["schedulingPolicies"])

# Run a YAML scenario with live overrides + tick-by-tick timeline
res = run_scenario(
    "examples/realtime-nasa_mars_pathfinder_rms_pi.yaml",
    protocol="PRIORITY_INHERITANCE",
    timeline=True,
)
print(res["ticks"], res["deadlinesMet"], res["averageResponseTime"])

# Benchmark all 28 CPU policies side-by-side
bench = compare_policies("examples/realtime-satellite_edf_srp_attitude.yaml", mode="cpu")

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
