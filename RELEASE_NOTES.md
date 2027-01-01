# Release Notes

The aim of Rainbow is to support students, educators, and practitioners studying operating-system process scheduling and resource allocation through interactive visual simulation.

---

## [5.0.6] - 2027-01-01

### Fixed (Standardisations)

- **Reviewed and fixed code standardiation in scheduler package**:
  - License headers & metadata — Replaced legacy 30-line 2006 GPL headers (including stale Modifies: changelogs and mislabelled headers such as
  File: `TimeSharing.java` in `PriorityRoundRobin.java` and `PreemptiveOnPriorityRoundRobin.java`) with the repository's concise Copyright (C) 2006-2026
  Rainbow Team GPLv3 header, removing legacy `@author` / `@version` tags.
  - Imports — Replaced wildcard imports (`java.util.*`, `org.rainbow.data.*`) with explicit, sorted single-type imports.
  - Javadoc & comments — Rewrote broken/verbose legacy Javadoc and removed redundant `/** {@inheritDoc} */` comments on `@Override` methods.
  - Java idioms & formatting — Consistent tabs, single blank lines, no redundant public on interface methods, enhanced for loops / `new
  ArrayList<>(queue)` instead of `while (it.hasNext())`, `.isEmpty()` instead of `.size() > 0`, `Math.min(...)` for remaining slice clamping, diamond <>
  operator, autoboxing/unboxing, instanceof pattern matching in RainbowICPPScheduler, and final on immutable queue/RNG fields in assignment
  policies.

---

## [5.0.5] - 2026-12-31

### Fixed (Translations & Localization)

- **Reviewed and fixed all 26 non-English language bundles** (`language/*.yaml`) against `language/english.yaml`:
  - Replaced legacy machine-translated blocks (~lines 3–95) with accurate, idiomatic OS scheduling terminology consistent with the newer UI keys.
  - Translated previously untranslated or stale entries across bundles (`ICPPTT`, `averageTurnAround`, `turnAround`, `ceilingPriority`, `preemptive`, `blockedProcesses`, `graphOfResourcesAssignment`, `graphOfRunningProcesses`, `noContentConfigured`) and fixed all `Troughput` typos.
  - Added `*.yml` to `configurationFile` (`*.yaml, *.yml`) across all bundles and localized `ER001`–`ER010` error prefixes and messages (including critical errors in Ukrainian, Greek, Korean, German, French, Spanish, Indonesian, Danish, Norwegian, Swedish, Arabic, Persian, Polish, Hungarian, Finnish, Portuguese, Chinese, Japanese, and Esperanto).
  - Normalized terminology, native sentence case, and whitespace (preserving the required trailing space on `about` while removing stray whitespace elsewhere).
  - Harmonized `language/portuguese.yaml` to PT-BR.
- **Updated `language/languageNames.yaml`**: fixed `chinese_simp` (`简体中文`) and `chinese_trad` (`繁體中文`).
- Validated all 27 YAML files against JSON schemas (`python3 scripts/verify_repo.py`) and full key-parity/order checks (186 keys each).

---

## [5.0.6] - 2026-12-31

### Changed (File Menu Cleanup)

- **Reorganized the File menu** into Create / Open / Save / Export / App groups:
  - **Open...** (`Ctrl+O`) now auto-detects configuration YAML vs. exported simulation-data YAML (replay); the separate *Load Simulation Data* item and `Ctrl+Shift+L` were removed.
  - **Examples** submenu now begins with **Browse Examples...** (`Ctrl+Shift+O`) followed by the categorized example submenus.
  - **Save Configuration** (`Ctrl+S`) overwrites the current user configuration in place and falls back to **Save Configuration As...** (`Ctrl+Shift+S`) for new workloads, bundled `examples/`, and replayed simulation data.
  - New **Export** submenu: Simulation Data (YAML), Timeline Data (CSV), Process Metrics (CSV, new), Workspace Screenshot (PNG), with suggested filenames.
- Added `saveConfiguration`, `saveConfigurationAs`, `exportMenu`, `exportProcessMetricsCsv`, `rainbowYamlFiles` to all 27 language bundles and `rainbow-language.schema.json`; updated user manual, shortcuts dialog and tests.

---

## [5.0.3] - 2026-12-31

### Fixed & Hardened (Performance & Stress Suite Audit)

- **Eliminated `OutOfMemoryError` on Large-Trace Simulation YAML Export (`SimulationYamlExporter`, `SimulationYamlImporter`, `schemas/rainbow-simulation-output.schema.json`)**:
  - In compressed interval mode (`> 5,000` ticks, such as `perf-periodic_avionics_hyperperiod_48000.yaml` with 47,919 ticks / 6,860 intervals / 2,108 periodic jobs), exported intervals now emit compact `newlyTerminated` deltas instead of repeating the entire cumulative `terminated` list on every interval (reducing serialized terminated nodes from `7,231,438` to `2,108` — >3,400× smaller, with 100% lossless replay via structurally shared `ImmutablePrefixList`).
- **Fixed `O(T^2)` UI-Thread Freeze / OOM on `Next Event` for Long Traces (`SimulationEventMatcher`, `RainbowFXApp`)**:
  - Replaced tick-by-tick `simulation.forward()` stepping in `advanceToNextEvent()` with `O(K)` compressed-interval scanning (`SimulationEventMatcher.findNextEventTick(...)`) followed by a single `seekToTick(targetTick)`, cutting `Next Event` latency on 48K–750K tick traces from billions of array copies to milliseconds.
- **Smooth Scrubber Dragging & Zero-Copy State Slice Updates (`RainbowFXApp`, `RunningGraphPane`)**:
  - Deferred live `seekToTick` while dragging the bottom tick scrubber on traces `> 5,000` ticks (updating the tick label live and seeking cleanly on release) and eliminated redundant full-trace `ArrayList` copies in `onStateTimelineUpdated` / `updateStateTimeline`.
- **GitHub Actions CI & Cross-Platform Release Fixes (`RainbowScheduler`, `rainbow.sh`, `SimulationEventMatcherTest`)**:
  - Fixed the strict Javadoc `-Xdoclint:all` broken link in `RainbowScheduler` (`{@link ProcessDispatcherInterface#removeCurrentPcb()}`).
  - Fixed ShellCheck `SC2086` word-splitting warning in `rainbow.sh` by parsing `JAVA_OPTS` via a properly quoted Bash array (`read -r -a java_opts`).
  - Fixed Windows-specific `File.separator` / drive-letter path assertions in `SimulationEventMatcherTest` so the `windows-x86_64` release build passes cleanly.

---

## [5.0.2] - 2026-12-31

### Added & Improved

- **Task-Oriented Workspace Layout Presets (`DockWorkspace`, `RainbowFXApp`, `Language`, all 27 locale bundles)**:
  - Replaced the legacy `Default layout` / `4-Quadrant Layout` / `Maximum layout` menu items with three clear, purpose-built presets under **Views**:
    - **Standard Layout (`60:40`)**: Focused 3-view workspace (`60:40` Execution Timeline / Resource Assignment top split, Statistics bottom) switching to Gantt lanes and Lock Cards.
    - **Large-Scale Layout (`50:50`, `Heatmap + Profiler`)**: 3-view profiling workspace (`50:50` horizontal split, `64:36` vertical height) that automatically activates Execution Timeline **Heatmap** and Resource Assignment **Lock Contention Profiler** while keeping secondary raw tables closed.
    - **Tabbed Layout**: Single full-width tabbed workspace for compact screens or presentations.
  - Bumped `LAYOUT_SCHEMA_VERSION` to `"6"`, updated `schemas/rainbow-language.schema.json` and all 27 `language/*.yaml` bundles (`standardLayout`, `largeScaleLayout`, `tabbedLayout`), updated docs/UML diagrams, and added a 2× HiDPI **Large-Scale Layout** screenshot (`doc/screenshots/rainbow_gui_large_scale.png`) alongside the **Standard Layout** screenshot in `README.md`.
- **Large-Scale Header & Deadlock Banner Polish (`RunningGraphPane`, `ResourcesGraphPane`)**:
  - Prevented Execution Timeline mode buttons (`By Process | By Core | Heatmap`) and `Zoom` controls from truncating when a long status banner is shown in narrow/50:50 panes.
  - Compacted huge multi-lock deadlock banners (`> 8` hops) to a concise summary line with the full chain in a hover tooltip so the Lock Contention Profiler table and Focused Subgraph remain fully visible even on 100-lock deadlock cascades.

---

## [5.0.1] - 2026-12-31

### Improved

- **55:45 Default Execution Timeline / Resource Assignment Split Ratio (`DockWorkspace`)**:
  - Adjusted `DEFAULT_TOP_DIVIDER` to `0.55` (55:45 horizontal ratio between Execution Timeline and Resource Assignment) and bumped `LAYOUT_SCHEMA_VERSION` to `"5"` so the Resource Assignment **Profiler** table gets extra horizontal breathing room while keeping the Execution Timeline spacious.
  - Updated documentation, `UML_JavaFX_UI_And_Docking.png`, and regenerated the 2× HiDPI README workspace screenshot.

---

## [5.0.0] - 2026-12-31

Rainbow 5.0.0 marks a major architectural and UX milestone uniting Rainbow's immutable MVC simulation trace engine, 1,000,000-tick / 50,000-process scalability, statistical workload generation, next-generation visual profiling (Heatmap & Lock Contention Profiler), unified user configuration, and strict single-class-per-file codebase hygiene.

### Fixed in 5.0.0

- **Preserve Execution Timeline View Mode Across Tick-0 Resets (`RunningGraphPane`, `RainbowFXApp`)**:
  - Added `RunningGraphPane.resetPlayback()` and `setConfiguredCores(int)` so scrubbing the status-bar tick slider back to tick `0`, clicking **Start**, or stepping backward to tick `0` resets playback progress without wiping the cached full trace or reverting a user's manually selected **Heatmap** / **By Core** mode back to **By Process**.
  - Set `totalDuration` and `configuredCores` before populating the full trace on load so auto-enabled Heatmap views render all SMP cores immediately at tick `0`.
- **Clean Bracketed Main Window Title Format (`SimulationEventMatcher`)**:
  - Updated the main window title format from middle-dot (`·`) to clean desktop brackets: `Rainbow 5.0.0 [~/path/to/config.yaml]`.

### Major 5.0.0 Platform Highlights (Cumulative since 4.x)

- **Immutable MVC Trace Architecture & Real-Scale Performance**: Run-length-compressed `SimulationTrace` read model scaling to **1,000,000 ticks** and up to **50,000 processes / 50,000 resources / 100,000 accesses**, $O(\log P)$ balanced Red-Black tree queues (CFS, dual-tree EEVDF, EDF, SJF/SRTF), atomic 2-phase SMP tick advancement, direct Simulation Data YAML export (auto-compressed > 5,000 ticks) & zero-regeneration replay, and RFC-4180 `pandas`-ready CSV timeline export.
- **Next-Generation Visualization & Lock Profiling**: Always-visible 3-button Execution Timeline (`By Process | By Core | Heatmap` with zoom slider, panning, plain numeric X-axis ticks, and window-highlighting bucket drill-down), 3-button Resource Assignment (`Cards | Graph | Profiler` with `lockstat`-style Top-K Contention Profiler, whole-trace `Trace Status`, and live current-tick deadlock/hotspot subgraphs), smart alert-driven Statistics Insights, synchronized Visual Gantt Diff scrolling, 60:40 default workspace split (`layout.version=4`), clean hover tooltips for all 48 CPU policies, 17 assignment policies, and 6 lock protocols, plus the `(?)` Configuration Description dialog.
- **Statistical Workloads & Unified User Preferences**: 2-tab Synthetic Workload Generator (Curated Presets + Statistical Distributions with Poisson/Uniform/Periodic+Jitter/Bursty arrivals, Exponential/Log-Normal/Pareto/Bimodal bursts, and Zipfian lock hotspots), unified user-scoped `~/.local/rainbow/config.yaml` with 3-tab **Preferences** UI (including configurable auto-Heatmap and auto-Profiler thresholds, automatic window-title version tracking, and legacy `settings.json` migration), and Home/last-directory file dialogs keeping custom scenarios separate from built-in examples.

---

## [4.19.35] - 2026-12-31

### Added

