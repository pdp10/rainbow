# Rainbow

[![CI](https://github.com/pdp10/rainbow/actions/workflows/ci.yml/badge.svg)](https://github.com/pdp10/rainbow/actions/workflows/ci.yml)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](https://www.gnu.org/licenses/gpl-3.0.html)
![Java 25+](https://img.shields.io/badge/Java-25%2B-orange.svg)
![Python 3.13+](https://img.shields.io/badge/Python-3.13%2B-3776ab.svg)
![Version 4.19.3](https://img.shields.io/badge/Version-4.19.3-2563eb.svg)

**Rainbow 4.19.3** is an open-source operating system simulator for studying CPU process scheduling algorithms, shared resource allocation, deadlock prevention/avoidance, and priority-inversion protocols across single-core and SMP multi-core (`1..16` CPUs) systems. It pairs an interactive **JavaFX 27** desktop workspace (with **Light / Dark / System** themes and **27 languages**) with a headless CLI and a zero-dependency **Python 3.13+ SDK** for automated benchmarking and custom scheduler prototyping.

![Rainbow 4.19.3 in execution: 2-core SMP Linux Unified scheduling, Writer-Preferring RW lock contention with Priority Inheritance boost, and live Active Priority trajectory](doc/screenshots/rainbow_gui_execution.png)

---

## Key Features

### Scheduling, Resource Allocation & Lock Protocols

| Domain | Included Algorithms & Capabilities |
| --- | --- |
| **Classic & University CS (18)** | `FIFO`, `SJF`, `SRTF`, `Round Robin`, `Virtual Round Robin (VRR)`, `Priority RR`, `Preemptive Priority RR`, `HPF`, `Preemptive HPF`, `HPF with Aging`, `HRRN`, `MF`, `Preemptive MF`, `MFDQ`, `Preemptive MFDQ`, `MLFQ with Periodic Boost (OSTEP)`, `Fair-Share Group-Fair`, `Guaranteed Entitled Ratio` |
| **Proportional-Share & Cloud (3)** | `Stride Scheduling`, `Lottery Scheduling`, `Weighted Fair Queuing (WFQ / DRR)` |
| **Desktop & Server OS Kernels (12)** | **Linux 6.6+** (`CFS`, `EEVDF`, `SCHED_FIFO`, `SCHED_RR`, `SCHED_DEADLINE`, `Unified RT+CFS`), **Windows 10/11** (`NT 32-Level Priority`, `Windows 11 Foreground / EcoQoS`), **macOS** (`XNU Mach Timeshare`, `QoS Unified XNU Clutch / GCD`), **FreeBSD** (`ULE Interactive`), **MINIX 3** (`Microkernel 16-Level`) |
| **Safety-Critical Real-Time (8)** | `RMS`, `DMS`, `LLF`, `ARINC 653 TDMA`, `Mixed-Criticality HI/LO`, `Deferrable Server`, `Sporadic Server (POSIX)`, `Constant Bandwidth Server (EDF-CBS)` |
| **AI & GPU Clusters (4)** | `Tiresias LAS`, `LLM Continuous Batching (Chunked Prefill)`, `SLO-Aware Inference (Clockwork)`, `Gang Co-Scheduling` |
| **Resource Assignment & Deadlock (15)** | `FIFO`, `HPF`, `Aging Priority (Starvation-Free)`, `Random`, `CFS Fair`, `SRTF`, `Reader-Preferring RW`, `Writer-Preferring RW`, `Windows SRW Lock`, `macOS os_unfair_lock`, `macOS XNU QoS RW Lock`, `EDF`, `AI Dominant Resource Fairness (DRF)`, **Dijkstra's `Banker's Algorithm`**, and **Rosenkrantz `Wait-Die`** |
| **Lock Protocols & SMP Overheads (6)** | `NONE`, **ICPP** (OSEK/AUTOSAR), **Priority Inheritance** (`rt_mutex` / Turnstile), **Windows AutoBoost (`Var <= 15`)**, **Baker's SRP**, and **NPCS (`RES_SCHEDULER`)** — with `1..16` SMP cores, per-process `cpuAffinity`, configurable context-switch & migration overheads, and periodic job horizons (`Auto LCM`) |
| **Custom Python Policies & SDK** | Prototype new CPU schedulers in ~20 lines of Python (`Simulation → Python Policy...` or `--python-policy`), benchmark them alongside all 45 built-in policies, generate YAML scenarios via `ScenarioBuilder`, or run high-throughput sweeps via persistent `--batch-stdin` streaming ([`python/README.md`](python/README.md)) |

### Interactive JavaFX 27 Workspace & Analytics

- **Focused 3-View Default Layout + 5 Optional Views (8 Total)**: Opens with **Execution timeline**, **Resource assignment** (*Cards* & *Graph* modes with crimson deadlock cycle highlighting), and **Statistics** (*Summary*, *Processes*, *Time Breakdown*, *Active Priority*, and automated root-cause **Insights / Diagnostics**), with a left Activity Rail to toggle **Processes**, **Event Log**, **Resources**, **Ready queue**, and **Terminated** across a persisted 4-quadrant dockable workspace.
- **Profiler-Grade Timeline & Experimentation**: **By Process / By Core** lanes, ready/blocked wait bands, deadline & preemption markers, lock-handoff arrows, **Perfetto-style drag-to-measure** windows, click-to-seek, live **Scheduler Decision Explainer**, conditional **Next Event** stepping (*Priority Boost*, *ICPP Violation*, *Deadline Miss*, *Deadlock*), and side-by-side **Compare Policies** (`Ctrl+E`: Benchmark Table, scrollable horizontal Benchmark Chart, and Visual Gantt Diff).
- **Learning & Workload Tools**: **82 curated scenarios** under [`examples/`](examples/) organized by suite (*Linux*, *Windows*, *macOS*, *FreeBSD*, *MINIX 3*, *Real-Time & Safety-Critical*, *AI & GPU Clusters*, *Classic*, *Resource Assignment & Deadlock*, *ICPP*, *Diagnostics & Edge Cases*, *Performance & Stress Testing*) with a searchable **Example Browser** (`Ctrl+Shift+O`), seeded **Synthetic Workload Generator** (`Ctrl+G`), and interactive **Guided OS Labs**.
- **Import, Export & Accessibility**: Schema-validated `.yaml` configs (`schemas/rainbow-configuration.schema.json`) with drag-and-drop loading, full **Simulation Data YAML export** (`schemas/rainbow-simulation-output.schema.json`), **2× HiDPI Workspace Screenshots (`.png`)** & per-view clipboard copy, CSV/Markdown comparison & CLI reports, reactive **27-language** switching (**A–G / H–P / R–Z** menu + searchable picker), **Light / Dark / System** themes, and an Okabe-Ito **Colorblind-Safe Palette**.

---

## Requirements

- **Runtime**: Java 25 or newer (tested on OpenJDK 25). JavaFX 27.0.1.1 and SnakeYAML 2.7 are shaded into the runnable assembly JAR.
- **Build from Source**: JDK 25+ with the bundled Maven Wrapper (`./mvnw` on Linux/macOS, `mvnw.cmd` on Windows).
- **Optional Python SDK & Custom Policies**: Python **3.13+** (zero runtime dependencies required for [`python/rainbow_sim`](python/README.md)).

> **Prebuilt Archives:** Platform bundles for Linux, macOS, and Windows are published on the [GitHub Releases](https://github.com/pdp10/rainbow/releases) page.

---

## Build, Test & Run

### Build and Run Tests

```bash
# Compile, run the JUnit 6 test suite (125 tests), verify JaCoCo coverage, and package the runnable JAR
./mvnw -B verify

# Generate strict Javadoc HTML documentation (-Xdoclint:all)
./mvnw -B javadoc:javadoc

# Run the Python 3.13+ SDK & custom-policy test suite (optional)
python3 -W error -m unittest discover -s python/tests -v
```

### Launch Rainbow 4.19.3

```bash
# Desktop GUI (Linux / macOS)
./rainbow.sh

# Desktop GUI (Windows)
rainbow.bat

# Or launch the runnable JAR directly
java --enable-native-access=ALL-UNNAMED -jar target/rainbow-4.19.3-jar-with-dependencies.jar
```

### Headless CLI & Python Quick Start

```bash
# Run a scenario headlessly with diagnostics and full YAML output
java --enable-native-access=ALL-UNNAMED -jar target/rainbow-4.19.3-jar-with-dependencies.jar \
  --headless examples/linux-periodic_edf_rt_control.yaml --diagnostics --format yaml

# Benchmark all 45 CPU policies + a custom Python policy
java --enable-native-access=ALL-UNNAMED -jar target/rainbow-4.19.3-jar-with-dependencies.jar \
  --headless examples/realtime-nasa_mars_pathfinder_rms_pi.yaml \
  --compare-cpu --python-policy python/examples/custom_policies/stride_scheduling.py
```

---

## Documentation & Architecture

- **User Manual**: [`doc/user_manual/user_manual.md`](doc/user_manual/user_manual.md) (also accessible via **Help → Help** inside Rainbow)
- **Developer Manual**: [`doc/developer_manual/developer_manual.md`](doc/developer_manual/developer_manual.md)
- **Python SDK Guide**: [`python/README.md`](python/README.md)
- **UML Diagrams**: [`doc/uml_class_diagrams/`](doc/uml_class_diagrams/) (Package, Data Model, Scheduler & Assignment, Simulation Engine, JavaFX UI & Docking, and Runtime Sequence)
- **Release Notes**: [`RELEASE_NOTES.md`](RELEASE_NOTES.md)

![Rainbow 4.19.3 Package Architecture](doc/uml_class_diagrams/UML_Package_Architecture.png)

---

## Background & Contributing

Rainbow originated in 2005–2006 at the Department of Pure and Applied Mathematics, University of Padua (Italy), evolving from SGPEMv1/SGPEMv2 into Rainbow, inspired by the colorful timeline bars of scheduled processes.

Contributions are welcome via GitHub issues and pull requests at [https://github.com/pdp10/rainbow](https://github.com/pdp10/rainbow). See [`CONTRIBUTING.md`](CONTRIBUTING.md) and the [Developer Manual](doc/developer_manual/developer_manual.md) for guidelines.
