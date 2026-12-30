/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */
package org.rainbow.fx.dialogs;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.SplitPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.rainbow.data.ConcurrencyProtocol;
import org.rainbow.data.Configuration;
import org.rainbow.data.NoPreemptiveResource;
import org.rainbow.data.Resource;
import org.rainbow.data.SchedulingClass;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.simulation.WorkloadGenerator;
import org.rainbow.simulation.WorkloadGenerator.Preset;

/**
 * Interactive Guided OS Labs companion window providing hands-on teaching case studies
 * (FCFS Convoy Effect, Mars Pathfinder Priority Inversion &amp; ICPP, Liu–Layland RMS vs. EDF,
 * Circular Deadlock Diagnosis, and AI Prefill+Decode Serving). Each lab lets learners load
 * a baseline scenario directly into the main workspace, predict the behavior, reveal the
 * explanation, and apply the architectural fix with one click.
 */
public class GuidedLabsDialog extends Stage {

	private record LabLesson(
			String title,
			String subtitle,
			String objective,
			String predictionPrompt,
			String answerExplanation,
			String baselineLabel,
			Supplier<Configuration> baselineFactory,
			String remedyLabel,
			Supplier<Configuration> remedyFactory,
			String takeaway) {
	}

	private final List<LabLesson> lessons;
	private final Consumer<Configuration> loader;
	private final Label titleLbl = new Label();
	private final Label subtitleLbl = new Label();
	private final Label objectiveLbl = new Label();
	private final Label questionLbl = new Label();
	private final Label answerLbl = new Label();
	private final Label takeawayLbl = new Label();
	private final Button btnBaseline = new Button();
	private final Button btnReveal = new Button("Reveal Answer");
	private final Button btnRemedy = new Button();
	private LabLesson activeLesson;

