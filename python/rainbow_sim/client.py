"""Subprocess and persistent JSONL-streaming client for Rainbow's headless CLI."""

import json
import os
import subprocess
from collections.abc import Iterable, Mapping, Sequence
from pathlib import Path
from types import TracebackType
from typing import Any, Self

type PathInput = str | os.PathLike[str]
type ScenarioInput = PathInput | Mapping[str, Any]


class RainbowCliError(RuntimeError):
    """Raised when the underlying Rainbow headless JVM reports an error."""


def find_rainbow_jar(jar_path: PathInput | None = None) -> Path:
    """Locate the shaded Rainbow JAR (explicit path, RAINBOW_JAR env var, or repo target/)."""
    if jar_path is not None:
        p = Path(jar_path).expanduser().resolve()
        if not p.is_file():
            raise FileNotFoundError(f"Rainbow JAR not found at {p}")
        return p

    env_jar = os.environ.get("RAINBOW_JAR")
    if env_jar:
        p = Path(env_jar).expanduser().resolve()
        if p.is_file():
            return p

    # Search relative to CWD and relative to this package's parent repository directory.
    search_roots = [Path.cwd(), Path(__file__).resolve().parents[2]]
    for root in search_roots:
        target = root / "target"
        if target.is_dir():
            candidates = sorted(target.glob("rainbow-*-jar-with-dependencies.jar"), reverse=True)
            if candidates:
                return candidates[0].resolve()

    raise FileNotFoundError(
        "Could not locate target/rainbow-*-jar-with-dependencies.jar. "
        "Build Rainbow with './mvnw -B package' or set RAINBOW_JAR."
    )


def _scenario_to_payload(scenario: ScenarioInput) -> dict[str, Any]:
    """Normalize a scenario YAML path or Python dict into a --batch-stdin JSON request fragment."""
    if isinstance(scenario, (str, os.PathLike)):
        return {"file": str(Path(scenario).expanduser().resolve())}
    if isinstance(scenario, Mapping):
        # Valid JSON is valid YAML 1.2, accepted directly by Rainbow's SafeConstructor parser.
        return {"yaml": json.dumps(dict(scenario))}
    raise TypeError(f"Expected path or scenario dict, got {type(scenario).__name__}")


def to_dataframe(results: Sequence[Mapping[str, Any]] | Mapping[str, Any]) -> Any:
    """Convert comparison results or process stats to a pandas DataFrame (requires optional pandas)."""
    try:
        import pandas as pd
    except ImportError as exc:
        raise ImportError("pandas is not installed; run 'pip install pandas' to use to_dataframe().") from exc

    if isinstance(results, Mapping):
        if "results" in results and isinstance(results["results"], list):
            return pd.DataFrame(results["results"])
        if "processes" in results and isinstance(results["processes"], list):
            return pd.DataFrame(results["processes"])
        return pd.DataFrame([dict(results)])
    return pd.DataFrame(list(results))


