/*
 * Rainbow - A simulator for process scheduling algorithms
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */
package org.rainbow.fx.dialogs;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.stage.Window;
import org.rainbow.fx.util.I18n;
import org.rainbow.language.Language;

/**
 * Industry-standard in-app Help Center presenting the User Manual, Developer Guide &amp;
 * Architecture (design patterns), and Release Notes with full-text search, section navigation,
 * rich Markdown rendering (tables, inline formatting, callouts, copyable code blocks),
 * and external browser/issue links.
 */
public class UserManualDialog extends Dialog<Void> {

	/** Documentation tabs available inside the Help Center. */
	public enum DocTab {
		/** End-user operational manual ({@code doc/user_manual/user_manual.md}). */
		USER_MANUAL("User Manual",
				Paths.get("doc", "user_manual", "user_manual.md"),
				"https://github.com/pdp10/rainbow/blob/main/doc/user_manual/user_manual.md"),
		/** Developer architecture &amp; design-patterns guide ({@code doc/developer_manual/developer_manual.md}). */
		DEVELOPER_MANUAL("Developer Guide & Architecture",
				Paths.get("doc", "developer_manual", "developer_manual.md"),
				"https://github.com/pdp10/rainbow/blob/main/doc/developer_manual/developer_manual.md"),
		/** Release changelog ({@code RELEASE_NOTES.md}). */
		RELEASE_NOTES("Release Notes",
				Paths.get("RELEASE_NOTES.md"),
				"https://github.com/pdp10/rainbow/blob/main/RELEASE_NOTES.md");

		private final String label;
		private final Path localPath;
		private final String remoteUrl;

		DocTab(String label, Path localPath, String remoteUrl) {
			this.label = label;
			this.localPath = localPath;
			this.remoteUrl = remoteUrl;
		}
	}

	private static final String ISSUES_URL = "https://github.com/pdp10/rainbow/issues";
	private static final Pattern INLINE_TOKEN = Pattern.compile(
			"(\\*\\*([^*]+)\\*\\*)|(`([^`]+)`)|(\\[([^\\]]+)\\]\\(([^)]+)\\))|(\\*([^*]+)\\*)");

	private record Section(String title, List<String> lines, String searchBlob) {
	}

	private final Consumer<String> uriDispatcher;

	/**
	 * Creates the Help Center dialog opening directly on the User Manual tab.
	 *
	 * @param owner         parent window for modality, or {@code null} if standalone
	 * @param uriDispatcher optional callback for opening documentation or issue URLs externally
	 */
	public UserManualDialog(Window owner, Consumer<String> uriDispatcher) {
		this(owner, uriDispatcher, DocTab.USER_MANUAL);
	}

	/**
	 * Creates the Help Center dialog opening on the requested {@link DocTab}.
	 *
	 * @param owner         parent window for modality, or {@code null} if standalone
	 * @param uriDispatcher optional callback for opening documentation or issue URLs externally
	 * @param initialTab    tab to select initially (defaults to {@link DocTab#USER_MANUAL} if {@code null})
	 */
	public UserManualDialog(Window owner, Consumer<String> uriDispatcher, DocTab initialTab) {
		this.uriDispatcher = uriDispatcher;
		initOwner(owner);
		if (owner != null && owner.getScene() != null) {
			getDialogPane().getStylesheets().addAll(owner.getScene().getStylesheets());
		}
		setTitle(Language.getHelp() + " \u2014 Rainbow Documentation Center");
		setResizable(true);
		getDialogPane().setPrefSize(1020, 700);
		getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

		TabPane docTabs = new TabPane();
		docTabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
		Tab userTab = new Tab(DocTab.USER_MANUAL.label, buildDocPane(DocTab.USER_MANUAL));
		Tab devTab = new Tab(DocTab.DEVELOPER_MANUAL.label, buildDocPane(DocTab.DEVELOPER_MANUAL));
		Tab relTab = new Tab(DocTab.RELEASE_NOTES.label, buildDocPane(DocTab.RELEASE_NOTES));
		docTabs.getTabs().addAll(userTab, devTab, relTab);

		DocTab target = (initialTab != null) ? initialTab : DocTab.USER_MANUAL;
		switch (target) {
		case DEVELOPER_MANUAL -> docTabs.getSelectionModel().select(devTab);
		case RELEASE_NOTES -> docTabs.getSelectionModel().select(relTab);
		default -> docTabs.getSelectionModel().select(userTab);
		}
		VBox.setVgrow(docTabs, Priority.ALWAYS);

		Button btnOpenExternal = new Button(Language.getOpenExternally());
		btnOpenExternal.setFocusTraversable(false);
		btnOpenExternal.setTooltip(I18n.tooltip("Open the active Markdown document in your default viewer or browser"));
		btnOpenExternal.setOnAction(e -> {
			int idx = docTabs.getSelectionModel().getSelectedIndex();
			DocTab active = (idx >= 0 && idx < DocTab.values().length) ? DocTab.values()[idx] : DocTab.USER_MANUAL;
			dispatchUri(Files.isRegularFile(active.localPath) ? active.localPath.toUri().toString() : active.remoteUrl);
		});

		Button btnReportIssue = new Button("Report an Issue...");
		btnReportIssue.setFocusTraversable(false);
		btnReportIssue.setTooltip(I18n.tooltip("Open GitHub Issues to report a bug or suggest a feature"));
		btnReportIssue.setOnAction(e -> dispatchUri(ISSUES_URL));

		Region footerSpacer = new Region();
		HBox.setHgrow(footerSpacer, Priority.ALWAYS);
		HBox footer = new HBox(8, btnOpenExternal, btnReportIssue, footerSpacer);
		footer.setAlignment(Pos.CENTER_LEFT);

		VBox root = new VBox(8, docTabs, footer);
		root.setPadding(new Insets(10));
		getDialogPane().setContent(root);
	}

