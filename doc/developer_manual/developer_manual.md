# Rainbow 4.0.0 Developer Manual

- **Author:** Piero Dalle Pezze
- **License:** GNU General Public License v2 (`LICENSE.txt`)
- **Repository:** [https://github.com/pdp10/rainbow](https://github.com/pdp10/rainbow)

---

## 1. Overview

This guide is intended for contributors maintaining or extending **Rainbow 4.0.0**.

---

## 2. Development Requirements

- **Git** 2.x
- **JDK 17+** (CI verifies Java **17**, **21**, and **25**)
- **Apache Maven 3.8+** (automatically resolves JavaFX 21.0.6 and JUnit 5.11.4 dependencies)

---

## 3. Clone, Build, Test & Document

```bash
# Clone the repository
git clone https://github.com/pdp10/rainbow.git
cd rainbow

# Compile and run all JUnit 5 unit tests (headless)
mvn test

# Build the self-contained runnable assembly JAR (target/rainbow-4.0.0-jar-with-dependencies.jar)
mvn package

# Generate and validate strict Javadocs (-Xdoclint:all)
mvn javadoc:javadoc

# Launch Rainbow
./rainbow.sh      # Linux / macOS
rainbow.bat       # Windows
```

---

## 4. Continuous Integration & Releases

Rainbow uses **GitHub Actions**:

- **`.github/workflows/ci.yml`**: Builds with Maven and runs the JUnit 5 suite across JDK 17, 21, and 25 on pushes and pull requests, then verifies packaging and headless GUI startup via `xvfb-run`.
- **`.github/workflows/release.yml`**: On pushed version tags matching `v*`, packages `.tar.gz` and `.zip` distributions and attaches them to the GitHub Release.

---

## 5. Package Architecture & UML Diagrams

| Package | Responsibility |
| --- | --- |
| `org.rainbow.main` | Entry point (`Rainbow`) delegating startup to `RainbowFXApp`. |
| `org.rainbow.config` | Global system limits/defaults (`RainbowConfig`) and validator (`InputControl`). |
| `org.rainbow.data` | Domain entities (`SimulatedProcess`, `PCB`, `Resource`, `Access`, `Request`, `Configuration`, `RandomConfigurationGenerator`). |
| `org.rainbow.scheduler` | Discrete-event engines (`Scheduler`, `RainbowScheduler`, `RainbowICPPScheduler`) and CPU scheduling policies. |
| `org.rainbow.scheduler.assignment` | Resource blocked-queue assignment policies (`FIFOAssign`, `HPFAssign`, `RandomAssign`). |
| `org.rainbow.simulation` | UI-independent timeline engine (`Evolution`, `Simulation`, `SimulationListener`, `State`, `Statistics`, `ProcessStatistics`). |
| `org.rainbow.io` | XML load/save, HTML export, and legacy `.fcs` import (`ConfigurationFileService`). |
| `org.rainbow.language` | Multi-language XML bundle loader and accessors (`Language`) supporting 24 languages. |
| `org.rainbow.fx` | Primary JavaFX 21 application window (`RainbowFXApp`), icon loader (`FxIcons`), color palette, and Light/Dark CSS themes. |
| `org.rainbow.fx.dock` | Pure-JavaFX 4-quadrant dockable workspace (`DockWorkspace`, `DockZone`, `DockableView`). |
| `org.rainbow.fx.views` | Visualization views (`RunningGraphPane`, `ResourcesGraphPane`, `SimulationTables`, `StatisticsPane`). |
| `org.rainbow.fx.dialogs` | Modal JavaFX dialogs (`ConfigurationDialog`, `SummaryDialog`, `AboutDialog`). |

All UML diagrams (and their Graphviz `.dot` sources under [`doc/uml_class_diagrams/src/`](../uml_class_diagrams/src/)) reflect the Rainbow 4.0.0 codebase:

### 5.1 Package Architecture
![Rainbow 4.0.0 Package Architecture](../uml_class_diagrams/UML_Package_Architecture.png)

### 5.2 Domain Data Model (`org.rainbow.data`)
![Rainbow Data Model Class Diagram](../uml_class_diagrams/UML_Data_Model.png)

### 5.3 Scheduler & Assignment Policies (`org.rainbow.scheduler.*`)
![Scheduler and Assignment Policies Class Diagram](../uml_class_diagrams/UML_Scheduler_And_Assignment.png)

### 5.4 Simulation Engine & Support Services (`org.rainbow.simulation`, `io`, `config`, `language`)
![Simulation Engine and Support Services Class Diagram](../uml_class_diagrams/UML_Simulation_And_Support.png)

### 5.5 JavaFX 21 UI & Dockable Workspace (`org.rainbow.fx.*`)
![JavaFX 21 UI and Docking Class Diagram](../uml_class_diagrams/UML_JavaFX_UI_And_Docking.png)

### 5.6 Runtime Simulation Sequence
![Simulation Execution and UI Update Sequence](../uml_class_diagrams/UML_Simulation_Sequence.png)

---

## 6. Contribution Workflow

1. Create a focused branch off the target integration branch (`feature/<topic>`, `bugfix/<topic>`, or `hotfix/<topic>`).
2. Add or update JUnit 5 tests in `src/test/java/` covering new behavior or bug fixes.
3. Ensure `mvn test` and `mvn javadoc:javadoc` (with `-Xdoclint:all`) pass without warnings or errors.
4. Open a Pull Request describing the motivation, architectural changes, and verification steps.