- **Lock Protocol ComboBox Hover Tooltips (`ConcurrencyProtocol`, `SimulationEventMatcher`, `QuickPolicyBar`)**:
  - Added concise descriptions to all 6 `ConcurrencyProtocol` values (`None`, `ICPP`, `Linux PI (rt_mutex)`, `Windows AutoBoost`, `SRP`, `NPCS`).
  - Wired hover tooltips on both the Quick Policy Bar's Lock Protocol ComboBox and every dropdown list item, showing the `"Lock Protocol"` header on Row 1 followed by the selected protocol's name and description—matching the Scheduling Policy and Assignment Policy tooltips.

---

## [4.19.34] - 2026-12-31

### Fixed & Improved

- **Lock Contention Profiler `Trace Status` Clarity (`ResourcesGraphPane`)**:
  - Renamed the Profiler table's `Status` column to **`Trace Status`** with a descriptive hover tooltip explaining that it summarizes contention across the entire simulation trace (`DEADLOCK`, `HOTSPOT`, `CONTENDED`, `OK`), while updating the bottom panel header to **`Focused Subgraph (current tick)`** so live tick state and whole-trace status are clearly distinguished.
- **Improved Heatmap Drill-Down & Long-Trace X-Axis Labels (`RunningGraphPane`, `GanttHeatmapModel`)**:
  - Double-clicking a Heatmap bucket `[startTick..endTick)` now advances playback through at least `endTick` without rewinding past already-executed ticks (eliminating blank white space to the right of the cursor), highlights the exact drilled window `[startTick..endTick)` in Gantt lanes (with duration/CPU/switch metrics, clearable with `Esc` or double-click), and scrolls the horizontal X-axis cleanly onto `startTick`.
  - Scaled Gantt X-axis label spacing (`labelStep`) automatically with tick digit width so 5- and 6-digit tick numbers never overlap after drilling into long traces, and updated Heatmap bucket tooltips to show the exact `[start..end)` drill-down range.

---

## [4.19.33] - 2026-12-31

### Improved & Updated

