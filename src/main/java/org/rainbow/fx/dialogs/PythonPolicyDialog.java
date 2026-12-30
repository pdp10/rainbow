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

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import org.rainbow.language.Language;

/**
 * Interactive editor dialog allowing users to author, load, save, and apply custom
 * Python 3 CPU scheduling policies directly inside Rainbow's desktop workspace.
 */
public final class PythonPolicyDialog extends Dialog<PythonPolicyDialog.PythonPolicySpec> {

	/**
	 * Immutable specification returned when the user applies a custom Python policy.
	 *
	 * @param label  friendly policy name or filename
	 * @param source Python 3 policy source code
	 */
	public record PythonPolicySpec(String label, String source) {
	}

	private static final Map<String, String> TEMPLATES = buildTemplates();

	private final TextArea codeArea = new TextArea();
	private String currentLabel;

	/**
	 * Creates a dialog for editing or loading a custom Python scheduling policy.
	 *
	 * @param owner         parent window
	 * @param initialLabel  currently attached policy label (may be empty)
	 * @param initialSource currently attached Python source code (uses default template if empty)
	 */
	public PythonPolicyDialog(Window owner, String initialLabel, String initialSource) {
		initOwner(owner);
		setTitle(Language.getPythonPolicy());
		setResizable(true);
		getDialogPane().setPrefSize(760, 540);

		this.currentLabel = (initialLabel != null && !initialLabel.isBlank())
				? initialLabel
				: "Stride Scheduling";

		ComboBox<String> templateCombo = new ComboBox<String>();
		templateCombo.getItems().setAll(TEMPLATES.keySet());
		templateCombo.setValue("Stride Scheduling");
		templateCombo.setOnAction(e -> {
			String key = templateCombo.getValue();
			if (key != null && TEMPLATES.containsKey(key)) {
				currentLabel = key;
				codeArea.setText(TEMPLATES.get(key));
			}
		});

		Button loadBtn = new Button("Load .py...");
		loadBtn.setOnAction(e -> loadScriptFile());
		Button saveBtn = new Button("Save .py...");
		saveBtn.setOnAction(e -> saveScriptFile());

		HBox topBar = new HBox(8, new Label("Template:"), templateCombo, loadBtn, saveBtn);
		topBar.setAlignment(Pos.CENTER_LEFT);

		Label hint = new Label(
				"Define select_next(ready, tick, context) -> index | name | (choice, note). "
						+ "Optional hooks: should_preempt(candidate, running, tick, context), "
						+ "time_slice(running, default_slice, tick, context), policy_name().");
		hint.setWrapText(true);
		hint.setStyle("-fx-font-size: 11px; -fx-opacity: 0.85;");

		codeArea.setStyle("-fx-font-family: 'JetBrains Mono', 'Fira Code', 'Consolas', 'Monospaced'; -fx-font-size: 12px;");
		codeArea.setText((initialSource != null && !initialSource.isBlank())
				? initialSource
				: TEMPLATES.get("Stride Scheduling"));
		VBox.setVgrow(codeArea, Priority.ALWAYS);

		VBox topSection = new VBox(6, topBar, hint);
		BorderPane content = new BorderPane(codeArea);
		content.setTop(topSection);
		BorderPane.setMargin(topSection, new Insets(0, 0, 8, 0));
		content.setPadding(new Insets(10));
		getDialogPane().setContent(content);

		ButtonType applyType = new ButtonType("Apply & Run", ButtonBar.ButtonData.OK_DONE);
		getDialogPane().getButtonTypes().addAll(applyType, ButtonType.CANCEL);

		setResultConverter(bt -> {
			if (bt == applyType) {
				String src = codeArea.getText();
				if (src != null && !src.isBlank()) {
					return new PythonPolicySpec(currentLabel, src);
				}
			}
			return null;
		});
	}

