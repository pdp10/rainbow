# Rainbow 5.0.3 — Developer Manual & Architecture Guide

- **Author:** Piero Dalle Pezze (`piero.dallepezze@gmail.com`)
- **License:** GNU General Public License v3 (`LICENSE.txt`)
- **Repository:** [https://github.com/pdp10/rainbow](https://github.com/pdp10/rainbow)

---

## 1. Overview

This manual documents Rainbow's build toolchain, strict 13-package acyclic architecture, core software design patterns, headless CLI and Python bridge protocols, testing standards, and step-by-step extension recipes for contributors maintaining or extending Rainbow 5.0.3.

---

## 2. Development Requirements

- **Git:** 2.x
- **JDK:** 25+ (verified on OpenJDK 25)
- **Bundled Maven Wrapper:** `./mvnw` / `mvnw.cmd` (resolves Apache Maven 3.9.16, JavaFX 27.0.1.1, SnakeYAML 2.7, JaCoCo 0.8.16, and JUnit 6.1.3 automatically)
- **Python 3.13+ (optional):** For running the zero-dependency `python/tests` suite and custom Python scheduling policies

---

## 3. Build, Test, Coverage & Verification Commands

```bash
# Clone the repository
git clone https://github.com/pdp10/rainbow.git
cd rainbow

# Full clean compile, JUnit 6 suite, runnable assembly JAR, and JaCoCo coverage report
./mvnw -B clean verify

# Validate strict Javadocs (-Xdoclint:all)
./mvnw javadoc:javadoc

# Run Python 3.13+ SDK & custom policy unit tests (treating warnings as errors)
python3 -W error -m unittest discover -s python/tests -v

# Launch GUI
./rainbow.sh      # Linux / macOS
rainbow.bat       # Windows
```

---

## 4. Layered 13-Package Architecture

Rainbow enforces a strict Directed Acyclic Graph (DAG) across 13 Java packages. Crucially, the simulation kernel (`data`, `config`, `scheduler`, `simulation`, `io`, `language`) has zero JavaFX imports, allowing the exact same engine to run inside the JavaFX desktop application, the headless CLI (`--headless` / `--batch-stdin`), and pure-JVM unit tests.

```text
org.rainbow.main  (Entry point & Headless CLI)
   ├──► org.rainbow.fx  (Desktop App, Activity Rail, Menus, Themes)
   │       ├──► org.rainbow.fx.dock     (4-Quadrant Dockable Workspace)
   │       ├──► org.rainbow.fx.views    (Timeline, Resource Assignment, Statistics, Tables, Event Log)
   │       ├──► org.rainbow.fx.dialogs  (Help Center, Config Editor, Compare, Python Policy, About)
   │       └──► org.rainbow.fx.util     (I18n Reactive Binding, SVG FxIcons, ProcessColorPalette)
   └──► org.rainbow.simulation          (SimulationEngine, Evolution, Simulation, Statistics, Diagnostics, PolicyComparator)
           ├──► org.rainbow.scheduler   (Discrete-Event Engines, PolicyFactory, 48 CPU Policies + Python)
           │       └──► org.rainbow.scheduler.assignment  (17 Resource Assignment Policies)
           ├──► org.rainbow.io          (YAML v2.0 Config, Simulation Output Exporter & Replay Importer)
           ├──► org.rainbow.config      (RainbowConfig, SystemBounds, UiSettings, InputControl)
           ├──► org.rainbow.language    (27-Locale YAML Bundle Loader)
           └──► org.rainbow.data        (Domain Model: Process, Resource, Access, State, SimulationTrace, Configuration)
```

| Package | Responsibility |
| --- | --- |
| `org.rainbow.main` | Entry point (`Rainbow`) dispatching GUI launch to `RainbowFXApp` or headless/batch JSON/YAML execution to `RainbowCli`. |
| `org.rainbow.config` | Immutable `SystemBounds` record, `RainbowConfig` unified user-scoped YAML settings (`~/.local/rainbow/config.yaml` on Linux, `~/Library/Application Support/Rainbow/config.yaml` on macOS, `%APPDATA%\Rainbow\config.yaml` on Windows; read-only bundled `config/config.yaml` template; Home/last-directory resolution), `UiSettings` (with legacy `settings.json` auto-migration and standalone `RowDensity`, `StatsColumnPreset`, `StatsDefaultTab`, and `RagViewMode` enums), and `InputControl` validation. |
| `org.rainbow.data` | Pure domain model (`SimulatedProcess`, `PCB`, `Resource`, `PreemptiveResource`, `NoPreemptiveResource`, `Access`, `Request`, immutable `State` with top-level `StateBuilder`, immutable run-length-compressed `SimulationTrace` backed by `ExpandedTickList`, `ConcurrencyProtocol`, `SchedulingClass`, `AccessMode`, `Configuration`, `PeriodicWorkloadExpander`). |
| `org.rainbow.scheduler` | Discrete-event simulation engines (`Scheduler`, `RainbowScheduler`, `RainbowICPPScheduler`, `RainbowPIScheduler`, `RainbowWindowsAutoBoostScheduler`, `RainbowSRPScheduler`, `RainbowNPCSScheduler`, `RainbowSmpScheduler`) returning immutable `SimulationTrace` instances (capped at 1,000,000 ticks), `SchedulingPolicyType`, `PolicyFactory`, and 48 CPU/accelerator scheduling policies (including stochastic policies and `PythonScriptScheduling`). |
| `org.rainbow.scheduler.assignment` | Blocked-queue wakeup and RW lock policies (`AssignmentPolicy`, `AbstractOrderedAssign`, `AssignmentPolicyType`, 17 concrete policies including `WindowsSRWLockAssign`, `MacOSUnfairLockAssign`, `MacOSQoSRWLockAssign`, `EDFAssign`, `DominantResourceFairnessAssign`, `BankersAssign`, `AgingHPFAssign`, `WaitDieAssign`, `LotteryAssign`, and `PowerOfTwoChoicesAssign`). |
| `org.rainbow.simulation` | UI-independent execution facade (`SimulationEngine`), trace playback controller (`Evolution`, `Simulation`, `SimulationListener`), single-pass analytics (`Statistics`, `ProcessStatistics`, `ProcessStatsAccumulator`), run-length-aware automated diagnostics (`DiagnosticsAnalyzer`), side-by-side policy benchmarking (`PolicyComparator`), curated `WorkloadGenerator`, and statistical `DistributionWorkloadGenerator` (`ArrivalDistribution`, `ServiceDistribution`, `DistributionWorkloadSpec`). |
| `org.rainbow.io` | Schema-validated YAML v2.0 scenario load/save (`ConfigurationFileService`), full simulation output exporter (`SimulationYamlExporter`, with automatic run-length interval compression above 5,000 ticks), RFC-4180 `pandas`-ready CSV timeline and process-metrics exporter (`SimulationCsvExporter`), and optional trace replay adapter (`SimulationYamlImporter`) loading exported YAML (tick-by-tick or interval-compressed) directly into `SimulationTrace` without re-running any scheduler. |
| `org.rainbow.language` | Multi-language YAML bundle loader (`Language`) covering 27 locales with classpath fallback. |
| `org.rainbow.fx` | Primary JavaFX 27 application (`RainbowFXApp`), `QuickPolicyBar`, `ActivityRailBuilder`, `WorkspaceMenuHelper`, JavaFX-free `SimulationEventMatcher`, and OS-native Light/Dark CSS themes. |
| `org.rainbow.fx.util` | Reactive localization bindings (`I18n`), non-auto-hiding tooltip configuration, HiDPI vector `SVGPath` icons (`FxIcons`), `FxSnapshot`, and Okabe-Ito `ProcessColorPalette`. |
| `org.rainbow.fx.dock` | Pure-JavaFX 4-quadrant docking framework (`DockWorkspace`, `DockZone`, `DockableView`) with Standard (`60:40`), Large-Scale (`50:50`), and Tabbed layout presets (`layout.version=6`). |
| `org.rainbow.fx.views` | Visualization views (`RunningGraphPane` backed by `GanttTimelineModel`, `GanttTooltipFormatter`, `GanttOverlayRenderer`, `TimelineViewMode`, `GanttHeatmapBucket`, `GanttHeatmapModel`, and `GanttHeatmapRenderer`; `ResourcesGraphPane` backed by `LockContentionProfiler` and `LockContentionEntry`; `StatisticsPane`, `SimulationTables`, `EventLogPane`). |
| `org.rainbow.fx.dialogs` | Modal dialogs (`UserManualDialog` Help Center, `PreferencesDialog`, `ConfigurationDialog`, `ComparePoliciesDialog`, `ExampleBrowserDialog`, `WorkloadGeneratorDialog`, `GuidedLabsDialog`, `PythonPolicyDialog`, `KeyboardShortcutsDialog`, `LanguagePickerDialog`, `AboutDialog`). |

---

## 5. Software Design Patterns Used in Rainbow

Rainbow's maintainability across 150+ source files relies on well-defined classical and modern design patterns. Every major subsystem maps cleanly to a specific pattern:

### 5.1 Strategy Pattern, Open/Closed Principle & Dependency Inversion (`SchedulingPolicy` & `AssignmentPolicy`)

- **Where:** `org.rainbow.scheduler.SchedulingPolicy` (48 implementations + custom Python) and `org.rainbow.scheduler.assignment.AssignmentPolicy` (17 implementations).
- **Why:** CPU scheduling algorithms (FIFO, EEVDF, Windows NT, macOS Clutch, RMS, Tiresias LAS, LLM Continuous Batching, Custom Python) and resource-wakeup algorithms (FIFO, HPF, SRW Lock, DRF, EDF, Banker's, Wait-Die) vary independently of the discrete-event clock and resource-lock mechanics.
- **How:** All scheduler kernels (`Scheduler`, `RainbowScheduler`, `RainbowSmpScheduler`, `RainbowSRPScheduler`, and the lock-protocol subclasses) depend exclusively on the `SchedulingPolicy` and `AssignmentPolicy` interfaces—never on concrete policy classes (`instanceof` checks against concrete policies are forbidden in kernel classes and automatically rejected by `scripts/verify_repo.py`). Specialized capabilities are delegated purely through polymorphic default hooks on the interfaces (`peekReady`, `preemptionLevel`, `onCoreTick`, `sliceFor`, `isHigherUrgency`, `onWakeup`, `getStatusNote` on `SchedulingPolicy`; `canAcquireShared`, `extractOnRelease`, `refreshPriority`, `requiresSafetyCheck`, `usesWaitDieRollback`, `removeRequest` on `AssignmentPolicy`), while policies call back into the kernel strictly through `ProcessDispatcherInterface`.
- **Compile-time safety vs. zero-recompilation extensibility:** Built-in Java policies are registered through closed, compile-time-safe enums (`SchedulingPolicyType`, `AssignmentPolicyType`) rather than reflection-based JAR classloaders, preserving static type checking, strict YAML schema validation, and safe kernel refactoring. When runtime experimentation without recompiling Rainbow is needed, `PythonScriptScheduling` provides process-isolated custom CPU scheduling policies loaded directly at runtime in the GUI or CLI.

### 5.2 Type-Safe Registry & Factory Method Pattern (`SchedulingPolicyType`, `AssignmentPolicyType`, `PolicyFactory`)

- **Where:** `org.rainbow.scheduler.SchedulingPolicyType`, `org.rainbow.scheduler.assignment.AssignmentPolicyType`, and `org.rainbow.scheduler.PolicyFactory`.
- **Why:** Eliminates brittle string-to-class reflection or scattered `if/else` chains when instantiating policies from YAML configurations, CLI flags, or UI dropdowns.
- **How:** Each enum constant encapsulates its canonical YAML display name, capabilities (`icppSupported`, `timeSharing`, `userSelectable`), human-readable `getDescription()`, and an abstract `create(...)` Factory Method. `PolicyFactory` resolves names in $O(1)$ via an immutable `Map` lookup.

### 5.3 Template Method Pattern (`Scheduler` Hierarchy & `AbstractOrderedAssign`)

- **Where:** Abstract `org.rainbow.scheduler.Scheduler` extended by `RainbowScheduler`, `RainbowICPPScheduler`, `RainbowPIScheduler`, `RainbowWindowsAutoBoostScheduler`, `RainbowSRPScheduler`, `RainbowNPCSScheduler`, and `RainbowSmpScheduler`; and `AbstractOrderedAssign` in `org.rainbow.scheduler.assignment`.
- **Why:** All lock protocols share the same discrete-event lifecycle (arrival activation, resource release, request acquisition, deadlock detection, context-switch accounting, state recording) while differing only in priority elevation, preemption gating, or ceiling-violation hooks.
- **How:** The base class defines the invariant tick loop (`run()`) and exposes protected protocol hooks (`onResourceAcquired`, `onResourceReleased`, `onBlocked`, `resolveActivePriority`) overridden by each specialized subclass.

### 5.4 Observer / Listener Pattern (`Simulation` → `SimulationListener`)

- **Where:** `org.rainbow.simulation.Simulation` and `org.rainbow.simulation.SimulationListener` (implemented by `RainbowFXApp` and test listeners).
- **Why:** Keeps `org.rainbow.simulation` 100% free of JavaFX dependencies while pushing state transitions, timeline updates, statistics snapshots, and termination events cleanly to any attached UI.
- **How:** `Simulation` accepts an optional `SimulationListener` (pass `null` for headless CLI/batch execution) and invokes lifecycle callbacks (`onSimulationReset`, `onStateChanged`, `onRunningTimelineUpdated`, `onMultiCoreTimelineUpdated`, `onStateTimelineUpdated`, `onStatisticsUpdated`, `onSimulationTerminated`).

### 5.5 Immutable In-Memory Trace (MVC Read Model) & Optional Replay Adapter (`SimulationTrace`, `State`, `SimulationEngine`, `SimulationYamlImporter`)

- **Where:** `org.rainbow.data.SimulationTrace`, `org.rainbow.data.State`, `org.rainbow.simulation.SimulationEngine`, `org.rainbow.simulation.Evolution`, `org.rainbow.simulation.Simulation`, and `org.rainbow.io.SimulationYamlImporter`.
- **Why:** Strictly separates internal scheduler execution from UI presentation without paying temporary-file I/O or serialization latency during interactive stepping, scrubbing, or multi-policy benchmarking—while scaling comfortably up to 1,000,000 simulation ticks.
- **How:** Schedulers produce an immutable, run-length-compressed `SimulationTrace` composed of immutable `State` snapshots (`State.builder(duration)` / `toBuilder()`, zero mutable setters, with sparse active-only `attributedResources`/`blockedQueues` snapshots) paired with a cumulative `intervalEndTicks[]` index supporting $O(\log K)$ random tick lookup and an $O(1)$-memory `expandAllTicks()` random-access view. `SimulationEngine.execute(Configuration)` expands periodic workloads, invokes the selected scheduler (using two-phase atomic SMP tick advancement, $O(\log P)$ balanced Red-Black tree ready queues in CFS, dual-tree EEVDF, EDF, and SJF/SRTF, and `SchedulingPolicy.extractMatching` for affinity/warm-core dispatch), and verifies formal invariants via `SchedulerInvariants.checkTrace(trace)`. Downstream, `Evolution`, `Simulation`, `Statistics.fromTrace(...)` (backed by single-pass `ProcessStatsAccumulator`), and run-length-aware `DiagnosticsAnalyzer` consume compressed intervals directly without $O(P \times T)$ scans—scaling cleanly across the 10K–50K process/resource sweet spot and up to 1,000,000 ticks—while `SimulationYamlImporter` loads exported simulation YAML directly into `SimulationTrace` without re-executing any scheduler. Likewise, `SimulationYamlExporter` serializes an existing `SimulationTrace` directly without redundant re-simulation (automatically emitting compact `tick` + `duration` run-length intervals when total duration exceeds `5,000` ticks, round-tripped seamlessly by `SimulationYamlImporter`), `SimulationCsvExporter` emits RFC-4180 run-length timeline and per-process KPI CSV tables for external data-science analysis (`pandas`, R, Julia), and the JavaFX views (`RunningGraphPane`, `EventLogPane`, `StatisticsPane`, `ResourcesGraphPane`) use viewport row/tick clipping, transition-mode log compression with $O(\log N)$ binary search, contextual overlay tooltips, and urgency-capped lock cards/graphs to stay responsive under heavy load.

### 5.6 Adapter & Process-IPC Bridge Pattern (`PythonScriptScheduling` & `RainbowClient`)

- **Where:** `org.rainbow.scheduler.PythonScriptScheduling` (Java → Python) and `python/rainbow_sim/client.py` (Python → Java).
- **Why:** Enables users to write custom scheduling algorithms in Python 3.13+ and execute high-throughput parameter sweeps from Jupyter/NumPy without embedding a fragile JNI/Jython runtime inside the JVM.
- **How:** `PythonScriptScheduling` adapts a local Python 3 subprocess communicating over line-delimited JSON stdin/stdout to the Java `SchedulingPolicy` interface (`AutoCloseable` ensures deterministic process cleanup). Conversely, `RainbowClient` maintains a persistent `java -jar rainbow.jar --batch-stdin` worker over JSONL pipes.

### 5.7 Composite & State-Persisted Docking Pattern (`DockWorkspace` → `DockZone` → `DockableView`)

- **Where:** `org.rainbow.fx.dock.*`.
- **Why:** Replaces deprecated Swing/InfoNode docking libraries with a lightweight, pure-JavaFX 27 layout tree supporting drag-and-drop, auto-collapsing empty quadrants, minimize-to-bar, maximize/restore, and undocking into themed floating `Stage` windows.
- **How:** `DockWorkspace` composes `SplitPane` containers holding four `DockZone` instances, each managing a `TabPane` of `DockableView` leaves, exposing three task-oriented presets: **Standard Layout** (`60:40` top split), **Large-Scale Layout** (`50:50` top split, `64:36` vertical split, paired with Heatmap + Profiler), and **Tabbed Layout**. Layout topology persists to `layout.properties` with explicit schema migration (`LAYOUT_SCHEMA_VERSION = "6"`).

### 5.8 Reactive Data Binding & Facade Pattern (`I18n` & `Language`)

- **Where:** `org.rainbow.fx.util.I18n` and `org.rainbow.language.Language`.
- **Why:** Allows switching between all 27 UI languages live at runtime without tearing down the JavaFX scene graph or losing simulation progress.
- **How:** `I18n` maintains an observable `IntegerProperty` locale epoch; every menu, column header, tab title, and tooltip binds to `I18n.createBinding(Language::get...)`. Changing language increments the epoch, triggering instant in-place re-evaluation across all windows. `I18n.configureTooltip(...)` also centralizes non-auto-hiding (`Duration.INDEFINITE`) tooltip behavior.

### 5.9 Value Object, Defensive Bounds & Versioned Settings Migration

- **Where:** `org.rainbow.config.SystemBounds` (Java `record`), `org.rainbow.config.UiSettings` (unified YAML persistence in `~/.local/rainbow/config.yaml` with configurable auto-Heatmap/auto-Profiler thresholds and automatic legacy `settings.json` migration), `org.rainbow.config.RainbowConfig` (automatic window-title version tracking), and `org.rainbow.fx.views.StatisticsKpiRow` (`record`).
- **Why:** Guarantees thread-safe immutability for system bounds, safe clamping/fallbacks against malformed user JSON, and seamless upgrades when new UI defaults are introduced. Every Java and Python source file strictly declares at most one top-level class/interface/enum/record (enforced automatically by `scripts/verify_repo.py`).

### 5.10 Fluent Builder Pattern (`ScenarioBuilder`)

- **Where:** `python/rainbow_sim/builder.py`.
- **Why:** Simplifies programmatic generation of complex periodic, real-time (UUniFast), and multi-resource scenarios in Python experiments with upfront input validation before YAML serialization.

---

## 6. UML Class & Sequence Diagrams

All UML diagrams (and their Graphviz `.dot` sources under `doc/uml_class_diagrams/src/`) illustrate the core package and class relationships:

### 6.1 Package Architecture

![Rainbow Package Architecture](../uml_class_diagrams/UML_Package_Architecture.png)

### 6.2 Domain Data Model (`org.rainbow.data`)

![Rainbow Data Model Class Diagram](../uml_class_diagrams/UML_Data_Model.png)

### 6.3 Scheduler & Assignment Policies (`org.rainbow.scheduler.*`)

![Scheduler and Assignment Policies Class Diagram](../uml_class_diagrams/UML_Scheduler_And_Assignment.png)

### 6.4 Simulation Engine & Support Services (`org.rainbow.simulation`, `io`, `config`, `language`)

![Simulation Engine and Support Services Class Diagram](../uml_class_diagrams/UML_Simulation_And_Support.png)

### 6.5 JavaFX 27 UI & Dockable Workspace (`org.rainbow.fx.*`)

![JavaFX 27 UI and Docking Class Diagram](../uml_class_diagrams/UML_JavaFX_UI_And_Docking.png)

### 6.6 Runtime Simulation Sequence

![Simulation Execution and UI Update Sequence](../uml_class_diagrams/UML_Simulation_Sequence.png)

---

## 7. Extension Recipes

### Adding a New CPU Scheduling Policy

1. Implement `SchedulingPolicy` in `org.rainbow.scheduler` (provide `insert`, `extract`, `size`, `getReadyQueue`, `execute`, and optionally override polymorphic hooks such as `peekReady`, `preemptionLevel`, `onCoreTick`, `sliceFor`, `isHigherUrgency`, `onWakeup`, or `getStatusNote`—never add concrete-class `instanceof` branches in `Scheduler` or its subclasses).
2. Register a new constant in `SchedulingPolicyType` with its display name, capabilities, `getDescription()` entry, and `create(...)` factory method, and add the canonical name to `schemas/rainbow-configuration.schema.json`.
3. Add positive and edge-case unit tests in `SchedulingPoliciesTest` and verify schema/example round-trips in `ConfigurationAndValidationTest`.

### Adding a New Resource Assignment Policy

1. Extend `AbstractOrderedAssign` (or implement `AssignmentPolicy`) in `org.rainbow.scheduler.assignment`, overriding polymorphic capability hooks (`canAcquireShared`, `extractOnRelease`, `refreshPriority`, `requiresSafetyCheck`, `usesWaitDieRollback`, `removeRequest`) as needed.
2. Register the new constant in `AssignmentPolicyType` and `schemas/rainbow-configuration.schema.json`.
3. Add happy and error-path unit tests in `AssignmentPoliciesTest`.

### Adding a New Scenario Example

1. Add a YAML v2.0 file under `examples/` conforming to `schemas/rainbow-configuration.schema.json` (prefix with `linux-`, `windows-`, `macos-`, `freebsd-`, `minix-`, `realtime-`, `ai-`, `stochastic-`, `diagnostics-`, `perf-`, `scheduler_icpp-`, or `scheduler_assign_` for automatic menu categorization).
2. Update the exact example count assertion in `ConfigurationAndValidationTest` and verify `./mvnw -B clean verify` passes.

---

## 8. Continuous Integration, Testing & Contribution Workflow

- **Consolidated Pre-Commit, Formatting, Security & Static Analysis (`scripts/verify_repo.py`, Spotless, Checkstyle, PMD, SpotBugs, Ruff, mypy, ShellCheck, actionlint, gitleaks, markdownlint):** Shared across `.pre-commit-config.yaml`, `.githooks/pre-commit`, `pom.xml`, and `.github/workflows/ci.yml`. Java formatting (`spotless:check` / `spotless:apply`) and static/bytecode analysis (`checkstyle:check` via `config/checkstyle.xml`, `pmd:check` via `config/pmd-ruleset.xml`, `spotbugs:check` via `config/spotbugs-exclude.xml`) run during `./mvnw -B verify` and pre-commit/pre-push; Python linting and static typing run via Ruff and mypy (`python/pyproject.toml`); shell scripts, GitHub Actions workflows, secrets, and Markdown docs are verified via ShellCheck, actionlint, gitleaks, and markdownlint-cli2 (`.markdownlint.json`); `scripts/verify_repo.py` enforces unused Java imports, GPLv3 license headers across all Java sources, the 13-package acyclic DAG, the scheduler-kernel DIP guard, `.editorconfig` formatting, YAML JSON schemas across all 27 language bundles and examples, and `Language.java` key parity.
- **`.github/workflows/ci.yml`:** Runs `scripts/verify_repo.py --all`, Ruff, mypy, ShellCheck, actionlint, gitleaks, and markdownlint-cli2, compiles on JDK 25, runs `./mvnw -B verify` under `xvfb-run` (141 JUnit 6 unit, formal invariant, headless view-model & JavaFX scene-graph UI tests + Spotless + Checkstyle + PMD + SpotBugs + JaCoCo) and Python 3.13+ SDK tests, validates strict Javadocs (`-Xdoclint:all`), verifies assembly JAR packaging, and runs headless GUI smoke checks.
- **`.github/workflows/release.yml`:** Automatically packages `.tar.gz` and `.zip` distributions on pushed `v*` tags and attaches them to GitHub Releases.
- **Test Standards:** Every feature must cover both happy paths and unsuccessful/error paths (invalid inputs, corrupt files, null arguments, boundary clamping).

### Pull Request Checklist

1. Branch off `main` (`feature/<topic>`, `bugfix/<topic>`).
2. Preserve the acyclic 13-package DAG and scheduler-kernel DIP boundary (`python3 scripts/verify_repo.py --all`).
3. Ensure `./mvnw -B clean verify`, `./mvnw javadoc:javadoc`, and `python3 -W error -m unittest discover -s python/tests -v` all pass cleanly.
4. Keep `RELEASE_NOTES.md`, `doc/user_manual/user_manual.md`, and `doc/developer_manual/developer_manual.md` synchronized with behavioral changes.
