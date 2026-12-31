/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 */
package org.rainbow.fx;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Pane;
import javafx.util.Duration;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.rainbow.config.RagViewMode;
import org.rainbow.config.RainbowConfig;
import org.rainbow.config.StatsDefaultTab;
import org.rainbow.config.UiSettings;
import org.rainbow.data.Configuration;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;
import org.rainbow.fx.dialogs.PreferencesDialog;
import org.rainbow.fx.dialogs.WorkloadGeneratorDialog;
import org.rainbow.fx.dock.DockWorkspace;
import org.rainbow.fx.dock.DockZoneSlot;
import org.rainbow.fx.util.FxIcons;
import org.rainbow.fx.util.I18n;
import org.rainbow.fx.views.EventLogPane;
import org.rainbow.fx.views.ResourcesGraphPane;
import org.rainbow.fx.views.RunningGraphPane;
import org.rainbow.fx.views.SimulationTables;
import org.rainbow.fx.views.StatisticsPane;
import org.rainbow.fx.views.TimelineViewMode;
import org.rainbow.io.ConfigurationFileService;
import org.rainbow.language.Language;
import org.rainbow.simulation.DiagnosticsAnalyzer;
import org.rainbow.simulation.Simulation;

/**
 * Real JavaFX scene-graph integration tests verifying {@link DockWorkspace} layout persistence,
 * {@link QuickPolicyBar}, {@link ActivityRailBuilder}, {@link I18n} tooltips, and live rendering
 * across {@link RunningGraphPane}, {@link ResourcesGraphPane}, {@link StatisticsPane},
 * {@link SimulationTables}, and {@link EventLogPane}. Automatically skipped if no graphics
 * display is available (runs under {@code xvfb-run} in headless CI).
 */
class JavaFxWorkspaceUiTest {

	private static final AtomicBoolean FX_AVAILABLE = new AtomicBoolean(false);

	@BeforeAll
	static void startJavaFxToolkitIfAvailable() {
		try {
			CountDownLatch latch = new CountDownLatch(1);
			try {
				Platform.startup(latch::countDown);
				if (latch.await(5, TimeUnit.SECONDS)) {
					FX_AVAILABLE.set(true);
				}
			} catch (IllegalStateException alreadyStarted) {
				FX_AVAILABLE.set(true);
			}
		} catch (Throwable unavailable) {
			FX_AVAILABLE.set(false);
		}
		Assumptions.assumeTrue(FX_AVAILABLE.get(),
				"Skipping JavaFX scene-graph tests: no display / toolkit available");
	}

	private static void runOnFxThread(Runnable task) throws Exception {
		CountDownLatch done = new CountDownLatch(1);
		AtomicReference<Throwable> failure = new AtomicReference<>();
		Platform.runLater(() -> {
			try {
				task.run();
			} catch (Throwable t) {
				failure.set(t);
			} finally {
				done.countDown();
			}
		});
		assertTrue(done.await(15, TimeUnit.SECONDS), "Timed out waiting for FX Application Thread");
		if (failure.get() != null) {
			throw new AssertionError("FX task failed", failure.get());
		}
	}