	private Node buildDocPane(DocTab docTab) {
		List<Section> allSections = parseSections(loadDocText(docTab));

		TextField searchField = new TextField();
		searchField.setPromptText("Search " + docTab.label.toLowerCase(Locale.ROOT) + "...");
		Label matchCount = new Label(allSections.size() + " sections");
		matchCount.setStyle("-fx-font-size: 11px; -fx-opacity: 0.72;");

		ListView<Section> toc = new ListView<>();
		toc.getItems().setAll(allSections);
		toc.setCellFactory(lv -> new ListCell<Section>() {
			@Override
			protected void updateItem(Section item, boolean empty) {
				super.updateItem(item, empty);
				if (empty || item == null) {
					setText(null);
				} else {
					setText(item.title());
					setStyle("-fx-padding: 5 8 5 8; -fx-font-size: 12.5px;");
				}
			}
		});
		VBox.setVgrow(toc, Priority.ALWAYS);

		VBox sidebar = new VBox(6, searchField, matchCount, toc);
		sidebar.setPadding(new Insets(8));

		VBox contentBox = new VBox(8);
		contentBox.setPadding(new Insets(18, 24, 24, 24));
		ScrollPane readerScroll = new ScrollPane(contentBox);
		readerScroll.setFitToWidth(true);
		VBox.setVgrow(readerScroll, Priority.ALWAYS);

		Button btnPrev = new Button("\u2190 Previous");
		Button btnNext = new Button("Next \u2192");
		btnPrev.setFocusTraversable(false);
		btnNext.setFocusTraversable(false);
		Label navPos = new Label();
		navPos.setStyle("-fx-font-size: 11.5px; -fx-opacity: 0.75;");
		Region navSp1 = new Region();
		Region navSp2 = new Region();
		HBox.setHgrow(navSp1, Priority.ALWAYS);
		HBox.setHgrow(navSp2, Priority.ALWAYS);
		HBox navBar = new HBox(8, btnPrev, navSp1, navPos, navSp2, btnNext);
		navBar.setAlignment(Pos.CENTER);
		navBar.setPadding(new Insets(6, 14, 6, 14));
		navBar.getStyleClass().add("help-nav-bar");

		Runnable updateNavButtons = () -> {
			int idx = toc.getSelectionModel().getSelectedIndex();
			int count = toc.getItems().size();
			btnPrev.setDisable(idx <= 0);
			btnNext.setDisable(idx < 0 || idx >= count - 1);
			navPos.setText(count > 0 && idx >= 0 ? (idx + 1) + " / " + count : "0 / 0");
		};

		btnPrev.setOnAction(e -> {
			int idx = toc.getSelectionModel().getSelectedIndex();
			if (idx > 0) {
				toc.getSelectionModel().select(idx - 1);
				toc.scrollTo(idx - 1);
			}
		});
		btnNext.setOnAction(e -> {
			int idx = toc.getSelectionModel().getSelectedIndex();
			if (idx >= 0 && idx < toc.getItems().size() - 1) {
				toc.getSelectionModel().select(idx + 1);
				toc.scrollTo(idx + 1);
			}
		});

		toc.getSelectionModel().selectedItemProperty().addListener((obs, oldSec, newSec) -> {
			if (newSec != null) {
				renderSection(contentBox, newSec);
				readerScroll.setVvalue(0.0);
			} else {
				contentBox.getChildren().clear();
			}
			updateNavButtons.run();
		});

		searchField.textProperty().addListener((obs, oldQ, newQ) -> {
			String q = (newQ == null) ? "" : newQ.trim().toLowerCase(Locale.ROOT);
			List<Section> filtered = new ArrayList<>();
			for (Section s : allSections) {
				if (q.isEmpty() || s.searchBlob().contains(q)) {
					filtered.add(s);
				}
			}
			toc.getItems().setAll(filtered);
			matchCount.setText(q.isEmpty()
					? allSections.size() + " sections"
					: filtered.size() + " matching section" + (filtered.size() == 1 ? "" : "s"));
			if (!filtered.isEmpty()) {
				toc.getSelectionModel().select(0);
			} else {
				contentBox.getChildren().setAll(new Label("No sections match \"" + newQ + "\"."));
				updateNavButtons.run();
			}
		});

		if (!allSections.isEmpty()) {
			toc.getSelectionModel().select(0);
		}
		updateNavButtons.run();

		VBox readerPane = new VBox(readerScroll, navBar);
		SplitPane split = new SplitPane(sidebar, readerPane);
		split.setDividerPositions(0.28);
		return split;
	}