class RainbowClient:
    """Persistent single-JVM client for high-throughput headless Rainbow simulations.

    Use as a context manager to execute hundreds or thousands of simulations over a single
    JVM process via ``--batch-stdin`` with negligible per-run overhead.
    """

    def __init__(
        self,
        jar_path: PathInput | None = None,
        java_bin: str = "java",
        workdir: PathInput | None = None,
    ) -> None:
        self.jar_path = find_rainbow_jar(jar_path)
        self.java_bin = java_bin
        self.workdir = Path(workdir).resolve() if workdir else self.jar_path.parent.parent
        self._proc: subprocess.Popen[str] | None = None

    def _base_cmd(self) -> list[str]:
        return [self.java_bin, "-jar", str(self.jar_path)]

    def start(self) -> Self:
        """Start the persistent ``--batch-stdin`` worker JVM if not already running."""
        if self._proc is None or self._proc.poll() is not None:
            self._proc = subprocess.Popen(
                [*self._base_cmd(), "--batch-stdin"],
                stdin=subprocess.PIPE,
                stdout=subprocess.PIPE,
                stderr=subprocess.PIPE,
                text=True,
                encoding="utf-8",
                cwd=str(self.workdir),
                bufsize=1,
            )
        return self

    def close(self) -> None:
        """Close the persistent worker JVM cleanly."""
        if self._proc is not None:
            try:
                if self._proc.stdin and not self._proc.stdin.closed:
                    self._proc.stdin.close()
                self._proc.wait(timeout=5)
            except Exception:
                self._proc.kill()
                self._proc.wait(timeout=2)
            finally:
                for stream in (self._proc.stdout, self._proc.stderr):
                    if stream and not stream.closed:
                        stream.close()
                self._proc = None

    def __enter__(self) -> Self:
        return self.start()

    def __exit__(
        self,
        exc_type: type[BaseException] | None,
        exc: BaseException | None,
        tb: TracebackType | None,
    ) -> None:
        self.close()

    def _send_batch_request(self, payload: Mapping[str, Any]) -> dict[str, Any]:
        self.start()
        assert self._proc is not None and self._proc.stdin is not None and self._proc.stdout is not None
        self._proc.stdin.write(json.dumps(dict(payload)) + "\n")
        self._proc.stdin.flush()
        line = self._proc.stdout.readline()
        if not line:
            err_text = self._proc.stderr.read() if self._proc.stderr else ""
            raise RainbowCliError(f"Rainbow batch JVM terminated unexpectedly: {err_text.strip()}")
        response: dict[str, Any] = json.loads(line)
        if not response.get("ok", False):
            raise RainbowCliError(response.get("error", "Unknown Rainbow simulation error"))
        return response

    def run(
        self,
        scenario: ScenarioInput,
        *,
        scheduling: str | None = None,
        assignment: str | None = None,
        protocol: str | None = None,
        cores: int | None = None,
        timeslice: int | None = None,
        context_switch_cost: int | None = None,
        migration_cost: int | None = None,
        random_seed: int | None = None,
        periodic_horizon: int | str | None = None,
        timeline: bool = False,
        diagnostics: bool = False,
        python_policy: PathInput | None = None,
        python_policy_source: str | None = None,
    ) -> dict[str, Any]:
        """Run a single simulation scenario (YAML path or Python dict) and return JSON metrics."""
        payload = _scenario_to_payload(scenario)
        if scheduling is not None:
            payload["scheduling"] = scheduling
        if assignment is not None:
            payload["assignment"] = assignment
        if protocol is not None:
            payload["protocol"] = protocol
        if cores is not None:
            payload["cores"] = int(cores)
        if timeslice is not None:
            payload["timeslice"] = int(timeslice)
        if random_seed is not None:
            payload["randomSeed"] = int(random_seed)
        if context_switch_cost is not None:
            payload["contextSwitchCost"] = int(context_switch_cost)
        if migration_cost is not None:
            payload["migrationCost"] = int(migration_cost)
        if random_seed is not None:
            payload["randomSeed"] = int(random_seed)
        if periodic_horizon is not None:
            payload["periodicHorizon"] = periodic_horizon
        if timeline:
            payload["timeline"] = True
        if diagnostics:
            payload["diagnostics"] = True
        if python_policy is not None:
            payload["pythonPolicy"] = str(Path(python_policy).expanduser().resolve())
        if python_policy_source is not None:
            payload["pythonPolicySource"] = python_policy_source
        return self._send_batch_request(payload)

    def compare(
        self,
        scenario: ScenarioInput,
        *,
        mode: str = "cpu",
        scheduling: str | None = None,
        assignment: str | None = None,
        protocol: str | None = None,
        cores: int | None = None,
        timeslice: int | None = None,
        random_seed: int | None = None,
        python_policy: PathInput | None = None,
        python_policy_source: str | None = None,
    ) -> dict[str, Any]:
        """Benchmark variants across ``cpu``, ``assignment``, ``protocols``, or ``smp``."""
        payload = _scenario_to_payload(scenario)
        payload["compare"] = mode
        if scheduling is not None:
            payload["scheduling"] = scheduling
        if assignment is not None:
            payload["assignment"] = assignment
        if protocol is not None:
            payload["protocol"] = protocol
        if cores is not None:
            payload["cores"] = int(cores)
        if timeslice is not None:
            payload["timeslice"] = int(timeslice)
        if random_seed is not None:
            payload["randomSeed"] = int(random_seed)
        if python_policy is not None:
            payload["pythonPolicy"] = str(Path(python_policy).expanduser().resolve())
        if python_policy_source is not None:
            payload["pythonPolicySource"] = python_policy_source
        return self._send_batch_request(payload)

    def batch_run(self, requests: Iterable[Mapping[str, Any]]) -> list[dict[str, Any]]:
        """Execute an iterable of scenario requests inside the single persistent JVM.

        Each request dict may specify ``scenario`` (dict or path), ``file``, or ``yaml`` plus
        optional overrides (``scheduling``, ``assignment``, ``protocol``, ``cores``, ``timeslice``,
        ``timeline``, ``compare``).
        """
        results: list[dict[str, Any]] = []
        for item in requests:
            req = dict(item)
            if "scenario" in req:
                scen = req.pop("scenario")
                req.update(_scenario_to_payload(scen))
            elif "file" in req:
                req["file"] = str(Path(req["file"]).expanduser().resolve())
            results.append(self._send_batch_request(req))
        return results

    def list_policies(self) -> dict[str, Any]:
        """Return all supported scheduling policies, assignment policies, lock protocols, and classes."""
        proc = subprocess.run(
            [*self._base_cmd(), "--list-policies"],
            capture_output=True,
            text=True,
            encoding="utf-8",
            cwd=str(self.workdir),
            check=False,
        )
        if proc.returncode != 0:
            raise RainbowCliError(proc.stderr.strip() or f"Exit code {proc.returncode}")
        result: dict[str, Any] = json.loads(proc.stdout)
        return result