	@Test
	void dockWorkspaceLayoutPresetsAndPersistenceHandleValidAndInvalidFiles() throws Exception {
		Path tmpDir = Files.createTempDirectory("rainbow-dock-test-");
		Path layoutFile = tmpDir.resolve("layout.properties");
		Path corruptFile = tmpDir.resolve("stale.properties");
		Files.writeString(corruptFile, "layout.version=1\nsplit.main=not-a-number\n");

		try {
			runOnFxThread(() -> {
				DockWorkspace ws = new DockWorkspace();
				ws.registerView("running", Language::getGraphOfRunningProcesses,
						() -> FxIcons.vector("gantt", 15), new Label("Gantt"), DockZoneSlot.TOP_LEFT, true);
				ws.registerView("rag", Language::getGraphOfResourcesAssignment,
						() -> FxIcons.vector("graph", 15), new Label("RAG"), DockZoneSlot.TOP_RIGHT, true);
				ws.registerView("stats", Language::getStatistics,
						() -> FxIcons.vector("stats", 15), new Label("Stats"), DockZoneSlot.BOTTOM_LEFT, true);
				ws.registerView("log", Language::getEventLog,
						() -> FxIcons.vector("log", 15), new Label("Log"), DockZoneSlot.BOTTOM_RIGHT, false);

				assertTrue(ws.isViewOpen("running"));
				assertFalse(ws.isViewOpen("log"));

				ws.setViewOpen("log", true);
				assertTrue(ws.isViewOpen("log"));
				ws.setViewOpen("rag", false);
				assertFalse(ws.isViewOpen("rag"));

				try {
					ws.saveLayout(layoutFile);
				} catch (Exception ex) {
					throw new RuntimeException(ex);
				}
				assertTrue(Files.isRegularFile(layoutFile));

				// Restore into fresh workspace
				DockWorkspace restored = new DockWorkspace();
				restored.registerView("running", Language::getGraphOfRunningProcesses,
						() -> FxIcons.vector("gantt", 15), new Label("Gantt"), DockZoneSlot.TOP_LEFT, true);
				restored.registerView("rag", Language::getGraphOfResourcesAssignment,
						() -> FxIcons.vector("graph", 15), new Label("RAG"), DockZoneSlot.TOP_RIGHT, true);
				restored.registerView("stats", Language::getStatistics,
						() -> FxIcons.vector("stats", 15), new Label("Stats"), DockZoneSlot.BOTTOM_LEFT, true);
				restored.registerView("log", Language::getEventLog,
						() -> FxIcons.vector("log", 15), new Label("Log"), DockZoneSlot.BOTTOM_RIGHT, false);

				assertTrue(restored.loadLayout(layoutFile));
				assertTrue(restored.isViewOpen("log"));
				assertFalse(restored.isViewOpen("rag"));

				// Layout presets & unsuccessful load paths
				assertFalse(Language.getStandardLayout().isBlank());
				assertFalse(Language.getLargeScaleLayout().isBlank());
				assertFalse(Language.getTabbedLayout().isBlank());
				restored.applyStandardLayout();
				assertTrue(restored.isViewOpen("running"));
				assertTrue(restored.isViewOpen("rag"));
				assertFalse(restored.isViewOpen("log"));
				assertEquals(0.60, restored.getTopDividerPosition(), 0.01);
				restored.applyLargeScaleLayout();
				assertTrue(restored.isViewOpen("running"));
				assertTrue(restored.isViewOpen("rag"));
				assertFalse(restored.isViewOpen("log"));
				assertEquals(0.50, restored.getTopDividerPosition(), 0.01);
				assertEquals(0.64, restored.getMainDividerPosition(), 0.01);
				restored.applyTabbedLayout();
				assertTrue(restored.isViewOpen("log"));

				assertFalse(restored.loadLayout(null));
				assertFalse(restored.loadLayout(tmpDir.resolve("missing.properties")));
				assertFalse(restored.loadLayout(corruptFile));
				restored.closeFloatingWindows();
			});
		} finally {
			Files.walk(tmpDir)
					.sorted((a, b) -> b.compareTo(a))
					.map(Path::toFile)
					.forEach(File::delete);
		}
	}