	private void loadScriptFile() {
		FileChooser chooser = new FileChooser();
		chooser.setTitle("Load Python Scheduling Policy");
		chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Python Policy (*.py)", "*.py"));
		File defaultDir = new File("python/examples/custom_policies");
		if (defaultDir.isDirectory()) {
			chooser.setInitialDirectory(defaultDir);
		}
		File chosen = chooser.showOpenDialog(getDialogPane().getScene().getWindow());
		if (chosen != null) {
			try {
				codeArea.setText(Files.readString(chosen.toPath(), StandardCharsets.UTF_8));
				currentLabel = chosen.getName();
			} catch (IOException ex) {
				showError("Failed to read script: " + ex.getMessage());
			}
		}
	}

	private void saveScriptFile() {
		FileChooser chooser = new FileChooser();
		chooser.setTitle("Save Python Scheduling Policy");
		chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Python Policy (*.py)", "*.py"));
		chooser.setInitialFileName("my_policy.py");
		File chosen = chooser.showSaveDialog(getDialogPane().getScene().getWindow());
		if (chosen != null) {
			try {
				Files.writeString(chosen.toPath(), codeArea.getText(), StandardCharsets.UTF_8);
				currentLabel = chosen.getName();
			} catch (IOException ex) {
				showError("Failed to save script: " + ex.getMessage());
			}
		}
	}

	private void showError(String msg) {
		Alert alert = new Alert(Alert.AlertType.ERROR, msg, ButtonType.OK);
		alert.initOwner(getDialogPane().getScene().getWindow());
		alert.showAndWait();
	}

	private static Map<String, String> buildTemplates() {
		Map<String, String> m = new LinkedHashMap<String, String>();
		m.put("Stride Scheduling", """
				# Waldspurger & Weihl Stride Scheduling (proportional-share deterministic)
				PASS = {}
				STRIDE_NUMERATOR = 10000

				def policy_name():
				    return "Stride Scheduling (Python)"

				def _tickets(p):
				    return max(1, p["activePriority"] + 51)

				def select_next(ready, tick, context):
				    for p in ready:
				        PASS.setdefault(p["name"], 0)
				    best_idx = min(range(len(ready)), key=lambda i: (PASS[ready[i]["name"]], ready[i]["id"]))
				    chosen = ready[best_idx]
				    stride = STRIDE_NUMERATOR // _tickets(chosen)
				    PASS[chosen["name"]] += stride
				    return best_idx, f"Stride picked {chosen['name']} (pass={PASS[chosen['name']]})"

				def should_preempt(candidate, running, tick, context):
				    return candidate["activePriority"] > running["activePriority"]
				""");
		m.put("Deterministic Lottery", """
				# Deterministic Ticket / Lottery Scheduling
				import random
				RNG = random.Random(42)

				def policy_name():
				    return "Lottery Scheduling (Python)"

				def select_next(ready, tick, context):
				    tickets = [max(1, p["activePriority"] + 51) for p in ready]
				    draw = RNG.randint(1, sum(tickets))
				    acc = 0
				    for idx, t in enumerate(tickets):
				        acc += t
				        if draw <= acc:
				            return idx, f"Lottery ticket {draw}/{sum(tickets)} -> {ready[idx]['name']}"
				    return 0
				""");
		m.put("Aging Priority (Anti-Starvation)", """
				# Preemptive Priority with Linear Aging (+1 priority every 2 ticks waited)
				def policy_name():
				    return "Aging Priority (Python)"

				def _effective_prio(p, tick):
				    waited = max(0, tick - p["readySinceTick"]) if p["readySinceTick"] >= 0 else 0
				    return p["activePriority"] + (waited // 2)

				def select_next(ready, tick, context):
				    best = max(range(len(ready)), key=lambda i: (_effective_prio(ready[i], tick), -i))
				    eff = _effective_prio(ready[best], tick)
				    return best, f"Aging effective prio={eff}"

				def should_preempt(candidate, running, tick, context):
				    return _effective_prio(candidate, tick) > running["activePriority"]

				def time_slice(running, default_slice, tick, context):
				    return max(1, default_slice)
				""");
		return m;
	}
}
