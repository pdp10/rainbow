package org.rainbow.fx.dialogs;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import org.rainbow.language.Language;

/**
 * In-app JavaFX reader for the Markdown User Manual ({@code doc/user_manual/user_manual.md})
 * with section navigation and external viewer support.
 */
public class UserManualDialog extends Dialog<Void> {

	private static final Path MANUAL_PATH = Paths.get("doc", "user_manual", "user_manual.md");
	private static final String REMOTE_MANUAL_URL =
			"https://github.com/pdp10/rainbow/blob/main/doc/user_manual/user_manual.md";

	private record Section(String title, List<String> lines) {
	}

	/**
	 * Creates the User Manual dialog window.
	 *
	 * @param owner         parent window for modality, or {@code null} if standalone
	 * @param uriDispatcher optional callback for opening the manual externally
	 */
	public UserManualDialog(Window owner, Consumer<String> uriDispatcher) {
		initOwner(owner);
		setTitle(Language.getHelp() + " — " + Language.getUserManual());
		setResizable(true);
		getDialogPane().setPrefSize(940, 660);

		ButtonType closeType = ButtonType.CLOSE;
		getDialogPane().getButtonTypes().add(closeType);

		List<Section> sections = parseSections(loadManualText());
		ListView<String> toc = new ListView<String>();
		for (Section s : sections) {
			toc.getItems().add(s.title());
		}

		VBox contentBox = new VBox(8);
		contentBox.setPadding(new Insets(16));
		ScrollPane readerScroll = new ScrollPane(contentBox);
		readerScroll.setFitToWidth(true);

		toc.getSelectionModel().selectedIndexProperty().addListener((obs, oldIdx, newIdx) -> {
			int idx = newIdx != null ? newIdx.intValue() : -1;
			if (idx >= 0 && idx < sections.size()) {
				renderSection(contentBox, sections.get(idx));
				readerScroll.setVvalue(0.0);
			}
		});
		if (!sections.isEmpty()) {
			toc.getSelectionModel().select(0);
		}

		SplitPane split = new SplitPane(toc, readerScroll);
		split.setDividerPositions(0.28);
		VBox.setVgrow(split, Priority.ALWAYS);

		Button openExternal = new Button(Language.getOpenExternally());
		openExternal.setOnAction(e -> {
			if (uriDispatcher != null) {
				String uri = Files.isRegularFile(MANUAL_PATH)
						? MANUAL_PATH.toUri().toString()
						: REMOTE_MANUAL_URL;
				uriDispatcher.accept(uri);
			}
		});
		HBox footerBar = new HBox(8, openExternal);
		ButtonBar.setButtonData(openExternal, ButtonBar.ButtonData.LEFT);

		VBox root = new VBox(10, split, footerBar);
		root.setPadding(new Insets(12));
		getDialogPane().setContent(root);
	}

	private static String loadManualText() {
		if (Files.isRegularFile(MANUAL_PATH)) {
			try {
				return Files.readString(MANUAL_PATH, StandardCharsets.UTF_8);
			} catch (IOException ignored) {
			}
		}
		return "# Rainbow 4.10.3 User Manual\n\nManual file `doc/user_manual/user_manual.md` is available at:\n\n"
				+ REMOTE_MANUAL_URL + "\n";
	}

	private static List<Section> parseSections(String markdown) {
		List<Section> sections = new ArrayList<Section>();
		String currentTitle = "Overview";
		List<String> currentLines = new ArrayList<String>();
		for (String line : markdown.split("\\R")) {
			if (line.startsWith("## ") || line.startsWith("# ")) {
				if (!currentLines.isEmpty() || !sections.isEmpty()) {
					sections.add(new Section(currentTitle, new ArrayList<String>(currentLines)));
					currentLines.clear();
				}
				currentTitle = line.replaceFirst("^#+\\s*", "").trim();
			} else {
				currentLines.add(line);
			}
		}
		if (!currentLines.isEmpty() || sections.isEmpty()) {
			sections.add(new Section(currentTitle, currentLines));
		}
		return sections;
	}

	private static void renderSection(VBox container, Section section) {
		container.getChildren().clear();
		Label header = new Label(section.title());
		header.setStyle("-fx-font-size: 19px; -fx-font-weight: bold;");
		header.setWrapText(true);
		container.getChildren().add(header);

		boolean inCode = false;
		StringBuilder codeBuf = new StringBuilder();
		for (String raw : section.lines()) {
			String line = raw.stripTrailing();
			if (line.startsWith("```")) {
				if (inCode) {
					Label code = new Label(codeBuf.toString());
					code.setStyle("-fx-font-family: monospace; -fx-background-color: rgba(127,127,127,0.12);"
							+ " -fx-padding: 8 10 8 10; -fx-background-radius: 6;");
					code.setWrapText(true);
					container.getChildren().add(code);
					codeBuf.setLength(0);
					inCode = false;
				} else {
					inCode = true;
				}
				continue;
			}
			if (inCode) {
				if (codeBuf.length() > 0) {
					codeBuf.append('\n');
				}
				codeBuf.append(line);
				continue;
			}
			if (line.isBlank() || line.equals("---") || line.startsWith("![")) {
				continue;
			}
			Node node = renderLineNode(line);
			container.getChildren().add(node);
		}
	}

	private static Node renderLineNode(String line) {
		Label label;
		if (line.startsWith("### ")) {
			label = new Label(cleanInline(line.substring(4)));
			label.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-padding: 6 0 0 0;");
		} else if (line.startsWith("- ") || line.startsWith("* ")) {
			label = new Label("•  " + cleanInline(line.substring(2)));
			label.setStyle("-fx-padding: 0 0 0 12;");
		} else if (line.startsWith("|")) {
			label = new Label(cleanInline(line));
			label.setStyle("-fx-font-family: monospace; -fx-font-size: 12px;");
		} else {
			label = new Label(cleanInline(line));
		}
		label.setWrapText(true);
		label.setMaxWidth(Double.MAX_VALUE);
		return label;
	}

	private static String cleanInline(String text) {
		return text.replace("**", "")
				.replace("`", "")
				.replaceAll("\\[([^\\]]+)\\]\\(([^)]+)\\)", "$1 ($2)");
	}
}
