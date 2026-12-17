# Rainbow

[![CI](https://github.com/pdp10/rainbow/actions/workflows/ci.yml/badge.svg)](https://github.com/pdp10/rainbow/actions/workflows/ci.yml)
[![License: GPL v2](https://img.shields.io/badge/License-GPL%20v2-blue.svg)](https://www.gnu.org/licenses/old-licenses/gpl-2.0.en.html)
![Java 25+](https://img.shields.io/badge/Java-25%2B-orange.svg)
![Version 4.0.0](https://img.shields.io/badge/Version-4.0.0-2563eb.svg)

**Rainbow 4.0.0** is an open-source operating system simulator for studying CPU process scheduling algorithms, shared resource allocation, and priority-inversion protocols (including Immediate Ceiling Priority Protocol — ICPP). It features an interactive **JavaFX 27** desktop interface with a fully dockable 4-quadrant workspace, real-time Gantt & Resource Allocation Graphs, per-process metrics, **Light / Dark** themes, and **24 languages**.

---

## Key Features

- **19 CPU Scheduling Policies**: FIFO, SJF, SRTF, Round Robin, Priority Round Robin, Preemptive Priority Round Robin, HPF, Preemptive HPF, HRRN, MF, Preemptive MF, MFDQ, Preemptive MFDQ, plus **Linux CFS (`SCHED_OTHER`)**, **Linux EEVDF (`SCHED_OTHER 6.6+`)**, **Linux `SCHED_FIFO`**, **Linux `SCHED_RR`**, **Linux `SCHED_DEADLINE` (EDF)**, and **Linux Unified (`DEADLINE > RT > CFS > IDLE`)**.
- **7 Resource Assignment & Reader/Writer Policies**: First In First Out (FIFO), Highest Priority First (HPF), Random, **CFS Fair (Lowest Executed Time)**, **Shortest Remaining Time First**, **Reader-Preferring RW**, and **Writer-Preferring RW (`rw_semaphore`)**.
- **Synchronization Protocols, Overheads & SMP Multi-Core**: Supports **ICPP**, **Linux Priority Inheritance (`rt_mutex` / `FUTEX_LOCK_PI`)**, **`1..16` symmetric CPU cores**, per-process **`cpuAffinity`** core pinning, configurable **context-switch & cross-core migration overheads**, optional **periodic job horizons**, side-by-side **Compare Policies** benchmarking (with grouped bar chart + CSV/Markdown export), and real-world scenarios under [`examples/`](examples/).
- **Modern Dockable JavaFX 27 Workspace**:
  - 7 independent views: *Running Processes Graph* (with **By Process / By Core** lanes, ready/blocked wait bands, deadline markers, click-to-seek, and zoom), *Resource Allocation Graph* (with crimson **deadlock cycle detection & highlighting**), *Processes*, *Ready Queue*, *Resources*, *Terminated*, and *Statistics*.
  - Toolbar quick-switch selectors (scheduling policy, assignment policy, lock protocol, CPU cores), **Play/Stop auto-advance** (default `0.5s`), conditional **Next Event** stepping (*Any Event*, *Priority Boost*, *ICPP Violation*, *Deadline Miss*, *Deadlock*), live **Scheduler Decision Explainer**, **timeline scrubber**, scenario metadata banner, keyboard shortcuts (`Space`, `←`/`→`, `Home`/`End`, `Ctrl+O`/`S`/`N`/`E`), drag-and-drop `.yaml` loading, *Open Example* menu, persisted dock layout, reactive 24-language switching via a clean **A–G / H–P / R–Z** menu and searchable picker, **Light / Dark / System** themes, and an Okabe-Ito **Colorblind-Safe Palette**.
- **Import & Export**: Load/save schema-validated `.yaml` configurations (`schemas/rainbow-configuration.schema.json`), export **Markdown (`.md`) summaries**, export **CSV statistics (`.csv`)**, and capture **PNG Gantt snapshots (`.png`)**.

---

## Requirements

- **Runtime**: Java 25 or newer (tested on OpenJDK 25). JavaFX 27.0.1.1 and SnakeYAML 2.7 dependencies are shaded into the runnable assembly JAR.
- **Build from Source**: JDK 25+ with the bundled Maven Wrapper (`./mvnw` on Linux/macOS, `mvnw.cmd` on Windows).

---

## Build, Test & Run

### Build and Run Tests

```bash
# Compile, run the JUnit 6 test suite (71 tests), and package the runnable JAR
./mvnw package

# Generate strict Javadoc HTML documentation (-Xdoclint:all)
./mvnw javadoc:javadoc
```

### Launch Rainbow 4.0.0

```bash
# On Linux / macOS:
./rainbow.sh

# On Windows:
rainbow.bat

# Or directly via Maven / Java:
java --enable-native-access=ALL-UNNAMED -jar target/rainbow-4.0.0-jar-with-dependencies.jar
```

---

## Documentation & Architecture

- **User Manual**: [`doc/user_manual/user_manual.md`](doc/user_manual/user_manual.md) (also accessible via **Help → Help** inside the application)
- **Developer Manual**: [`doc/developer_manual/developer_manual.md`](doc/developer_manual/developer_manual.md)
- **UML Diagrams**: [`doc/uml_class_diagrams/`](doc/uml_class_diagrams/) (Package, Data Model, Scheduler & Assignment, Simulation Engine, JavaFX UI & Docking, and Runtime Sequence)
- **Release Notes**: [`RELEASE_NOTES.md`](RELEASE_NOTES.md)

![Rainbow 4.0.0 Package Architecture](doc/uml_class_diagrams/UML_Package_Architecture.png)

---

## Background & Contributing

Rainbow originated in 2005–2006 at the Department of Pure and Applied Mathematics, University of Padua (Italy), evolving from SGPEMv1/SGPEMv2 into Rainbow, inspired by the colorful timeline bars of scheduled processes.

Contributions are welcome via GitHub issues and pull requests at [https://github.com/pdp10/rainbow](https://github.com/pdp10/rainbow). See the [Developer Manual](doc/developer_manual/developer_manual.md) for guidelines.
