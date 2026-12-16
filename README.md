# Rainbow

[![CI](https://github.com/pdp10/rainbow/actions/workflows/ci.yml/badge.svg)](https://github.com/pdp10/rainbow/actions/workflows/ci.yml)
[![License: GPL v2](https://img.shields.io/badge/License-GPL%20v2-blue.svg)](https://www.gnu.org/licenses/old-licenses/gpl-2.0.en.html)
![Java 17+](https://img.shields.io/badge/Java-17%2B-orange.svg)
![Version 4.0.0](https://img.shields.io/badge/Version-4.0.0-2563eb.svg)

**Rainbow 4.0.0** is an open-source operating system simulator for studying CPU process scheduling algorithms, shared resource allocation, and priority-inversion protocols (including Immediate Ceiling Priority Protocol — ICPP). It features an interactive **JavaFX 21** desktop interface with a fully dockable 4-quadrant workspace, real-time Gantt & Resource Allocation Graphs, per-process metrics, **Light / Dark** themes, and **24 languages**.

---

## Key Features

- **13 CPU Scheduling Policies**: FIFO, SJF, SRTF, Round Robin, Priority Round Robin, Preemptive Priority Round Robin, HPF, Preemptive HPF, HRRN, Multilevel Feedback (MF), Preemptive MF, Multilevel Feedback Dynamic Quantum (MFDQ), and Preemptive MFDQ.
- **3 Resource Assignment Policies**: First In First Out (FIFO), Highest Priority First (HPF), and Random.
- **Immediate Ceiling Priority Protocol (ICPP)**: Configurable priority ceiling checks, ceiling elevation, and violation/priority-inversion detection across non-preemptive resources.
- **Modern Dockable JavaFX 21 Workspace**:
  - 7 independent views: *Running Processes Graph*, *Resource Allocation Graph*, *Processes*, *Ready Queue*, *Resources*, *Terminated*, and *Statistics*.
  - Drag-and-drop tabs between quadrants, maximize/restore, minimize to taskbar, undock to floating windows, close/reopen from the *Views* menu, plus *Default Layout* and *Maximum Layout* presets.
- **24 Languages & Light/Dark Themes**: Immediate runtime switching persisted to [`config/config.xml`](config/config.xml).
- **Import & Export**: Load/save `.xml` configurations, import legacy `.fcs` files, and export formatted `.html` summaries.

---

## Requirements

- **Runtime**: Java 17 or newer (tested on OpenJDK 17, 21, and 25). JavaFX 21.0.6 dependencies are shaded into the runnable assembly JAR.
- **Build from Source**: Apache Maven 3.8+ and JDK 17+.

---

## Build, Test & Run

### Build and Run Tests

```bash
# Compile, run the JUnit 5 test suite (53 tests), and package the runnable JAR
mvn package

# Generate strict Javadoc HTML documentation (-Xdoclint:all)
mvn javadoc:javadoc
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

- **User Manual**: [`doc/user_manual/rainbow_manual_4_0_0.pdf`](doc/user_manual/rainbow_manual_4_0_0.pdf) (also accessible via **Help → Help** inside the application)
- **Developer Manual**: [`doc/developer_manual/developer_manual.md`](doc/developer_manual/developer_manual.md)
- **UML Diagrams**: [`doc/uml_class_diagrams/`](doc/uml_class_diagrams/) (Package, Data Model, Scheduler & Assignment, Simulation Engine, JavaFX UI & Docking, and Runtime Sequence)
- **Release Notes**: [`RELEASE_NOTES.md`](RELEASE_NOTES.md)

![Rainbow 4.0.0 Package Architecture](doc/uml_class_diagrams/UML_Package_Architecture.png)

---

## Background & Contributing

Rainbow originated in 2005–2006 at the Department of Pure and Applied Mathematics, University of Padua (Italy), evolving from SGPEMv1/SGPEMv2 into Rainbow, inspired by the colorful timeline bars of scheduled processes.

Contributions are welcome via GitHub issues and pull requests at [https://github.com/pdp10/rainbow](https://github.com/pdp10/rainbow). See the [Developer Manual](doc/developer_manual/developer_manual.md) for guidelines.
