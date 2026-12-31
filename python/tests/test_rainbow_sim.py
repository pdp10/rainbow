"""End-to-end tests for the Python rainbow_sim wrapper against the compiled Rainbow JAR."""

import sys
import tempfile
import tomllib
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
    def test_python_runtime_and_package_metadata_target_313_plus(self) -> None:
        self.assertGreaterEqual(sys.version_info, (3, 13))
        pyproject = tomllib.loads((REPO_ROOT / "python" / "pyproject.toml").read_text(encoding="utf-8"))
        self.assertEqual(pyproject["project"]["requires-python"], ">=3.13")
        self.assertEqual(pyproject["project"]["license"], "GPL-3.0-or-later")
        self.assertTrue((REPO_ROOT / "python" / "rainbow_sim" / "py.typed").is_file())

    def test_list_policies_reports_all_suites(self) -> None:
        info = list_policies()
        self.assertTrue(info["ok"])
        self.assertGreaterEqual(len(info["schedulingPolicies"]), 48)
        self.assertEqual(len(info["assignmentPolicies"]), 17)
        self.assertEqual(len(info["concurrencyProtocols"]), 6)
        self.assertIn("Windows NT Priority (32-Level)", info["schedulingPolicies"])
        self.assertIn("macOS QoS Unified (XNU Clutch)", info["schedulingPolicies"])
        self.assertIn("FreeBSD ULE (Interactive)", info["schedulingPolicies"])
        self.assertIn("MINIX 3 Microkernel (16-Level)", info["schedulingPolicies"])
        self.assertIn("Virtual Round Robin (VRR)", info["schedulingPolicies"])
        self.assertIn("Fair-Share Scheduling (Group-Fair)", info["schedulingPolicies"])
        self.assertIn("Constant Bandwidth Server (EDF-CBS)", info["schedulingPolicies"])
        self.assertIn("ARINC 653 Partitioned (TDMA)", info["schedulingPolicies"])
        self.assertIn("AI Tiresias (Least-Attained Service)", info["schedulingPolicies"])
        self.assertIn("Power of Two Choices (P2C)", info["schedulingPolicies"])
        self.assertIn("Softmax Probabilistic Priority (Boltzmann)", info["schedulingPolicies"])
        self.assertIn("Epsilon-Greedy Adaptive (Stochastic)", info["schedulingPolicies"])
        self.assertIn("AI Dominant Resource Fairness (DRF)", info["assignmentPolicies"])
        self.assertIn("Lottery Ticket (Proportional-Share)", info["assignmentPolicies"])
        self.assertIn("Power of Two Choices (P2C)", info["assignmentPolicies"])
        self.assertIn("Banker's Algorithm (Deadlock Avoidance)", info["assignmentPolicies"])
        self.assertIn("Aging Priority (Starvation-Free)", info["assignmentPolicies"])
        self.assertIn("Wait-Die (Deadlock Prevention)", info["assignmentPolicies"])

    def test_run_scenario_from_yaml_path_and_timeline(self) -> None:
        scenario = REPO_ROOT / "examples" / "realtime-nasa_mars_pathfinder_rms_pi.yaml"
        res = run_scenario(scenario, timeline=True)
        self.assertTrue(res["ok"])
        self.assertFalse(res["deadlock"])
        self.assertGreater(res["ticks"], 0)
        self.assertIn("timeline", res)
        self.assertGreater(len(res["timeline"]), 0)
        self.assertEqual(res["deadlinesMet"], res["deadlinesTotal"])
        self.assertGreaterEqual(res["jainsFairnessIndex"], 0.0)
        self.assertLessEqual(res["jainsFairnessIndex"], 1.0)
        self.assertIn("contextSwitches", res)
        self.assertIn("averageSlowdown", res)
        self.assertIn("readyWaitTime", res["processes"][0])
        self.assertIn("blockedWaitTime", res["processes"][0])
        self.assertIn("deadlineLateness", res["processes"][0])

    def test_compare_policies_across_all_cpu_policies(self) -> None:
        scenario = REPO_ROOT / "examples" / "realtime-satellite_edf_srp_attitude.yaml"
        bench = compare_policies(scenario, mode="cpu")
        self.assertTrue(bench["ok"])
        self.assertEqual(len(bench["results"]), 48)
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
                {
                    "name": "Fg",
                    "activationTime": 0,
                    "executionTime": 4,
                    "basePriority": 10,
                    "schedulingClass": "WIN_FOREGROUND",
                },
                {
                    "name": "Bg",
                    "activationTime": 0,
                    "executionTime": 4,
                    "basePriority": 4,
                    "schedulingClass": "WIN_ECOQOS",
                },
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

            # Compare with custom Python policy -> 48 built-in + 1 custom = 49 variants!
            bench = compare_policies(yaml_path, mode="cpu", python_policy=stride_script)
            self.assertEqual(len(bench["results"]), 49)
            self.assertTrue(any("stride_scheduling.py" in r["variant"] for r in bench["results"]))

        # Also verify UUniFast periodic workload generator
        periodic = ScenarioBuilder.uunifast_periodic([6, 10, 15], target_utilization=0.75, horizon=30)
        p_res = run_scenario(periodic.to_dict())
        self.assertTrue(p_res["ok"])
        self.assertFalse(p_res["deadlock"])

    def test_all_bundled_custom_python_policies_execute_cleanly(self) -> None:
        scenario = REPO_ROOT / "examples" / "scheduler-round_robin_timesharing.yaml"
        policies_dir = REPO_ROOT / "python" / "examples" / "custom_policies"
        policy_files = sorted(policies_dir.glob("*.py"))
        self.assertGreaterEqual(len(policy_files), 4)
        with RainbowClient() as client:
            for script in policy_files:
                with self.subTest(policy=script.name):
                    res = client.run(scenario, python_policy=script, timeline=True)
                    self.assertTrue(res["ok"])
                    self.assertFalse(res["deadlock"])
                    self.assertEqual(res["schedulingPolicy"], "Custom Policy (Python)")
                    self.assertGreater(len(res["timeline"]), 0)

    def test_missing_jar_and_invalid_argument_types_raise_clear_errors(self) -> None:
        with self.assertRaises(FileNotFoundError):
            RainbowClient(jar_path="/nonexistent/path/to/rainbow.jar")
        with self.assertRaises(TypeError):
            run_scenario(12345)  # type: ignore[arg-type]

    def test_missing_file_invalid_compare_mode_and_broken_python_policies_raise_cli_error(self) -> None:
        with self.assertRaises(RainbowCliError):
            run_scenario(REPO_ROOT / "examples" / "does_not_exist.yaml")

        scenario = REPO_ROOT / "examples" / "windows-balance_set_starvation.yaml"
        with self.assertRaises(RainbowCliError):
            compare_policies(scenario, mode="unsupported_mode")

        with self.assertRaises(RainbowCliError):
            run_scenario(scenario, python_policy=REPO_ROOT / "python" / "does_not_exist.py")

        with self.assertRaises(RainbowCliError) as ctx_syntax:
            run_scenario(scenario, python_policy_source="def select_next(r, t, c:\n    return 0\n")
        self.assertIn("SyntaxError", str(ctx_syntax.exception))

        with self.assertRaises(RainbowCliError) as ctx_missing:
            run_scenario(scenario, python_policy_source="def unrelated(): return 0\n")
        self.assertIn("select_next", str(ctx_missing.exception))

        with self.assertRaises(RainbowCliError) as ctx_runtime:
            run_scenario(
                scenario,
                python_policy_source="def select_next(ready, tick, ctx):\n    raise RuntimeError('kaboom')\n",
            )
        self.assertIn("kaboom", str(ctx_runtime.exception))

    def test_persistent_client_recovers_after_failed_request(self) -> None:
        valid = REPO_ROOT / "examples" / "scheduler-fifo.yaml"
        with RainbowClient() as client:
            with self.assertRaises(RainbowCliError):
                client.run({"version": "1.0", "processes": []})
            # Same persistent JVM must stay healthy for subsequent requests
            res = client.run(valid)
            self.assertTrue(res["ok"])
            self.assertFalse(res["deadlock"])

    def test_scenario_builder_unsuccessful_inputs_and_invalid_access_rejected(self) -> None:
        with self.assertRaises(ValueError):
            ScenarioBuilder.uunifast_periodic([])
        with self.assertRaises(ValueError):
            ScenarioBuilder.uunifast_periodic([1, 6])
        with self.assertRaises(ValueError):
            ScenarioBuilder.uunifast_periodic([6, 10], target_utilization=0.0)
        with self.assertRaises(ValueError):
            ScenarioBuilder.uunifast_periodic([6, 10], horizon=0)

        # Access referencing an undefined resource must be rejected by Rainbow's YAML validator
        bad_builder = (
            ScenarioBuilder()
            .add_process("P1", 0, 4, base_priority=2)
            .add_access("P1", "MissingResource", 0, 2)
        )
        with self.assertRaises(RainbowCliError):
            run_scenario(bad_builder.to_dict())

    def test_ai_suite_scenarios_and_ucb_bandit_python_policy(self) -> None:
        ai_scenario = REPO_ROOT / "examples" / "ai-llm_prefill_vs_decode_chunking.yaml"
        res = run_scenario(ai_scenario, timeline=True)
        self.assertTrue(res["ok"])
        self.assertFalse(res["deadlock"])
        self.assertEqual(res["deadlinesMet"], res["deadlinesTotal"])

        ucb_script = REPO_ROOT / "python" / "examples" / "custom_policies" / "ucb_bandit_scheduler.py"
        ucb_res = run_scenario(ai_scenario, python_policy=ucb_script, timeline=True)
        self.assertTrue(ucb_res["ok"])
        self.assertFalse(ucb_res["deadlock"])
        self.assertTrue(any("UCB1 picked" in step["decisionReason"] for step in ucb_res["timeline"]))

    def test_overhead_overrides_auto_hyperperiod_and_diagnostics(self) -> None:
        rt_scenario = REPO_ROOT / "examples" / "linux-periodic_edf_rt_control.yaml"
        res = run_scenario(
            rt_scenario,
            context_switch_cost=1,
            migration_cost=2,
            periodic_horizon="auto",
            diagnostics=True,
        )
        self.assertTrue(res["ok"])
        self.assertEqual(res["contextSwitchCost"], 1)
        self.assertEqual(res["migrationCost"], 2)
        self.assertGreater(res["periodicHorizon"], 0)
        self.assertIsInstance(res["diagnostics"], list)
        self.assertGreaterEqual(len(res["diagnostics"]), 1)

    def test_stochastic_suite_and_seed_reproducibility(self) -> None:
        stoch_scenario = REPO_ROOT / "examples" / "stochastic-power_of_two_choices_smp.yaml"
        r1 = run_scenario(stoch_scenario, random_seed=777, timeline=True)
        r2 = run_scenario(stoch_scenario, random_seed=777, timeline=True)
        self.assertTrue(r1["ok"])
        self.assertFalse(r1["deadlock"])
        self.assertEqual(r1["randomSeed"], 777)
        self.assertEqual(r1["timeline"], r2["timeline"])

        builder = (
            ScenarioBuilder(
                scheduling_policy="Softmax Probabilistic Priority (Boltzmann)",
                assignment_policy="Lottery Ticket (Proportional-Share)",
                time_slice=2,
                random_seed=99,
                title="Seeded Softmax Test",
            )
            .add_process("High", 0, 5, base_priority=16)
            .add_process("Low", 0, 5, base_priority=2)
        )
        res = run_scenario(builder.to_dict())
        self.assertTrue(res["ok"])
        self.assertEqual(res["randomSeed"], 99)


if __name__ == "__main__":
    unittest.main()