	private void dispatchUri(String uri) {
		if (uriDispatcher != null && uri != null && !uri.isBlank()) {
			uriDispatcher.accept(uri);
		}
	}

	private static String loadDocText(DocTab tab) {
		if (Files.isRegularFile(tab.localPath)) {
			try {
				return Files.readString(tab.localPath, StandardCharsets.UTF_8);
			} catch (IOException ex) {
				System.getLogger(UserManualDialog.class.getName())
						.log(System.Logger.Level.DEBUG, "Unable to read manual {0}: {1}", tab.localPath, ex.getMessage());
			}
		}
		return "# Rainbow 4.19.16 " + tab.label + "\n\nDocumentation file `" + tab.localPath
				+ "` is available online at:\n\n[" + tab.remoteUrl + "](" + tab.remoteUrl + ")\n";
	}

	private static List<Section> parseSections(String markdown) {
		List<Section> sections = new ArrayList<>();
		String currentTitle = "Overview";
		List<String> currentLines = new ArrayList<>();
		boolean inFence = false;
		for (String line : markdown.split("\\R")) {
			if (line.trim().startsWith("```")) {
				inFence = !inFence;
				currentLines.add(line);
				continue;
			}
			if (!inFence && (line.startsWith("## ") || line.startsWith("# "))) {
				if (!currentLines.isEmpty() || !sections.isEmpty()) {
					sections.add(createSection(currentTitle, currentLines));
					currentLines = new ArrayList<>();
				}
				currentTitle = line.replaceFirst("^#+\\s*", "").trim();
			} else {
				currentLines.add(line);
			}
		}
		if (!currentLines.isEmpty() || sections.isEmpty()) {
			sections.add(createSection(currentTitle, currentLines));
		}
		return sections;
	}

	private static Section createSection(String title, List<String> lines) {
		StringBuilder blob = new StringBuilder(title.toLowerCase(Locale.ROOT));
		for (String l : lines) {
			blob.append(' ').append(l.toLowerCase(Locale.ROOT));
		}
		return new Section(title, List.copyOf(lines), blob.toString());
	}

