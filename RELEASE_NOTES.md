# Release Notes

The aim of Rainbow is to support students, educators, and practitioners studying operating-system process scheduling and resource allocation through interactive visual simulation.

---

## [4.0.0] - 2026-12-16

### Added
- **Pure-JavaFX 27 Desktop UI (`org.rainbow.fx.*`)**: Complete replacement of the legacy Swing / InfoNode / Matisse interface with a hardware-accelerated JavaFX 27 UI, **Light / Dark / System** themes (`rainbow-light.css`, `rainbow-dark.css`), Okabe-Ito **Colorblind-Safe Palette**, interactive Gantt chart (zoom, **By Process / By Core** lanes, ready/blocked wait bands, deadline markers, click-to-seek, timeline scrubber, PNG snapshots), vector Resource Allocation Graph with crimson **deadlock cycle highlighting**, KPI cards, live **Scheduler Decision Explainer**, conditional **Next Event** stepping, CSV statistics export, drag-and-drop YAML opening, keyboard shortcuts, and scenario info banner.
- **Pure-JavaFX Dockable Workspace (`org.rainbow.fx.dock`)**: Seven independent views (*Running Processes Graph*, *Resource Allocation Graph*, *Processes*, *Ready Queue*, *Resources*, *Terminated*, *Statistics*) supporting drag-and-drop between quadrants, persisted dock layout, uncluttered **A–G / H–P / R–Z** language menu + searchable picker across 24 locales, two-row quick toolbar with always-visible `CPU cores`, **Auto-Play / Stop** with configurable step interval (default `0.5s`), two-way **YAML** tab in `ConfigurationDialog`, and *Compare Policies...* benchmarking with grouped bar chart and CSV/Markdown exports.
- **Real-World Linux & Multi-Core SMP Suite**: 19 CPU policies (including Linux CFS, EEVDF, `SCHED_FIFO`, `SCHED_RR`, `SCHED_DEADLINE` EDF, and Unified multi-class), 7 resource assignment policies (CFS Fair, SRTF, Reader/Writer locks), Linux `rt_mutex` Priority Inheritance alongside ICPP, `1..16` core SMP simulation, per-process `cpuAffinity` core pinning, configurable `contextSwitchCost` & `migrationCost` overheads, periodic workload expansion, YAML v2.0 schema (`schemas/rainbow-configuration.schema.json`), and 12 runnable real-world `linux-*.yaml` examples.
- **Comprehensive JUnit 6 Test Suite**: 71 automated tests spanning all scheduling and assignment policies, SMP multi-core execution, CPU affinity pinning, context-switch & migration overheads, ICPP and PI lock protocols, RW locks, YAML v2.0 persistence & schema validation, simulation evolution/statistics, and all 24 language bundles.
- **GitHub Actions CI/CD**: Automated Maven build, test, strict `-Xdoclint:all` Javadoc verification, and Xvfb launch check on Java 25 (`.github/workflows/ci.yml`) plus tagged release packaging (`.github/workflows/release.yml`).
- **Package-level & Javadoc Coverage**: Acyclic 13-package DAG, standardized Javadoc comments, and `package-info.java` files across all packages (`-Xdoclint:all` clean).
- **Updated Documentation**: Rainbow 4.0.0 Markdown User Manual (`doc/user_manual/user_manual.md`) with built-in JavaFX reader dialog, `README.md`, `developer_manual.md`, and Markdown configuration summary export (`Export (md)`).

### Changed
- **Modern Java Compatibility**: Targeted Java 25+ (`<source>25</source>`) with JavaFX 27.0.1.1, SnakeYAML 2.7, and JUnit 6.1.3, replacing deprecated APIs and removing unmaintained InfoNode/JGoodies/Swing-layout/JavaHelp JAR dependencies.
- **Refactored Architecture**: Standardized packages and naming (`org.rainbow.config`, `org.rainbow.language`, `org.rainbow.scheduler.assignment`, camelCase methods across domain and scheduler classes) and decoupled `Simulation` from UI via `SimulationListener`.
- **Language Support Fixes**: Migrated all 24 translations and language metadata to schema-validated YAML (`language/*.yaml`, `schemas/rainbow-language.schema.json`), corrected localization keys (`nederlands.yaml`, `chinese-simp.yaml`, `chinese-trad.yaml`, `id.png`), and implemented thread-safe fallback to English.
- **License Upgrade (`GPLv3`)**: Upgraded project license from GPL v2 to **GNU General Public License v3 (`GPL-3.0-or-later`)** for Apache-2.0 (`SnakeYAML`) dependency compatibility (`LICENSE.txt`, `pom.xml`, `README.md`, documentation, and source headers).

### Fixed
- **Scheduling & Resource Assignment Correctness**: Fixed ICPP blocking/waking on ceiling violations, elevated ceiling priority buckets in `HPF`/`PriorityRoundRobin`, `SRTF` sorted preemption ordering, `MF`/`PreemptiveMF` level promotion/demotion tracking, `HRRN` waiting-time calculation, and null/edge-case guards throughout `Scheduler`, `Evolution`, `Statistics`, and file I/O.

---

## [3.2.16]

- Removed import function for old binary CFC configuration files.
- Re-packaged classes under `org.rainbow`.
- Adopted Apache Maven instead of Ant.

## [3.2.14]

- Migrated source repository to GitHub.

## [3.2.12]

- Bug fixes and minimal foundational support for future multi-core simulation.

## [3.2.10]

- Modularised Swing GUI components (`Toolbar`, `Menubar`, and views separated from `RainbowMainGUI`).

## [3.2.8]

- Consolidated multi-language XML loading and lookup.

## [3.2.6]

- Replaced timer-based advancement with deterministic multi-step advancement.

## [3.2.4]

- Redesigned `scheduler` package contracts to support alternative scheduler implementations.

## Earlier (Pre-3.2)

- Multi-language support, ICPP protocol support, MLFQ/MFDQ policies, Highest Priority First assignment, HTML summary export, XML configuration files, and GPLv2 licensing.