	/**
	 * Opens a non-modal Guided OS Labs teaching window linked to the main Rainbow workspace.
	 *
	 * @param owner  parent application stage (used for stylesheet inheritance)
	 * @param loader callback that loads and runs a generated {@link Configuration} in the main workspace
	 */
	public GuidedLabsDialog(Window owner, Consumer<Configuration> loader) {
		this.loader = loader;
		this.lessons = buildLessons();

		initOwner(owner);
		setTitle("Rainbow Guided OS Labs");
		setMinWidth(780);
		setMinHeight(540);

		ListView<LabLesson> labList = new ListView<LabLesson>();
		labList.getItems().setAll(lessons);
		labList.setCellFactory(lv -> new ListCell<LabLesson>() {
			@Override
			protected void updateItem(LabLesson item, boolean empty) {
				super.updateItem(item, empty);
				if (empty || item == null) {
					setText(null);
				} else {
					setText(item.title());
					setWrapText(true);
				}
			}
		});
		labList.setPrefWidth(250);
		labList.setMinWidth(210);

		titleLbl.setStyle("-fx-font-size: 18px; -fx-font-weight: bold;");
		titleLbl.setWrapText(true);
		subtitleLbl.setStyle("-fx-opacity: 0.78; -fx-font-size: 12.5px;");
		subtitleLbl.setWrapText(true);

		Label hObj = sectionHeader("1. Learning Objective");
		objectiveLbl.setWrapText(true);

		Label hStep1 = sectionHeader("2. Run Baseline & Predict");
		questionLbl.setWrapText(true);
		btnBaseline.getStyleClass().add("accent-button");
		btnBaseline.setOnAction(e -> {
			if (activeLesson != null && this.loader != null) {
				this.loader.accept(activeLesson.baselineFactory().get());
			}
		});

		btnReveal.setOnAction(e -> {
			boolean show = !answerLbl.isVisible();
			answerLbl.setVisible(show);
			answerLbl.setManaged(show);
			btnReveal.setText(show ? "Hide Answer" : "Reveal Answer");
		});
		answerLbl.setWrapText(true);
		answerLbl.getStyleClass().add("help-callout");
		answerLbl.setVisible(false);
		answerLbl.setManaged(false);

		Label hStep2 = sectionHeader("3. Apply Remedy & Compare");
		btnRemedy.setOnAction(e -> {
			if (activeLesson != null && this.loader != null) {
				this.loader.accept(activeLesson.remedyFactory().get());
			}
		});

		Label hTakeaway = sectionHeader("4. Key Systems Takeaway");
		takeawayLbl.setWrapText(true);
		takeawayLbl.setStyle("-fx-font-weight: bold;");

		HBox step1Actions = new HBox(10, btnBaseline, btnReveal);
		step1Actions.setAlignment(Pos.CENTER_LEFT);

		VBox detailBox = new VBox(10,
				titleLbl, subtitleLbl, new Separator(),
				hObj, objectiveLbl,
				hStep1, questionLbl, step1Actions, answerLbl,
				hStep2, btnRemedy,
				new Separator(), hTakeaway, takeawayLbl);
		detailBox.setPadding(new Insets(16, 20, 20, 20));
		detailBox.setFillWidth(true);

		ScrollPane detailScroll = new ScrollPane(detailBox);
		detailScroll.setFitToWidth(true);

		SplitPane split = new SplitPane(labList, detailScroll);
		split.setDividerPositions(0.31);
		VBox.setVgrow(split, Priority.ALWAYS);

		Button closeBtn = new Button("Close");
		closeBtn.setOnAction(e -> close());
		Region spacer = new Region();
		HBox.setHgrow(spacer, Priority.ALWAYS);
		Label hint = new Label("Tip: Keep this window open alongside Rainbow — each step loads straight into the live workspace.");
		hint.setStyle("-fx-opacity: 0.72; -fx-font-size: 11.5px;");
		HBox footer = new HBox(10, hint, spacer, closeBtn);
		footer.setAlignment(Pos.CENTER_LEFT);
		footer.setPadding(new Insets(8, 12, 10, 12));

		VBox root = new VBox(split, footer);
		Scene scene = new Scene(root, 860, 580);
		if (owner != null && owner.getScene() != null) {
			scene.getStylesheets().addAll(owner.getScene().getStylesheets());
		}
		setScene(scene);

		labList.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> selectLesson(n));
		labList.getSelectionModel().selectFirst();
	}

	private static Label sectionHeader(String text) {
		Label lbl = new Label(text);
		lbl.setStyle("-fx-font-weight: bold; -fx-font-size: 13.5px; -fx-padding: 6 0 0 0;");
		return lbl;
	}

	private void selectLesson(LabLesson lesson) {
		if (lesson == null) {
			return;
		}
		activeLesson = lesson;
		titleLbl.setText(lesson.title());
		subtitleLbl.setText(lesson.subtitle());
		objectiveLbl.setText(lesson.objective());
		questionLbl.setText(lesson.predictionPrompt());
		answerLbl.setText(lesson.answerExplanation());
		answerLbl.setVisible(false);
		answerLbl.setManaged(false);
		btnReveal.setText("Reveal Answer");
		btnBaseline.setText(lesson.baselineLabel());
		btnRemedy.setText(lesson.remedyLabel());
		takeawayLbl.setText(lesson.takeaway());
	}

	private static List<LabLesson> buildLessons() {
		List<LabLesson> list = new ArrayList<LabLesson>();

		// Lab 1: FCFS Convoy Effect
		list.add(new LabLesson(
				"Lab 1: The FCFS Convoy Effect",
				"Classic OS Scheduling  •  Non-preemptive vs. Fair / Preemptive",
				"Observe how a single long CPU-bound job at t=0 stalls short interactive requests behind it under non-preemptive FCFS, inflating average waiting time and P95 slowdown.",
				"Prediction: Load the baseline FCFS workload and run to completion. Open Statistics -> Time Breakdown and Insights. Which processes suffer the highest Ready Wait slowdown, and why?",
				"Under FCFS, Batch1 holds the CPU uninterrupted until completion while short interactive UI tasks pile up in the Ready Queue (gray bands on the Execution timeline). Statistics -> Insights flags a Convoy Effect warning with >5x stretch.",
				"Load Baseline (FCFS Convoy)",
				() -> WorkloadGenerator.generate(Preset.MIXED_INTERACTIVE_BATCH, 42, 6, 1, 0.8),
				"Apply Fix (Switch to Linux EEVDF)",
				() -> {
					Configuration cfg = WorkloadGenerator.generate(Preset.MIXED_INTERACTIVE_BATCH, 42, 6, 1, 0.8);
					cfg.setSchedulingPolicy("Linux EEVDF");
					cfg.setTitle("Lab 1 Remedy: Linux EEVDF");
					return cfg;
				},
				"Preemptive fair schedulers (Linux EEVDF, Round Robin, SRTF) bound tail response latency by slicing long CPU bursts before short interactive tasks starve."));

		// Lab 2: Mars Pathfinder Priority Inversion
		list.add(new LabLesson(
				"Lab 2: Mars Pathfinder Priority Inversion",
				"Concurrency & Lock Protocols  •  None vs. ICPP",
				"Reproduce the classic 1997 Mars Pathfinder bug where a low-priority mutex holder is preempted by medium-priority CPU work while a high-priority real-time task blocks — then eliminate it using Immediate Ceiling Priority Protocol (ICPP).",
				"Prediction: Load the Priority Inversion baseline (Lock Protocol = None) and run to completion. Check Statistics -> Insights and watch HighTask's amber Blocked Wait band. Why does MedCPU run ahead of HighTask?",
				"LowTask acquires SharedBus at t=0, then MedCPU preempts LowTask because MedCPU has higher base priority than LowTask. HighTask cannot acquire SharedBus until LowTask finishes, causing unbounded priority inversion and a deadline miss on HighTask.",
				"Load Baseline (No Lock Protocol)",
				() -> WorkloadGenerator.generate(Preset.PRIORITY_INVERSION, 7, 4, 1, 0.8),
				"Apply Fix (Enable ICPP Ceiling Protocol)",
				() -> {
					Configuration cfg = WorkloadGenerator.generate(Preset.PRIORITY_INVERSION, 7, 4, 1, 0.8);
					cfg.setConcurrencyProtocol(ConcurrencyProtocol.ICPP);
					cfg.setTitle("Lab 2 Remedy: ICPP Priority Ceiling");
					return cfg;
				},
				"ICPP immediately elevates a lock holder to the resource's ceiling priority, preventing medium-priority preemption and guaranteeing bounded blocking without deadlock."));

		// Lab 3: Breaking Liu-Layland RMS with EDF
		list.add(new LabLesson(
				"Lab 3: Breaking RMS with EDF",
				"Real-Time Systems  •  Liu-Layland Bound (0.78) vs. Dynamic EDF (1.00)",
				"Construct a 3-task real-time workload whose CPU utilization (~0.88) exceeds the Liu-Layland Rate Monotonic bound (~0.78) yet remains below 1.00, demonstrating EDF's optimality on a single core.",
				"Prediction: Load the baseline under Rate Monotonic (RMS). Does RMS meet all deadlines? Inspect Statistics -> Insights for the Liu-Layland utilization calculation.",
				"Static-priority RMS cannot guarantee schedulability above n(2^(1/n)-1) ≈ 0.78 for 3 tasks. Under EDF, dynamic urgency scheduling achieves 100% deadline compliance up to U = 1.00 on a uniprocessor.",
				"Load Baseline (RMS at U ≈ 0.88)",
				() -> buildRmsVsEdfLabConfig("Rate Monotonic (RMS)"),
				"Apply Fix (Switch to EDF)",
				() -> buildRmsVsEdfLabConfig("Earliest Deadline First (EDF)"),
				"On a single processor, EDF is optimal among preemptive schedulers: if any feasible schedule exists (U <= 1.0), EDF finds it."));

		// Lab 4: Circular Resource Deadlock
		list.add(new LabLesson(
				"Lab 4: Diagnosing a Resource Deadlock",
				"Deadlock Detection  •  Wait-For Cycle vs. Lock Ordering",
				"Trigger a 3-process circular wait deadlock, trace the exact wait-for cycle in Resource assignment Cards and Insights, and then eliminate the deadlock by enforcing a global lock acquisition order.",
				"Prediction: Run the circular deadlock baseline to completion. Open Resource assignment (Cards) and Statistics -> Insights. What is the exact circular wait chain?",
				"Worker1 holds Lock1 waiting for Lock2 -> Worker2 holds Lock2 waiting for Lock3 -> Worker3 holds Lock3 waiting for Lock1. Because Coffman's 4th condition (Circular Wait) holds, all three freeze permanently.",
				"Load Baseline (3-Way Circular Deadlock)",
				() -> WorkloadGenerator.generate(Preset.DEADLOCK_CYCLE, 11, 3, 1, 0.8),
				"Apply Fix (Enforce Strict Lock Ordering)",
				GuidedLabsDialog::buildOrderedLocksFix,
				"Breaking Circular Wait via a strict global lock hierarchy (always acquire Lock1 before Lock2 before Lock3) provably prevents deadlock without runtime rollback."));

		// Lab 5: AI Serving Prefill vs Decode
		list.add(new LabLesson(
				"Lab 5: AI Serving — Prefill vs. Decode",
				"AI / GPU Cluster Scheduling  •  FCFS vs. AI Prefill-Decode",
				"Compare naive FCFS against disaggregated AI Prefill-Decode scheduling when heavy LLM prompt Prefill jobs arrive alongside latency-sensitive autoregressive Decode token steps.",
				"Prediction: Run the AI serving workload under FCFS first, then inspect P95 Response Time and Time Breakdown. How does AI Prefill-Decode change Decode latency?",
				"Under FCFS, long Prefill jobs monopolize GPU slots and cause head-of-line blocking for Decode steps. AI Prefill-Decode prioritizes latency-critical Decode phases so Time-Between-Tokens stays crisp while Prefill fills remaining capacity.",
				"Load Baseline (FCFS on AI Serving)",
				() -> {
					Configuration cfg = WorkloadGenerator.generate(Preset.AI_PREFILL_DECODE, 99, 7, 2, 0.8);
					cfg.setSchedulingPolicy("First Come First Served");
					cfg.setTitle("Lab 5 Baseline: FCFS on AI Prefill+Decode");
					return cfg;
				},
				"Apply Fix (Switch to AI Prefill-Decode)",
				() -> WorkloadGenerator.generate(Preset.AI_PREFILL_DECODE, 99, 7, 2, 0.8),
				"Separating compute-bound Prefill from memory/latency-bound Decode dramatically lowers tail token latency (P95) in modern LLM serving stacks."));

		return list;
	}

	private static Configuration buildRmsVsEdfLabConfig(String policy) {
		ArrayList<SimulatedProcess> procs = new ArrayList<SimulatedProcess>();
		SimulatedProcess t1 = new SimulatedProcess("Sensor_A", 0, 2, 20);
		t1.setRelativeDeadline(5);
		t1.setSchedulingClass(SchedulingClass.DEADLINE);

		SimulatedProcess t2 = new SimulatedProcess("Control_B", 0, 2, 15);
		t2.setRelativeDeadline(7);
		t2.setSchedulingClass(SchedulingClass.DEADLINE);

		SimulatedProcess t3 = new SimulatedProcess("Telemetry_C", 0, 2, 10);
		t3.setRelativeDeadline(8);
		t3.setSchedulingClass(SchedulingClass.DEADLINE);

		SimulatedProcess t1b = new SimulatedProcess("Sensor_A2", 5, 2, 20);
		t1b.setRelativeDeadline(5);
		t1b.setSchedulingClass(SchedulingClass.DEADLINE);

		procs.add(t1);
		procs.add(t2);
		procs.add(t3);
		procs.add(t1b);

		Configuration cfg = new Configuration(
				"First In First Out", policy, procs, new ArrayList<Resource>(), 1);
		cfg.setTitle("Lab 3: " + policy + " (High Utilization Real-Time)");
		cfg.setCategory("Real-Time");
		return cfg;
	}

	private static Configuration buildOrderedLocksFix() {
		ArrayList<Resource> resources = new ArrayList<Resource>();
		NoPreemptiveResource r1 = new NoPreemptiveResource("Lock1", 1, 10);
		NoPreemptiveResource r2 = new NoPreemptiveResource("Lock2", 1, 10);
		NoPreemptiveResource r3 = new NoPreemptiveResource("Lock3", 1, 10);
		resources.add(r1);
		resources.add(r2);
		resources.add(r3);

		ArrayList<SimulatedProcess> procs = new ArrayList<SimulatedProcess>();
		SimulatedProcess w1 = new SimulatedProcess("Worker1", 0, 5, 5);
		w1.addNewAccessRequest(r1, 0, 5);
		w1.addNewAccessRequest(r2, 1, 3);

		SimulatedProcess w2 = new SimulatedProcess("Worker2", 0, 5, 5);
		w2.addNewAccessRequest(r2, 0, 5);
		w2.addNewAccessRequest(r3, 1, 3);

		// Fixed: Worker3 acquires Lock1 BEFORE Lock3 (strict global order Lock1 < Lock2 < Lock3)
		SimulatedProcess w3 = new SimulatedProcess("Worker3", 0, 5, 5);
		w3.addNewAccessRequest(r1, 0, 5);
		w3.addNewAccessRequest(r3, 1, 3);

		procs.add(w1);
		procs.add(w2);
		procs.add(w3);

		Configuration cfg = new Configuration(
				"First In First Out", "Round Robin", procs, resources, 1);
		cfg.setTitle("Lab 4 Remedy: Strict Global Lock Ordering (Lock1 < Lock2 < Lock3)");
		cfg.setCategory("Concurrency");
		return cfg;
	}
}
