# Rainbow 4.11.0 — User Manual

![Rainbow Logo](images/rainbow_logo.png)

> **An Open-Source Simulator for Operating System Process Scheduling and Shared Resource Allocation**

| Field | Details |
| --- | --- |
| **Document Version** | 4.11.0 |
| **Software Release** | Rainbow 4.11.0 (JavaFX 27 Edition) |
| **Release Date** | December 30, 2026 |
| **Primary Author** | Piero Dalle Pezze (`piero.dallepezze@gmail.com`) |
| **Repository** | [https://github.com/pdp10/rainbow](https://github.com/pdp10/rainbow) |
| **Software License** | GNU General Public License v3 (`GPLv3`) |
| **Documentation License** | GNU Free Documentation License v1.3+ |

---

## Document Revision History

| Version | Date | Author | Summary of Changes |
| --- | --- | --- | --- |
| 4.11.0 | 2026-12-30 | Rainbow Team | Redesigned `Statistics` view into four full-height tabs (`Summary` KPI table with one row per KPI, `Processes`, `Time Breakdown` stacked chart of CPU vs. Ready Wait vs. Blocked Wait, and `Active Priority`), and added CPU Idle %, SMP Core Load Balance %, P95 tail latencies (Wait/Response/Turnaround), and Lock-Blocked Wait Share % across GUI, YAML export, and CLI JSON. |
| 4.10.5 | 2026-12-30 | Rainbow Team | Updated Dark theme to a neutral OS-native charcoal palette (`#1e1e1e` / `#252526`) matching GNOME Adwaita Dark, macOS Dark, and Windows 11 Dark across stylesheets and canvases. |
| 4.10.4 | 2026-12-30 | Rainbow Team | Renamed `"Running processes graph"` → `"Execution timeline"` across the UI for cleaner profiler-style terminology alongside `"Resource assignment"` and `"Statistics"`. |
| 4.10.3 | 2026-12-30 | Rainbow Team | Displayed a clean centered `"No content to display"` empty state in both `Running processes graph` and `Resource assignment` on startup before a scenario is loaded. |
| 4.10.2 | 2026-12-30 | Rainbow Team | Replaced arc-based `"gear"` SVG path in `FxIcons.java` with a pure cubic-Bézier path to eliminate JavaFX `createSVGPath2D` console warnings. |
| 4.10.1 | 2026-12-30 | Rainbow Team | Renamed `Resources` table columns `"Assignment"` → `"Held"` and `"Blocked processes"` → `"Queue"` for consistency with `Resource assignment` Lock Cards. |
| 4.10.0 | 2026-12-30 | Rainbow Team | Focused default workspace to 3 views (`Running processes graph`, `Resource assignment`, `Statistics`) with `Processes`, `Event Log`, and `Resources` unticked by default; renamed `Export Simulation Data (YAML)...`; enabled `Hide Idle Items` by default in Cards & Graph modes; added live execution progress to `Processes` view and Gantt hover tooltips; populated Event Log `State` column on every tick. |
| 4.9.2 | 2026-12-30 | Rainbow Team | Made `Cards` the default Resource Allocation Graph mode (with segmented `Cards | Graph` toggle and urgency sorting) and fixed freezes/crashes on large deadlock scenarios (`deadlock.yaml`) via RLE + lazy chart rendering in `StatisticsPane`, re-entrancy-safe `ResourcesGraphPane` layout, and zero-duplicate `EventLogPane` trace loading. |
| 4.9.1 | 2026-12-30 | Rainbow Team | Updated bottom status bar to display live per-tick Event Log entries during execution (while preserving initial, completed, and deadlock status messages). |
| 4.9.0 | 2026-12-30 | Rainbow Team | Made all tooltips persistent until the pointer moves away, folded policy/scenario/tick-decision descriptions into the Scheduling Policy dropdown tooltip (removing redundant top bars), pinned the Gantt X-axis to the bottom of the viewport, and redesigned the Resource Allocation Graph with Adaptive Auto-Fit Graph + 1-click Lock Contention Cards modes persisted in `settings.json`. |
| 4.8.0 | 2026-12-30 | Rainbow Team | Added Left Graphical Activity Rail, rich per-process Gantt hover telemetry, per-view `⚙` visualization options across Gantt/RAG/Statistics/Event Log, Fit-to-Window zoom, toggleable Quick Policy Bar, `"Open Example"` capitalization fix, and automatic cross-platform JSON settings persistence (`~/.local/rainbow/settings.json`, macOS `Application Support`, Windows `%APPDATA%`). |
| 4.7.0 | 2026-12-30 | Rainbow Team | Redesigned default workspace into an uncluttered profiler-style Timeline (`66%`) + RAG (`34%`, auto-collapsed on pure CPU scenarios) + full-width tabbed bottom drawer, moved `Ready Queue` & `Terminated` to optional views, added `4-Quadrant Layout` preset, and decluttered `StatisticsPane` with a single slim KPI strip and full-width `Table | Chart | Priority` sub-tabs. |
| 4.6.0 | 2026-12-30 | Rainbow Team | Added AI & GPU Cluster Suite: Tiresias LAS, LLM Continuous Batching (Chunked Prefill/Decode), SLO-Aware Inference (Clockwork), Gang Co-Scheduling (Distributed Training), Dominant Resource Fairness (DRF) assignment, `AI_DECODE`/`AI_PREFILL`/`AI_TRAIN` classes, 6 `examples/ai-*.yaml` scenarios (78 total), and `ucb_bandit_scheduler.py` online RL example. |
| 4.5.2 | 2026-12-30 | Rainbow Team | Removed startup Welcome intro overlay so Rainbow opens directly into the dockable workspace. |
| 4.5.1 | 2026-12-30 | Rainbow Team | Consolidated GUI data export into a single `File → Export Data (YAML)...` menu item (removing redundant Markdown/CSV menu entries) across all 24 locales. |
| 4.5.0 | 2026-12-30 | Rainbow Team | Added comprehensive OS, SMP, and real-time analytics: CPU Utilization (aggregate & per-core), Jain's Fairness Index, Context Switches, Preemptions, SMP Core Migrations, Ready vs. Blocked Wait split, Normalized Turnaround (Slowdown), Max Wait/Response, and Deadline Lateness / Hit Rate / Max Tardiness across GUI, CSV, CLI JSON, and YAML output. |
| 4.4.0 | 2026-12-30 | Rainbow Team | Added searchable Example Browser & Welcome screen, Open Recent, dockable Event Log, Visual Gantt Diff (A vs. B) & Apply Selected in Compare Policies, Active Priority Over Time chart, cross-view process highlighting, live Quantum & Context-Switch toolbar controls, Keyboard Shortcuts (`F1`), YAML Source inspector, and consolidated full Simulation Output YAML export (`--format yaml` + schema). |
| 4.3.1 | 2026-12-30 | Rainbow Team | Expanded unsuccessful/error-path unit test suites across Java (103 tests) and Python SDK (10 tests), implemented `AutoCloseable` on `SchedulingPolicy`, and added input validation to `ScenarioBuilder.uunifast_periodic`. |
| 4.3.0 | 2026-12-30 | Rainbow Team | Added Custom Python Scheduling Policy plugin (JavaFX editor + CLI `--python-policy`), `ScenarioBuilder` & 3 custom Python policy examples, and 2026 codebase modernization (removed 285 unused bitmap PNGs, `java.time`, NIO.2 `Files`, `System.Logger`). |
| 4.2.0 | 2026-12-30 | Rainbow Team | Added headless CLI & batch JSONL runner, zero-dependency Python SDK (`python/rainbow_sim`), split `Classic & ICPP` submenus across 24 locales, modern geometric Gantt logo, and theme-aware vector `SVGPath` icons with Play/Pause semantics. |
| 4.1.0 | 2026-12-30 | Rainbow Team | Added Windows 10/11 NT & EcoQoS, macOS XNU/Mach & QoS Clutch, and Safety-Critical Real-Time (RMS, DMS, LLF, ARINC 653, Mixed-Criticality) schedulers, 4 new resource assignment policies, AutoBoost/SRP/NPCS lock protocols, and 15 real-world examples. |
| 4.0.0 | 2026-12-16 | Rainbow Team | Migrated to Markdown; updated for Java 25+, JavaFX 27 UI, YAML v2.0 + JSON Schemas, Linux policies, SMP `1..16` cores, dockable workspace, Light/Dark themes, Auto-Play, and 24 YAML locales. |
| 3.2.2 | 2016-05-01 | Piero Dalle Pezze | Legacy Swing / InfoNode manual edition. |

---

## Table of Contents

1. [Introduction](#1-introduction)
2. [System Requirements and Installation](#2-system-requirements-and-installation)
3. [User Interface and Dockable Workspace](#3-user-interface-and-dockable-workspace)
4. [System Configuration (`config/config.yaml`)](#4-system-configuration-configconfigyaml)
5. [Creating and Managing Simulation Scenarios](#5-creating-and-managing-simulation-scenarios)
6. [Running and Analyzing Simulations](#6-running-and-analyzing-simulations)
7. [Scheduling Policies, Resource Assignment, and Lock Protocols](#7-scheduling-policies-resource-assignment-and-lock-protocols)
8. [Multi-Language Localization](#8-multi-language-localization)
9. [Menu Reference and Troubleshooting](#9-menu-reference-and-troubleshooting)
10. [Appendix: Glossary, Architecture, and References](#10-appendix-glossary-architecture-and-references)

---

## 1. Introduction

**Rainbow 4.11.0** is an interactive, open-source educational and analytical simulator designed for operating-systems students, instructors, and practitioners. It models how single-core or symmetric multi-core (`1..16` CPUs) multitasking kernels dispatch competing processes, resolve contention over preemptive and non-preemptive shared resources (`READ` / `WRITE`), detect deadlock conditions, and mitigate priority inversion using **ICPP**, **Priority Inheritance (`rt_mutex` / VxWorks / Turnstile)**, **Windows AutoBoost**, **Stack Resource Policy (SRP)**, or **NPCS**.

Unlike batch-only simulation scripts, Rainbow lets you author deterministic or periodic scenarios in schema-validated **YAML**, step **forward** and **backward** tick-by-tick (or use configurable **Auto-Play**), inspect Resource Allocation Graphs at every state transition, benchmark policy variants side by side, and export Markdown reports.

### What Is New in Rainbow 4.11.0 / 4.10.x

- **Modern Java & Dependencies:** Targets Java 25+ (OpenJDK 25) with JavaFX 27.0.1.1, SnakeYAML 2.7, and JUnit 6.1.3.
- **Pure-JavaFX 27 User Interface:** Hardware-accelerated vector Resource Allocation Graph, zoomable Gantt execution timeline with hover tooltips, KPI cards, comparative bar charts, Light/Dark themes, and Auto-Play with configurable interval (`0.1s`–`5.0s`, default `0.5s`).
- **Flexible Dockable Workspace:** Seven independent views can be dragged across four quadrants, minimized to the dock bar, maximized, detached into floating windows, persisted across sessions, or switched between *Default layout* and *Maximum layout*.
- **Linux, Windows, macOS, Real-Time & Multi-Core SMP:** 28 selectable CPU scheduling policies (classic, Linux CFS/EEVDF/RT/EDF/Unified, Windows NT 32-Level & Windows 11 Foreground/EcoQoS, macOS XNU Mach Timeshare & QoS Unified Clutch, and Safety-Critical RMS/DMS/LLF/ARINC 653/Mixed-Criticality), 11 resource assignment policies (including Windows SRW Lock, macOS `os_unfair_lock`, macOS XNU QoS RW Lock, and EDF), 6 lock protocols (None, ICPP, Priority Inheritance, Windows AutoBoost, Stack Resource Policy, and NPCS), SMP (`1..16` cores) with per-process `cpuAffinity` core pinning, configurable `contextSwitchCost` & `migrationCost` overheads, and periodic workloads.
- **YAML-First Configuration & Schemas:** Human-readable YAML v2.0 files for scenarios (`examples/*.yaml`), system defaults (`config/config.yaml`), and 24 UI locales (`language/*.yaml`), each backed by JSON Schemas under `schemas/`.

---

## 2. System Requirements and Installation

Rainbow runs on Linux, macOS, and Windows desktops.

| Component | Requirement |
| --- | --- |
| **Java Runtime** | OpenJDK / JDK 25 or newer |
| **UI & YAML Libraries** | JavaFX 27.0.1.1 and SnakeYAML 2.7 (shaded into the runnable assembly JAR) |
| **Build Tools (source)** | JDK 25+ with bundled Maven Wrapper (`./mvnw` / `mvnw.cmd`) |
| **Processor** | Dual-core 1.0 GHz or faster |
| **Memory (RAM)** | 512 MB minimum |
| **Display** | 1024 x 768 resolution or higher |

### Building and Running

```bash
# Build, run unit tests, and create runnable JAR
./mvnw package

# Validate strict Javadocs
./mvnw javadoc:javadoc

# Launch on Linux / macOS
./rainbow.sh

# Launch on Windows
rainbow.bat
```

Or run the packaged fat JAR directly:

```bash
java --enable-native-access=ALL-UNNAMED -jar target/rainbow-4.11.0-jar-with-dependencies.jar
```

---

## 3. User Interface and Dockable Workspace

![Main Rainbow 4.0.0 JavaFX Window](images/main_window.png)

### Dockable View Management

Rainbow organizes analysis into seven independent views:

1. **Running processes graph** (top-left by default)
2. **Resource assignment graph** (top-right by default)
3. **Processes**, **Ready queue**, **Resources**, and **Terminated** tables (tabbed bottom-left by default)
4. **Statistics** (bottom-right by default)

Each tab header includes workspace controls and drag-and-drop support:

- **Move / Reorder:** Drag any view tab header into any quadrant. Empty quadrants reveal drop targets during dragging and collapse automatically when empty.
- **Minimize (`_`):** Collapses the view into a restore button on the bottom dock bar.
- **Maximize / Restore (`□`):** Expands a view to fill the workspace (or double-click any tab header).
- **Undock (`↗`):** Detaches a view into an independent floating window matching the active Light/Dark theme; click `↙` to dock back.
- **Close / Reopen (`×`):** Hides the view and syncs its checkbox in the **Views** menu.
- **Layout Presets:** Use **Views → Default layout** (4-quadrant split) or **Views → Maximum layout** (all open views in one tabbed zone). Layout geometry persists automatically in `~/.config/rainbow/layout.properties`.

### Themes & Palette

Switch between **Light**, **Dark**, or **System** (follows OS dark/light preference automatically via JavaFX platform preferences) under **Themes**, or enable the Okabe-Ito **Colorblind-Safe Palette** for processes across Gantt and RAG charts. Preferences persist automatically to `config/config.yaml` (or `~/.config/rainbow/config.yaml`).

---

## 4. System Configuration (`config/config.yaml`)

Application defaults and validation bounds are loaded on startup from `config/config.yaml` (falling back to `~/.config/rainbow/config.yaml` or built-in defaults if missing/malformed) and validated against `schemas/rainbow-system-config.schema.json`.

| YAML Key | Default Value | Valid / Enforced Range |
| --- | --- | --- |
| `application_name` | `Rainbow 4.11.0` | Non-empty string |
| `bounds.max_number_processes` | `100` | `1 .. 10000` |
| `bounds.max_number_resources` | `100` | `1 .. 10000` |
| `bounds.max_number_accesses` | `500` | `1 .. 20000` |
| `bounds.max_activation_time` | `100` | `1 .. 14997` |
| `bounds.max_execution_time` | `100` | `1 .. 14998` |
| `bounds.min_priority` | `-50` | `-199 .. 0` |
| `bounds.max_priority` | `50` | `1 .. 200` (`> min_priority`) |
| `bounds.min_ceiling_priority` | `0` | `-199 .. 0` |
| `bounds.max_ceiling_priority` | `99` | `1 .. 200` (`> min_ceiling_priority`) |
| `bounds.max_multiplicity` | `99` | `1 .. 99` |
| `bounds.max_quantum` | `99` | `1 .. 200` |
| `bounds.number_levels_MF_policies` | `10` | `1 .. 100` |
| `ui.language` | `English` | Any of the 24 supported languages |
| `ui.theme` | `Light` | `Light` or `Dark` |
| `ui.look_and_feel` | `JavaFX` | `JavaFX` (legacy identifiers accepted) |

---

## 5. Creating and Managing Simulation Scenarios

You can open a scenario from `examples/` (**File → Open Example** or **File → Open**), generate a randomized configuration (**Simulation → Random**), or author one via **File → New** / **Simulation → Modify**.

### Policies Tab

Choose the CPU scheduling policy, blocked-queue resource assignment policy, time slice (for time-sharing algorithms), lock protocol (`NONE`, `ICPP`, `PRIORITY_INHERITANCE`, `WINDOWS_AUTOBOOST`, `SRP`, or `NPCS`), CPU cores (`1..16`), optional periodic horizon, and optional `contextSwitchCost` / `migrationCost` penalties (in ticks).

![Configuration Dialog — Policies Tab](images/config_policies.png)

### Processes Tab

Define each process with a unique name, activation time (`>= 0`), execution duration (`>= 1`), base priority within bounds, and optional Linux class, relative deadline, period, runtime budget, and comma-separated SMP `cpuAffinity` core indices (for example `0,1`).

![Configuration Dialog — Processes Tab](images/config_processes.png)

### Resources Tab

Define shared resources by name, unit multiplicity (`>= 1`), preemptive or non-preemptive behavior, and ceiling priority for ICPP analysis.

![Configuration Dialog — Resources Tab](images/config_resources.png)

### Resource Usage (Accesses) Tab

Associate process execution intervals with resource acquisitions by specifying the process, resource, relative request offset (`requestTime >= 0`), hold duration (`requestDuration >= 1`), and access mode (`WRITE` exclusive or `READ` shared).

![Configuration Dialog — Accesses Tab](images/config_accesses.png)

### Schema, Import, Export, and Summary

- **YAML Configurations (`.yaml` / `.yml`):** Load and save portable v2.0 scenarios validated against `schemas/rainbow-configuration.schema.json` via **File → Open**, **File → Save**, drag-and-drop onto the window, or live editing in the **YAML** tab of the Configuration Editor (**Apply YAML**).
- **Markdown Report (`.md`), CSV & PNG Exports:** Export Markdown summaries (**File → Export (md)**), process/aggregate CSV metrics (**File → Export Statistics (csv)**), or a PNG Gantt image (**File → Save Gantt Snapshot (png)**).
- **Configuration Summary:** View a read-only overview of active policies, processes, resources, and accesses via **File → Configuration Summary**.

---

## 6. Running and Analyzing Simulations

Once a scenario is loaded, the discrete-event timeline is precomputed deterministically up to the simulation duration cap (`15000` ticks). Use the toolbar controls, **Next Event** conditional stepping (*Any Event*, *Priority Boost*, *ICPP Violation*, *Deadline Miss*, *Deadlock*), the status-bar **timeline scrubber slider**, clicking directly on Gantt ticks, **Simulation** menu actions, or keyboard shortcuts (`Space` Play/Stop, `←`/`→` step, `Home`/`End` reset/end) to navigate. Scenario metadata (`title`, `category`, `description`) appears in the dismissible header banner above the workspace, and a live **Scheduler Decision Explainer** strip summarizes each step's dispatch, boost, switch, or migration reason. You can also switch scheduling policies, assignment policies, lock protocols, and CPU core counts live from the toolbar, or run **Compare Policies...** (`Ctrl+E`) to benchmark variants side by side with a grouped bar chart and CSV/Markdown report exports.

![Active Simulation View](images/rainbow_simulation.png)

![Maximized Statistics View](images/rainbow_statistics.png)

### Simulation Views

- **Running processes graph:** Tick-by-tick Gantt timeline across `1` to `16` symmetric cores (`By Process` rows or `By Core` CPU lanes), supporting ready/blocked wait bands, explicit vertical deadline markers (`D`), horizontal zoom, click-to-seek navigation, and tick hover tooltips.
- **Resource assignment graph:** Vector Resource Allocation Graph (RAG). Resources show multiplicity `M` and ceiling `C` (or preemptive marker `P`); processes display live priority boosts (`base → boosted ↑`). Solid blue/teal arrows (`Resource → Process`) show active `WRITE`/`READ` allocations; dashed amber arrows (`Process → Resource`) show blocked wait requests. When a deadlock occurs, nodes and edges forming circular wait-for chains are highlighted in bold crimson.
- **Processes:** Process name, activation time, execution duration, base/active priority, scheduling class, and live state (*To Activate*, *Ready*, *Running*, *Blocked*, *Terminated*).
- **Ready queue:** Runnable processes ordered by the active scheduler (or bucketed by queue/level).
- **Resources:** Resource type, multiplicity, ceiling priority, current holders, and blocked waiters.
- **Terminated:** Completed processes in order of completion.
- **Statistics:** System *Throughput* (completed processes per 100 CPU ticks), *CPU Usage (%)*, *Average waiting time*, *Average response time*, *Average turnaround time*, per-process metrics table, and comparative bar chart.

---

## 7. Scheduling Policies, Resource Assignment, and Lock Protocols

### CPU Scheduling Policies (28 Selectable Policies)

- **First In First Out (`FIFO`):** Non-preemptive batch policy dispatching processes in activation order.
- **Shortest Job First (`SJF`):** Non-preemptive batch policy selecting the ready process with minimum execution time.
- **Shortest Remaining Time First (`SRTF`):** Preemptive SJF; newly ready processes preempt if their remaining time is strictly shorter.
- **Round Robin:** Time-sliced FIFO rotation using `timeSlice`.
- **Priority Round Robin:** Fixed-priority buckets with FIFO round-robin rotation inside each priority level.
- **Preemptive on Priority Round Robin:** Priority Round Robin with immediate preemption when a strictly higher-priority process arrives or wakes.
- **Highest Priority First (`HPF`):** Non-preemptive fixed-priority scheduling (FIFO tie-breaking).
- **Preemptive Highest Priority First:** Preemptive HPF; higher-priority arrivals preempt immediately.
- **Highest Remaining Ratio First (`HRRN`):** Non-preemptive scheduling maximizing:
  `Response Ratio = (remaining execution time + waiting time) / remaining execution time`.
- **Multilevel Feedback (`MF`):** Feedback queues `Q0 .. Q(L-1)`. Processes enter `Q0` and demote on quantum expiration; lower-index queues dispatch first.
- **Preemptive Multilevel Feedback:** MF variant where an arrival in `Qi` preempts a running process from `Qj` when `i < j`.
- **Multilevel Feedback Dynamic Quantum (`MFDQ`):** MF variant where queue level `i` uses quantum `timeSlice * 2^i`.
- **Preemptive MFDQ:** Preemptive variant of Multilevel Feedback with Dynamic Quantum.
- **Linux CFS (`SCHED_OTHER`):** Completely Fair Scheduler mapping priorities to Linux exponential weights (`~1.25^prio`) and dispatching lowest accumulated `vruntime`.
- **Linux EEVDF (`SCHED_OTHER 6.6+`):** Earliest Eligible Virtual Deadline First restricting dispatch to lag-eligible tasks (`vruntime <= V_bar`) sorted by earliest virtual deadline `vd = vi + slice / wi`.
- **Linux `SCHED_FIFO` (Real-Time):** Preemptive fixed-priority real-time FIFO without time slicing.
- **Linux `SCHED_RR` (Real-Time):** Preemptive fixed-priority real-time round-robin rotating equal-priority tasks every `timeSlice`.
- **Linux `SCHED_DEADLINE` (EDF):** Preemptive Earliest Deadline First dispatching by `activationTime + relativeDeadline`.
- **Linux Unified (RT + CFS):** Multi-band scheduler enforcing `SCHED_DEADLINE` > Real-Time (`SCHED_FIFO` / `SCHED_RR` and priority-boosted holders) > Fair (`SCHED_OTHER` / `SCHED_BATCH`) > `SCHED_IDLE`.
- **Windows NT Priority (32-Level):** Models Windows 10/11 NT scheduling across Real-Time (`16..31`), Variable (`1..15`, with `+2` wakeup priority boost and quantum-expiry decay), Idle (`0`), and the Balance Set Manager anti-starvation boost (`prio 15`, `2x` quantum).
- **Windows 11 Foreground / EcoQoS:** Extends NT scheduling with `3x` Foreground quantum boost (`WIN_FOREGROUND`) and capped EcoQoS Efficiency Mode background throttling (`WIN_ECOQOS`).
- **macOS XNU Mach Timeshare:** Preemptive Mach scheduler combining `MAC_TIME_CONSTRAINT` EDF, fixed-priority, and timeshare CPU-usage priority decay (`basePriority - cpuUsage / decayStep`) with exponential wait recovery.
- **macOS QoS Unified (XNU Clutch):** Grand Central Dispatch / Apple Silicon XNU Clutch scheduler spanning `Time-Constraint` > `User-Interactive` > `User-Initiated` > `Default` > `Utility` > `Background` via QoS-weighted virtual deadlines and Turnstile QoS override.
- **Rate-Monotonic (`RMS`):** Hard real-time static preemptive scheduler ordering periodic tasks strictly by shortest `period` (NASA VxWorks / RTEMS, avionics, automotive).
- **Deadline-Monotonic (`DMS`):** Static preemptive constrained-deadline scheduler ordering tasks strictly by shortest relative `deadline` (DO-178C, AUTOSAR / OSEK OS).
- **Least Laxity First (`LLF`):** Dynamic preemptive real-time scheduler evaluating slack `(deadline - t) - remainingTime` tick by tick.
- **ARINC 653 Partitioned (`TDMA`):** Strict temporal-isolation scheduler cycling fixed `timeSlice` windows across `Part-A`, `Part-B`, and `Part-C` with idle guard gaps (IEC 61508 SIL-4 nuclear safety, DO-178C IMA avionics).
- **Mixed-Criticality FP (`HI/LO`):** Vestal / AMC adaptive mixed-criticality scheduler switching to `HI-CRIT` mode upon a high-criticality `runtime` budget overrun, shedding `LO-CRIT` tasks until safe recovery.

*(Internal legacy `Linux` and `UNIX` scheduler variants also remain available to YAML configurations via `PolicyFactory`.)*

### Resource Assignment Policies (11 Policies)

- **First In First Out:** Wakes the longest-waiting blocker first (waking consecutive leading `READ` waiters concurrently).
- **Highest Priority First:** Wakes the waiting process with the highest active dynamic priority (FIFO tie-breaking).
- **CFS Fair (Lowest Executed Time):** Wakes the waiter with lowest accumulated `vruntime` and CPU execution time.
- **Shortest Remaining Time First:** Wakes the blocked process closest to completion, mitigating lock convoys.
- **Reader-Preferring RW:** Allows concurrent `READ` acquisitions whenever no writer holds the lock, waking queued readers together.
- **Writer-Preferring RW:** Models Linux `rw_semaphore` by blocking incoming `READ` requests while an exclusive `WRITE` waiter is queued.
- **Windows SRW Lock (Fair RW):** Models Windows Slim Reader/Writer Lock with concurrent shared reads and fair alternating reader-batch / writer handoff preventing starvation for both sides.
- **macOS `os_unfair_lock` (QoS):** Non-FIFO priority/QoS-ordered wakeup policy with shortest-remaining-time anti-convoy tie-breaking.
- **macOS XNU QoS RW Lock:** Models XNU `lck_rw` / `pthread_rwlock` waking high-QoS writers ahead of lower-QoS readers while supporting concurrent same/higher-QoS reads.
- **EDF (Earliest Deadline First):** Wakes the blocked process with the earliest effective absolute deadline first for real-time shared buses and actuators.
- **Random:** Selects a waiting process uniformly at random.

### Lock Protocols: ICPP, Priority Inheritance, Windows AutoBoost, SRP, and NPCS

- **Immediate Ceiling Priority Protocol (`ICPP`):** Equivalent to POSIX `PRIO_PROTECT` and OSEK/AUTOSAR Priority Ceiling. Acquiring a non-preemptive resource `R` elevates active priority immediately to ceiling `C(R)` (flagging ceiling violations if `p(P) > C(R)`) and restores priority on release.
- **Priority Inheritance (`PRIORITY_INHERITANCE`):** Models Linux `rt_mutex` / `FUTEX_LOCK_PI`, VxWorks `SEM_INVERSION_SAFE`, and macOS XNU Turnstile PI; a lock holder inherits higher active priority dynamically and transitively only while higher-priority waiters block on resources it holds.
- **Windows AutoBoost (`WINDOWS_AUTOBOOST`):** Models Windows 8.1/10/11 NT AutoBoost elevating variable-band lock holders dynamically up to the NT variable ceiling (`15`) without crossing into the Real-Time band (`16..31`).
- **Stack Resource Policy (`SRP`):** Baker's protocol supporting EDF, RMS, DMS, LLF, and multi-unit resources; tracks preemption levels and dynamic system ceilings so arriving tasks can only preempt when their preemption level strictly exceeds the system ceiling (guaranteeing deadlock freedom and single blocking).
- **Non-Preemptive Critical Section (`NPCS`):** Models OSEK `RES_SCHEDULER` and SIL-4 PLC interrupt-masked critical sections by suppressing preemption while holding any non-preemptive lock and yielding immediately upon release.

---

## 8. Multi-Language Localization

Rainbow 4.11.0 includes 24 YAML localization bundles under `language/` (validated against `schemas/rainbow-language.schema.json` and `schemas/rainbow-language-names.schema.json`):

English, Italian, German, French, Spanish, Portuguese, Dutch, Norwegian, Swedish, Finnish, Danish, Russian, Ukrainian, Polish, Greek, Japanese, Korean, Chinese (Simplified), Chinese (Traditional), Arabic, Hungarian, Indonesian, Persian, and Esperanto.

Selecting any language in the **Language** menu translates menus, buttons, tooltips, charts, tables, and floating dock windows in place and saves the selection in `config/config.yaml`.

---

## 9. Menu Reference and Troubleshooting

### Menu Bar Summary

- **File:** New (`Ctrl+N`), Open (`Ctrl+O`), Open Example (`Linux Real-World`, `Windows Real-World`, `macOS Real-World`, `Real-Time & Safety-Critical`, `Classic CPU Scheduling`, `Resource Assignment & Deadlock`, & `ICPP (Priority Ceiling)`), Save (`Ctrl+S`), Export (`*.md`), Export Statistics (`*.csv`), Save Gantt Snapshot (`*.png`), Configuration Summary, Exit.
- **Simulation:** Random, Modify, Compare Policies... (`Ctrl+E`), Initial state (`Home`), Step backward (`←`), Play / Stop Auto-Play (`Space`), Step forward (`→`), Final state (`End`).
- **Views:** Individual toggles for all 7 views, plus *Default layout* and *Maximum layout*.
- **Language:** Searchable picker (**Select Language...**) and alphabetized native-name submenus (`A – G`, `H – P`, `R – Z`) covering all 24 UI locales.
- **Themes:** Toggle between *Light*, *Dark*, and *System* themes plus *Colorblind-Safe Palette*.
- **Help:** Open this User Manual or view version, license, and contributor details via *About*.

### Reporting Issues

File issues and feature requests at [https://github.com/pdp10/rainbow/issues](https://github.com/pdp10/rainbow/issues). Include your Rainbow version (`4.11.0`), JDK version, active policy settings, and the `.yaml` scenario reproducing the behavior.

---

## 10. Appendix: Glossary, Architecture, and References

### Glossary

- **Attribution:** Granting available resource units to a requesting process.
- **Deadlock:** Circular wait across non-preemptive resources where mutual exclusion, hold-and-wait, no preemption, and circular wait hold simultaneously and no blocked process can make progress.
- **Multiplicity:** Maximum number of concurrent holders of a resource (`1` for mutual exclusion).
- **Process States:** *To Activate* (future arrival), *Ready* (waiting for CPU), *Running* (executing on CPU), *Blocked* (waiting on an unavailable resource), and *Terminated* (completed).
- **Response Time:** Ticks elapsed from activation until first CPU dispatch.
- **Throughput:** Completed processes divided by elapsed simulation ticks (per 100 ticks).
- **Time Slice (Quantum):** Maximum contiguous CPU ticks allocated before a time-sharing preemption check.
- **Turnaround Time:** Ticks elapsed from activation to completion.
- **Waiting Time:** Total ticks spent ready or blocked while not terminated.

### Architecture and UML Overview

Rainbow 4.11.0 maintains an acyclic 13-package architecture separating simulation & scheduling logic from the JavaFX 27 UI and dockable workspace (`doc/uml_class_diagrams/`).

![Layered Package Architecture](../uml_class_diagrams/UML_Package_Architecture.png)

![Runtime Simulation Sequence](../uml_class_diagrams/UML_Simulation_Sequence.png)

### References

- Andrew S. Tanenbaum, *Modern Operating Systems*, Pearson.
- Abraham Silberschatz, Peter B. Galvin, and Greg Gagne, *Operating System Concepts*, Wiley.
- Alan Burns and Andy Wellings, *Concurrency in Ada*, Cambridge University Press.
- IEEE Computer Society, *Guide to the Software Engineering Body of Knowledge (SWEBOK)*.