- **60:40 Default Execution Timeline / Resource Assignment Split Ratio (`DockWorkspace`)**:
  - Updated `DEFAULT_TOP_DIVIDER` (and the 4-Quadrant layout preset's top split) to `0.60` (60:40 between Execution Timeline and Resource Assignment) and bumped `LAYOUT_SCHEMA_VERSION` to `"4"` so existing workspaces migrate cleanly to the balanced split ratio.
- **Documentation, UML Diagrams & Live README Screenshot Refresh**:
  - Updated `README.md`, `doc/user_manual/user_manual.md`, `doc/developer_manual/developer_manual.md`, and all UML class/architecture diagrams (`doc/uml_class_diagrams/`) to document every feature added across `v4.19.20`–`v4.19.33` (CSV export, statistical workload generator, Heatmap zoom & drill-down, Lock Contention Profiler & deadlock subgraphs, unified `~/.local/rainbow/config.yaml` & Preferences UI, configurable auto-thresholds, synchronized Gantt Diff scrolling, `(?)` configuration description button, status bar truncation + tooltip, and 60:40 layout).
  - Regenerated `doc/screenshots/rainbow_gui_execution.png` at 2× HiDPI from the live `4.19.33` workspace.

---

## [4.19.32] - 2026-12-31

### Added & Fixed

- **Configurable Auto-Enable Thresholds for Heatmap & Lock Contention Profiler (`UiSettings`, `PreferencesDialog`, `RunningGraphPane`, `ResourcesGraphPane`)**:
  - Added `ui.gantt.auto_heatmap_processes` (default `100`), `ui.gantt.auto_heatmap_ticks` (default `10,000`), and `ui.rag.auto_profiler_resources` (default `50`) to `~/.local/rainbow/config.yaml` and `schemas/rainbow-system-config.schema.json` (setting any threshold to `0` disables auto-switching for that criterion).
  - Exposed all three thresholds directly in **File → Preferences → Views & Visualization**.
- **Auto-Upgrade Main Window Title Version (`RainbowConfig`)**:
  - Fixed a regression where a previously persisted `application_name: Rainbow 4.19.23` in `~/.local/rainbow/config.yaml` kept the main window title pinned to an older version across upgrades; standard `"Rainbow <version>"` titles now automatically track `RainbowConfig.APPLICATION_VERSION`.

---

## [4.19.31] - 2026-12-31

### Fixed & Improved

- **Execution Timeline Heatmap Zoom & Consistent Plain X-Axis Ticks (`RunningGraphPane`, `GanttHeatmapRenderer`)**:
  - Wired the Zoom slider and horizontal scrollbar into **Heatmap** mode (`100%` fits the full trace; zooming up to `250%` magnifies bucket density with clipped horizontal panning and synchronized mouse hover/click hit-testing).
  - Removed the inconsistent `"t"` prefix from Heatmap X-axis labels so ticks display as plain integers matching **By Process** and **By Core** views.
- **Clean Policy Configuration Bar Tooltips (`QuickPolicyBar`, `AssignmentPolicyType`, `SimulationEventMatcher`)**:
  - Added descriptions for all 17 resource assignment policies in `AssignmentPolicyType.getDescription()`.
  - Updated both the **Scheduling Policy** and **Assignment Policy** ComboBox tooltips to show the policy category header on Row 1 (`Scheduling Policy` / `Assignment Policy`) followed cleanly by the selected policy's description—removing `"Current tick"` and scenario descriptions from the policy tooltips.
- **Configuration Description `(?)` Button (`RainbowFXApp`)**:
  - Added a `(?)` button immediately to the right of **Next Event** in the main toolbar (with hover tooltip `"Describe current configuration"`) that opens a dedicated dialog displaying the loaded configuration's title, category, description, policies, and source file path.

---

## [4.19.30] - 2026-12-31

### Fixed & Improved

- **Status Bar Log Truncation & Full-Message Tooltip (`RainbowFXApp`, `SimulationEventMatcher`)**:
  - Truncated overly long status-bar log entries cleanly via `SimulationEventMatcher.truncateStatusText(...)` with `OverrunStyle.ELLIPSIS` and protected right-hand `tickScrubber` and `tickLabel` minimum widths (`Region.USE_PREF_SIZE`) so long log messages never overlap the bottom-right tick slider.
  - Attached a wrapping, non-auto-hiding hover tooltip on the status label displaying the complete untruncated log message.

---

## [4.19.29] - 2026-12-31

### Added

- **Loaded Configuration Path in Main Window Title (`RainbowFXApp`, `SimulationEventMatcher`)**:
  - Updated the main window title bar to display the active YAML file path alongside the Rainbow title using `~` home-directory abbreviation (e.g., `Rainbow 4.19.29 · ~/local_software/rainbow/examples/scheduler-fifo.yaml`), or the scenario title for unsaved generated workloads.

---

## [4.19.28] - 2026-12-31

### Fixed & Improved

- **Synchronized Visual Gantt Diff Scrolling (`ComparePoliciesDialog`, `RunningGraphPane`)**:
  - Moving the tick slider in **Compare Policies → Visual Gantt Diff** now automatically pans the horizontal X-axis of both Variant A and Variant B together via `RunningGraphPane.scrollTickIntoView(int)` so the active tick cursor stays visible in both plots.
  - Linked Variant A and Variant B horizontal scrollbars bidirectionally (`setOnHorizontalScrollChanged` / `setHorizontalScrollValue`) so manually panning or scrolling either plot moves both timelines in lockstep.

---

## [4.19.27] - 2026-12-31

### Improved

- **Decluttered Preferences Dialog & Explicit Save Confirmation (`PreferencesDialog`, `RainbowFXApp`)**:
  - Removed the redundant bottom `"Unified config file: ..."` footer and cluttered header text from `PreferencesDialog`.
  - Added a clean confirmation popup (`"Configuration saved to: <path>"`) alongside the status bar update when pressing **Save & Apply**.

---

## [4.19.26] - 2026-12-31

### Fixed

- **Execution Timeline Heatmap Drill-Down X-Axis Scroll & Full-Trace Stability (`RunningGraphPane`)**:
  - Preserved the complete simulation trace via `RunningGraphPane.setFullStateTrace(...)` so seeking the playhead inside Heatmap mode never truncates or rescales the Heatmap X-axis between clicks.
  - Added `RunningGraphPane.scrollTickIntoView(int)` invoked on Heatmap double-click drill-down (both synchronously and after scrollbar layout) so switching from Heatmap to `By Core` / `By Process` lands squarely on the clicked bucket's tick along the X-axis.

---

## [4.19.25] - 2026-12-31

### Added

- **Resource Assignment Lock Contention Profiler & Deadlock Subgraph Extraction (`Cards` | `Graph` | `Profiler`)**:
  - Added `PROFILER` mode to `RagViewMode` (`schemas/rainbow-system-config.schema.json`) and a 3-button segmented selector (**Cards** | **Graph** | **Profiler**) in `ResourcesGraphPane` that auto-activates when a scenario defines `> 50` shared resources.
  - Added pure JavaFX-free `LockContentionEntry` and `LockContentionProfiler` performing a single run-length-skipping pass over the simulation trace to rank resources by deadlock cycle participation, cumulative blocked wait ticks, peak concurrent waiters, contended ticks, held ticks, and priority-boost overlap.
  - Added an interactive Top-K contention table with double-click / **Jump to Contention** playhead navigation and an on-demand **Focused Subgraph** panel showing only the selected hotspot lock (and coupled 1-hop locks) or the exact circular deadlock wait cycle.

---

## [4.19.24] - 2026-12-31

### Improved

- **3-Button Segmented Execution Timeline Mode Selector (`RunningGraphPane`)**:
  - Replaced the flipping `By Core`/`By Process` toggle + separate `Heatmap` button with a permanent 3-button segmented `ToggleGroup` (**By Process** | **By Core** | **Heatmap**) so every mode label stays static, localized, and unambiguously highlighted with 1-click switching.
- **Smart Statistics Default Tab (`StatsDefaultTab`)**:
  - Added `org.rainbow.config.StatsDefaultTab` (`AUTO_ON_ALERTS`, `SUMMARY`, `INSIGHTS`), persisted under `ui.statistics.default_tab` in `~/.local/rainbow/config.yaml` and configurable from both the Statistics `⚙` menu and **File → Preferences…**.
  - Defaults to **Auto (Insights on Alerts)**: displays quantitative **Summary** KPIs on clean runs while automatically surfacing the **Insights** diagnostics tab (with live `Insights (N)` alert badge) whenever Warning or Critical anomalies are detected.

---

## [4.19.23] - 2026-12-31

### Added & Improved

- **Unified User-Scoped YAML Configuration (`~/.local/rainbow/config.yaml`)**:
  - Consolidated `RainbowConfig` system bounds and `UiSettings` workspace/visualization preferences into a single schema-validated YAML file under the platform user directory (`~/.local/rainbow/config.yaml` on Linux, `~/Library/Application Support/Rainbow/config.yaml` on macOS, `%APPDATA%\Rainbow\config.yaml` on Windows), validated by the extended `schemas/rainbow-system-config.schema.json` (`bounds:` + dedicated `ui.gantt`, `ui.rag`, `ui.statistics`, `ui.event_log`, and `ui.last_directory` sections).
  - Treated bundled `config/config.yaml` strictly as a read-only factory defaults template (never mutated at runtime) and added automatic one-time migration from legacy `settings.json` and `~/.config/rainbow/config.yaml`.
- **Interactive 3-Tab Preferences Dialog (`File → Preferences…`, `Ctrl+,`)**:
  - Added `org.rainbow.fx.dialogs.PreferencesDialog` making every unified setting editable directly in the GUI across **General & Appearance** (language, theme, colorblind palette, policy bar, default user directory), **Simulation Bounds** (all 12 `SystemBounds` limits with live validation), and **Views & Visualization** (all Gantt, RAG, Statistics, and Event Log options), plus a **Restore Factory Defaults** button and instant live UI refresh.
- **Home / Last-Directory File Chooser Defaults & Built-in vs. Custom Configuration Separation**:
  - Updated all Open, Save, and Export dialogs (`RainbowFXApp`, `FxSnapshot`, `ComparePoliciesDialog`, `PythonPolicyDialog`) to default to the user's Home directory (or remembered `last_directory`), never inside Rainbow's working directory or bundled `examples/` folder.
  - Kept `ExampleBrowserDialog` focused on Rainbow's bundled scenarios while adding an **Open Custom File…** button starting in the user's Home/last directory, and pointed `File → Open Configuration (YAML)` and `File → Load Simulation Data (YAML)` straight to the user's directory so custom YAML files remain cleanly separated from built-in examples.

### Fixed

- **Statistical Distributions Dialog Label Truncation (`WorkloadGeneratorDialog`)**:
  - Split the crowded 4-spinner scale row in the **Statistical Distributions** tab into two well-spaced rows (`Workload Scale` and `CPU & Quantum`), applied `Region.USE_PREF_SIZE` to all inline labels so `Processes:`, `Shared Resources:`, `CPU Cores:`, `Time Slice (Quantum):`, `Zipf α:`, `Lock Prob:`, `Max/Task:`, and `Read %:` never ellipsize, and widened the dialog slightly (`860×710`).

---

## [4.19.22] - 2026-12-31

### Added

- **Execution Timeline Heatmap Mode & Click-to-Drill-Down (`RunningGraphPane`)**:
  - Added JavaFX-free density binning and Canvas rendering components (`TimelineViewMode`, `GanttHeatmapBucket`, `GanttHeatmapModel`, and `GanttHeatmapRenderer`) that aggregate even 1,000,000-tick traces into viewport-fitted time buckets in a single run-length-skipping pass.
  - Visualizes per-core CPU utilization intensity rows, normalized **Ready Queue** depth pressure, **Lock Blocked** contention, and an **Alerts** strip highlighting priority boosts, explicit deadline misses, and deadlocks, complete with color-scale legend, active playhead cursor, and live hover bucket tooltips.
  - Added a **Heatmap** toggle button in `RunningGraphPane` that automatically activates when a loaded simulation exceeds `100` processes or `10,000` ticks (while remaining 1-click switchable back to `Core Lanes` or `Process Lanes`), with single-click to seek the playhead and double-click to drill directly into Core/Process lanes scrolled to that bucket's tick.

---

## [4.19.21] - 2026-12-31

### Added

- **Statistical Distribution Workload Generator (`DistributionWorkloadGenerator`)**:
  - Added deterministic, seed-based statistical workload generation under `org.rainbow.simulation` (`ArrivalDistribution`, `ServiceDistribution`, `DistributionWorkloadSpec`, and `DistributionWorkloadGenerator`), synthesizing schema-valid v2.0 configurations directly from queueing-theory models without manual process-by-process authoring.
  - Supports 4 arrival processes (`POISSON`, `UNIFORM`, `PERIODIC_JITTER`, `BURSTY_ON_OFF`), 4 service-time distributions (`EXPONENTIAL`, `LOG_NORMAL`, `PARETO_HEAVY_TAIL`, `BIMODAL`), Zipfian lock hotspot contention ($O(R)$ CDF + $O(\log R)$ binary sampling with tunable exponent $\alpha$), configurable lock probability, read/write (`SHARED`/`EXCLUSIVE`) ratios, and optional deadlock-free ascending lock ordering.
  - Upgraded `WorkloadGeneratorDialog` (`Ctrl+G`) into a 2-tab wizard (**Curated Presets** + **Statistical Distributions**) featuring live statistical summaries (offered load $\rho$, empirical min/p50/mean/p95/max burst lengths, read/write split, and hottest lock share) and capped 100-row previews.

### Fixed

- **SMP Tick-Boundary Termination/Wakeup Race (`RainbowSmpScheduler`)**: Detached completed cores at the start of Phase 2 of `advanceOneTickAcrossCores()` (and excluded `remainingTime <= 0` PCBs from `selectVictimCoreFor`) so lock wakeups triggered during a finishing task's resource release cannot preempt and re-enqueue an already-terminated process into the ready queue.

---

## [4.19.20] - 2026-12-31

### Added & Improved

- **RFC-4180 `pandas`-Ready CSV Timeline & Process Metrics Export (`SimulationCsvExporter`)**:
  - Added `org.rainbow.io.SimulationCsvExporter` exporting run-length-compressed execution timelines (`start_tick,end_tick,duration,core,process,ready_count,blocked_count,terminated_count,priority_boosted,icpp_violation,deadline_missed,deadlock,decision_reason`) and per-process KPI metrics tables ready for direct ingestion by `pandas`, R, Julia, or spreadsheet tools.
  - Added **File → Export Timeline Data (CSV)** in `RainbowFXApp`, localized across all 27 `language/*.yaml` bundles (`exportCsvOutput`, validated by `schemas/rainbow-language.schema.json`).
  - Added headless CLI formats `--format timeline-csv`, `--format processes-csv`, and `--format csv --timeline` in `RainbowCli`.
- **Automatic Compressed-Interval YAML Export & Replay (Scaling to 1,000,000 Ticks)**:
  - Extended `schemas/rainbow-simulation-output.schema.json` with an optional `duration` integer (`>= 1`) per timeline entry, preserving 100% backward compatibility with tick-by-tick v2.0 YAML exports.
  - Updated `SimulationYamlExporter` with `AUTO_COMPRESS_TICK_THRESHOLD = 5,000` and explicit `compressIntervals` overloads so long traces emit compact run-length intervals (`tick` + `duration`) instead of hundreds of thousands of repetitive entries.
  - Updated `SimulationYamlImporter` to validate and replay both tick-by-tick and interval-compressed YAML outputs directly into `SimulationTrace` without re-running any scheduler.

---

## [4.19.19] - 2026-12-31

### Fixed & Optimized

- **Eliminated `OutOfMemoryError` on 10,000-Task Synthetic Workload Generator Runs**:
  - **Sparse `activePriorities` in `Scheduler` & `State`**: Only records priority entries when `activePriority != initialPriority`, eliminating gigabytes of redundant `HashMap` allocations across long traces while preserving exact priority charts (`StatisticsPane`) and protocol verification (`SchedulerInvariants`).
  - **Zero-Copy Structural Sharing for `terminated` (`ImmutablePrefixList<E>`)**: Added `org.rainbow.data.ImmutablePrefixList` backed by append-only 256-element chunks so every `State` shares `terminated` prefixes in `O(1)` memory instead of copying growing lists across tens of thousands of transitions.
  - **Per-Resource Structural Sharing for Held & Blocked Lock Snapshots**: Cached immutable `ResourceAttribution` entries and `List.copyOf(...)` snapshots in `Scheduler` (rebuilding only dirty locks per tick and reusing unchanged `List.copyOf` references zero-copy in `State.<init>`), plus reused shared attribution lists in `DiagnosticsAnalyzer` and incremental terminated tracking in `StatisticsPane`.
  - **Calibrated High-Scale Synthetic Generator & Defensive GUI/Launcher Memory Handling**: Scaled `WorkloadGenerator` quantum and arrival spread smoothly for large `n > 100..200` (keeping `n <= 100` identical), added a graceful `OutOfMemoryError` dialog handler in `RainbowFXApp.loadSimulation(...)`, and defaulted `rainbow.sh` / `rainbow.bat` to `-XX:MaxRAMPercentage=50.0` (overridable via `JAVA_OPTS`).

---

## [4.19.18] - 2026-12-31

### Added & Improved

- **Heavy-Load Scalability (10K–50K Processes & Resources, 1M-Tick Scale)**:
  - Raised schema ceilings in `schemas/rainbow-system-config.schema.json` and `SystemBounds` to `50,000` processes, `50,000` resources, `100,000` accesses, `1,000` multiplicity, and `1,000` quantum, with out-of-the-box factory defaults in `config/config.yaml` and `SystemBounds.defaults()` raised to `10,000` processes, `10,000` resources, `50,000` accesses, `256` multiplicity, `500` quantum, and `999,997`/`999,998` activation/execution limits.
  - Made `State` resource snapshots (`attributedResources` / `blockedQueues`) sparse via lazily pruned `activeHeldResources` / `activeBlockedResources` tracking in `Scheduler` and `RainbowSRPScheduler`.
  - Upgraded hot CPU scheduling queues to `O(log P)` Red-Black trees (`TreeSet<PCB>`) in `LinuxCFSScheduling`, dual-tree `LinuxEEVDFScheduling` (with `O(1)` incremental weighted fair clock), `LinuxDeadlineScheduling` (EDF), and `SJF` / `SRTF`, plus added `SchedulingPolicy.extractMatching(Predicate<PCB>)` and `HashMap`/`HashSet` `O(P+R+A)` YAML parsing in `ConfigurationFileService`.
  - Replaced `O(P * T * (P + R))` analytics scans with single-pass `ProcessStatsAccumulator` + compressed-interval `Statistics.fromTrace(...)` and run-length skipping across `ProcessStatistics`, `DiagnosticsAnalyzer`, and `SchedulerInvariants`.
  - Scaled JavaFX views for large traces and workloads: viewport row/tick clipping and cached gutter metrics in `RunningGraphPane` and `GanttOverlayRenderer`, transition-mode compression + `O(log N)` binary search in `EventLogPane`, single-pass priority chart in `StatisticsPane`, and urgency-capped lock cards/graph in `ResourcesGraphPane`.
- **Two-Phase SMP Tick Atomicity Fix**:
  - Fixed an SMP tick-boundary preemption race in `RainbowSmpScheduler.advanceOneTickAcrossCores()` by advancing all running cores atomically in Phase 1 before executing resource releases and wakeups in Phase 2, ensuring exact execution-tick accounting for every process.
- **Execution Timeline Overlay Hover Tooltips**:
  - Added contextual hover tooltip descriptions in `GanttTooltipFormatter` and `RunningGraphPane` explaining amber preemption triangles (`▼`), curved teal lock-handoff arrows (`↳` with resource and partner process), and dashed deadline markers (`D`), along with clearer gear-menu labels.
- **High-Scale Synthetic Workload Generator & Upgraded Stress Suite**:
  - Removed the legacy 24-process / 8-deadlock cap in `WorkloadGenerator` and `WorkloadGeneratorDialog`, wiring process and optional resource spinners directly to `SystemBounds` (`RainbowConfig.getMaxProcessesNumber()` / `getMaxResourcesNumber()`) with a capped 100-row live preview for instantaneous UI responsiveness.
  - Added 5 production-scale performance stress configurations (`examples/perf-*.yaml`, 91 total examples) up to 2,500 processes × 16 SMP cores, 500 processes × 2,000 resources, >825,000 ticks, 2,108 periodic avionics jobs, and a 100-hop deadlock cascade, backed by `HeavyLoadScalabilityTest`.

---

## [4.19.17] - 2026-12-31

### Refactored

- **Strict One-Class-Per-File Codebase Hygiene (Java & Python)**:
  - Extracted every nested and inner class, enum, and record across 28 Java files (main and test) into dedicated top-level source files (`StateBuilder`, `ExpandedTickList`, `RowDensity`, `StatsColumnPreset`, `RagViewMode`, `LanguageItem`, `SingleCoreProcessDispatcher`, `SmpProcessDispatcher`, `SporadicReplenishment`, `DiagnosticSeverity`, `DiagnosticFinding`, `ComparisonMode`, `ComparisonResult`, `WorkloadPreset`, `ActivityRailNodes`, `SimulationEventFilter`, `DockZoneSlot`, `EventLogRow`, `EventLogFilter`, `GanttViewport`, `GanttSelectionSummary`, `ResourceCycleAnalysis`, `ProcessTableRow`, `ResourceTableRow`, `StatisticsKpiRow`, `BenchmarkChartMetric`, `PolicyDeltaRow`, `PolicyDiffRun`, `ConfigurationAccessEntry`, `ConfigurationCatalogEntry`, `GuidedLabLesson`, `KeyboardShortcutRow`, `PythonPolicySpec`, `ManualDocTab`, `ManualSection`, `CliOutput`, `StubProcessDispatcher`).
  - Extracted `RainbowCliError` from `python/rainbow_sim/client.py` into `python/rainbow_sim/errors.py` (re-exported for full backward compatibility).
  - Added an automated single-type-per-file verification guard in `scripts/verify_repo.py` covering both Java (`src/`) and Python (`python/`, `scripts/`), expanded enum parser unit tests, and refreshed UML diagrams and Developer Manual documentation.

---

## [4.19.16] - 2026-12-31

### Added & Changed

- **Immutable In-Memory Trace MVC Model (`SimulationTrace` & Immutable `State`)**:
  - Refactored `org.rainbow.data.State` into a strictly immutable value object built via fluent `State.builder(duration)` / `toBuilder()` / `ofDuration(duration)` with zero mutable setters and `isEquivalentTo(State)` interval equivalence checks.
  - Introduced `org.rainbow.data.SimulationTrace` as Rainbow's read-only, run-length-compressed MVC data contract (`O(log K)` binary tick lookup, `O(1)`-memory `expandAllTicks()` random-access view) and `org.rainbow.simulation.SimulationEngine` execution facade.
  - Updated `Scheduler.run()` and all single-core/SMP scheduler implementations to return `SimulationTrace` directly (replacing legacy `LinkedList<State>`), decoupled `Evolution` and `Simulation` from concrete schedulers, and eliminated redundant double-execution in `SimulationYamlExporter` and `RainbowCli`.
- **Optional YAML Replay Adapter (`SimulationYamlImporter`) & Direct GUI Replay**:
  - Added `org.rainbow.io.SimulationYamlImporter` to deserialize exported simulation output YAML v2.0 (`kind: simulation_output`) directly into an immutable `SimulationTrace` (with full invariant verification and backward compatibility for legacy exports without `terminated`) without re-running any scheduler.
  - Added File → `Load Simulation Data (YAML)` (`Ctrl+Shift+L`) and drag-and-drop / Open Recent auto-detection for exported simulation output files.
- **1,000,000-Tick Simulation Cap**:
  - Raised `SystemBounds.DEFAULT_MAX_LENGTH_SIMULATION` from `15,000` to `1,000,000` ticks (and `max_activation_time` / `max_execution_time` schema bounds to `999,997` / `999,998`), enforced cleanly across both single-core and SMP schedulers and localized `ER003` across all 27 language bundles.
- **Menu & Localization Refinements**:
  - Renamed `"Open Example"` → `"Open Configuration (YAML)"`, `"Browse Examples..."` → `"Browse Configurations (YAML)..."`, `"Export Simulation Data (YAML)..."` → `"Export Simulation Data (YAML)"`, and `"Save Workspace Screenshot (png)"` → `"Save Workspace Screenshot (PNG)"`, and added localized `"Load Simulation Data (YAML)"` (`loadYamlOutput`) across all 27 language bundles and JSON schemas.
- **Tests, Documentation & UML**:
  - Added `SimulationTraceAndReplayTest` covering successful and unsuccessful paths for `SimulationTrace`, `SimulationEngine`, `SimulationYamlExporter`, `SimulationYamlImporter`, and the 1,000,000-tick cap, and refreshed UML diagrams and manuals.

---

## [4.19.15] - 2026-12-31

### Fixed

- **Execution timeline `"By Core"` toggle & SMP core lane axis alignment**:
  - Fixed a `RuntimeException` (`A bound value cannot be set`) thrown when clicking the `"By Core"` toggle button in `RunningGraphPane`: replaced the conflicting imperative `coreViewToggle.setText(...)` call with a reactive multi-dependency `I18n.bind(..., Observable...)` binding on `coreViewToggle.selectedProperty()` and locale refresh.
  - Fixed inverted Y-axis core labels (`Core 0..N-1`) in `"By Core"` mode so the left-axis labels align top-to-bottom with the rendered execution blocks and hover tooltips (`Core 0` at the top, `Core N-1` at the bottom).
  - Added JavaFX scene-graph regression tests in `JavaFxWorkspaceUiTest` exercising `"By Core"` <-> `"By Process"` toggling across empty, single-core, and multi-core SMP timelines as well as live locale switching.

---

## [4.19.14] - 2026-12-31

### Added

- **Stochastic / Randomized scheduling & resource assignment suite**:
  - Added three seeded stochastic CPU scheduling policies: `Power of Two Choices (P2C)` (Mitzenmacher 2-sample shortest-remaining dispatch), `Softmax Probabilistic Priority (Boltzmann)` (probabilistic priority sampling preventing starvation), and `Epsilon-Greedy Adaptive (Stochastic)` (85% shortest-remaining exploitation / 15% uniform exploration), bringing built-in selectable CPU policies to 48 (+ Custom Python).
  - Added two seeded stochastic resource assignment policies: `Lottery Ticket (Proportional-Share)` and `Power of Two Choices (P2C)` (plus deterministic seed wiring for `Random` and `Lottery Scheduling`), bringing resource assignment policies to 17.
  - Added optional deterministic `randomSeed` across `Configuration`, YAML v2.0 (`schemas/rainbow-configuration.schema.json`), `RainbowCli` (`--seed <N>` / JSONL `"randomSeed"`), and the Python SDK (`ScenarioBuilder`, `RainbowClient`, `run_scenario`, `compare_policies`) for reproducible runs and Monte Carlo seed sweeps.
  - Added a dedicated `Stochastic / Randomized` submenu under File → Open Example (`stochastic-*.yaml`) localized across all 27 language bundles (`stochasticExamples`), 4 curated stochastic example scenarios (86 total), `StochasticPoliciesTest`, Python SDK seed-reproducibility tests, and refreshed UML diagrams and manuals.

---

## [4.19.13] - 2026-12-31

### Added

- **Headless view-model & JavaFX scene-graph UI test suites**:
  - Added `GanttViewModelTest` covering `GanttTimelineModel` (coordinate/row hit-testing, single-core and SMP drag-selection metrics, completion ticks above the `Integer` cache boundary, resource/blocked set helpers) and `GanttTooltipFormatter` across nominal and invalid/null inputs.
  - Added `SimulationEventMatcherTest` covering `SimulationEventMatcher` (`EventFilter` rising edges, context switches, SMP signatures, YAML drop filtering, play-interval clamping, policy tooltip formatting) and reactive `I18n` locale bindings.
  - Added `SmpHelpersTest` covering `SmpStateHistory` interval merging and SMP decision-reason formatting.
  - Added `JavaFxWorkspaceUiTest` executing real JavaFX 27 scene-graph tests (dock workspace layout persistence & presets, `QuickPolicyBar`, `ActivityRailBuilder`, `I18n` tooltips, and live rendering across `RunningGraphPane`, `ResourcesGraphPane`, `StatisticsPane`, `SimulationTables`, and `EventLogPane`), wired into GitHub Actions CI under `xvfb-run` with `--enable-native-access=ALL-UNNAMED`.

---

## [4.19.12] - 2026-12-31

### Changed

- **Modular decomposition of `RainbowSmpScheduler`, `RunningGraphPane`, and `RainbowFXApp`**:
  - Extracted `SmpProtocolController` (SMP ICPP/PI/AutoBoost/SRP/NPCS coordination) and `SmpStateHistory` (decision-reason assembly and run-length state merging) out of `RainbowSmpScheduler` (`807 → 476` lines).
  - Extracted JavaFX-free `GanttTimelineModel` (geometry, hit-testing, execution lookups, and drag-selection metrics), JavaFX-free `GanttTooltipFormatter`, and stateless `GanttOverlayRenderer` out of `RunningGraphPane` (`1,615 → ~1,040` lines).
  - Extracted JavaFX-free `SimulationEventMatcher` (conditional event stepping, running-process signatures, YAML drop filtering, playback speed clamping, and policy tooltip formatting), `QuickPolicyBar`, and `ActivityRailBuilder` out of `RainbowFXApp` (`1,771 → 1,459` lines).
- **Updated UML architecture diagrams & Developer Manual**: Regenerated all six UML diagrams (`UML_Package_Architecture`, `UML_Data_Model`, `UML_Scheduler_And_Assignment`, `UML_Simulation_And_Support`, `UML_JavaFX_UI_And_Docking`, and `UML_Simulation_Sequence`) from their Graphviz `.dot` sources to reflect the decomposed architecture, `SchedulerInvariants`, immutable `State`/`ResourceAttribution` snapshots, 6 lock protocols, and 27 locales.

---

## [4.19.11] - 2026-12-31

### Added

- **Formal runtime scheduler invariant contracts (`SchedulerInvariants`)**: Added `org.rainbow.scheduler.SchedulerInvariants` verifying state partitioning (disjoint running/ready/blocked/terminated sets and single-core residency per process), mutual exclusion and resource multiplicity bounds, concurrency-protocol priority floors (Priority Inheritance, Windows NT AutoBoost variable-band ceiling, and ICPP ceiling elevation), and trace monotonicity. Wired into `Evolution` via assertions so every unit test and all 82 bundled scenarios are verified tick-by-tick.

### Changed

- **Immutable simulation snapshot collections (`State`, `ResourceAttribution`)**: `State` and `ResourceAttribution` now defensively copy and expose unmodifiable `List` snapshots (`getReady`, `getTerminated`, `getAttributedResources`, `getBlockedQueues`, `getProcessList`, `getAccessModes`), and SpotBugs `EI_EXPOSE_REP` checking is now active on both classes.

### Fixed

- **Concurrency-protocol priority floor bugs discovered by formal invariants**: Re-evaluate Priority Inheritance and Windows NT AutoBoost boosts upon lock acquisition when higher-priority waiters remain queued (e.g., under DRF/FIFO wakeup order), and preserve active PI/AutoBoost/ICPP priority floors against dynamic scheduler quantum decay (`WindowsNTPriorityScheduling`, `FreeBSDULEScheduling`) in both single-core and SMP schedulers.

---

## [4.19.10] - 2026-12-31

### Added

- **Expanded pre-commit and CI quality gates**: Added SpotBugs (`spotbugs-maven-plugin:4.10.5.0`, `config/spotbugs-exclude.xml`) bound to Maven `verify` and pre-push, `gitleaks` secret detection, `mypy` static type checking (`[tool.mypy]` in `python/pyproject.toml`), `shellcheck`, `actionlint`, `markdownlint-cli2` (`.markdownlint.json`), and automated GPLv3 license header enforcement across all Java source and test files in `scripts/verify_repo.py`.

### Fixed

- **SpotBugs correctness and null-safety fixes**: Replaced boxed `Integer == Integer` reference comparisons with `Objects.equals` in `DiagnosticsAnalyzer` and `RunningGraphPane` (preventing broken ID matching above the `Integer` cache boundary of 127), removed dead `activeCore` state in `RainbowSmpScheduler`, replaced unsafe `Path.getParent()`/`Path.getFileName()` dereferences in `RainbowConfig`, `UiSettings`, `DockWorkspace`, `RainbowFXApp`, and `RainbowCli`, tightened CLI exception handlers to `IOException | RuntimeException`, and fixed `Resource` static ID allocation and `RunningGraphPane` odd-row parity check.
- **Documentation & Markdown hygiene**: Added missing GPLv3 headers across 33 main and 8 test Java files and normalized Markdown heading/list spacing and link formatting across all documentation files.

---

## [4.19.9] - 2026-12-31

### Added

- **Java & Python static analysis and formatting in pre-commit and CI**: Added Spotless (`3.12.0`), Checkstyle (`3.6.0`, `config/checkstyle.xml`), and PMD (`3.28.0` / PMD 7.17, `config/pmd-ruleset.xml`) bound to Maven `verify` and wired into `.pre-commit-config.yaml`, `.githooks/pre-commit`, and `.github/workflows/ci.yml`, alongside Ruff (`python/pyproject.toml`) and `.editorconfig` formatting verification in `scripts/verify_repo.py`.

### Fixed

- Resolved all static analysis findings reported by Checkstyle and PMD across the codebase (unused local variables in `SimulationYamlExporter` and `RainbowCli`, unused private fields in `ComparePoliciesDialog`, try-with-resources in `RainbowScheduler`/`RainbowSmpScheduler`, missing braces and enhanced `for` loops in `PCB`, and 75 missing `@Override` annotations).

---

## [4.19.8] - 2026-12-30

### Changed

- **Developer Manual architecture documentation**: Documented Rainbow's Open/Closed Principle and Dependency Inversion guarantees (polymorphic policy hooks, kernel blindness to concrete policy types, compile-time-safe registries vs. zero-recompilation Python extensibility, and the automated `scripts/verify_repo.py` DIP/DAG guard) in `doc/developer_manual/developer_manual.md`.

---

## [4.19.7] - 2026-12-30

### Changed

- **Eliminated concrete policy `instanceof` checks in scheduler kernels (strict DIP/OCP)**: Replaced concrete-class checks across `Scheduler`, `RainbowSmpScheduler`, and `RainbowSRPScheduler` with polymorphic default hooks on `SchedulingPolicy` (`preemptionLevel`, `onCoreTick`, `sliceFor`, `isHigherUrgency`) and `AssignmentPolicy` (`requiresSafetyCheck`, `usesWaitDieRollback`, `removeRequest`), and added an automated DIP guard in `scripts/verify_repo.py` enforced by both pre-commit and GitHub Actions CI.

---

## [4.19.6] - 2026-12-30

### Changed

- Removed the embedded package UML diagram image from `README.md` (diagrams remain linked under `doc/uml_class_diagrams/`).

---

## [4.19.5] - 2026-12-30

### Changed

- **Dead code & legacy cleanup**: Removed unused `Serializable` / `serialVersionUID` boilerplate across 74 Java files, retired superseded `RandomConfigurationGenerator`, `LinuxScheduling`, and `UNIXScheduling` (plus legacy `"Linux"`/`"UNIX"` schema entries), removed dead `Configuration.isICPP()`/`setICPP()`, `RainbowConfig` look-and-feel methods, `ConfigurationFileService.exportMarkdown()`, `Statistics.exportCsv()`, unused `FxIcons` raster helpers, `UiSettings.statsShowKpiStrip`, dead CSS rules, 8 unreferenced legacy manual images, 3 newly obsolete i18n keys (`accessParameters`, `processParameters`, `resourceParameters`), and all unused Java imports.
- **Single source of truth for policy registries & UI refactoring**: Replaced duplicated hardcoded policy arrays in `RainbowConfig` with `SchedulingPolicyType.selectableDisplayNames()` / `icppDisplayNames()` / `isKnownDisplayName()` and `AssignmentPolicyType.displayNames()` / `isKnownDisplayName()`, extracted `WorkspaceMenuHelper` from `RainbowFXApp`, modernized 314 generic constructors with the diamond operator `<>`, and added debug logging for previously silent catch blocks.
- **Consolidated pre-commit & GitHub Actions checks**: Added `scripts/verify_repo.py`, `.pre-commit-config.yaml`, and `.githooks/pre-commit` checking unused Java imports, 13-package acyclic DAG rules, locale-safe case conversions, Python 3.13+ syntax/typing, YAML schemas, and i18n key parity, and consolidated `.github/workflows/ci.yml` to run the exact same script.

### Fixed

- **Stateful Python policy `peekReady()` caching**: Fixed `RainbowScheduler` calling `peekReady()` three times in one guard and cached `PythonScriptScheduling.peekReady()` selections (invalidated on queue/tick changes) so stateful Python policies (`Stride`, `UCB1`, `Lottery`) are not double-invoked; also guarded against Python `bool` being treated as an `int` index.
- **SMP lock-protocol & locale edge cases**: Wired `WINDOWS_AUTOBOOST` into the SMP preemption-blocking branch and restored priority on Wait-Die lock rollback in `RainbowSmpScheduler`, verified SMP Banker's Algorithm and Wait-Die end-to-end with unit tests, and fixed 6 locale-sensitive `.toLowerCase()` calls to use `Locale.ROOT`.

---

## [4.19.4] - 2026-12-30

### Changed

- **Documentation formatting & accuracy**: Removed excessive inline bold emphasis across `README.md`, `CONTRIBUTING.md`, `doc/user_manual/user_manual.md`, and `doc/developer_manual/developer_manual.md` so bold is reserved for structural lead-in labels; fixed stale policy, locale, and example counts in the user and developer manuals.

---

## [4.19.3] - 2026-12-30

### Changed

- **Python 3.13+ SDK Modernization (`python/rainbow_sim`)**: Ported the Python SDK, custom scheduling policies, examples, and tests to Python 3.13+ (`requires-python = ">=3.13"`, PEP 639 SPDX `license`, `py.typed`, `collections.abc` types, `typing.Self`, PEP 695 `type` aliases, `zip(..., strict=True)`, updated optional `[data]` floors, and Python 3.13 CI test execution).
- **Cleaned Up Obsolete i18n Keys Across All 27 Languages**: Removed 27 unused legacy keys from all 27 `language/*.yaml` bundles, `Language.java`, and `schemas/rainbow-language.schema.json` (183 active keys with 100% schema/code parity; added `freebsdExamples` and `minixExamples` to schema `required`).
- **Refreshed `README.md` & Package Architecture Diagram**: Updated feature tables, 27-language / 8-view / export descriptions, Python 3.13+ and Headless CLI quick starts, and regenerated `doc/uml_class_diagrams/UML_Package_Architecture.png` for 4.19.3.

---

## [4.19.2] - 2026-12-30

### Changed

- **Repurposed `File → Save Workspace Screenshot (png)`**: Replaced the redundant single-plot `Save Gantt Snapshot (png)` menu item with a full-workspace 2× HiDPI lossless PNG capture (`rainbow-workspace.png`) covering the policy bar, all open docked views, and the live status bar — updated across all 27 languages.

---

## [4.19.1] - 2026-12-30

### Changed

- **Removed Redundant `Configuration Summary` Dialog & Toolbar Icon**: Deleted `SummaryDialog`, removed `File → Configuration Summary` and its top-toolbar button for a leaner UI, and moved its 1-click **`Copy YAML`** button directly into **`Simulation → Modify → YAML`** (which already displays Scenario Title, Description, Processes, Resources, Accesses, and live YAML).

---

## [4.19.0] - 2026-12-30

### Added

- **8 University CS Curriculum Scheduling & Concurrency Policies (45 Selectable CPU Policies + 15 Resource Assignment Policies)**:
  - **`Virtual Round Robin (VRR)`** *(Stallings)*: Tracks unused quantum when processes block on resources and routes wakeups through a high-priority auxiliary queue for leftover ticks.
  - **`Fair-Share Scheduling (Group-Fair)`** *(Tanenbaum / cgroup)*: Splits CPU equally per user/tenant group prefix (`UserA_*` vs. `UserB_*`) rather than per individual process.
  - **`Guaranteed Scheduling (Entitled Ratio)`** *(Tanenbaum)*: Accumulates `1/N` entitled CPU ticks and dispatches the lowest `actual / entitled` fulfillment ratio.
  - **`MLFQ with Periodic Boost (OSTEP)`** *(Arpaci-Dusseau Ch. 8)*: Full Rules 1–5 including per-level allotment accounting (anti-gaming) and periodic global Rule 5 priority boosts to `Q0`.
  - **`HPF with Aging (Starvation-Free)`** *(Silberschatz Ch. 5)*: Dynamically ages waiting ready processes so low-priority jobs cannot starve indefinitely.
  - **`Real-Time Sporadic Server (POSIX)`** *(Sprunt, Sha & Lehoczky)*: Schedules individual per-consumption replenishments at `t_a + T_s`, preserving the full Liu-Layland RMS bound.
  - **`Constant Bandwidth Server (EDF-CBS)`** *(Abeni & Buttazzo)*: Postpones a task's dynamic server deadline `d = d + T` whenever it overruns budget `Q`, enforcing strict temporal isolation.
  - **`Wait-Die (Deadlock Prevention)`** *(Rosenkrantz et al.)*: Timestamp-based deadlock prevention in `Scheduler` & `PCB` where older requesters wait and younger requesters roll back held locks — breaking circular wait cycles such as Dining Philosophers automatically.
- **Dedicated `FreeBSD Real-World` & `MINIX 3 Microkernel` Submenus**: Added top-level `File → Open Example` submenus, `ExampleBrowserDialog` suites, and `ComparePoliciesDialog` chart filters for **FreeBSD** (`freebsd-*.yaml`) and **MINIX 3** (`minix-*.yaml`), localized across all **27 languages**.
- **10 New Curated Example Scenarios (82 Total)**: Added dedicated FreeBSD SMP and MINIX 3 IPC server scenarios plus 8 textbook University CS scenarios covering every new policy.

---

## [4.18.1] - 2026-12-30

### Fixed

- **GitHub Actions CI (`Build & Test (Java 25)` strict Javadoc)**: Escaped HTML entity `&amp;` in `WorkloadGenerator.Preset.LOCK_CONTENTION` Javadoc (which caused `-Xdoclint:all` to fail with `error: bad HTML entity`), escaped `&gt;` in `SchedulingPolicyType.LINUX_UNIFIED`, and documented all 9 record components of `EventLogPane.EventRow`.
- **GitHub Actions CI (`Validate YAML Configurations & Schemas`)**: Updated the expected language bundle count assertion in `.github/workflows/ci.yml` from `24` to `27` to match the newly added Hindi, Turkish, and Vietnamese locales.

---

## [4.18.0] - 2026-12-30

### Added

- **6 New Real-World CPU Scheduling Policies (38 Selectable CPU Policies + Custom Python)**:
  - **`FreeBSD ULE (Interactive)`**: Interactivity score (sleep/run ratio) preempting CPU-bound batch jobs + timeshare decay.
  - **`MINIX 3 Microkernel (16-Level)`**: Tanenbaum's 16-queue strict-priority round-robin scheduler with quantum demotion and periodic `sched` server balance boosts.
  - **`Stride Scheduling (Proportional Share)`**: Deterministic `pass += stride` proportional-share scheduling.
  - **`Lottery Scheduling (Proportional Share)`**: Deterministic-seeded probabilistic ticket-based proportional share.
  - **`Weighted Fair Queuing (WFQ / DRR)`**: Starvation-free multi-tenant weighted deficit round-robin scheduler.
  - **`Real-Time Deferrable Server`**: Bounded periodic server capacity for urgent aperiodic events alongside hard real-time tasks.
- **2 New Resource Assignment Policies (14 Assignment Policies)**:
  - **`Banker's Algorithm (Deadlock Avoidance)`**: Runs Dijkstra's safety check in `Scheduler` before granting non-preemptive locks — automatically deferring unsafe requests to prevent circular deadlocks such as Dining Philosophers on both single-core and SMP runs.
  - **`Aging Priority (Starvation-Free)`**: Boosts bypassed lock waiters (`+2` aging credit per grant) to guarantee starvation-free wakeup.
- **3 New UI Languages (27 Languages Total)**: Added full schema-validated translations for **Hindi (`हिन्दी`)**, **Turkish (`Türkçe`)**, and **Vietnamese (`Tiếng Việt`)**.
- **6 New Curated Example Scenarios**: Added dedicated YAML examples for FreeBSD ULE, MINIX 3, Stride/Lottery/WFQ, Real-Time Deferrable Server, Banker's Deadlock-Free Dining Philosophers, and Aging Priority Lock.

### Changed

- **Overhauled `Compare Policies` Visualization (`ComparePoliciesDialog`)**: Replaced the cramped vertical bar chart with 3 full-height tabs (**`Benchmark Table`**, **`Benchmark Chart`**, **`Visual Gantt Diff`**); the **`Benchmark Chart`** uses a scrollable horizontal `BarChart<Number, String>` with explicit axis category resets, **Metric selector**, **Suite filter**, **Sort Best-First** toggle, persistent hover tooltips, and **2× HiDPI PNG Export**.

---

## [4.17.0] - 2026-12-30

### Added

- **Performance & Stress Testing Example Suite (`examples/perf-*.yaml`, top-level submenu + Example Browser)**:
  - Added 5 high-load stress benchmarks (`perf-80_processes_rr_quantum1.yaml`, `perf-16_core_smp_100_tasks_eevdf.yaml`, `perf-high_contention_60_tasks_20_locks.yaml`, `perf-periodic_realtime_hyperperiod_240.yaml`, `perf-large_deadlock_cascade_50_tasks.yaml`) exercising maximum processes/cores, fine-grained time-sharing, heavy lock contention, periodic LCM expansion, and deep deadlock cycles.
  - Added top-level **`Performance & Stress Testing`** submenu localized across all 24 languages (`perfExamples`).
- **General Random Workload Preset (`WorkloadGenerator.Preset.GENERAL_RANDOM`)**: Added a seeded general-purpose random workload option directly inside the Synthetic Workload Generator.

### Changed

- **Redesigned Synthetic Workload Generator Dialog (`WorkloadGeneratorDialog`)**: Fixed missing `GridPane` `ColumnConstraints` that truncated left-column labels to `"..."`, added clear inline guidance hints next to every field, and increased comfortable layout sizing (`740 × 560`).
- **Removed Redundant `Simulation → Random` Menu Item**: Consolidated random scenario generation into **`File → Generate Workload…`** (`Ctrl/Cmd+G`) and re-wired the toolbar dice button directly to the Synthetic Workload Generator.
- **Curated Classic, Resource Assignment & ICPP Example Suites**: Replaced 45 redundant legacy 2006-era example files with 17 crisp, schema-validated, richly documented YAML v2.0 scenarios (8 Classic CPU Scheduling, 6 Resource Assignment & Deadlock including Dining Philosophers, and 3 ICPP scenarios including Ceiling Violation detection).

---

## [4.16.0] - 2026-12-30

### Added

- **Diagnostics & Edge-Case Example Suite (`examples/diagnostics-*.yaml`)**:
  - Added 11 documented, unit-test-verified YAML scenarios triggering every automated root-cause diagnostic in `Statistics → Insights`:
    - `diagnostics-deadlock_cycle.yaml` (`CRITICAL` Deadlock circular wait chain)
    - `diagnostics-priority_inversion_unbounded.yaml` (`WARNING` Unbounded Priority Inversion)
    - `diagnostics-priority_inversion_mitigated.yaml` (`INFO` Priority Inversion mitigated via ICPP)
    - `diagnostics-realtime_rms_bound_exceeded.yaml` (`WARNING` Liu–Layland RMS bound exceeded)
    - `diagnostics-realtime_overload.yaml` (`CRITICAL` Real-Time overload & deadline misses)
    - `diagnostics-convoy_effect_fcfs.yaml` (`WARNING` FCFS Convoy Effect)
    - `diagnostics-starvation_ready_queue.yaml` (`WARNING` Ready-queue Starvation)
    - `diagnostics-lock_contention_hotspot.yaml` (`WARNING` Lock Contention hotspot)
    - `diagnostics-smp_imbalance.yaml` (`WARNING` SMP Load Imbalance)
    - `diagnostics-smp_frequent_migrations.yaml` (`INFO` SMP Frequent Migrations)
    - `diagnostics-healthy_balanced_baseline.yaml` (`OK` Healthy reference baseline)
  - Added a top-level **`Diagnostics & Edge Cases`** submenu under **`File → Open Example`** (alongside Linux, Windows, macOS, Real-Time, and AI), localized across all 24 languages, and integrated into **`ExampleBrowserDialog`** (`Ctrl+Shift+O`) and **`doc/user_manual/user_manual.md`**.

---

## [4.15.0] - 2026-12-30

### Added

- **Automatic LCM Hyperperiod Calculation (`PeriodicWorkloadExpander`, `ConfigurationDialog`, `RainbowCli`)**:
  - Added exact least-common-multiple hyperperiod computation (`PeriodicWorkloadExpander.computeHyperperiod`) with safe horizon capping (`DEFAULT_MAX_HYPERPERIOD = 240`).
  - Added a 1-click **`Auto LCM`** button beside `Periodic Horizon` in `ConfigurationDialog` (and synced Light/Dark theme stylesheet inheritance).
- **Live SMP Migration Cost Control (`RainbowFXApp`)**:
  - Added a live **`Migration Cost`** spinner to the Quick Policy Bar alongside `Context Switch Cost` (automatically enabled whenever `CPU Cores > 1`).
- **Full Overhead, Auto-Hyperperiod & Diagnostics Support in Headless CLI & Python SDK (`RainbowCli`, `rainbow_sim`)**:
  - Added `--context-switch-cost <N>`, `--migration-cost <N>`, `--periodic-horizon <N|auto>`, and `--diagnostics` flags to `RainbowCli` (plus matching JSONL `--batch-stdin` fields and `RainbowClient.run` / `run_scenario` keyword parameters).
  - Emits `contextSwitchCost`, `migrationCost`, `periodicHorizon`, and optional `diagnostics` root-cause findings in JSON output.

### Changed

- **Updated User Manual & Developer Guide (`doc/user_manual/user_manual.md`, `doc/developer_manual/developer_manual.md`)**: Documented all 4.13–4.15 profiler, diagnostics, policy diff, workload generator, guided labs, overhead, and hyperperiod capabilities.

---

## [4.14.0] - 2026-12-30

### Added

- **Enhanced Side-by-Side Visual Policy Diff (`ComparePoliciesDialog`)**:
  - Added a live color-coded **KPI Delta Table** (`Metric | A | B | Delta (B − A)`) beside the synchronized dual Execution timelines showing green/red improvements across Ticks, CPU Util %, Throughput %, Avg/P95 Wait, Response, Turnaround, Slowdown, Jain's Fairness, Context Switches, Preemptions, Deadlines, and Deadlock status.
  - Synced cross-process highlighting between Variant A and Variant B timelines and added **Export Diff PNG…**.
- **Synthetic Workload Generator Wizard (`WorkloadGenerator`, `WorkloadGeneratorDialog`)**:
  - Accessible via **`File → Generate Workload…`** (`Ctrl/Cmd+G`), offering 6 deterministic, seed-based presets (*CPU-Bound vs. Interactive Mix*, *Real-Time Deadline Suite with Target Utilization U*, *Priority Inversion Stress Test*, *Circular Resource Deadlock*, *Heavy Lock Contention*, and *AI Prefill + Decode Burst*) with live scenario preview.
- **Interactive Guided OS Labs (`GuidedLabsDialog`)**:
  - Accessible via **`Help → Guided OS Labs…`** — a non-modal teaching companion with 5 hands-on case studies (*FCFS Convoy Effect*, *Mars Pathfinder Priority Inversion & ICPP*, *Breaking Liu–Layland RMS with EDF*, *Diagnosing a Resource Deadlock*, and *AI Prefill vs. Decode Serving*), each featuring 1-click Baseline load, prediction prompt with revealable explanation, and 1-click Remedy load.

---

## [4.13.0] - 2026-12-30

### Added

- **Automated Diagnostics & Root-Cause Analyzer (`DiagnosticsAnalyzer`, `StatisticsPane` → `Insights` tab)**:
  - Automatically detects and explains **Deadlock circular wait chains**, **Unbounded Priority Inversion windows** (and active PI/ICPP mitigation summaries), **Real-Time deadline misses & Liu–Layland RMS/EDF utilization bounds**, **Starvation & Convoy Effect outliers**, **Lock Contention hotspots**, and **SMP load imbalance / migration churn**.
  - Clicking any finding row with a `Tick` badge jumps the entire simulation workspace directly to that tick.
- **Execution Timeline Profiler Enhancements (`RunningGraphPane`)**:
  - **Perfetto-Style Drag-to-Measure Window (`[t₁..t₂]`)**: Click-and-drag across the timeline to measure duration, CPU busy %, and context switches inside any custom tick window (double-click or `Esc` clears).
  - **Lock-Handoff Dependency Arrows & Preemption Markers**: Visualizes resource hand-offs (`holder → unblocked waiter`) and involuntary preemptions directly on process lanes (toggleable & persisted in `settings.json`).
- **Cross-View Process Highlighting (`StatisticsPane`)**: Clicking a process row in `Statistics → Processes` now cross-highlights that process across `Execution timeline`, `Resource assignment`, `SimulationTables`, and `Statistics`.
- **2x HiDPI PNG Export & Clipboard Copy (`FxSnapshot`)**: Upgraded image snapshots to crisp 2x resolution and added **Export PNG…** and **Copy to Clipboard** actions in the `⚙` menus of `Execution timeline`, `Resource assignment`, and `Statistics`.

---

## [4.12.1] - 2026-12-30

### Added

- **Interactive Tooltips on `Time Breakdown` Stacked Bars (`StatisticsPane`)**: Hovering over any **CPU Executed**, **Ready Wait**, or **Blocked Wait** bar segment now displays a persistent (non-auto-hiding) tooltip highlighting that segment's exact tick count and share alongside the process's complete CPU / Ready / Blocked / Total time breakdown.

---

## [4.12.0] - 2026-12-30

### Added

- **Industry-Standard In-App Help Center (`UserManualDialog`, `RainbowFXApp`)**:
  - Tabbed Documentation Center providing direct in-app access to **User Manual**, **Developer Guide & Architecture**, and **Release Notes**.
  - Live full-text search with match counts, synchronized section Table of Contents, and **`← Previous` / `Next →`** section navigation.
  - Rich Markdown rendering including styled tables (`GridPane`), inline **bold** / *italic* / `code` / clickable external hyperlinks, callout boxes, copyable code blocks (`Copy` → `Copied`), automatic Light/Dark theme inheritance, **`Open Externally`**, and **`Report an Issue…`**.
  - Expanded **Help** menu with dedicated entries for **User Manual**, **Developer Guide & Architecture**, **Release Notes**, **Keyboard Shortcuts (`F1`)**, and **About Rainbow**.
- **Software Architecture & Design Patterns Documentation (`doc/developer_manual/developer_manual.md`)**:
  - Added a dedicated **Software Design Patterns Used in Rainbow** section cataloging 10 architectural patterns (Strategy, Type-Safe Registry / Factory Method, Template Method, Observer / Listener, Memento / Compressed Event Sourcing, Adapter / Process-IPC Bridge, Composite Docking, Reactive Data Binding / Facade, Value Objects / Versioned Settings Migration, and Fluent Builder) mapped directly to concrete classes and packages.
  - Updated the 13-package acyclic architecture diagram, extension recipes, and verification checklist for Rainbow 4.12.0.

### Changed

- **Rewritten User Manual (`doc/user_manual/user_manual.md`)**: Comprehensive overhaul documenting the focused 3-view workspace (**`Execution timeline`**, **`Resource assignment`**, **`Statistics`**), Left Graphical Activity Rail, persistent `settings.json`, all 32 CPU scheduling policies, 12 resource assignment policies, 6 lock protocols, headless CLI & Python SDK, complete KPI reference, keyboard shortcuts, and glossary.

---

## [4.11.0] - 2026-12-30

### Added

- **Expanded KPI Analytics Suite (`Statistics`, `SimulationYamlExporter`, `RainbowCli`)**:
  - **CPU Idle %**, **SMP Core Load Balance %** (Jain's balance across per-core utilization), **P95 Waiting / Response / Turnaround Tail Latencies**, **Lock-Blocked Wait Share %**, and explicit **Completed Process / Simulated Tick counts**.
- **`Time Breakdown` Stacked Bar Chart (`StatisticsPane`)**: Replaced the redundant grouped Waiting/Response/Turnaround bar chart with a color-coded **`StackedBarChart`** decomposing each process into **CPU Executed** (blue), **Ready Wait** (slate), and **Blocked Wait** (amber) to expose starvation vs. lock contention at a glance.

### Changed

- **Redesigned Full-Height `Statistics` View**: Removed the top horizontal KPI card strip and moved all aggregate metrics into a clean, scalable **`Summary`** table tab (`Category | Metric | Value | Detail`, one row per KPI), leaving four crisp full-height tabs (**`Summary` | `Processes` | `Time Breakdown` | `Active Priority`**) with `⚙` options tucked neatly onto the tab bar.

---

## [4.10.5] - 2026-12-30

### Changed

- **OS-Native Neutral Charcoal Dark Theme**: Replaced the bluish slate/navy dark palette (`#0f172a` / `#1e293b`) in `rainbow-dark.css`, `RunningGraphPane`, and `ResourcesGraphPane` with a neutral charcoal palette (`#1e1e1e` / `#252526` / `#2a2a2c`, neutral `#38383a` dividers, crisp `#e5e5e7` text, and `#3584e4` native blue accents) that blends seamlessly with GNOME Adwaita Dark, Ubuntu Yaru Dark, macOS Dark Mode, and Windows 11 Dark.

---

## [4.10.4] - 2026-12-30

### Changed

- **Renamed Main Timeline View**: Renamed `"Running processes graph"` → **`"Execution timeline"`** in `Language.java` and `language/english.yaml`, giving the 3 default workspace views a cohesive profiler-style naming set (**`Execution timeline`**, **`Resource assignment`**, **`Statistics`**).

---

## [4.10.3] - 2026-12-30

### Changed

- **Consistent Empty State on Startup**: Replaced the empty grid/axes drawn in `RunningGraphPane` before a scenario is loaded with a clean centered **`"No content to display"`** placeholder matching `ResourcesGraphPane` (updated `noContentConfigured` in `Language.java` and `language/english.yaml`).

---

## [4.10.2] - 2026-12-30

### Fixed

- **Eliminated JavaFX `SVGPath` Warning on Gear Icon**: Replaced the arc-based `"gear"` icon path in `FxIcons.java` with a pure cubic-Bézier 24×24 Material Settings Gear path, fixing the JavaFX `createSVGPath2D: 0 <= tfrom <= tto <= 1 required` warning on startup.

---

## [4.10.1] - 2026-12-30

### Changed

- **Consistent `Resources` Table Column Labels**: Renamed `"Assignment"` → **`"Held"`** and `"Blocked processes"` → **`"Queue"`** in the `Resources` table (`Language.java` & `language/english.yaml`) to match the `Resource assignment` Lock Cards terminology.

---

## [4.10.0] - 2026-12-30

### Changed

- **Focused 3-View Default Workspace (`layout.version=3`)**: Streamlined the default workspace to show only **`Running processes graph`**, **`Resource assignment`** (renamed from *Resource assignment graph* so it stays consistent across `Cards` and `Graph` modes), and **`Statistics`**. Moved **`Processes`**, **`Event Log`**, and **`Resources`** alongside `Ready Queue` and `Terminated` as optional 1-click toggleable views on the Left Activity Rail and `Views` menu.
- **`Hide Idle Items` Enabled by Default**: Enabled `Hide Idle Items` by default in both `Cards` and `Graph` modes of `Resource assignment` (with automatic `settings.json` `1.2` migration), collapsing free/idle resources behind a 1-click `"Show all"` pill.
- **Renamed Export Menu**: Renamed `File → Export Data (YAML)...` to **`File → Export Simulation Data (YAML)...`**.
- **Live Process Progress in `Processes` View & Gantt Tooltips**:
  - Added a live **`Progress`** (`done / total (N rem)`) column to the `Processes` table in `SimulationTables` that updates as the simulation advances.
  - Added activation time, live execution progress (`done/total`, remaining ticks), and deadline info directly to `RunningGraphPane` bar hover tooltips (matching left-axis label tooltips).
- **Populated `State` Column in `Event Log`**: Populated the Event Log's `State` column on every tick (`Dispatch`, `Running`, `Idle`, plus color-coded `BOOST`, `MISS`, `ICPP`, and `DEADLOCK` alerts) instead of leaving normal ticks blank.

---

## [4.9.2] - 2026-12-30

### Changed

- **Lock Contention Cards Default in Resource Allocation Graph**: Made **`Cards`** the default presentation mode in `ResourcesGraphPane` (with a crisp segmented **`Cards` | `Graph`** toggle in the header and automatic `settings.json` migration from `1.0` → `1.1`). Lock Cards now sort resources by urgency (**`DEADLOCK` → `CONTENDED` → `HELD` → `FREE`**) and collapse excess free resources behind a 1-click pill on large scenarios.

### Fixed

- **Fixed Freeze / Crash on Large Deadlock Scenarios (`examples/deadlock.yaml`, `maxi-simulation.yaml`)**:
  - **Step-Function RLE + Lazy Rendering in `StatisticsPane`**: Compressed `Active Priority Over Time` trajectories to emit points only on priority transitions instead of every tick (reducing 88 processes × ~4,000 ticks from ~352,000 JavaFX `XYChart.Data` nodes down to ~176 nodes), and deferred `BarChart`/`LineChart` rebuilds until their tab is selected.
  - **Eliminated Re-Entrant ScrollPane Layout Loop in `ResourcesGraphPane`**: Guarded `rebuild()` against re-entrancy, coalesced viewport resize rebuilds via `Platform.runLater(...)`, avoided redundant `scrollPane.setContent(...)` reassignments, and added null guards in deadlock cycle analysis.
  - **Eliminated Duplicate Random Simulation Run on Load**: Added `Evolution.expandAllStates()` / `Simulation.getFullStateTrace()` so `EventLogPane` reads the exact precomputed states of the active simulation instead of running a second simulation.

---

## [4.9.1] - 2026-12-30

### Changed

- **Live Event Log in Bottom Status Bar**: Updated the bottom status bar in `RainbowFXApp` to display the current tick's concise Event Log entry (`[FLAGS] Running — Decision Reason`, with full hover tooltip if truncated) while stepping or running, while preserving `"Simulation at the initial state"`, `"Simulation completed"`, and deadlock termination messages. Also ensured `status-pill-warn` resets cleanly after priority-boost ticks.

---

## [4.9.0] - 2026-12-30

### Changed

- **Non-Auto-Hiding Tooltips Across the Entire GUI**: Configured all tooltips via `I18n.configureTooltip` with `Duration.INDEFINITE` (and explicit cursor-tracking non-auto-hiding telemetry popups in `RunningGraphPane`), so tooltips stay visible as long as the pointer remains hovered and hide only when the mouse moves away.
- **Reclaimed Top Workspace Chrome**: Removed the redundant top tick-decision explainer strip and scenario description banner from `RainbowFXApp` and moved the active scheduling policy's algorithm description (`SchedulingPolicyType.getDescription()`), loaded scenario title/description, and current tick's scheduler decision into a persistent hover tooltip on the **Scheduling Policy** dropdown (including per-policy tooltips inside the dropdown list).
- **Gantt Timeline X-Axis Anchoring (`RunningGraphPane`)**: Pinned the X-axis cleanly near the bottom of the viewport and anchored process/core lanes directly above it, eliminating dead empty space below the X-axis on scenarios with few processes while keeping click-to-seek and hover hit-testing precisely aligned.
- **Redesigned Resource Allocation Graph (`ResourcesGraphPane` — Option A)**:
  - **Adaptive Auto-Fit Graph Mode**: Automatically orients **Left (Resources) ↔ Right (Processes)** in narrow side panels and **Top ↔ Bottom** in wide layouts, scaling cleanly to the viewport with zero wasted whitespace, smooth Bézier curves, visual multiplicity slot pips (`● ○`), Gantt-matched process color dots, deadlock cycle trail banner (`P1 → R2 → P2 → R1 → P1`), and idle processes collapsed by default behind a 1-click `"+N idle processes"` chip.
  - **1-Click Lock Contention Cards Mode (`Graph` / `Cards` toggle, persisted in `settings.json`)**: Displays each resource as a compact contention card listing current holders (`R`/`W`, priority boost) and the waiting queue in exact scheduler wakeup order (`1.`, `2.`, …).

---

## [4.8.0] - 2026-12-30

### Added

- **Left Graphical Activity Rail**: Added a slim 46 px VS Code / JetBrains-style left icon bar (`RainbowFXApp`) for one-click toggling of every dockable view (`Gantt`, `RAG`, `Processes`, `Statistics`, `Event Log`, `Resources`, `Ready Queue`, `Terminated`) with active-view indicator highlights, plus quick tools (`Toggle Quick Policy Bar`, `Browse Examples`, `Compare Policies`, `Python Policy`, `Keyboard Shortcuts`).
- **Rich Per-Process Gantt Hover Telemetry**: Hovering over process labels or execution/wait bars in `RunningGraphPane` now shows live per-process metrics (response time, ready vs. blocked wait, turnaround & slowdown, CPU %, preemptions, SMP core migrations, signed deadline margin) alongside tick-level state, active vs. base priority, and scheduler `decisionReason`.
- **Per-View Visualization Options (`⚙`) & Fit-to-Window**:
  - **Gantt Timeline (`RunningGraphPane`)**: Fit-to-Window zoom button plus `⚙` menu for Ready/Blocked wait overlays, Deadline markers, Active Tick cursor, Grid lines, inline Block labels, and Compact / Normal / Spacious row density.
  - **Resource Allocation Graph (`ResourcesGraphPane`)**: `⚙` menu to hide uninvolved processes, toggle priority-boost badges, `READ`/`WRITE` access-mode tags, and resource multiplicity/ceiling subtitles.
  - **Statistics (`StatisticsPane`)**: `⚙` menu to toggle the top KPI strip, switch table column presets (`Full`, `Basic`, `Real-Time`), and filter bar-chart series (`Waiting`, `Response`, `Turnaround`).
  - **Event Log (`EventLogPane`)**: `⚙` menu to hide idle ticks and toggle auto-follow playhead.
  - **Toggleable Quick Policy Bar**: Can be hidden from the Left Rail or `Views → Quick Policy Bar` to reclaim vertical screen space.
- **Persistent Cross-Platform GUI Settings (`UiSettings`)**: All visualization toggles, row density, zoom level, column presets, policy-bar visibility, and window dimensions are automatically saved to JSON and restored on startup:
  - Linux / Unix: `~/.local/rainbow/settings.json`
  - macOS: `~/Library/Application Support/Rainbow/settings.json`
  - Windows: `%APPDATA%\Rainbow\settings.json`

### Fixed

- **UI Capitalization**: Updated `"Open example"` to `"Open Example"` in `Language.java` and `language/english.yaml`.

---

## [4.7.0] - 2026-12-30

### Changed

- **Uncluttered Industry-Standard Workspace Layout (Timeline + Full-Width Bottom Drawer)**:
  - Replaced the cramped equal 2×2 default grid with a profiler-style layout: **Hero Gantt Timeline (`66%`)** + **Resource Allocation Graph (`34%`)** on top, and a **full-width tabbed bottom drawer** (`Processes` | `Statistics` | `Event Log` | `Resources`).
  - **Smart Context-Aware Resource Views**: On pure CPU-scheduling scenarios with no shared resources, the Resource Allocation Graph and Resources table automatically collapse so the Gantt timeline spans 100% width; they reopen automatically whenever a scenario configures shared resources (and remain toggleable anytime under `Views`).
  - **Progressive Disclosure**: Moved `Ready Queue` and `Terminated` to optional views (unchecked by default in `Views`, still one-click toggleable and freely dockable). Added `Views → 4-Quadrant Layout` preset for ultrawide displays (`layout.version=2` seamlessly migrates legacy layout files).
- **Decluttered `StatisticsPane`**: Replaced the 2-row tall KPI block and cramped side-by-side table/chart split with a single slim 8-card KPI strip (`~50 px` tall) and full-width internal tabs (`Processes` table | `Metrics Bar Chart` | `Active Priority Over Time`), eliminating the need to maximize Statistics.

---

## [4.6.0] - 2026-12-30

### Added

- **AI & GPU Cluster Scheduling Suite (32 selectable CPU/accelerator policies, 12 resource assignment policies)**:
  - `AI Tiresias (Least-Attained Service)` (`TiresiasLASScheduling`): GPU training cluster scheduler prioritizing lowest attained service (`executedTime`) without requiring known remaining durations.
  - `AI LLM Continuous Batching (Chunked Prefill)` (`LLMContinuousBatchingScheduling`): vLLM / Sarathi-Serve style serving separating latency-sensitive `AI_DECODE` (TPOT) from chunked `AI_PREFILL` (TTFT) and background `AI_TRAIN`.
  - `AI SLO-Aware Inference (Clockwork)` (`SLOAwareInferenceScheduling`): EDF over feasible latency-SLO requests with automatic deferral of infeasible requests to protect overall SLO attainment %.
  - `AI Gang Co-Scheduling (Distributed Training)` (`GangCoScheduling`): Co-schedules distributed worker gangs (`DDP_Rank0..Rank3`) simultaneously across SMP cores to avoid `AllReduce` barrier fragmentation.
  - `AI Dominant Resource Fairness (DRF)` (`DominantResourceFairnessAssign`): Multi-resource fair-sharing wakeup policy over contended GPUs, HBM/VRAM pools, KV-Cache, and NVLink.
- **AI Scheduling Classes & 6 New Scenarios**: Added `AI_DECODE`, `AI_PREFILL`, and `AI_TRAIN` to `SchedulingClass` and `schemas/rainbow-configuration.schema.json`, plus 6 YAML v2.0 scenarios (`examples/ai-*.yaml`, 78 total examples) under a new localized **`AI & GPU Clusters`** submenu and Example Browser suite across all 24 languages.
- **Adaptive ML Custom Policy Example**: Added zero-dependency online RL bandit scheduler `python/examples/custom_policies/ucb_bandit_scheduler.py` (`UCB1 Online Bandit`).

---

## [4.5.2] - 2026-12-30

### Changed

- **Direct Workspace Startup**: Removed the startup Welcome intro overlay so Rainbow launches directly into the dockable 4-quadrant workspace (while keeping `File → Browse Examples...` and `File → Open Recent`).

---

## [4.5.1] - 2026-12-30

### Changed

- **Consolidated `File → Export Data (YAML)...`**: Replaced the nested `Export` submenu and separate Markdown/CSV menu entries in the desktop GUI with a single unified **`File → Export Data (YAML)...`** (`Ctrl+Shift+E`, localized across all 24 languages) alongside **`Save Gantt Snapshot (png)`**, giving users one clean YAML v2.0 output file containing configuration, summary KPIs, per-process metrics, and full tick-by-tick timeline for external CLI/Python inspection.

---

## [4.5.0] - 2026-12-30

### Added

- **Modern OS, SMP & Real-Time Analytics Suite (`Statistics`, `ProcessStatistics`, `StatisticsPane`)**:
  - **Efficiency & Overhead**: Aggregate **CPU Utilization (%)**, per-core SMP utilization breakdown, **Context Switches**, **Involuntary Preemptions**, and **SMP Core Migrations**.
  - **Fairness & Tail Latency**: **Jain's Fairness Index (`0.0–1.0`)**, per-process & aggregate **Normalized Turnaround (Slowdown / Stretch = `Turnaround / ExecutionTime`)**, and **Max Waiting / Response Time**.
  - **Lock Contention & Real-Time Compliance**: Split waiting time into **Ready Wait** vs. **Blocked Wait**, plus signed **Deadline Lateness / Margin** (`completionTick - absoluteDeadline`), **Deadline Hit Rate (%)**, **Max Tardiness**, and **Priority-Boost Ticks**.
  - Exposed across the upgraded 8-card KPI grid and 9-column table in `StatisticsPane`, CSV export, headless CLI JSON (`RainbowCli`), full YAML output export (`SimulationYamlExporter` + `schemas/rainbow-simulation-output.schema.json`), and all 24 localized bundles.

---

## [4.4.0] - 2026-12-30

### Added

- **Consolidated Full Simulation Output Export (YAML v2.0)**: Added `SimulationYamlExporter` (`File → Export → Simulation Results (YAML)...`, `Ctrl+Shift+E`, and CLI `--format yaml`) plus JSON Schema `schemas/rainbow-simulation-output.schema.json`, exporting the embedded input configuration, summary KPIs, per-process metrics, active priorities, and full tick-by-tick execution trace into a single interoperable YAML file.
- **Searchable Example Browser, Welcome Screen & Open Recent**: Added `ExampleBrowserDialog` (`Ctrl+Shift+O`) with live search and suite filtering across all 72 YAML scenarios (displaying metadata titles, descriptions, policies, protocols, and core counts), a modern Welcome card with quick-launch featured scenarios when no file is open, and persisted `File → Open Recent` history.
- **Dockable Event Trace (`EventLogPane`)**: Added a filterable, searchable tick-by-tick event log (`All`, `Switches`, `Boosts`, `Deadlines`, `Alerts`) docked in the workspace with click-to-seek navigation and active-tick synchronization.
- **Side-by-Side Visual Gantt Diff & Apply Selected (`ComparePoliciesDialog`)**: Added one-click **Apply Selected** (or double-click row) to apply any benchmarked policy/protocol/SMP variant directly to the workspace, plus a **Visual Gantt Diff (A vs. B)** tab with synchronized tick scrubbing and delta KPI bar.
- **Active Priority Over Time Chart & Cross-View Process Highlighting**: Added an `Active Priority Over Time` line-chart tab inside `StatisticsPane` visualizing dynamic priority boosts/decay across ticks, plus click-to-highlight process synchronization across Gantt lanes, RAG nodes/edges, and simulation tables (`Esc` to clear).
- **Quick Quantum & Context-Switch Controls, Keyboard Shortcuts & YAML Inspector**: Added live `Quantum` (auto-enabled for time-sharing/Python policies) and `Context Switch Cost` spinners to the Quick Policy toolbar, a `Help → Keyboard Shortcuts` (`F1`) reference dialog, and a read-only **YAML Source** tab with one-click *Copy YAML* in `SummaryDialog`.

### Changed

- **Consolidated `File → Export` Submenu**: Grouped `Simulation Results (YAML)...` (primary), `Save Gantt Snapshot (png)`, `Export Statistics (csv)`, and `Export (md)` cleanly under `File → Export`, localized across all 24 languages.

---

## [4.3.1] - 2026-12-30

### Added

- **Comprehensive Unsuccessful-Path Unit Test Coverage (103 Java + 10 Python tests)**:
  - Added `PythonScriptSchedulingTest` covering syntax errors, missing `select_next`, runtime exceptions inside `select_next`/`should_preempt`/`time_slice`, out-of-bounds/negative/unknown-name/`None` return clamping, unexpected worker exit, and blank-script FIFO fallback.
  - Expanded `RainbowCliTest` with negative-path coverage for unknown CLI flags, missing flag values, invalid numeric arguments, missing/invalid YAML files, unsupported `--compare` modes and `--format` values, broken `--python-policy` scripts, and malformed/failing `--batch-stdin` JSONL items without aborting subsequent valid items.
  - Expanded `SchedulerAndICPPTest` verifying Windows AutoBoost strictly caps variable-band holders at ceiling `15` even against Real-Time waiters (priority `24`), `null` config rejection across SMP/AutoBoost/SRP/NPCS schedulers, and circular deadlock detection on multi-core SMP.
  - Expanded `python/tests/test_rainbow_sim.py` covering missing JAR (`FileNotFoundError`), invalid scenario types (`TypeError`), missing files, invalid compare modes, broken Python policy scripts, persistent client recovery after errors, and `ScenarioBuilder` invalid inputs.

### Changed

- **`SchedulingPolicy` implements `AutoCloseable`**: Enables idiomatic `try-with-resources` lifecycle cleanup for external policy resources such as `PythonScriptScheduling`.
- **`ScenarioBuilder.uunifast_periodic` input validation**: Fails fast with `ValueError` for empty periods, periods `< 2`, non-positive utilization, or non-positive horizon.

---

## [4.3.0] - 2026-12-30

### Added

- **Custom Python Scheduling Policy Engine (`PythonScriptScheduling` + `PythonPolicyDialog`)**: Author custom CPU scheduling policies in ~20 lines of Python (`select_next`, optional `should_preempt`, `time_slice`, `policy_name`) and run them live inside Rainbow's JavaFX workspace (**Simulation → Python Policy...** with built-in *Stride*, *Lottery*, and *Aging* templates, `.py` load/save, and live Decision Explainer notes), via the headless CLI (`--python-policy <file.py>`), or benchmarked directly against all 28 built-in OS/RTOS schedulers in **Compare Policies...**.
- **Python `ScenarioBuilder` & Custom Policy Examples**: Added fluent `ScenarioBuilder` (`add_process`, `add_resource`, `add_access`, `save_yaml`, `uunifast_periodic`) to `python/rainbow_sim` plus 3 standalone custom policy examples (`stride_scheduling.py`, `lottery_scheduling.py`, `aging_priority.py`).

### Changed

- **2026 Codebase Modernization**: Removed 285 unused legacy 2006 bitmap PNGs (249 country flags + 36 glossy KDE/Crystal icons), migrated `Calendar`/`SimpleDateFormat` to `java.time.ZonedDateTime`/`DateTimeFormatter`, migrated legacy stream wrappers to NIO.2 `java.nio.file.Files`, removed debug `System.out.println` leftovers, and routed config/language diagnostics through `java.lang.System.Logger` so headless CLI `stdout` stays strictly clean.

---

## [4.2.0] - 2026-12-30

### Added

- **Headless CLI & High-Throughput Batch Mode (`org.rainbow.main.RainbowCli`)**: Run simulations, policy benchmarks (`--compare cpu|assignment|protocols|smp`), JSON/CSV/Markdown exports, tick-by-tick timelines (`--timeline`), policy discovery (`--list-policies`), and persistent single-JVM JSONL streaming (`--batch-stdin`) without initializing JavaFX or a display server.
- **Python SDK (`python/rainbow_sim`)**: Zero-dependency Python package (`RainbowClient`, `run_scenario`, `compare_policies`, `list_policies`, `batch_run`, optional `to_dataframe()`) with a runnable RMS/DMS/EDF/LLF schedulability sweep example (`python/examples/schedulability_sweep.py`) and automated Python test suite (`python/tests/test_rainbow_sim.py`).
- **Categorized Example Submenus**: Split the 45-item `Classic & ICPP` submenu into **Classic CPU Scheduling**, **Resource Assignment & Deadlock**, and **ICPP (Priority Ceiling)** alongside **Linux**, **Windows**, **macOS**, and **Real-Time & Safety-Critical** across all 24 localized bundles.

### Changed

- **Modern Vector UI Icons & Brand Identity**: Replaced legacy 2006 glossy bitmap icons across the toolbar, menus, and 7 dockable tabs with resolution-independent, CSS-themed JavaFX vector `SVGPath` icons; updated Play/Stop to proper **Play / Pause (`▶` / `⏸`)** semantics; renamed `Speed (s)` to **`Interval (s)`** across all 24 locales; replaced the legacy photographic logo with a square geometric Gantt-bars icon (`rainbow_logo.svg` / `rainbow_logo.png` / `logo2.png`); and removed unused `splash.png`.

---

## [4.1.0] - 2026-12-30

### Added

- **Windows 10/11 (NT Kernel) Policies & Synchronization**:
  - **Windows NT Priority (32-Level)**: Real-Time (`16..31`), Variable (`1..15` with `+2` wakeup boost & quantum-expiry decay), Idle (`0`), and **Balance Set Manager** anti-starvation rescue (`prio 15`, `2x` quantum).
  - **Windows 11 Foreground / EcoQoS**: Workstation `3x` Foreground quantum boost (`WIN_FOREGROUND`) and capped EcoQoS Efficiency Mode background throttling (`WIN_ECOQOS`).
  - **Windows SRW Lock (Fair RW)** resource assignment policy with concurrent shared reads and fair alternating reader-batch / writer handoff.
  - **Windows AutoBoost (`WINDOWS_AUTOBOOST`)** lock protocol dynamically elevating variable-band holders capped at ceiling `15`.
- **macOS (XNU / Mach / Grand Central Dispatch) Policies & Synchronization**:
  - **macOS XNU Mach Timeshare**: `MAC_TIME_CONSTRAINT` EDF + Fixed-Priority + Mach CPU-usage priority decay with exponential wait recovery.
  - **macOS QoS Unified (XNU Clutch)**: Six-tier GCD QoS scheduler (`Time-Constraint` > `User-Interactive` > `User-Initiated` > `Default` > `Utility` > `Background`) using Clutch QoS-weighted virtual deadlines and Turnstile QoS override.
  - **macOS `os_unfair_lock` (QoS)** anti-convoy assignment policy and **macOS XNU QoS RW Lock** (`lck_rw`) assignment policy.
- **Safety-Critical Real-Time Policies & Protocols**:
  - **Rate-Monotonic (`RMS`)**, **Deadline-Monotonic (`DMS`)**, **Least Laxity First (`LLF`)**, **ARINC 653 Partitioned (`TDMA`)** strict temporal isolation, and **Mixed-Criticality FP (`HI/LO`)** adaptive mode-switch schedulers.
  - **EDF (Earliest Deadline First)** resource assignment policy, **Baker's Stack Resource Policy (`SRP`)**, and **Non-Preemptive Critical Section (`NPCS` / `RES_SCHEDULER`)** lock protocols.
- **15 New Real-World Scenarios & Localized Example Submenus**: Added `windows-*.yaml` (5), `macos-*.yaml` (5), and `realtime-*.yaml` (5) scenarios (72 total examples), new **Windows Real-World**, **macOS Real-World**, and **Real-Time & Safety-Critical** submenus localized across all 24 `language/*.yaml` bundles, updated JSON Schemas, and expanded the JUnit 6 test suite to 84 automated tests.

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
