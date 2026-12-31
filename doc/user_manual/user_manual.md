# Rainbow 5.0.4 — User Manual

![Rainbow Logo](images/rainbow_logo.png)

> An Open-Source Simulator for Operating System Process Scheduling, Shared Resource Allocation, and AI/Real-Time Workloads

| Field | Details |
| --- | --- |
| Document Version | 5.0.4 |
| Software Release | Rainbow 5.0.4 (JavaFX 27 Edition) |
| Release Date | December 30, 2026 |
| Primary Author | Piero Dalle Pezze (`piero.dallepezze@gmail.com`) |
| Repository | [https://github.com/pdp10/rainbow](https://github.com/pdp10/rainbow) |
| Software License | GNU General Public License v3 (`GPLv3`) |
| Documentation License | GNU Free Documentation License v1.3+ |

---

## 1. Overview & Quick Start

Rainbow 5.0.4 is an interactive, open-source educational and analytical simulator for studying how operating-system kernels, safety-critical real-time executives, and AI GPU cluster schedulers dispatch competing processes, manage shared resources, prevent priority inversion, and detect deadlocks across single-core or multi-core SMP (`1..16` CPUs) systems.

### 5-Minute Quick Start

1. **Launch Rainbow:** Run `./rainbow.sh` on Linux/macOS or `rainbow.bat` on Windows.
2. **Load a configuration scenario:** Press `Ctrl+Shift+O` (or click the Search icon on the Left Activity Rail, or open **File → Examples → Browse Examples...**) containing 91 dynamically discovered scenarios across Linux, Windows, macOS, FreeBSD, MINIX 3, Real-Time & Safety-Critical, AI & GPU Clusters, Stochastic / Randomized, Classic, Resource Allocation & Deadlock, ICPP, Diagnostics & Edge Cases, and Performance & Stress Testing.
3. **Run and inspect:** Press `Space` to play/pause, `←` / `→` to step tick-by-tick, or `End` to jump to completion. Click directly on any tick in the Execution timeline to seek to that instant.
4. **Hover for telemetry:** Move your cursor over any process bar or left-axis label in the Execution timeline to inspect live state, active vs. base priority, execution progress, wait split, slowdown, preemptions, and deadline margin. Tooltips stay visible until your cursor moves away.
5. **Experiment live:** Change the Scheduling Policy, Assignment Policy, Lock Protocol, CPU Cores, Quantum, or Context-Switch Cost directly in the Quick Policy Bar (hover the Scheduling Policy dropdown for policy and scenario descriptions), or press `Ctrl+E` to benchmark multiple policies side by side in Compare Policies.
6. **Export or replay simulation data:** Use **File → Export → Simulation Data (YAML)...** (`Ctrl+Shift+E`) to export configuration, summary KPIs, per-process metrics, and the full tick-by-tick trace into one interoperable YAML v2.0 file—or use **File → Open...** (`Ctrl+O`) (or Drag & Drop) to reload and replay any exported simulation data file directly without re-running the scheduler.

---

## 2. System Requirements & Installation

Rainbow runs natively on Linux, macOS, and Windows.

| Component | Requirement |
| --- | --- |
| Java Runtime | OpenJDK / JDK 25 or newer |
| Bundled Libraries | JavaFX 27.0.1.1 and SnakeYAML 2.7 (shaded into the runnable JAR) |
| Build Tools (source) | JDK 25+ with bundled Maven Wrapper (`./mvnw` / `mvnw.cmd`) |
| Optional Python SDK | Python 3.13+ (zero external dependencies required for `python/rainbow_sim` and custom Python policies) |
| Display | 1024 × 768 or higher (HiDPI supported with resolution-independent SVG icons) |

### Building and Launching

```bash
# Compile, run all JUnit 6 tests, and package the runnable JAR
./mvnw -B clean verify

# Launch Rainbow GUI
./rainbow.sh       # Linux / macOS
rainbow.bat        # Windows

# Or launch the runnable JAR directly
java --enable-native-access=ALL-UNNAMED -jar target/rainbow-5.0.4-jar-with-dependencies.jar
```

---

## 3. Workspace & User Interface

Rainbow uses a focused, profiler-style workspace designed to keep primary visualizations large and uncluttered while keeping every secondary view one click away.

### Default 3-View Layout

1. **Execution timeline** *(top-left, 60% width in Standard Layout — 50% in Large-Scale Layout, 100% on pure CPU scenarios)*:
   - Virtualized, zoomable Gantt chart with an always-visible 3-button segmented selector (`By Process` | `By Core` | `Heatmap`), Fit-to-Window zoom, click-to-seek navigation, drag-to-measure windows (`[t₁..t₂]`) reporting window duration, CPU busy %, and context switches (double-click or `Esc` to clear), cross-view process highlighting, and persistent hover telemetry (including preemption and lock-handoff descriptions).
   - **Heatmap mode** supports the Zoom slider (`100%`–`250%`) with horizontal panning, plain numeric X-axis ticks matching lane views, single-click playhead seeking, and double-click drill-down directly into the corresponding tick in Process/Core lanes. Auto-enables above configurable thresholds (defaults: `> 100` processes or `> 10,000` ticks; configurable in **File → Preferences…**).
   - Use the `⚙` options button to toggle Ready Wait overlays, Blocked Wait overlays, Deadline markers (`D`), Lock-Handoff dependency arrows, Preemption markers, Active Tick cursor, Grid lines, inline Block labels, Compact / Normal / Spacious row density, plus Export Timeline as PNG… (2× HiDPI) and Copy Timeline to Clipboard.
2. **Resource assignment** *(top-right, 40% width in Standard Layout — 50% in Large-Scale Layout, auto-collapsed on pure CPU scenarios)*:
   - **Cards mode (default):** Compact per-resource contention cards sorted by urgency (`DEADLOCK` → `CONTENDED` → `HELD` → `FREE`), showing visual multiplicity slot pips (`● ○`), current holders (`[R]`/`[W]`, priority boost), and the waiting queue in exact scheduler wakeup order (`1.`, `2.`, …).
   - **Graph mode (`Cards | Graph | Profiler`):** Adaptive auto-fit bipartite Resource Allocation Graph that automatically orients Left↔Right in narrow side panes and Top↔Bottom in wide panes, with smooth Bézier arrows, Gantt-matched process colors, and a red deadlock cycle trail banner.
   - **Profiler mode (`Cards | Graph | Profiler`):** `lockstat`-style Top-K Contention Profiler ranking locks by deadlock participation, cumulative blocked wait ticks, peak waiters, and priority-boost overlap, paired with an on-demand focused subgraph inspector for the selected lock or deadlock cycle. Auto-enables above a configurable resource threshold (default `> 50` resources; configurable in **File → Preferences…**).
   - **Hide Idle Items** (enabled by default in `⚙`): Hides free resources and idle processes behind a 1-click "Click to show all" pill.
3. **Statistics** *(full-width bottom drawer)*:
   - **Auto Default Tab (`Auto (Insights on Alerts)` / `Summary` / `Insights`):** Automatically surfaces **Insights** whenever Warning/Critical findings are detected, and **Summary** on clean runs (configurable in `⚙` or **File → Preferences…**).
   - **Summary:** Structured KPI table (`Category | Metric | Value | Detail`, one row per KPI) covering Efficiency, Latency & P95 Tail Latency, Lock Contention, Fairness, Overhead, and Real-Time / SLO compliance.
   - **Processes:** Sortable per-process analytics table with Full Analytics, Basic OS, and Real-Time / SLO column presets in `⚙`. Clicking any process row cross-highlights that process across the workspace.
   - **Time Breakdown:** Color-coded stacked bar chart decomposing each process into CPU Executed (blue), Ready Wait (slate), and Blocked Wait (amber), with persistent per-segment hover tooltips showing exact ticks and percentage shares.
   - **Active Priority:** Step-function trajectory chart showing priority boosts (ICPP, PI, AutoBoost) and priority decay (MLFQ, macOS XNU) over time.
   - **Insights:** Automated root-cause diagnostics detecting Deadlock circular wait chains, Unbounded Priority Inversion windows, Real-Time deadline misses & Liu–Layland RMS/EDF utilization bounds, Convoy Effects / Starvation, Lock Contention hotspots, and SMP load imbalance — click any finding row with a `Tick` badge to jump directly to that tick.
   - Use the `⚙` menu on any of the three views to export a 2× HiDPI PNG or copy the image to the clipboard.

### Left Graphical Activity Rail & Optional Views

The slim left icon rail toggles every view with active highlights and provides quick access to tools:

- **Default views (top group):** Execution timeline, Resource assignment, Statistics.
- **Optional views (closed by default, 1 click to open):**
  - **Processes:** Live table showing activation time, execution duration, live Progress (`done / total (rem)`), base/active priority, class, and current state.
  - **Event Log:** Searchable, filterable tick-by-tick trace (`All`, `Context Switches`, `Priority Boosts`, `Deadline Misses`, `Alerts`) with color-coded State (`Dispatch`, `Running`, `Idle`, `BOOST`, `MISS`, `ICPP`, `DEADLOCK`) and click-to-seek.
  - **Resources:** Tabular view of resource type, multiplicity, ceiling, Held holders, and Queue waiters.
  - **Ready queue & Terminated:** Live ready-queue ordering and completed processes.
- **Quick tools (bottom group):** Toggle Quick Policy Bar, Browse Configurations (YAML)..., Compare Policies, Custom Python Policy, and Keyboard Shortcuts.
- **Docking controls & workspace presets:** Every tab supports drag-and-drop across dock zones, Minimize (`_`), Maximize (`□` or double-click tab), Undock to floating window (`↗`), and 3 task-oriented presets under **Views**:
  - **Standard Layout:** 3-view layout (`60:40` Execution Timeline / Resource Assignment top split, Statistics bottom) with Gantt lanes and Lock Cards.
  - **Large-Scale Layout:** 3-view profiling layout (`50:50` top split, `64:36` top/bottom height) that automatically activates Execution Timeline **Heatmap** and Resource Assignment **Profiler** while keeping secondary raw tables closed.
  - **Tabbed Layout:** Single full-width tabbed workspace for compact screens or presentations.

### Themes, Palette & Persistent Settings

- **Themes (Themes menu):** Switch between Light, Dark (OS-native neutral charcoal palette matching GNOME Adwaita Dark, macOS Dark, and Windows 11 Dark), and System (tracks OS dark/light mode automatically), plus the Okabe-Ito Colorblind-Safe Palette.
- **Window title & unified persistence:** The main window title displays the active version and loaded configuration path (e.g., `Rainbow 5.0.4 [~/my_scenarios/custom.yaml]`). All simulation bounds, language, theme, colorblind palette, auto-Heatmap/auto-Profiler thresholds, visualization options, zoom level, row density, RAG mode, column presets, policy-bar visibility, and window size save automatically to one unified YAML file (editable via **File → Preferences…**, `Ctrl+,`):
  - Linux / Unix: `~/.local/rainbow/config.yaml`
  - macOS: `~/Library/Application Support/Rainbow/config.yaml`
  - Windows: `%APPDATA%\Rainbow\config.yaml`

---

## 4. Authoring, Importing & Exporting Scenarios

- **Create or edit (`Ctrl+N` / Simulation → Modify):** Use the 5-tab Configuration Editor (Policies including Scenario Title & Description, Processes, Resources, Resource Usage, and live YAML source editor with 1-click Copy YAML and Apply YAML). Supports configurable Context-Switch Cost, SMP Migration Cost, and per-process Period with a 1-click `Auto LCM` hyperperiod calculator.
- **Synthetic Workload Generator (File → Generate Workload…, `Ctrl+G`, or toolbar dice icon):** Two-tab seeded scenario generator supporting:
  1. **Curated Presets:** 7 classic OS archetypes (CPU-Bound vs. Interactive Mix, Real-Time Deadline Suite with Target Utilization U, Priority Inversion Stress Test, Circular Resource Deadlock, Heavy Lock Contention, AI Prefill + Decode Burst, and General Random Workload).
  2. **Statistical Distributions:** Generate workloads directly from queueing-theory probability distributions without manual process-by-process authoring—choosing arrival process (`Poisson`, `Uniform`, `Periodic with Gaussian Jitter`, `Bursty On/Off`) at rate $\lambda$, service-time distribution (`Exponential`, `Log-Normal`, `Pareto Heavy-Tail`, `Bimodal`), Zipfian lock hotspot skew ($\alpha$), lock access probability, read/write ratio, deadlock-free ascending vs. unordered lock order, CPU scheduling policy, assignment policy, concurrency protocol, and SMP core count, with live statistical summary ($\rho$, min/p50/mean/p95/max burst, hotspot share) and preview.
- **Guided OS Labs (Help → Guided OS Labs…):** Non-modal interactive companion with 5 hands-on university case studies (FCFS Convoy, Mars Pathfinder Priority Inversion & ICPP, Breaking RMS with EDF, Circular Deadlock Diagnosis, and AI Prefill vs. Decode Serving).
- **Schema-validated YAML v2.0:** Configuration files validate against `schemas/rainbow-configuration.schema.json`, and simulations scale up to 1,000,000 ticks. Drag-and-drop any configuration or exported simulation data `.yaml` / `.yml` file directly onto the Rainbow window to load it.
- **Unified Open & Examples:** Use **File → Open...** (`Ctrl+O`) to open either a custom configuration YAML or an exported simulation data YAML (`kind: simulation_output`) — Rainbow auto-detects the format and either simulates the configuration or replays the immutable trace directly without re-running any scheduler. Use **File → Examples → Browse Examples...** (`Ctrl+Shift+O`) or the categorized **File → Examples** submenus to explore Rainbow's curated built-in scenarios in `examples/`.
- **Save Configuration vs. Save Configuration As:** **File → Save Configuration** (`Ctrl+S`) saves edits to your current configuration YAML in place (while automatically prompting **Save Configuration As...**, `Ctrl+Shift+S`, for unsaved workloads, bundled `examples/` files, or replayed simulation-data files so you never accidentally overwrite a bundled example or trace archive).
- **Home / Last-Directory Defaults for Open, Save & Export:** Every Open, Save, and Export dialog (`YAML`, `CSV`, `PNG`, Compare exports, Python policies) opens in your Home directory—or your latest custom user directory—never inside Rainbow's installation or bundled `examples/` folder.
- **Unified User Configuration & Preferences UI (File → Preferences…, `Ctrl+,`):** All simulation bounds (`max_number_processes`, `max_number_resources`, priority/quantum caps, etc.), language, theme, colorblind palette, default directory, and per-view visualization defaults (`gantt`, `rag`, `statistics`, `event_log`) are consolidated into one user-scoped YAML file (`~/.local/rainbow/config.yaml` on Linux, `~/Library/Application Support/Rainbow/config.yaml` on macOS, `%APPDATA%\Rainbow\config.yaml` on Windows) and editable directly from the 3-tab **Preferences** dialog (with 1-click **Restore Factory Defaults**). Bundled `config/config.yaml` stays read-only as a factory defaults template, and any legacy `settings.json` is migrated automatically on first launch.
- **Recent files:** Quickly reopen recent configurations or exported simulation traces via **File → Open Recent** (auto-detecting both formats).
- **Export submenu (File → Export):**
  - **Simulation Data (YAML)... (`Ctrl+Shift+E`):** Exports the complete input configuration, summary KPIs, per-process statistics, and execution trace from the active trace into a single YAML v2.0 file validated by `schemas/rainbow-simulation-output.schema.json`. Traces longer than 5,000 ticks automatically emit run-length-compressed intervals (`tick` + `duration`), keeping even 1,000,000-tick exports compact while remaining 100% lossless for direct reload via **File → Open...** (`Ctrl+O`).
  - **Timeline Data (CSV)...:** Exports the active trace as an RFC-4180, run-length-compressed CSV table (`start_tick,end_tick,duration,core,process,ready_count,blocked_count,terminated_count,priority_boosted,icpp_violation,deadline_missed,deadlock,decision_reason`) ready for direct ingestion by `pandas`, R, Julia, or spreadsheet tools.
  - **Process Metrics (CSV)...:** Exports per-process KPI metrics (`process,activation_time,execution_time,base_priority,scheduling_class,cpu_usage_ticks,cpu_usage_percent,waiting_time,ready_wait_time,blocked_wait_time,response_time,turnaround_time,normalized_turnaround,preemptions,migrations,deadline_configured,absolute_deadline,completion_tick,deadline_met,deadline_lateness`) as RFC-4180 CSV.
  - **Workspace Screenshot (PNG)...:** Saves a 2× HiDPI lossless PNG screenshot of the entire Rainbow workspace (policy bar, Execution timeline, Resource assignment, Statistics, and status bar). Individual views can also be exported or copied to the clipboard via each view's `⚙` menu.

---

## 5. Running, Navigating & Comparing Simulations

- **Playback & stepping:** Use the toolbar (`Start`, `Back`, `Play/Pause`, `Forward`, `End`), adjustable Step size, Interval (s) auto-play speed (`0.1s`–`5.0s`), the bottom timeline scrubber, or click any tick on the Execution timeline.
- **Execution Timeline Modes (`By Process` | `By Core` | `Heatmap`):** A 3-button segmented selector in the Execution Timeline header keeps all three modes visible and unambiguously highlighted at all times. For large simulations (default `> 100` processes or `> 10,000` ticks, configurable in **File → Preferences → Views & Visualization**, or `0` to disable), Rainbow automatically activates **Heatmap** mode—aggregating the entire trace into zoomable, horizontally scrollable density strips (`100%`–`250%` Zoom slider) with plain numeric X-axis ticks for per-core CPU utilization, Ready Queue pressure, Lock Blocked contention, and Priority Boost / Deadline Miss / Deadlock alerts. Hover any bucket for detailed window statistics, single-click to seek the playhead, or double-click to open and highlight that exact `[start..end)` bucket window in Core/Process lanes (advancing through `end` without rewinding already-executed ticks and scrolling the X-axis cleanly onto `start`).
- **Resource Assignment Modes (`Cards` | `Graph` | `Profiler`):** Switch between **Cards** (lock-centric contention cards), **Graph** (adaptive bipartite Resource Allocation Graph), and **Profiler** (`lockstat`-style Top-K Contention Profiler ranking locks by deadlock participation, total blocked wait ticks, peak waiters, and priority-boost overlap with a whole-trace **`Trace Status`** column, paired with an on-demand **`Focused Subgraph (current tick)`** inspector for the selected hotspot or exact deadlock cycle). Profiler mode activates automatically whenever a workload exceeds the configured resource threshold (default `> 50` resources, configurable in **File → Preferences…**, or `0` to disable), and double-clicking any row jumps the playhead directly to that lock's first contention tick.
- **Statistics Default Tab (`Auto (Insights on Alerts)` / `Summary` / `Insights`):** By default, the Statistics pane automatically surfaces the **Insights** tab whenever Warning or Critical diagnostics findings (deadlocks, priority inversions, starvation, convoys, deadline misses) are detected while showing **Summary** KPIs on clean runs; this strategy can be changed anytime from the Statistics `⚙` menu or **File → Preferences…**.
- **Conditional event stepping & Configuration Description (`?`):** Select an event filter (Any Event, Priority Boost, ICPP Violation, Deadline Miss, Deadlock) and click **Next Event** to jump straight to the next interesting transition. Click the `(?)` button immediately to the right of **Next Event** (hover tooltip: `"Describe current configuration"`) to view the active scenario's title, category, description, policies, and file path. Hovering the Scheduling Policy, Assignment Policy, or Lock Protocol dropdowns in the Quick Policy Bar displays the category header and the selected policy/protocol description cleanly.
- **Live status bar:** Displays `"Simulation at the initial state"` at tick 0, the live Event Log entry (`[State] Running — Decision Reason`) during execution, and `"Simulation completed"` (or deadlock alert) at termination. Long status messages are cleanly truncated with an ellipsis so they never overlap the bottom-right tick slider, with the full message available on hover.
- **Compare Policies (`Ctrl+E`):** Benchmarks all compatible CPU policies, assignment policies, lock protocols, or SMP core counts across 3 full-height tabs: Benchmark Table (sortable KPIs + double-click Apply), Benchmark Chart (scrollable horizontal bar chart with Metric selector, Suite filter, Sort Best-First, persistent tooltips, and 2× HiDPI PNG export), and Visual Gantt Diff (Policy A vs. Policy B) with synchronized horizontal scrolling (both tick scrubber panning and bidirectional scrollbar lock) and a color-coded KPI Delta Table.

---

## 6. Policies & Lock Protocols Reference

### CPU & Accelerator Scheduling Policies (48 Selectable + Custom Python)

| Suite | Policies |
| --- | --- |
| Classic & University CS | `First In First Out (FIFO)`, `Shortest Job First (SJF)`, `Shortest Remaining Time First (SRTF)`, `Round Robin`, `Virtual Round Robin (VRR)` (Stallings auxiliary queue), `Priority Round Robin`, `Preemptive on Priority Round Robin`, `Highest Priority First (HPF)`, `Preemptive Highest Priority First`, `HPF with Aging (Starvation-Free)` (Silberschatz), `Highest Remaining Ratio First (HRRN)`, `Multilevel Feedback (MF)`, `Preemptive MF`, `Multilevel Feedback Dynamic Quantum (MFDQ)`, `Preemptive MFDQ`, `MLFQ with Periodic Boost (OSTEP)` (Arpaci-Dusseau Rules 1–5) |
| Linux Kernel (6.6+) | `Linux CFS (SCHED_OTHER)`, `Linux EEVDF (SCHED_OTHER 6.6+)`, `Linux SCHED_FIFO (Real-Time)`, `Linux SCHED_RR (Real-Time)`, `Linux SCHED_DEADLINE (EDF)`, `Linux Unified (RT + CFS)` |
| Microsoft Windows | `Windows NT Priority (32-Level)` (Real-Time 16–31, Variable 1–15 + wakeup boost & Balance Set Manager), `Windows 11 Foreground / EcoQoS` (3× foreground quantum + Efficiency Mode throttling) |
| Apple macOS | `macOS XNU Mach Timeshare` (CPU-usage decay + Time-Constraint EDF), `macOS QoS Unified (XNU Clutch)` (GCD QoS bands + Turnstile override) |
| FreeBSD | `FreeBSD ULE (Interactive)` (sleep/run interactivity score preempting CPU batch + SMP load balance) |
| MINIX 3 Microkernel | `MINIX 3 Microkernel (16-Level)` (Tanenbaum 16-queue strict-priority RR + periodic `sched` balance timer) |
| Proportional-Share & Fair-Share | `Fair-Share Scheduling (Group-Fair)` (Tanenbaum user/tenant group fairness), `Guaranteed Scheduling (Entitled Ratio)` (actual/entitled `1/N` share), `Stride Scheduling (Proportional Share)` (deterministic `pass += stride`), `Weighted Fair Queuing (WFQ / DRR)` (deficit round-robin multi-tenant weights) |
| Stochastic & Randomized | `Lottery Scheduling (Proportional Share)` (Waldspurger & Weihl ticket draws), `Power of Two Choices (P2C)` (Mitzenmacher 2-sample shortest-remaining dispatch), `Softmax Probabilistic Priority (Boltzmann)` (probabilistic priority anti-starvation), `Epsilon-Greedy Adaptive (Stochastic)` (85% shortest-remaining exploitation / 15% uniform exploration) — reproducible via `randomSeed` / `--seed` |
| Safety-Critical Real-Time | `Rate-Monotonic (RMS)`, `Deadline-Monotonic (DMS)`, `Least Laxity First (LLF)`, `ARINC 653 Partitioned (TDMA)`, `Mixed-Criticality FP (HI/LO)`, `Real-Time Deferrable Server`, `Real-Time Sporadic Server (POSIX)` (`SCHED_SPORADIC` per-consumption replenishment), `Constant Bandwidth Server (EDF-CBS)` (Abeni & Buttazzo temporal isolation on overrun) |
| AI & GPU Clusters | `AI Tiresias (Least-Attained Service)`, `AI LLM Continuous Batching (Chunked Prefill)` (`AI_DECODE` / `AI_PREFILL` / `AI_TRAIN`), `AI SLO-Aware Inference (Clockwork)`, `AI Gang Co-Scheduling (Distributed Training)` |
| Custom Scripting | `Custom Policy (Python)` — author custom schedulers directly in Python 3.13+ (Simulation → Python Policy...) |

### Resource Assignment Policies (17 Policies)

- **Classic & fair:** `First In First Out`, `Highest Priority First`, `Aging Priority (Starvation-Free)` (+2 aging credit per bypassed grant), `CFS Fair (Lowest Executed Time)`, `Shortest Remaining Time First`.
- **Stochastic & randomized:** `Random` (uniform seeded selection), `Lottery Ticket (Proportional-Share)` (ticket-weighted wakeup proportional to waiter priority), `Power of Two Choices (P2C)` (samples two waiters at random and wakes the higher-priority/shorter candidate).
- **Deadlock avoidance & prevention:** `Banker's Algorithm (Deadlock Avoidance)` (Dijkstra safety-state check) and `Wait-Die (Deadlock Prevention)` (Rosenkrantz timestamp prevention: older waits, younger rolls back held locks to structurally break circular wait).
- **Reader / Writer:** `Reader-Preferring RW`, `Writer-Preferring RW` (Linux `rw_semaphore`), `Windows SRW Lock (Fair RW)`, `macOS XNU QoS RW Lock`.
- **OS, Real-Time & AI:** `macOS os_unfair_lock (QoS)`, `EDF (Earliest Deadline First)`, `AI Dominant Resource Fairness (DRF)` (multi-resource GPU/HBM/KV-Cache fair sharing).

### Lock & Priority-Inversion Protocols (6 Protocols)

| Protocol | Mechanism |
| --- | --- |
| `NONE` | No priority elevation; exhibits classic unbounded priority inversion when low-priority holders are preempted. |
| `ICPP` | Immediate Ceiling Priority Protocol (POSIX `PRIO_PROTECT` / OSEK): elevates holder immediately to resource ceiling `C(R)` and flags ceiling violations. |
| `PRIORITY_INHERITANCE` | Linux `rt_mutex` / VxWorks / XNU Turnstile PI: transitively boosts a lock holder only when higher-priority waiters block on it. |
| `WINDOWS_AUTOBOOST` | Windows NT AutoBoost: dynamically elevates variable-band holders up to the variable ceiling (`15`) without entering the Real-Time band (`16..31`). |
| `SRP` | Baker's Stack Resource Policy: tracks preemption levels and dynamic system ceilings for EDF/RMS/DMS/LLF and multi-unit resources. |
| `NPCS` | Non-Preemptive Critical Section (OSEK `RES_SCHEDULER` / SIL-4 PLC): suppresses preemption while holding non-preemptive locks. |

---

## 7. Headless CLI & Python SDK (`rainbow_sim`)

Rainbow's runnable JAR includes a full headless CLI for CI pipelines, research sweeps, and Jupyter notebooks:

```bash
# Run a scenario with overhead overrides, auto LCM hyperperiod, and automated diagnostics
java --enable-native-access=ALL-UNNAMED -jar target/rainbow-5.0.4-jar-with-dependencies.jar \
    --headless examples/linux-periodic_edf_rt_control.yaml \
    --context-switch-cost 1 --migration-cost 2 --periodic-horizon auto --diagnostics --timeline

# Export full YAML v2.0 simulation output (lossless, replayable; auto-compresses > 5,000 ticks)
java --enable-native-access=ALL-UNNAMED -jar target/rainbow-5.0.4-jar-with-dependencies.jar \
    --headless examples/ai-llm_prefill_vs_decode_chunking.yaml --format yaml > report.yaml

# Export pandas-ready run-length timeline CSV or per-process KPI metrics CSV
java --enable-native-access=ALL-UNNAMED -jar target/rainbow-5.0.4-jar-with-dependencies.jar \
    --headless examples/linux-smp_2core_rwsem.yaml --format timeline-csv > timeline.csv
java --enable-native-access=ALL-UNNAMED -jar target/rainbow-5.0.4-jar-with-dependencies.jar \
    --headless examples/realtime-nasa_mars_pathfinder_rms_pi.yaml --format processes-csv > processes.csv

# Benchmark all CPU policies against a scenario
java --enable-native-access=ALL-UNNAMED -jar target/rainbow-5.0.4-jar-with-dependencies.jar \
    --headless examples/realtime-rms_satellite_avionics.yaml --compare-cpu

# Run a custom Python scheduling policy from CLI
java --enable-native-access=ALL-UNNAMED -jar target/rainbow-5.0.4-jar-with-dependencies.jar \
    --headless examples/ai-tiresias_gpu_training_las.yaml \
    --python-policy python/examples/custom_policies/ucb_bandit_scheduler.py
```

### Python SDK (`python/rainbow_sim`)

Install locally (`pip install -e ./python`) or add `python/` to `PYTHONPATH`:

- **`RainbowClient`:** Persistent `--batch-stdin` JSONL worker running thousands of randomized sweeps in seconds without JVM restart overhead.
- **`ScenarioBuilder`:** Fluent builder (`add_process`, `add_resource`, `add_access`, `uunifast_periodic`) that validates and exports schema-compliant YAML v2.0 scenarios.
- **Custom Policy Examples:** See `python/examples/custom_policies/` (`stride_scheduling.py`, `lottery_scheduling.py`, `aging_priority.py`, and `ucb_bandit_scheduler.py`).

---

## 8. Analytics & KPI Reference

| Category | KPI | Definition |
| --- | --- | --- |
| Efficiency | CPU Utilization / Idle (%) | Fraction of core-ticks busy vs. idle across all configured cores (plus per-core breakdown). |
| Efficiency | SMP Core Load Balance (%) | Jain's fairness index over per-core utilizations (`100%` = perfectly balanced across cores). |
| Efficiency | Throughput (%) | Completed processes per 100 simulated ticks (`100 × completed / ticks`). |
| Latency | Waiting Time (Avg / P95 / Max) | Ticks spent ready or lock-blocked while active (`Ready Wait + Blocked Wait`). |
| Latency | Response Time (Avg / P95 / Max) | Ticks from activation until first CPU dispatch. |
| Latency | Turnaround Time (Avg / P95) | Ticks from activation until completion (`completionTick - activationTime`). |
| Latency | Slowdown / Stretch (Avg / Max) | Normalized turnaround `Turnaround / ExecutionTime` (`1.0x` = zero delay). |
| Contention | Ready vs. Blocked Wait | Split between CPU queueing delay and shared-resource lock delay, plus Blocked Wait Share (%). |
| Fairness | Jain's Fairness Index | `(\sum x_i)^2 / (n \sum x_i^2)` over per-process progress rates in `[0.00, 1.00]`. |
| Overhead | Context Switches / Preemptions / Migrations | Core owner transitions, involuntary preemptions before completion, and cross-core SMP migrations. |
| Real-Time | Deadlines Met (SLO %) & Max Tardiness | Percentage of deadline-constrained jobs finishing `<= absoluteDeadline` and worst-case overrun (`+t`). |

### Automated Diagnostics Edge-Case Examples (File → Examples → Diagnostics & Edge Cases)

Rainbow bundles 11 dedicated edge-case YAML scenarios (also searchable under Diagnostics & Edge Cases in `Ctrl+Shift+O`) designed to trigger every root-cause detector in Statistics → Insights:

| Example File | Triggered Diagnostic | Root Cause Demonstrated & Fix to Try |
| --- | --- | --- |
| `diagnostics-deadlock_cycle.yaml` | `CRITICAL` Deadlock | 3-way circular wait (`Worker1 → Lock2 → Worker2 → Lock3 → Worker3 → Lock1 → Worker1`). Enforce global lock ordering or enable `ICPP`. |
| `diagnostics-priority_inversion_unbounded.yaml` | `WARNING` Priority Inversion | Mars Pathfinder pattern: `LowTask` holds `SharedBus` while `MedCPU` preempts it and `HighTask` blocks (`NONE`). Switch Lock Protocol to `ICPP` or `PRIORITY_INHERITANCE`. |
| `diagnostics-priority_inversion_mitigated.yaml` | `INFO` Priority Inversion | Same contention with `ICPP` enabled — shows priority elevation ticks in Active Priority and zero deadline misses. |
| `diagnostics-realtime_rms_bound_exceeded.yaml` | `WARNING` Schedulability | 3 periodic tasks at `U ≈ 0.87` exceeding the Liu–Layland RMS bound (`0.78`). Switch CPU policy to `Linux SCHED_DEADLINE (EDF)`. |
| `diagnostics-realtime_overload.yaml` | `CRITICAL` Real-Time SLO & Schedulability | Overloaded task set (`U ≈ 1.35 > 1.00`) causing deadline misses even under EDF. Increase CPU Cores to `2` or use `Mixed-Criticality FP`. |
| `diagnostics-convoy_effect_fcfs.yaml` | `WARNING` Convoy Effect | 16-tick batch job at `t=0` stalling short interactive UI tasks under `First In First Out`. Switch to `Linux EEVDF`, `Round Robin`, or `SRTF`. |
| `diagnostics-starvation_ready_queue.yaml` | `WARNING` Starvation | Low-priority `BackupJob` continuously starved by higher-priority arrivals under `Preemptive Highest Priority First`. Switch to `HRRN` or `Linux EEVDF`. |
| `diagnostics-lock_contention_hotspot.yaml` | `WARNING` Lock Contention | 4 exclusive writers serialized on a single `DB_HotLock` mutex across 4 SMP cores (`>80%` blocked wait). Shard the lock (raise `multiplicity`), switch read-only paths to `READ` + Reader-Writer policy, or shorten critical sections. |
| `diagnostics-smp_imbalance.yaml` | `WARNING` SMP Balance | 3 heavy tasks pinned to Core 0 on a 4-core SMP system (`<75%` load balance). Inspect By Core lanes and relax `cpuAffinity`. |
| `diagnostics-smp_frequent_migrations.yaml` | `INFO` SMP Migrations | Unpinned tasks thrashing across 2 cores under `Round Robin (q=1)`. Raise Migration Cost in the Quick Policy Bar to measure cache impact. |
| `diagnostics-healthy_balanced_baseline.yaml` | `OK` Health | Balanced 2-core EEVDF workload with 0 deadlocks, 0 deadline misses, and low contention — clean reference baseline. |

### Performance & Stress Testing Suite (File → Examples → Performance & Stress Testing)

Rainbow ships 10 high-load benchmark scenarios (`examples/perf-*.yaml`) covering baseline stress tests through real-world production-scale workloads (up to 2,500 concurrent processes, 2,000 shared resources, >825,000 simulation ticks under the 1,000,000-tick cap, and 16 SMP cores):

| Example File | Scale & Workload | Subsystem Stressed |
| --- | --- | --- |
| `perf-80_processes_rr_quantum1.yaml` | 80 processes, `Round Robin (q=1)`, ~3,800 ticks | Fine-grained context-switch rate, Gantt canvas virtualization, Event Log indexing |
| `perf-16_core_smp_100_tasks_eevdf.yaml` | 100 processes × 16 SMP cores, `Linux EEVDF`, CS=1, Mig=1 | Baseline 16-core SMP scheduling, load-balance analytics, Core Lanes |
| `perf-2500_processes_16_core_smp_eevdf.yaml` | **2,500 processes × 16 SMP cores**, `Linux EEVDF`, CS=1, Mig=1 | $O(\log P)$ dual-RB-tree EEVDF dispatch, single-pass statistics, viewport-clipped Gantt lanes |
| `perf-high_contention_60_tasks_20_locks.yaml` | 60 processes × 20 locks (120 mixed R/W accesses), 8 cores, PI | Wait queues, transitive priority inheritance, Lock-Handoff arrows, RAG Cards/Graph |
| `perf-500_processes_2000_resources_rw_locks.yaml` | **500 processes × 2,000 resources** (1,500 mixed R/W accesses), 16 cores, SRW + PI | Sparse `State` resource snapshots, two-phase SMP tick execution, contention-prioritized RAG Cards/Graph |
| `perf-750k_ticks_long_horizon_batch_server.yaml` | **150 batch jobs × 20 checkpoint locks, ~826,000 ticks** (`Round Robin q=500`) | 1,000,000-tick ceiling, run-length `SimulationTrace` compression, `Statistics.fromTrace`, transition-mode Event Log |
| `perf-periodic_realtime_hyperperiod_240.yaml` | 10 periodic RT tasks expanded over 240-tick LCM (100 jobs), 2 cores, EDF + SRP | `PeriodicWorkloadExpander`, deadline compliance, SRP system ceilings |
| `perf-periodic_avionics_hyperperiod_48000.yaml` | **16 periodic avionics tasks over 48,000-tick hyperperiod (2,108 jobs)**, 4 cores, EDF + SRP | Large periodic job expansion, $O(\log P)$ EDF Red-Black tree, bus mutex SRP ceilings |
| `perf-large_deadlock_cascade_50_tasks.yaml` | 50 processes × 25 mutexes, 4 cores, 25-hop circular deadlock | DFS cycle extraction, RAG deadlock banner, Diagnostics root-cause analysis |
| `perf-200_processes_100_locks_deadlock_cascade.yaml` | **200 processes × 100 mutexes, 8 cores, 100-hop circular deadlock** | Deep 100-hop circular wait DFS extraction, massive wait-queue diagnostics, capped RAG rendering |

---

## 9. Keyboard Shortcuts, Localization & Support

### Keyboard Shortcuts

| Shortcut | Action |
| --- | --- |
| `Space` | Play / Pause Auto-Play |
| `←` / `→` | Step Backward / Forward |
| `Home` / `End` | Jump to Initial State / Final State |
| `Ctrl+N` / `Ctrl+O` | New Configuration / Open Configuration or Simulation Data (YAML) |
| `Ctrl+S` / `Ctrl+Shift+S` | Save Configuration / Save Configuration As... |
| `Ctrl+G` | Open Synthetic Workload Generator |
| `Ctrl+Shift+O` | Browse Examples... |
| `Ctrl+E` | Compare Policies & Visual Diff Dialog |
| `Ctrl+,` | Open Preferences (`~/.local/rainbow/config.yaml`) |
| `Ctrl+Shift+E` | Export — Simulation Data (YAML)... |
| `Esc` | Clear Timeline Drag Selection or Process Highlighting |
| `F1` | Open Keyboard Shortcuts / Help |

### Multi-Language Localization (27 Languages)

Rainbow ships 27 schema-validated YAML locales under `language/` (English, Italian, German, French, Spanish, Portuguese, Dutch, Norwegian, Swedish, Finnish, Danish, Russian, Ukrainian, Polish, Greek, Japanese, Korean, Chinese Simplified, Chinese Traditional, Arabic, Hungarian, Indonesian, Persian, Esperanto, Hindi, Turkish, and Vietnamese). Switching languages in the Language menu updates the live UI immediately.

### System Configuration (`config/config.yaml`) & Reporting Issues

System validation limits (`max_number_processes: 10000`, `max_number_resources: 10000`, `max_number_accesses: 50000`, `max_activation_time: 999997`, `max_execution_time: 999998`, `max_multiplicity: 256`, `max_quantum: 500`, and `1,000,000`-tick cap by default; configurable up to `50,000` processes/resources, `100,000` accesses, `1,000` multiplicity/quantum) load from `config/config.yaml` (or `~/.config/rainbow/config.yaml`). Report bugs or feature requests at [https://github.com/pdp10/rainbow/issues](https://github.com/pdp10/rainbow/issues) with your Rainbow version (`5.0.4`), JDK version, and reproducing `.yaml` scenario.

---

## 10. Glossary & References

- **Attribution:** Granting available resource unit(s) (`WRITE` exclusive or `READ` shared) to a process.
- **Deadlock:** Circular wait-for cycle among non-preemptive resources where no blocked process can make progress.
- **Multiplicity:** Number of concurrent units of a resource (`1` = mutex; `> 1` = semaphore/pool).
- **Priority Inversion:** A high-priority task waits on a resource held by a lower-priority task preempted by medium-priority work.
- **Virtual Runtime (`vruntime`):** Weighted CPU execution time tracked by Linux CFS and EEVDF.

### References

- Andrew S. Tanenbaum & Herbert Bos, *Modern Operating Systems*, Pearson.
- Abraham Silberschatz, Peter B. Galvin, & Greg Gagne, *Operating System Concepts*, Wiley.
- Alan Burns & Andy Wellings, *Real-Time Systems and Programming Languages*, Addison-Wesley.
- Peter Zijlstra, *EEVDF (Earliest Eligible Virtual Deadline First) in Linux 6.6+*, LKML / kernel.org.
- Juncheng Gu et al., *Tiresias: A GPU Cluster Manager for Distributed Deep Learning*, USENIX NSDI.
- Woosuk Kwon et al., *Efficient Memory Management for Large Language Model Serving with PagedAttention (vLLM)*, ACM SOSP.
