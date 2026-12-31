"""Thin Python SDK for the Rainbow OS scheduling & resource allocation simulator."""

from .builder import ScenarioBuilder
from .client import (
    RainbowClient,
    RainbowCliError,
    batch_run,
    compare_policies,
    find_rainbow_jar,
    list_policies,
    run_scenario,
    to_dataframe,
)

__all__ = [
    "RainbowClient",
    "RainbowCliError",
    "ScenarioBuilder",
    "batch_run",
    "compare_policies",
    "find_rainbow_jar",
    "list_policies",
    "run_scenario",
    "to_dataframe",
]
__version__ = "4.19.11"
