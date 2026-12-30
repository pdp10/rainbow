"""End-to-end tests for the Python rainbow_sim wrapper against the compiled Rainbow JAR."""

from __future__ import annotations

import sys
import unittest
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(REPO_ROOT / "python"))

from rainbow_sim import (  # noqa: E402
    RainbowClient,
    RainbowCliError,
    ScenarioBuilder,
    compare_policies,
    list_policies,
    run_scenario,
)


class RainbowSimTest(unittest.TestCase):
    def test_list_policies_reports_all_suites(self) -> None:
        info = list_policies()
        self.assertTrue(info["ok"])
        self.assertGreaterEqual(len(info["schedulingPolicies"]), 28)
        self.assertEqual(len(info["assignmentPolicies"]), 11)
        self.assertEqual(len(info["concurrencyProtocols"]), 6)
        self.assertIn("Windows NT Priority (32-Level)", info["schedulingPolicies"])
        self.assertIn("macOS QoS Unified (XNU Clutch)", info["schedulingPolicies"])
        self.assertIn("ARINC 653 Partitioned (TDMA)", info["schedulingPolicies"])

    def test_run_scenario_from_yaml_path_and_timeline(self) -> None:
        scenario = REPO_ROOT / "examples" / "realtime-nasa_mars_pathfinder_rms_pi.yaml"
        res = run_scenario(scenario, timeline=True)
        self.assertTrue(res["ok"])
        self.assertFalse(res["deadlock"])
        self.assertGreater(res["ticks"], 0)
        self.assertIn("timeline", res)
        self.assertGreater(len(res["timeline"]), 0)
        self.assertEqual(res["deadlinesMet"], res["deadlinesTotal"])

    def test_compare_policies_across_all_28_cpu_policies(self) -> None:
        scenario = REPO_ROOT / "examples" / "realtime-satellite_edf_srp_attitude.yaml"
        bench = compare_policies(scenario, mode="cpu")
        self.assertTrue(bench["ok"])
        self.assertEqual(len(bench["results"]), 28)
        for row in bench["results"]:
            self.assertFalse(row["deadlock"], f"Unexpected deadlock for {row['variant']}")

    def test_persistent_batch_client_accepts_dicts_and_overrides(self) -> None:
        inline_scenario = {
            "version": "2.0",
            "schedulingPolicy": "Windows NT Priority (32-Level)",
            "assignmentPolicy": "Windows SRW Lock (Fair RW)",
            "timeSlice": 2,
            "concurrencyProtocol": "WINDOWS_AUTOBOOST",
            "processes": [
                {"name": "Fg", "activationTime": 0, "executionTime": 4, "basePriority": 10, "schedulingClass": "WIN_FOREGROUND"},
                {"name": "Bg", "activationTime": 0, "executionTime": 4, "basePriority": 4, "schedulingClass": "WIN_ECOQOS"},
            ],
            "resources": [],
            "accesses": [],
        }
        with RainbowClient() as client:
            batch = client.batch_run(
                [
                    {"scenario": inline_scenario},
                    {"scenario": inline_scenario, "scheduling": "macOS QoS Unified (XNU Clutch)", "cores": 2},
                    {"file": str(REPO_ROOT / "examples" / "windows-balance_set_starvation.yaml")},
                ]
            )
        self.assertEqual(len(batch), 3)
        for r in batch:
            self.assertTrue(r["ok"])
            self.assertFalse(r["deadlock"])
        self.assertEqual(batch[1]["cpuCores"], 2)

    def test_invalid_scenario_raises_rainbow_cli_error(self) -> None:
        with self.assertRaises(RainbowCliError):
            run_scenario({"version": "1.0", "processes": []})

    def test_scenario_builder_saves_valid_yaml_and_runs_custom_python_policy(self) -> None:
        import tempfile

        builder = (
            ScenarioBuilder(
                scheduling_policy="Round Robin",
                assignment_policy="Highest Priority First",
                time_slice=2,
                concurrency_protocol="PRIORITY_INHERITANCE",
                title="Python Builder Scenario",
            )
            .add_resource("BusMutex", preemptive=False, multiplicity=1, ceiling_priority=20)
            .add_process("Low", 0, 5, base_priority=2)
            .add_process("High", 1, 3, base_priority=20, deadline=8)
            .add_access("Low", "BusMutex", 0, 3)
            .add_access("High", "BusMutex", 0, 2)
        )
        stride_script = REPO_ROOT / "python" / "examples" / "custom_policies" / "stride_scheduling.py"
        with tempfile.TemporaryDirectory() as tmpdir:
            yaml_path = builder.save_yaml(Path(tmpdir) / "generated.yaml")
            self.assertTrue(yaml_path.is_file())
            res = run_scenario(yaml_path, python_policy=stride_script, timeline=True)
            self.assertTrue(res["ok"])
            self.assertFalse(res["deadlock"])
            self.assertEqual(res["schedulingPolicy"], "Custom Policy (Python)")

            # Compare with custom Python policy -> 28 built-in + 1 custom = 29 variants!
            bench = compare_policies(yaml_path, mode="cpu", python_policy=stride_script)
            self.assertEqual(len(bench["results"]), 29)
            self.assertTrue(any("stride_scheduling.py" in r["variant"] for r in bench["results"]))

        # Also verify UUniFast periodic workload generator
        periodic = ScenarioBuilder.uunifast_periodic([6, 10, 15], target_utilization=0.75, horizon=30)
        p_res = run_scenario(periodic.to_dict())
        self.assertTrue(p_res["ok"])
        self.assertFalse(p_res["deadlock"])


if __name__ == "__main__":
    unittest.main()