	@Test
	void visualizationViewsQuickPolicyBarAndActivityRailRenderRealSingleAndSmpSimulations() throws Exception {
		ConfigurationFileService svc = new ConfigurationFileService();
		Configuration piCfg = svc.loadYaml(new File("examples/realtime-nasa_mars_pathfinder_rms_pi.yaml"));
		Configuration smpCfg = svc.loadYaml(new File("examples/freebsd-ule_smp_load_balance.yaml"));

		runOnFxThread(() -> {
			Language.setLanguage("English");
			I18n.refresh();

			// Verify I18n non-auto-hiding tooltip configuration
			Tooltip tt = I18n.tooltip(Language::getStatistics);
			assertEquals(Duration.INDEFINITE, tt.getShowDuration());
			assertEquals(Language.getStatistics(), tt.getText());

			// ActivityRailBuilder + QuickPolicyBar wiring
			Map<String, Button> viewButtons = new HashMap<>();
			List<String> toggled = new ArrayList<>();
			ActivityRailNodes rail = ActivityRailBuilder.build(
					viewButtons,
					toggled::add,
					() -> { },
					() -> { },
					() -> { },
					() -> { },
					() -> { });
			assertEquals(8, viewButtons.size());
			assertNotNull(rail.rail());
			assertNotNull(rail.policyBarButton());
			assertNotNull(rail.compareButton());
			viewButtons.get("running").fire();
			assertEquals(List.of("running"), toggled);

			AtomicReference<Configuration> activeCfg = new AtomicReference<>(piCfg);
			QuickPolicyBar policyBar = new QuickPolicyBar(activeCfg::get, activeCfg::set);
			policyBar.syncFromConfiguration(piCfg);
			policyBar.updateTooltip(piCfg, "RMS -> High");
			policyBar.setVisible(true);
			assertTrue(policyBar.getToolBar().isVisible());

			// Views wired to real single-core PI simulation
			UiSettings settings = new UiSettings();
			RunningGraphPane gantt = new RunningGraphPane();
			gantt.bindSettings(settings, () -> { });
			ResourcesGraphPane rag = new ResourcesGraphPane();
			rag.bindSettings(settings, () -> { });
			StatisticsPane statsPane = new StatisticsPane();
			SimulationTables tables = new SimulationTables();
			EventLogPane logPane = new EventLogPane();
			logPane.bindSettings(settings, () -> { });

			Simulation piSim = new Simulation(piCfg, null);
			piSim.end();
			List<State> piStates = piSim.getFullStateTrace();
			List<SimulatedProcess> piRunning = new ArrayList<>(piStates.size());
			for (State st : piStates) {
				piRunning.add(st.getRunning());
			}
			gantt.initialize(piCfg.getProcesses());
			gantt.setTotalDuration(piSim.getDuration());
			gantt.updateTimeline(piRunning);
			gantt.updateStateTimeline(piStates);
			gantt.updateStatistics(piSim.computeStatistics());
			gantt.setCurrentTick(piSim.getCurrentTick());
			gantt.setHighlightedProcess(piCfg.getProcesses().get(0).getName());
			gantt.setDarkMode(true);
			gantt.setDarkMode(false);
			gantt.setCompactMode(true);
			gantt.clearSelection();
			assertFalse(gantt.hasSelection());

			rag.initialize(piCfg.getResources(), piCfg.getProcesses());
			rag.updateState(piSim.getCurrentState());
			rag.setDarkMode(true);

			tables.initialize(piCfg.getProcesses(), piCfg.getResources());
			tables.updateState(piSim.getCurrentState());

			statsPane.updateStatistics(piSim.computeStatistics());
			statsPane.updateDiagnostics(DiagnosticsAnalyzer.analyze(
					piSim.getEffectiveConfiguration(), piStates, piSim.computeStatistics()));
			statsPane.clear();

			logPane.setFullTrace(piStates);
			logPane.highlightTick(2);
			logPane.clear();

			// Multi-core SMP simulation through RunningGraphPane
			Simulation smpSim = new Simulation(smpCfg, null);
			smpSim.end();
			List<State> smpStates = smpSim.getFullStateTrace();
			List<List<SimulatedProcess>> perTick = new ArrayList<>(smpStates.size());
			for (State st : smpStates) {
				perTick.add(st.getRunningProcesses());
			}
			gantt.initialize(smpCfg.getProcesses());
			gantt.updateMultiCoreTimeline(perTick);
			gantt.updateStateTimeline(smpStates);
			gantt.updateStatistics(smpSim.computeStatistics());
		});
	}