	private void renderSection(VBox container, Section section) {
		container.getChildren().clear();

		Label header = new Label(section.title());
		header.setStyle("-fx-font-size: 20px; -fx-font-weight: bold;");
		header.setWrapText(true);
		container.getChildren().addAll(header, new Separator());

		List<String> lines = section.lines();
		int i = 0;
		while (i < lines.size()) {
			String line = lines.get(i).stripTrailing();
			String trimmed = line.trim();

			if (trimmed.isEmpty() || trimmed.equals("---") || trimmed.startsWith("![")) {
				i++;
				continue;
			}

			// Fenced code block with Copy button
			if (trimmed.startsWith("```")) {
				StringBuilder codeBuf = new StringBuilder();
				i++;
				while (i < lines.size() && !lines.get(i).trim().startsWith("```")) {
					if (codeBuf.length() > 0) {
						codeBuf.append('\n');
					}
					codeBuf.append(lines.get(i));
					i++;
				}
				if (i < lines.size()) {
					i++;
				}
				container.getChildren().add(buildCodeBlock(codeBuf.toString()));
				continue;
			}

			// Markdown table block -> clean styled GridPane
			if (trimmed.startsWith("|") && trimmed.endsWith("|")) {
				List<String> tableLines = new ArrayList<>();
				while (i < lines.size()) {
					String tl = lines.get(i).trim();
					if (tl.startsWith("|") && tl.endsWith("|")) {
						tableLines.add(tl);
						i++;
					} else {
						break;
					}
				}
				container.getChildren().add(buildTableNode(tableLines));
				continue;
			}

			// Blockquote / Callout
			if (trimmed.startsWith("> ")) {
				StringBuilder quote = new StringBuilder();
				while (i < lines.size() && lines.get(i).trim().startsWith("> ")) {
					if (quote.length() > 0) {
						quote.append(' ');
					}
					quote.append(lines.get(i).trim().substring(2).trim());
					i++;
				}
				container.getChildren().add(buildCalloutBox(quote.toString()));
				continue;
			}

			// Subheadings (H3 / H4)
			if (trimmed.startsWith("### ")) {
				Label h3 = new Label(stripMarkdown(trimmed.substring(4)));
				h3.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-padding: 8 0 2 0;");
				h3.setWrapText(true);
				container.getChildren().add(h3);
				i++;
				continue;
			}
			if (trimmed.startsWith("#### ")) {
				Label h4 = new Label(stripMarkdown(trimmed.substring(5)));
				h4.setStyle("-fx-font-size: 13.5px; -fx-font-weight: bold; -fx-padding: 6 0 1 0;");
				h4.setWrapText(true);
				container.getChildren().add(h4);
				i++;
				continue;
			}

			// Bullet list item
			if (trimmed.startsWith("- ") || trimmed.startsWith("* ")) {
				int indent = line.indexOf(trimmed.charAt(0));
				TextFlow flow = buildInlineFlow(trimmed.substring(2));
				Label bullet = new Label(indent >= 2 ? "\u25E6" : "\u2022");
				bullet.setStyle("-fx-font-weight: bold; -fx-opacity: 0.75;");
				HBox row = new HBox(8, bullet, flow);
				row.setPadding(new Insets(0, 0, 0, 10 + Math.min(indent, 6) * 4));
				HBox.setHgrow(flow, Priority.ALWAYS);
				container.getChildren().add(row);
				i++;
				continue;
			}

			// Numbered list item (e.g. "1. ...")
			if (trimmed.matches("^\\d+\\.\\s+.*")) {
				int dot = trimmed.indexOf('.');
				Label num = new Label(trimmed.substring(0, dot + 1));
				num.setStyle("-fx-font-weight: bold; -fx-min-width: 22;");
				TextFlow flow = buildInlineFlow(trimmed.substring(dot + 1).trim());
				HBox row = new HBox(6, num, flow);
				row.setPadding(new Insets(0, 0, 0, 8));
				HBox.setHgrow(flow, Priority.ALWAYS);
				container.getChildren().add(row);
				i++;
				continue;
			}

			// Regular paragraph (merge consecutive plain lines)
			StringBuilder para = new StringBuilder(trimmed);
			i++;
			while (i < lines.size()) {
				String next = lines.get(i).trim();
				if (next.isEmpty() || next.startsWith("#") || next.startsWith("- ") || next.startsWith("* ")
						|| next.startsWith("|") || next.startsWith("> ") || next.startsWith("```")
						|| next.equals("---") || next.matches("^\\d+\\.\\s+.*")) {
					break;
				}
				para.append(' ').append(next);
				i++;
			}
			TextFlow flow = buildInlineFlow(para.toString());
			flow.setLineSpacing(2.5);
			container.getChildren().add(flow);
		}
	}

	private Node buildCodeBlock(String codeText) {
		Label code = new Label(codeText);
		code.setStyle("-fx-font-family: monospace; -fx-font-size: 12px;");
		code.setWrapText(true);
		code.setMaxWidth(Double.MAX_VALUE);

		Button copyBtn = new Button("Copy");
		copyBtn.setFocusTraversable(false);
		copyBtn.setStyle("-fx-font-size: 10.5px; -fx-padding: 2 8 2 8;");
		copyBtn.setOnAction(e -> {
			ClipboardContent cc = new ClipboardContent();
			cc.putString(codeText);
			Clipboard.getSystemClipboard().setContent(cc);
			copyBtn.setText("Copied");
		});
		Region sp = new Region();
		HBox.setHgrow(sp, Priority.ALWAYS);
		HBox topBar = new HBox(sp, copyBtn);
		topBar.setAlignment(Pos.CENTER_RIGHT);

		VBox box = new VBox(4, topBar, code);
		box.getStyleClass().add("help-code-block");
		return box;
	}

