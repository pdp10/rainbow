# Release Notes

The aim of Rainbow is to support students, educators, and practitioners studying operating-system process scheduling and resource allocation through interactive visual simulation.

---

## [4.0.0] - 2026-12-16

### Added
- **Pure-JavaFX 21 Desktop UI (`org.rainbow.fx.*`)**: Complete replacement of the legacy Swing / InfoNode / Matisse interface with a hardware-accelerated JavaFX 21 UI, **Light** and **Dark** themes (`rainbow-light.css`, `rainbow-dark.css`), interactive Gantt chart with zoom and hover tooltips, vector Resource Allocation Graph, KPI cards, and bar charts.
- **Pure-JavaFX Dockable Workspace (`org.rainbow.fx.dock`)**: Seven independent views (*Running Processes Graph*, *Resource Allocation Graph*, *Processes*, *Ready Queue*, *Resources*, *Terminated*, *Statistics*) supporting drag-and-drop between quadrants, maximize/restore, minimize bar, floating undocked windows, *Default layout*, and *Maximum layout*.
- **Comprehensive JUnit 5 Test Suite**: 53 automated tests spanning scheduling policies, assignment policies, ICPP scheduling, data model invariants, simulation evolution/statistics, XML configuration persistence, and all 24 language bundles.
- **GitHub Actions CI/CD**: Automated Maven build & test matrix across Java 17, 21, and 25 (`.github/workflows/ci.yml`) plus tagged release packaging (`.github/workflows/release.yml`).
- **Package-level & Javadoc Coverage**: Standardized Javadoc comments and `package-info.java` files across all 12 packages (`-Xdoclint:all` clean).
- **Updated Documentation**: Rainbow 4.0.0 User Manual (`doc/user_manual/rainbow_manual_4_0_0.pdf`), built-in HTML help, `README.md`, and `developer_manual.md`.

### Changed
- **Modern Java Compatibility**: Targeted Java 17+ (`<source>17</source>`) and verified on OpenJDK 17, 21, and 25, replacing deprecated APIs and removing unmaintained InfoNode/JGoodies/Swing-layout/JavaHelp JAR dependencies.
- **Refactored Architecture**: Standardized packages and naming (`org.rainbow.config`, `org.rainbow.language`, `org.rainbow.scheduler.assignment`, camelCase methods across domain and scheduler classes) and decoupled `Simulation` from UI via `SimulationListener`.
- **Language Support Fixes**: Audited and corrected all 24 XML translations (`nederlands.xml`, `chinese-simp.xml`, `chinese-trad.xml`, `id.png`, multi-word DOM attribute parsing, thread-safe fallback to English).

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