	@Test
	void coreViewToggleSwitchesLanesAndLocaleWithoutBoundPropertyErrors() throws Exception {
		ConfigurationFileService svc = new ConfigurationFileService();
		Configuration singleCfg = svc.loadYaml(new File("examples/realtime-nasa_mars_pathfinder_rms_pi.yaml"));
		Configuration smpCfg = svc.loadYaml(new File("examples/freebsd-ule_smp_load_balance.yaml"));

		runOnFxThread(() -> {
			try {
				Language.setLanguage("English");
				I18n.refresh();

				// Verify null-safe I18n.bind with dependencies
				I18n.bind(null, Language::getCoreLanes);
				I18n.bind(null, Language::getCoreLanes, new ToggleButton().selectedProperty());

				RunningGraphPane gantt = new RunningGraphPane();
				List<ToggleButton> modeButtons = findAllToggleButtons(gantt);
				assertEquals(3, modeButtons.size(),
						"RunningGraphPane must expose 3 explicit mode buttons (By Process, By Core, Heatmap)");
				ToggleButton procBtn = modeButtons.get(0);
				ToggleButton coreBtn = modeButtons.get(1);
				ToggleButton heatmapBtn = modeButtons.get(2);

				// Empty state: By Process is active by default; clicking active button keeps it selected
				assertTrue(procBtn.isSelected());
				assertFalse(coreBtn.isSelected());
				assertFalse(heatmapBtn.isSelected());
				assertEquals(Language.getProcessLanes(), procBtn.getText());
				assertEquals(Language.getCoreLanes(), coreBtn.getText());
				assertEquals("Heatmap", heatmapBtn.getText());
				assertDoesNotThrow(procBtn::fire);
				assertTrue(procBtn.isSelected(), "Active segmented mode button must stay selected on repeat click");

				assertDoesNotThrow(coreBtn::fire);
				assertEquals(TimelineViewMode.CORE_LANES, gantt.getViewMode());
				assertTrue(coreBtn.isSelected());
				assertFalse(procBtn.isSelected());

				assertDoesNotThrow(heatmapBtn::fire);
				assertEquals(TimelineViewMode.HEATMAP, gantt.getViewMode());
				assertTrue(heatmapBtn.isSelected());

				assertDoesNotThrow(procBtn::fire);
				assertEquals(TimelineViewMode.PROCESS_LANES, gantt.getViewMode());

				// Single-core simulation: switch across all 3 segmented modes cleanly
				Simulation singleSim = new Simulation(singleCfg, null);
				singleSim.end();
				List<State> singleStates = singleSim.getFullStateTrace();
				List<SimulatedProcess> singleRunning = new ArrayList<>(singleStates.size());
				for (State st : singleStates) {
					singleRunning.add(st.getRunning());
				}
				gantt.initialize(singleCfg.getProcesses());
				gantt.setTotalDuration(singleSim.getDuration());
				gantt.updateTimeline(singleRunning);
				gantt.updateStateTimeline(singleStates);
				assertDoesNotThrow(coreBtn::fire);
				assertTrue(coreBtn.isSelected());
				assertDoesNotThrow(heatmapBtn::fire);
				assertTrue(heatmapBtn.isSelected());
				assertDoesNotThrow(procBtn::fire);
				assertTrue(procBtn.isSelected());

				// SMP multi-core simulation: switch modes and verify live Italian localization
				Simulation smpSim = new Simulation(smpCfg, null);
				smpSim.end();
				List<State> smpStates = smpSim.getFullStateTrace();
				List<List<SimulatedProcess>> perTick = new ArrayList<>(smpStates.size());
				for (State st : smpStates) {
					perTick.add(st.getRunningProcesses());
				}
				gantt.initialize(smpCfg.getProcesses());
				gantt.setTotalDuration(smpSim.getDuration());
				gantt.updateMultiCoreTimeline(perTick);
				gantt.updateStateTimeline(smpStates);
				assertDoesNotThrow(coreBtn::fire);
				assertTrue(coreBtn.isSelected());
				assertEquals(Language.getProcessLanes(), procBtn.getText());
				assertEquals(Language.getCoreLanes(), coreBtn.getText());

				Language.setLanguage("Italian");
				I18n.refresh();
				assertEquals(Language.getProcessLanes(), procBtn.getText());
				assertEquals(Language.getCoreLanes(), coreBtn.getText());

				assertDoesNotThrow(procBtn::fire);
				assertTrue(procBtn.isSelected());
				assertEquals(TimelineViewMode.PROCESS_LANES, gantt.getViewMode());

				// StatisticsPane default tab behavior: Auto (Insights on Alerts), Summary, Insights
				StatisticsPane sp = new StatisticsPane();
				UiSettings spSettings = new UiSettings();
				spSettings.setStatsDefaultTab(StatsDefaultTab.AUTO_ON_ALERTS);
				sp.bindSettings(spSettings, () -> { });
				sp.updateDiagnostics(List.of(new org.rainbow.simulation.DiagnosticFinding(
						org.rainbow.simulation.DiagnosticSeverity.INFO, "OK", "Clean", "All clear", "None", 0)));
				assertFalse(sp.isInsightsTabSelected(), "Clean run under AUTO_ON_ALERTS must show Summary");
				sp.updateDiagnostics(List.of(new org.rainbow.simulation.DiagnosticFinding(
						org.rainbow.simulation.DiagnosticSeverity.CRITICAL, "DLK", "Deadlock", "Cycle", "Fix", 5)));
				assertTrue(sp.isInsightsTabSelected(), "Warning/Critical run under AUTO_ON_ALERTS must show Insights");

				sp.clear();
				spSettings.setStatsDefaultTab(StatsDefaultTab.SUMMARY);
				sp.bindSettings(spSettings, () -> { });
				sp.updateDiagnostics(List.of(new org.rainbow.simulation.DiagnosticFinding(
						org.rainbow.simulation.DiagnosticSeverity.CRITICAL, "DLK", "Deadlock", "Cycle", "Fix", 5)));
				assertFalse(sp.isInsightsTabSelected(), "SUMMARY strategy must stay on Summary even with alerts");

				sp.clear();
				spSettings.setStatsDefaultTab(StatsDefaultTab.INSIGHTS);
				sp.bindSettings(spSettings, () -> { });
				sp.updateDiagnostics(List.of(new org.rainbow.simulation.DiagnosticFinding(
						org.rainbow.simulation.DiagnosticSeverity.INFO, "OK", "Clean", "All clear", "None", 0)));
				assertTrue(sp.isInsightsTabSelected(), "INSIGHTS strategy must open Insights even on clean runs");
			} finally {
				Language.setLanguage("English");
				I18n.refresh();
			}
		});
	}