def list_policies(jar_path: PathInput | None = None) -> dict[str, Any]:
    """One-shot helper returning all supported Rainbow policies, protocols, and classes."""
    return RainbowClient(jar_path=jar_path).list_policies()


def run_scenario(
    scenario: ScenarioInput,
    *,
    jar_path: PathInput | None = None,
    scheduling: str | None = None,
    assignment: str | None = None,
    protocol: str | None = None,
    cores: int | None = None,
    timeslice: int | None = None,
    context_switch_cost: int | None = None,
    migration_cost: int | None = None,
    random_seed: int | None = None,
    periodic_horizon: int | str | None = None,
    timeline: bool = False,
    diagnostics: bool = False,
    python_policy: PathInput | None = None,
    python_policy_source: str | None = None,
) -> dict[str, Any]:
    """One-shot helper running a single scenario YAML path or dict."""
    with RainbowClient(jar_path=jar_path) as client:
        return client.run(
            scenario,
            scheduling=scheduling,
            assignment=assignment,
            protocol=protocol,
            cores=cores,
            timeslice=timeslice,
            context_switch_cost=context_switch_cost,
            migration_cost=migration_cost,
            random_seed=random_seed,
            periodic_horizon=periodic_horizon,
            timeline=timeline,
            diagnostics=diagnostics,
            python_policy=python_policy,
            python_policy_source=python_policy_source,
        )


def compare_policies(
    scenario: ScenarioInput,
    *,
    mode: str = "cpu",
    jar_path: PathInput | None = None,
    scheduling: str | None = None,
    assignment: str | None = None,
    protocol: str | None = None,
    cores: int | None = None,
    timeslice: int | None = None,
    random_seed: int | None = None,
    python_policy: PathInput | None = None,
    python_policy_source: str | None = None,
) -> dict[str, Any]:
    """One-shot helper benchmarking policy variants for a scenario."""
    with RainbowClient(jar_path=jar_path) as client:
        return client.compare(
            scenario,
            mode=mode,
            scheduling=scheduling,
            assignment=assignment,
            protocol=protocol,
            cores=cores,
            timeslice=timeslice,
            random_seed=random_seed,
            python_policy=python_policy,
            python_policy_source=python_policy_source,
        )


def batch_run(
    requests: Iterable[Mapping[str, Any]],
    *,
    jar_path: PathInput | None = None,
) -> list[dict[str, Any]]:
    """One-shot helper running a batch of scenarios inside a single JVM process."""
    with RainbowClient(jar_path=jar_path) as client:
        return client.batch_run(requests)
