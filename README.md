# Rainbow

[![CI](https://github.com/pdp10/rainbow/actions/workflows/ci.yml/badge.svg)](https://github.com/pdp10/rainbow/actions/workflows/ci.yml)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](https://www.gnu.org/licenses/gpl-3.0.html)
![Java 25+](https://img.shields.io/badge/Java-25%2B-orange.svg)
![Python 3.13+](https://img.shields.io/badge/Python-3.13%2B-3776ab.svg)
![Version 5.0.2](https://img.shields.io/badge/Version-5.0.2-2563eb.svg)

Rainbow 5.0.2 is an open-source operating system simulator for studying CPU process scheduling algorithms, shared resource allocation, deadlock prevention and avoidance, and priority-inversion protocols across single-core and SMP multi-core (`1..16` CPUs) systems. It combines an interactive JavaFX 27 desktop workspace (with light/dark themes and 27 languages) with a headless CLI and a zero-dependency Python 3.13+ SDK for automated benchmarking and custom scheduler prototyping.

**Standard Layout (60:40)** — 2-core SMP Linux Unified scheduling, Writer-Preferring RW lock contention with Priority Inheritance boost, and live Active Priority trajectory:

![Rainbow 5.0.2 Standard Layout: 2-core SMP Linux Unified scheduling, Writer-Preferring RW lock contention with Priority Inheritance boost, and live Active Priority trajectory](doc/screenshots/rainbow_gui_execution.png)

**Large-Scale Layout (50:50 · Heatmap + Lock Contention Profiler)** — 8-core SMP stress scenario (200 processes, 100 shared locks, circular deadlock cascade) with aggregated per-core CPU/Ready/Blocked/Alert density strips, `lockstat`-style Top-K Contention Profiler & Focused Subgraph, and automated root-cause Insights:

![Rainbow 5.0.2 Large-Scale Layout: 8-core SMP Heatmap, Lock Contention Profiler with Deadlock Subgraph, and automated Insights](doc/screenshots/rainbow_gui_large_scale.png)

---

## Key Features

### Scheduling, Resource Allocation & Lock Protocols

| Domain | Included Algorithms & Capabilities |
| --- | --- |
| Classic & University CS (18) | `FIFO`, `SJF`, `SRTF`, `Round Robin`, `Virtual Round Robin (VRR)`, `Priority RR`, `Preemptive Priority RR`, `HPF`, `Preemptive HPF`, `HPF with Aging`, `HRRN`, `MF`, `Preemptive MF`, `MFDQ`, `Preemptive MFDQ`, `MLFQ with Periodic Boost (OSTEP)`, `Fair-Share Group-Fair`, `Guaranteed Entitled Ratio` |
| Proportional-Share & Cloud (2) | `Stride Scheduling`, `Weighted Fair Queuing (WFQ / DRR)` |
| Stochastic & Randomized (4) | `Lottery Scheduling (Proportional Share)`, `Power of Two Choices (P2C)`, `Softmax Probabilistic Priority (Boltzmann)`, `Epsilon-Greedy Adaptive (Stochastic)` — all supporting deterministic `randomSeed` / `--seed` reproducibility |
| Desktop & Server OS Kernels (12) | Linux 6.6+ (`CFS`, `EEVDF`, `SCHED_FIFO`, `SCHED_RR`, `SCHED_DEADLINE`, `Unified RT+CFS`), Windows 10/11 (`NT 32-Level Priority`, `Windows 11 Foreground / EcoQoS`), macOS (`XNU Mach Timeshare`, `QoS Unified XNU Clutch / GCD`), FreeBSD (`ULE Interactive`), MINIX 3 (`Microkernel 16-Level`) |
| Safety-Critical Real-Time (8) | `RMS`, `DMS`, `LLF`, `ARINC 653 TDMA`, `Mixed-Criticality HI/LO`, `Deferrable Server`, `Sporadic Server (POSIX)`, `Constant Bandwidth Server (EDF-CBS)` |
| AI & GPU Clusters (4) | `Tiresias LAS`, `LLM Continuous Batching (Chunked Prefill)`, `SLO-Aware Inference (Clockwork)`, `Gang Co-Scheduling` |
| Resource Assignment & Deadlock (17) | `FIFO`, `HPF`, `Aging Priority (Starvation-Free)`, `Random`, `Lottery Ticket (Proportional-Share)`, `Power of Two Choices (P2C)`, `CFS Fair`, `SRTF`, `Reader-Preferring RW`, `Writer-Preferring RW`, `Windows SRW Lock`, `macOS os_unfair_lock`, `macOS XNU QoS RW Lock`, `EDF`, `AI Dominant Resource Fairness (DRF)`, Dijkstra's `Banker's Algorithm`, Rosenkrantz `Wait-Die` |
| Lock Protocols & SMP Overheads (6) | `NONE`, `ICPP` (OSEK/AUTOSAR), `PRIORITY_INHERITANCE` (`rt_mutex` / Turnstile), `WINDOWS_AUTOBOOST` (`Var <= 15`), Baker's `SRP`, and `NPCS` (`RES_SCHEDULER`) — with `1..16` SMP cores, per-process `cpuAffinity`, configurable context-switch and migration overheads, and periodic job horizons (`Auto LCM`) |
| Custom Python Policies & SDK | Prototype new CPU schedulers in ~20 lines of Python (Simulation → Python Policy... or `--python-policy`), benchmark them alongside all 48 built-in policies, generate YAML scenarios via `ScenarioBuilder`, or run high-throughput sweeps via persistent `--batch-stdin` streaming ([`python/README.md`](python/README.md)) |

### Interactive Workspace & Analytics

- **Dockable workspace (8 views & 3 presets)**: Opens in **Standard Layout** — Execution timeline (60% width), Resource assignment (40% width, with `Cards | Graph | Profiler` modes: lock-centric contention cards, adaptive bipartite RAG with deadlock cycle highlighting, and a `lockstat`-style Top-K Contention Profiler with on-demand deadlock/hotspot subgraphs), and Statistics (Summary, Processes, Time Breakdown, Active Priority, and automated root-cause Insights with smart auto-focus on alerts) — plus a 1-click **Large-Scale Layout** (`50:50` split with **Heatmap** + **Profiler**), **Tabbed Layout**, and a left activity rail to toggle Processes, Event Log, Resources, Ready queue, and Terminated.
- **Timeline, heatmap & policy comparison**: Always-visible 3-button segmented Execution Timeline selector (`By Process | By Core | Heatmap`) with zoomable, horizontally scrollable Heatmap density strips (auto-enabled at configurable process/tick thresholds with click-to-seek and double-click drill-down), ready/blocked wait bands, deadline and preemption markers, lock-handoff arrows, drag-to-measure time windows, live Scheduler Decision Explainer, conditional Next Event stepping + `(?)` Configuration Description button, and side-by-side Compare Policies (`Ctrl+E`: Benchmark Table, scrollable horizontal Benchmark Chart, and synchronized Visual Gantt Diff).
- **Scenarios, statistical generators & guided labs**: Includes 91 curated scenarios under [`examples/`](examples/) organized by suite dynamically discovered via Browse Configurations (YAML)... (`Ctrl+Shift+O`, cleanly separated from user custom YAML files in Home/last directory), a 2-tab seeded Synthetic Workload Generator (`Ctrl+G`: Curated Presets + Statistical Distributions with Poisson/Uniform/Periodic/Bursty arrivals, Exponential/Log-Normal/Pareto/Bimodal bursts, and Zipfian lock hotspots), and interactive Guided OS Labs.
- **Import, replay, export, preferences & accessibility**: Schema-validated `.yaml` configurations (`schemas/rainbow-configuration.schema.json`) with drag-and-drop loading, immutable in-memory traces scaling up to 1,000,000 ticks, direct Simulation Data YAML export (auto-compressed above 5,000 ticks) and zero-regeneration replay (`Ctrl+Shift+E` / `Ctrl+Shift+L`), RFC-4180 `pandas`-ready CSV timeline export, 2× HiDPI workspace screenshots (`.png`) and clipboard copy, unified user-scoped `~/.local/rainbow/config.yaml` with a 3-tab Preferences UI (`Ctrl+,`, including configurable auto-Heatmap/auto-Profiler thresholds), live switching across 27 languages, light/dark/system themes, and an Okabe-Ito colorblind-safe palette.

---

## Requirements

- **Runtime**: Java 25 or newer (tested on OpenJDK 25). JavaFX 27.0.1.1 and SnakeYAML 2.7 are shaded into the runnable assembly JAR.
- **Build from source**: JDK 25+ with the bundled Maven Wrapper (`./mvnw` on Linux/macOS, `mvnw.cmd` on Windows).
- **Python SDK & custom policies (optional)**: Python 3.13+ (zero runtime dependencies required for [`python/rainbow_sim`](python/README.md)).

Prebuilt archives for Linux, macOS, and Windows are published on the [GitHub Releases](https://github.com/pdp10/rainbow/releases) page.

---

## Build, Test & Run

### Build and Run Tests

```bash
# Compile, run the JUnit 6 test suite, verify JaCoCo coverage, and package the runnable JAR
./mvnw -B verify

# Generate strict Javadoc HTML documentation (-Xdoclint:all)
./mvnw -B javadoc:javadoc

# Run the Python 3.13+ SDK & custom-policy test suite (optional)
python3 -W error -m unittest discover -s python/tests -v
```

### Launch Rainbow 5.0.2

```bash
# Desktop GUI (Linux / macOS)
./rainbow.sh

# Desktop GUI (Windows)
rainbow.bat

# Or launch the runnable JAR directly
java --enable-native-access=ALL-UNNAMED -jar target/rainbow-5.0.2-jar-with-dependencies.jar
```

### Headless CLI Quick Start

```bash
# Run a scenario headlessly with diagnostics and full YAML output
java --enable-native-access=ALL-UNNAMED -jar target/rainbow-5.0.2-jar-with-dependencies.jar \
  --headless examples/linux-periodic_edf_rt_control.yaml --diagnostics --format yaml

# Benchmark all 48 CPU policies + a custom Python policy
java --enable-native-access=ALL-UNNAMED -jar target/rainbow-5.0.2-jar-with-dependencies.jar \
  --headless examples/realtime-nasa_mars_pathfinder_rms_pi.yaml \
  --compare-cpu --python-policy python/examples/custom_policies/stride_scheduling.py
```

---

## Documentation & Architecture

- **User Manual**: [`doc/user_manual/user_manual.md`](doc/user_manual/user_manual.md) (also accessible via Help → Help inside Rainbow)
- **Developer Manual**: [`doc/developer_manual/developer_manual.md`](doc/developer_manual/developer_manual.md)
- **Python SDK Guide**: [`python/README.md`](python/README.md)
- **UML Diagrams**: [`doc/uml_class_diagrams/`](doc/uml_class_diagrams/) (Package, Data Model, Scheduler & Assignment, Simulation Engine, JavaFX UI & Docking, and Runtime Sequence)
- **Release Notes**: [`RELEASE_NOTES.md`](RELEASE_NOTES.md)

---

## Background & Contributing

Rainbow originated in 2005–2006 at the Department of Pure and Applied Mathematics, University of Padua (Italy), evolving from SGPEMv1/SGPEMv2 into Rainbow, inspired by the colorful timeline bars of scheduled processes.

Contributions are welcome via GitHub issues and pull requests at [https://github.com/pdp10/rainbow](https://github.com/pdp10/rainbow). See [`CONTRIBUTING.md`](CONTRIBUTING.md) and the [Developer Manual](doc/developer_manual/developer_manual.md) for guidelines.