	@Test
	void heavyLoadViewsRenderCompressedLongHorizonAndManyResourcesResponsively() throws Exception {
		ConfigurationFileService svc = new ConfigurationFileService();
		Configuration batchCfg = svc.loadYaml(new File("examples/perf-750k_ticks_long_horizon_batch_server.yaml"));
		Configuration rwCfg = svc.loadYaml(new File("examples/perf-500_processes_2000_resources_rw_locks.yaml"));

		runOnFxThread(() -> {
			// 1. 750k+ tick trace compresses in EventLogPane & supports O(log N) summary/highlight
			Simulation batchSim = new Simulation(batchCfg, null);
			batchSim.end();
			List<State> expanded = batchSim.getFullStateTrace();
			assertTrue(expanded.size() > 750_000);

			EventLogPane eventLog = new EventLogPane();
			eventLog.setFullTrace(expanded);
			String summaryMid = eventLog.getEventSummaryForTick(250_000, expanded.get(249_999));
			assertNotNull(summaryMid);
			assertFalse(summaryMid.isBlank());
			assertDoesNotThrow(() -> eventLog.highlightTick(250_000));

			StatisticsPane statsPane = new StatisticsPane();
			statsPane.updateStatistics(batchSim.computeStatistics());
			statsPane.updatePriorityHistory(batchSim.getEffectiveConfiguration().getProcesses(), expanded);

			// 2. 500 processes x 200 resources auto-enables Heatmap mode and renders cleanly in both themes
			Simulation rwSim = new Simulation(rwCfg, null);
			rwSim.end();
			RunningGraphPane gantt = new RunningGraphPane();
			gantt.initialize(rwSim.getEffectiveConfiguration().getProcesses());
			gantt.setTotalDuration(rwSim.getDuration());
			gantt.updateStateTimeline(rwSim.getFullStateTrace());
			assertEquals(TimelineViewMode.HEATMAP, gantt.getViewMode(),
					"500-process trace should auto-enable Heatmap mode");
			gantt.setDarkMode(true);
			gantt.setDarkMode(false);
			int[] soughtTick = { -1 };
			gantt.setOnTickClicked(t -> soughtTick[0] = t);
			int drillStart = Math.min(100, Math.max(0, rwSim.getDuration() - 20));
			int drillEnd = Math.min(rwSim.getDuration(), drillStart + 25);
			gantt.drillDownToWindow(drillStart, drillEnd);
			assertNotEquals(TimelineViewMode.HEATMAP, gantt.getViewMode(),
					"Drilling down from Heatmap must switch into Gantt lanes");
			assertTrue(gantt.hasSelection(),
					"Drilling down must highlight the drilled bucket window");
			assertEquals(drillEnd, soughtTick[0],
					"Drilling down must advance through bucket endTick so the drilled window is rendered");
			assertTrue(gantt.getHorizontalScrollValue() > 0.0,
					"Drilling/scrolling to tick 100 must advance the X-axis scroll offset");
			RunningGraphPane paired = new RunningGraphPane();
			paired.initialize(rwSim.getEffectiveConfiguration().getProcesses());
			paired.setTotalDuration(rwSim.getDuration());
			paired.updateStateTimeline(rwSim.getFullStateTrace());
			paired.setViewMode(TimelineViewMode.CORE_LANES);
			paired.setHorizontalScrollValue(gantt.getHorizontalScrollValue());
			assertEquals(gantt.getHorizontalScrollValue(), paired.getHorizontalScrollValue(), 1.0);
			// Unsuccessful/boundary drill-down inputs clamp safely without throwing
			assertDoesNotThrow(() -> gantt.drillDownToWindow(-50, -10));
			gantt.setViewMode(TimelineViewMode.PROCESS_LANES);
			assertEquals(TimelineViewMode.PROCESS_LANES, gantt.getViewMode());
			// Manually selecting Heatmap or Core Lanes must persist across tick-0 playback resets
			gantt.setConfiguredCores(rwSim.getEffectiveConfiguration().getCpuCores());
			gantt.setFullStateTrace(rwSim.getFullStateTrace());
			gantt.setViewMode(TimelineViewMode.HEATMAP);
			gantt.resetPlayback();
			assertEquals(TimelineViewMode.HEATMAP, gantt.getViewMode(),
					"Resetting playback to tick 0 must preserve manual Heatmap selection");
			gantt.setViewMode(TimelineViewMode.CORE_LANES);
			gantt.resetPlayback();
			assertEquals(TimelineViewMode.CORE_LANES, gantt.getViewMode(),
					"Resetting playback to tick 0 must preserve manual Core Lanes selection");

			ResourcesGraphPane rag = new ResourcesGraphPane();
			rag.initialize(rwSim.getEffectiveConfiguration().getResources(),
					rwSim.getEffectiveConfiguration().getProcesses());
			assertEquals(RagViewMode.PROFILER, rag.getActiveViewMode(),
					"2,000-resource trace should auto-enable Profiler mode");
			assertTrue(rag.getProfilerColumnTitles().contains("Trace Status"),
					"Profiler status column must be labeled 'Trace Status'");
			rag.updateStateTimeline(rwSim.getFullStateTrace());
			rag.updateState(rwSim.getFullStateTrace().get(Math.min(20, rwSim.getDuration() - 1)));
			rag.setActiveViewMode(RagViewMode.CARDS);
			assertEquals(RagViewMode.CARDS, rag.getActiveViewMode());
			rag.setActiveViewMode(RagViewMode.GRAPH);
			assertEquals(RagViewMode.GRAPH, rag.getActiveViewMode());
			rag.setActiveViewMode(RagViewMode.PROFILER);
			assertEquals(RagViewMode.PROFILER, rag.getActiveViewMode());

			// 3. Two-tab WorkloadGeneratorDialog generates both curated presets and statistical distributions
			WorkloadGeneratorDialog genDlg = new WorkloadGeneratorDialog(null);
			assertNotNull(genDlg.getPreviewConfiguration());
			assertTrue(genDlg.getPreviewConfiguration().getProcesses().size() >= 3);
			genDlg.selectStatisticalDistributionsTab();
			Configuration distCfg = genDlg.getPreviewConfiguration();
			assertNotNull(distCfg);
			assertEquals(24, distCfg.getProcesses().size());
			assertTrue(distCfg.getTitle().contains("Statistical Workload"));

			// 4. WorkspaceMenuHelper builds the Examples submenu with Browse Examples... at top
			AtomicBoolean browseInvoked = new AtomicBoolean(false);
			javafx.scene.control.Menu examplesMenu = WorkspaceMenuHelper.buildExamplesMenu(
					() -> browseInvoked.set(true), f -> { });
			assertEquals("Examples", examplesMenu.getText());
			assertFalse(examplesMenu.getItems().isEmpty());
			assertEquals("Browse Examples...", examplesMenu.getItems().get(0).getText());
			examplesMenu.getItems().get(0).fire();
			assertTrue(browseInvoked.get());

			// 5. PreferencesDialog constructs and persists unified config cleanly to an isolated path
			try {
				Path prefTmp = Files.createTempDirectory("rainbow-pref-ui-");
				Path prefFile = prefTmp.resolve("config.yaml");
				try {
					RainbowConfig.setUserConfigPathOverride(prefFile);
					PreferencesDialog prefDlg = new PreferencesDialog(null);
					assertNull(prefDlg.applyAndPersist());
					assertTrue(Files.isRegularFile(prefFile));
				} finally {
					RainbowConfig.setUserConfigPathOverride(null);
					RainbowConfig.setRainbowConfig();
					Files.deleteIfExists(prefFile);
					Files.deleteIfExists(prefTmp);
				}
			} catch (Exception ex) {
				throw new RuntimeException(ex);
			}
		});
	}

	private static List<ToggleButton> findAllToggleButtons(Node root) {
		List<ToggleButton> found = new ArrayList<>();
		collectToggleButtons(root, found);
		return found;
	}

	private static void collectToggleButtons(Node root, List<ToggleButton> out) {
		if (root instanceof ToggleButton tb) {
			out.add(tb);
		}
		if (root instanceof Pane pane) {
			for (Node child : pane.getChildren()) {
				collectToggleButtons(child, out);
			}
		}
	}
}