	private Node buildCalloutBox(String text) {
		TextFlow flow = buildInlineFlow(text);
		flow.setLineSpacing(2.0);
		VBox box = new VBox(flow);
		box.getStyleClass().add("help-callout");
		return box;
	}

	private Node buildTableNode(List<String> tableLines) {
		List<List<String>> rows = new ArrayList<List<String>>();
		for (String raw : tableLines) {
			String inner = raw.substring(1, raw.length() - 1);
			String[] parts = inner.split("\\|", -1);
			boolean isSeparator = true;
			List<String> cells = new ArrayList<>(parts.length);
			for (String p : parts) {
				String c = p.trim();
				if (!c.matches("^:?-{2,}:?$")) {
					isSeparator = false;
				}
				cells.add(c);
			}
			if (!isSeparator) {
				rows.add(cells);
			}
		}
		if (rows.isEmpty()) {
			return new Region();
		}
		int cols = rows.get(0).size();
		GridPane grid = new GridPane();
		grid.getStyleClass().add("help-table");
		grid.setMaxWidth(Double.MAX_VALUE);

		for (int c = 0; c < cols; c++) {
			ColumnConstraints cc = new ColumnConstraints();
			cc.setHgrow(c == cols - 1 ? Priority.ALWAYS : Priority.SOMETIMES);
			cc.setMinWidth(c == 0 ? 110 : 90);
			grid.getColumnConstraints().add(cc);
		}

		for (int r = 0; r < rows.size(); r++) {
			List<String> row = rows.get(r);
			boolean isHeader = (r == 0);
			for (int c = 0; c < cols; c++) {
				String cellText = (c < row.size()) ? row.get(c) : "";
				Node content = isHeader
						? styledHeaderCell(stripMarkdown(cellText))
						: buildInlineFlow(cellText);
				VBox cellBox = new VBox(content);
				cellBox.setPadding(new Insets(6, 10, 6, 10));
				if (isHeader) {
					cellBox.getStyleClass().add("help-table-header");
				} else if (r % 2 == 0) {
					cellBox.getStyleClass().add("help-table-row-alt");
				} else {
					cellBox.getStyleClass().add("help-table-row");
				}
				grid.add(cellBox, c, r);
			}
		}
		return grid;
	}

	private static Label styledHeaderCell(String text) {
		Label lbl = new Label(text);
		lbl.setStyle("-fx-font-weight: bold; -fx-font-size: 12px;");
		lbl.setWrapText(true);
		return lbl;
	}

	private TextFlow buildInlineFlow(String text) {
		TextFlow flow = new TextFlow();
		Matcher m = INLINE_TOKEN.matcher(text);
		int last = 0;
		while (m.find()) {
			if (m.start() > last) {
				flow.getChildren().add(styledText(text.substring(last, m.start()), ""));
			}
			if (m.group(2) != null) {
				flow.getChildren().add(styledText(m.group(2), "-fx-font-weight: bold;"));
			} else if (m.group(4) != null) {
				Label code = new Label(m.group(4));
				code.getStyleClass().add("help-inline-code");
				flow.getChildren().add(code);
			} else if (m.group(6) != null) {
				String label = m.group(6);
				String url = m.group(7);
				Hyperlink link = new Hyperlink(label);
				link.setStyle("-fx-padding: 0 2 0 2; -fx-border-color: transparent;");
				link.setTooltip(I18n.tooltip(url));
				link.setOnAction(e -> dispatchUri(url));
				flow.getChildren().add(link);
			} else if (m.group(9) != null) {
				flow.getChildren().add(styledText(m.group(9), "-fx-font-style: italic;"));
			}
			last = m.end();
		}
		if (last < text.length()) {
			flow.getChildren().add(styledText(text.substring(last), ""));
		}
		return flow;
	}

	private static Text styledText(String content, String extraStyle) {
		Text t = new Text(content);
		t.getStyleClass().add("help-body-text");
		if (extraStyle != null && !extraStyle.isEmpty()) {
			t.setStyle(extraStyle);
		}
		return t;
	}

	private static String stripMarkdown(String text) {
		return text.replace("**", "")
				.replace("`", "")
				.replaceAll("\\[([^\\]]+)\\]\\(([^)]+)\\)", "$1");
	}
}
