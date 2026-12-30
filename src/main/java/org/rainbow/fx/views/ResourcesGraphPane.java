package org.rainbow.fx.views;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.function.Consumer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Line;
import javafx.scene.shape.Polygon;
import org.rainbow.config.UiSettings;
import org.rainbow.data.AccessMode;
import org.rainbow.data.NoPreemptiveResource;
import org.rainbow.data.PreemptiveResource;
import org.rainbow.data.Resource;
import org.rainbow.data.ResourceAttribution;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.fx.util.FxIcons;
import org.rainbow.fx.util.I18n;
import org.rainbow.language.Language;
import org.rainbow.data.State;

/**
 * Interactive Resource Allocation Graph showing resources, processes,
 * attributions (held), and blocked requests.
 */
public class ResourcesGraphPane extends BorderPane {

	private final Pane graphCanvas = new Pane();
	private final ScrollPane scrollPane = new ScrollPane(graphCanvas);
	private final Label legendCycle = new Label();
	private final CheckMenuItem optHideUninvolved = new CheckMenuItem("Hide Uninvolved Processes");
	private final CheckMenuItem optPriorityBadges = new CheckMenuItem("Priority Boost Badges");
	private final CheckMenuItem optAccessModes = new CheckMenuItem("Access Mode Labels (R/W)");
	private final CheckMenuItem optResourceMeta = new CheckMenuItem("Resource Multiplicity / Ceiling");

	private List<Resource> resources = new ArrayList<Resource>();
	private List<SimulatedProcess> processes = new ArrayList<SimulatedProcess>();
	private State currentState;
	private boolean darkMode = false;
	private boolean syncingSettings = false;
	private UiSettings uiSettings = new UiSettings();
	private Runnable onSettingsChanged;
	private String highlightedProcessName = null;
	private Consumer<String> onProcessSelected;

	/**
	 * Creates the Resource Allocation Graph pane with legend and scrollable canvas.
	 */
	public ResourcesGraphPane() {
		getStyleClass().add("card-pane");
		Label legendRequest = new Label();
		I18n.bind(legendRequest.textProperty(), () -> "● " + Language.getRequestBlocked());
		legendRequest.setStyle("-fx-text-fill: #d97706; -fx-font-weight: bold;");
		Label legendAlloc = new Label();
		I18n.bind(legendAlloc.textProperty(), () -> "● " + Language.getAttributedHeld());
		legendAlloc.setStyle("-fx-text-fill: #2563eb; -fx-font-weight: bold;");
		I18n.bind(legendCycle.textProperty(), () -> "● " + Language.getDeadlock());
		legendCycle.setStyle("-fx-text-fill: #dc2626; -fx-font-weight: bold;");
		legendCycle.setVisible(false);
		legendCycle.setManaged(false);
		optHideUninvolved.setSelected(false);
		optPriorityBadges.setSelected(true);
		optAccessModes.setSelected(true);
		optResourceMeta.setSelected(true);
		Runnable syncOpts = () -> {
			if (syncingSettings) {
				return;
			}
			uiSettings.setRagHideUninvolvedProcesses(optHideUninvolved.isSelected());
			uiSettings.setRagShowPriorityBadges(optPriorityBadges.isSelected());
			uiSettings.setRagShowAccessModes(optAccessModes.isSelected());
			uiSettings.setRagShowResourceMeta(optResourceMeta.isSelected());
			if (onSettingsChanged != null) {
				onSettingsChanged.run();
			}
			rebuild();
		};
		optHideUninvolved.setOnAction(e -> syncOpts.run());
		optPriorityBadges.setOnAction(e -> syncOpts.run());
		optAccessModes.setOnAction(e -> syncOpts.run());
		optResourceMeta.setOnAction(e -> syncOpts.run());

		MenuButton optsBtn = new MenuButton("", FxIcons.vector("gear", 14));
		optsBtn.setFocusTraversable(false);
		optsBtn.setTooltip(new Tooltip("Resource graph options"));
		optsBtn.getItems().addAll(optHideUninvolved, optPriorityBadges, optAccessModes, optResourceMeta);

		Region spacer = new Region();
		HBox.setHgrow(spacer, Priority.ALWAYS);
		HBox legend = new HBox(14, legendAlloc, legendRequest, legendCycle, spacer, optsBtn);
		legend.setAlignment(Pos.CENTER_LEFT);
		legend.setPadding(new Insets(0, 0, 8, 0));
		setTop(legend);

		scrollPane.setFitToWidth(true);
		scrollPane.setFitToHeight(true);
		setCenter(scrollPane);
	}

	/**
	 * Binds persistent {@link UiSettings} and a change listener to this Resource Graph pane.
	 *
	 * @param settings persistent settings object
	 * @param onChange callback invoked whenever a visualization option changes
	 */
	public void bindSettings(UiSettings settings, Runnable onChange) {
		this.uiSettings = (settings != null) ? settings : new UiSettings();
		this.onSettingsChanged = onChange;
		syncingSettings = true;
		try {
			optHideUninvolved.setSelected(uiSettings.isRagHideUninvolvedProcesses());
			optPriorityBadges.setSelected(uiSettings.isRagShowPriorityBadges());
			optAccessModes.setSelected(uiSettings.isRagShowAccessModes());
			optResourceMeta.setSelected(uiSettings.isRagShowResourceMeta());
		} finally {
			syncingSettings = false;
		}
		rebuild();
	}

	/**
	 * Switches diagram colors between light and dark theme palettes.
	 *
	 * @param darkMode {@code true} for dark mode, {@code false} for light mode
	 */
	public void setDarkMode(boolean darkMode) {
		this.darkMode = darkMode;
		rebuild();
	}

	/**
	 * Binds configured resources and processes and resets the diagram to the initial state.
	 *
	 * @param resources configured system resources
	 * @param processes configured simulation processes
	 */
	public void initialize(List<Resource> resources, List<SimulatedProcess> processes) {
		this.resources = (resources == null) ? new ArrayList<Resource>() : new ArrayList<Resource>(resources);
		this.processes = (processes == null) ? new ArrayList<SimulatedProcess>() : new ArrayList<SimulatedProcess>(processes);
		this.currentState = null;
		rebuild();
	}

	/**
	 * Redraws allocation and request edges for the supplied simulation state.
	 *
	 * @param state current simulation state snapshot, or {@code null} for initial state
	 */
	public void updateState(State state) {
		this.currentState = state;
		rebuild();
	}

	/**
	 * Registers a callback invoked when the user clicks a process card in the RAG diagram.
	 *
	 * @param listener process selection handler
	 */
	public void setOnProcessSelected(Consumer<String> listener) {
		this.onProcessSelected = listener;
	}

	/**
	 * Highlights edges and node card for {@code processName}, dimming unrelated edges.
	 *
	 * @param processName process name to highlight, or {@code null} to clear
	 */
	public void setHighlightedProcess(String processName) {
		this.highlightedProcessName = (processName != null && !processName.isBlank()) ? processName : null;
		rebuild();
	}

	private void rebuild() {
		graphCanvas.getChildren().clear();

		CycleAnalysis cycles = (currentState != null && currentState.isDeadlock())
				? analyzeDeadlockCycles(currentState)
				: CycleAnalysis.EMPTY;
		boolean showCycleLegend = !cycles.cycleNodes().isEmpty();
		legendCycle.setVisible(showCycleLegend);
		legendCycle.setManaged(showCycleLegend);

		if (resources.isEmpty() && processes.isEmpty()) {
			Label empty = new Label();
			I18n.bind(empty.textProperty(), Language::getNoContentConfigured);
			empty.setLayoutX(20);
			empty.setLayoutY(20);
			graphCanvas.getChildren().add(empty);
			return;
		}

		double cardWidth = 135;
		double resHeight = 64;
		double procWidth = 110;
		double procHeight = 42;
		double spacing = 24;
		double topY = 24;
		double bottomY = 210;

		Map<String, double[]> resAnchors = new LinkedHashMap<String, double[]>();
		for (int i = 0; i < resources.size(); i++) {
			Resource r = resources.get(i);
			double x = 24 + i * (cardWidth + spacing);

			VBox card = new VBox(2);
			card.setAlignment(Pos.CENTER);
			card.setPrefSize(cardWidth, resHeight);
			card.setLayoutX(x);
			card.setLayoutY(topY);
			card.getStyleClass().add("rag-resource-card");
			card.setStyle(cycles.cycleNodes().contains("R:" + r.getName())
					? "-fx-border-color: #dc2626; -fx-border-width: 2.5;"
					: "");

			Label title = new Label(r.getName());
			title.setStyle("-fx-font-weight: bold;");
			card.getChildren().add(title);
			if (optResourceMeta.isSelected()) {
				String meta = "M: " + r.getMultiplicity();
				if (r instanceof NoPreemptiveResource) {
					meta += "  •  C: " + ((NoPreemptiveResource) r).getCeilingPriority();
				} else if (r instanceof PreemptiveResource) {
					meta += "  •  P";
				}
				Label sub = new Label(meta);
				sub.setStyle("-fx-font-size: 11px;");
				card.getChildren().add(sub);
			}

			String tip = r.getName() + "\n" + Language.getMultiplicity() + ": " + r.getMultiplicity()
					+ "\n" + Language.getPreemptive() + ": " + (r instanceof PreemptiveResource);
			if (r instanceof NoPreemptiveResource) {
				tip += "\n" + Language.getCeilingPriority() + ": "
						+ ((NoPreemptiveResource) r).getCeilingPriority();
			}
			Tooltip.install(card, new Tooltip(tip));

			graphCanvas.getChildren().add(card);
			resAnchors.put(r.getName(), new double[] { x + cardWidth / 2.0, topY + resHeight });
		}

		Set<Integer> involvedProcIds = collectInvolvedProcessIds(currentState);
		List<SimulatedProcess> visibleProcs = new ArrayList<SimulatedProcess>();
		for (SimulatedProcess p : processes) {
			if (!optHideUninvolved.isSelected() || currentState == null || involvedProcIds.contains(p.getId())) {
				visibleProcs.add(p);
			}
		}

		Map<String, double[]> procAnchors = new LinkedHashMap<String, double[]>();
		for (int i = 0; i < visibleProcs.size(); i++) {
			SimulatedProcess p = visibleProcs.get(i);
			double x = 24 + i * (procWidth + spacing);

			VBox node = new VBox();
			node.setAlignment(Pos.CENTER);
			node.setPrefSize(procWidth, procHeight);
			node.setLayoutX(x);
			node.setLayoutY(bottomY);
			node.getStyleClass().add("rag-process-card");
			boolean isCycleNode = cycles.cycleNodes().contains("P:" + p.getName());
			boolean isHighlighted = highlightedProcessName != null && highlightedProcessName.equals(p.getName());
			if (isCycleNode) {
				node.setStyle("-fx-border-color: #dc2626; -fx-border-width: 2.5;");
			} else if (isHighlighted) {
				node.setStyle("-fx-border-color: #2563eb; -fx-border-width: 2.5;");
			} else if (highlightedProcessName != null) {
				node.setOpacity(0.45);
			}
			node.setOnMouseClicked(ev -> {
				if (onProcessSelected != null) {
					onProcessSelected.accept(p.getName());
				}
			});

			Label title = new Label(p.getName());
			title.setStyle("-fx-font-weight: bold;");
			node.getChildren().add(title);

			int basePrio = p.getInitialPriority();
			Integer activePrio = (currentState != null)
					? currentState.getActivePriorities().get(p.getId())
					: null;
			if (optPriorityBadges.isSelected() && activePrio != null && activePrio.intValue() != basePrio) {
				Label prioTag = new Label("P: " + basePrio + " \u2192 " + activePrio + " \u2191");
				prioTag.setStyle("-fx-font-size: 10px; -fx-font-weight: bold; -fx-text-fill: #d97706;");
				node.getChildren().add(prioTag);
			}

			String prioDesc = (activePrio != null && activePrio.intValue() != basePrio)
					? basePrio + " -> " + activePrio
					: String.valueOf(basePrio);
			Tooltip.install(node, new Tooltip(
					p.getName() + "\n" + Language.getActivationTime() + ": " + p.getActivationTime()
							+ "\n" + Language.getExecutionTime() + ": " + p.getExecutionTime()
							+ "\n" + Language.getBasePriority() + ": " + prioDesc));

			graphCanvas.getChildren().add(node);
			procAnchors.put(p.getName(), new double[] { x + procWidth / 2.0, bottomY });
		}

		Group arrowsLayer = new Group();
		if (currentState != null) {
			Color allocColor = darkMode ? Color.web("#60a5fa") : Color.web("#2563eb");
			Color sharedColor = darkMode ? Color.web("#2dd4bf") : Color.web("#0d9488");
			Color reqColor = darkMode ? Color.web("#fbbf24") : Color.web("#d97706");

			if (currentState.getAttributedResources() != null) {
				for (ResourceAttribution ra : currentState.getAttributedResources()) {
					if (ra == null || ra.getResource() == null || ra.getProcessList() == null) {
						continue;
					}
					double[] rPt = resAnchors.get(ra.getResource().getName());
					if (rPt == null) {
						continue;
					}
					List<SimulatedProcess> held = ra.getProcessList();
					for (int idx = 0; idx < held.size(); idx++) {
						SimulatedProcess p = held.get(idx);
						double[] pPt = procAnchors.get(p.getName());
						if (pPt != null) {
							AccessMode mode = ra.getModeAt(idx);
							boolean inCycle = cycles.cycleEdges().contains(
									"R:" + ra.getResource().getName() + "->P:" + p.getName());
							Color edgeColor = inCycle
									? Color.web("#dc2626")
									: (mode == AccessMode.SHARED ? sharedColor : allocColor);
							Group arrow = createArrow(rPt[0], rPt[1] + 2, pPt[0], pPt[1] - 2,
									edgeColor, false, inCycle ? 3.2 : 2.0,
									optAccessModes.isSelected() ? (mode == AccessMode.SHARED ? "R" : "W") : null);
							if (highlightedProcessName != null && !highlightedProcessName.equals(p.getName())) {
								arrow.setOpacity(0.22);
							}
							Tooltip.install(arrow, new Tooltip(
									ra.getResource().getName() + " \u2192 " + p.getName()
											+ " (" + mode.getToken()
											+ (inCycle ? ", " + Language.getDeadlock() : "") + ")"));
							arrowsLayer.getChildren().add(arrow);
						}
					}
				}
			}

			if (currentState.getBlockedQueues() != null) {
				for (ResourceAttribution ra : currentState.getBlockedQueues()) {
					if (ra == null || ra.getResource() == null || ra.getProcessList() == null) {
						continue;
					}
					double[] rPt = resAnchors.get(ra.getResource().getName());
					if (rPt == null) {
						continue;
					}
					List<SimulatedProcess> blocked = ra.getProcessList();
					for (int idx = 0; idx < blocked.size(); idx++) {
						SimulatedProcess p = blocked.get(idx);
						double[] pPt = procAnchors.get(p.getName());
						if (pPt != null) {
							AccessMode mode = ra.getModeAt(idx);
							boolean inCycle = cycles.cycleEdges().contains(
									"P:" + p.getName() + "->R:" + ra.getResource().getName());
							Color edgeColor = inCycle ? Color.web("#dc2626") : reqColor;
							Group arrow = createArrow(pPt[0], pPt[1] - 2, rPt[0], rPt[1] + 2,
									edgeColor, true, inCycle ? 3.2 : 2.0,
									optAccessModes.isSelected() ? (mode == AccessMode.SHARED ? "R?" : "W?") : null);
							if (highlightedProcessName != null && !highlightedProcessName.equals(p.getName())) {
								arrow.setOpacity(0.22);
							}
							Tooltip.install(arrow, new Tooltip(
									p.getName() + " \u2192 " + ra.getResource().getName()
											+ " (" + mode.getToken() + ", "
											+ (inCycle ? Language.getDeadlock() : Language.getBlockedState()) + ")"));
							arrowsLayer.getChildren().add(arrow);
						}
					}
				}
			}
		}

		graphCanvas.getChildren().add(arrowsLayer);
		double minW = Math.max(480,
				24 + Math.max(resources.size() * (cardWidth + spacing),
						visibleProcs.size() * (procWidth + spacing)));
		graphCanvas.setPrefSize(minW, bottomY + procHeight + 28);
	}

	private static Set<Integer> collectInvolvedProcessIds(State state) {
		Set<Integer> ids = new HashSet<Integer>();
		if (state == null) {
			return ids;
		}
		if (state.getAttributedResources() != null) {
			for (ResourceAttribution ra : state.getAttributedResources()) {
				if (ra != null && ra.getProcessList() != null) {
					for (SimulatedProcess p : ra.getProcessList()) {
						if (p != null) {
							ids.add(p.getId());
						}
					}
				}
			}
		}
		if (state.getBlockedQueues() != null) {
			for (ResourceAttribution ra : state.getBlockedQueues()) {
				if (ra != null && ra.getProcessList() != null) {
					for (SimulatedProcess p : ra.getProcessList()) {
						if (p != null) {
							ids.add(p.getId());
						}
					}
				}
			}
		}
		return ids;
	}

	private record CycleAnalysis(Set<String> cycleNodes, Set<String> cycleEdges) {
		static final CycleAnalysis EMPTY = new CycleAnalysis(Set.of(), Set.of());
	}

	private static CycleAnalysis analyzeDeadlockCycles(State state) {
		Map<String, List<String>> adj = new HashMap<String, List<String>>();
		if (state.getAttributedResources() != null) {
			for (ResourceAttribution ra : state.getAttributedResources()) {
				if (ra == null || ra.getResource() == null || ra.getProcessList() == null) {
					continue;
				}
				String rKey = "R:" + ra.getResource().getName();
				for (SimulatedProcess p : ra.getProcessList()) {
					adj.computeIfAbsent(rKey, k -> new ArrayList<String>()).add("P:" + p.getName());
				}
			}
		}
		if (state.getBlockedQueues() != null) {
			for (ResourceAttribution ra : state.getBlockedQueues()) {
				if (ra == null || ra.getResource() == null || ra.getProcessList() == null) {
					continue;
				}
				String rKey = "R:" + ra.getResource().getName();
				for (SimulatedProcess p : ra.getProcessList()) {
					adj.computeIfAbsent("P:" + p.getName(), k -> new ArrayList<String>()).add(rKey);
				}
			}
		}
		Set<String> cycleNodes = new HashSet<String>();
		Set<String> cycleEdges = new HashSet<String>();
		for (Map.Entry<String, List<String>> entry : adj.entrySet()) {
			String from = entry.getKey();
			for (String to : entry.getValue()) {
				if (canReach(adj, to, from)) {
					cycleNodes.add(from);
					cycleNodes.add(to);
					cycleEdges.add(from + "->" + to);
				}
			}
		}
		return new CycleAnalysis(cycleNodes, cycleEdges);
	}

	private static boolean canReach(Map<String, List<String>> adj, String start, String target) {
		Set<String> visited = new HashSet<String>();
		Queue<String> queue = new ArrayDeque<String>();
		queue.add(start);
		visited.add(start);
		while (!queue.isEmpty()) {
			String curr = queue.poll();
			if (curr.equals(target)) {
				return true;
			}
			List<String> nexts = adj.get(curr);
			if (nexts != null) {
				for (String next : nexts) {
					if (visited.add(next)) {
						queue.add(next);
					}
				}
			}
		}
		return false;
	}

	private static Group createArrow(double x1, double y1, double x2, double y2,
			Color color, boolean dashed, double strokeWidth, String badgeText) {
		Line line = new Line(x1, y1, x2, y2);
		line.setStroke(color);
		line.setStrokeWidth(strokeWidth);
		if (dashed) {
			line.getStrokeDashArray().addAll(6.0, 4.0);
		}

		double angle = Math.atan2(y2 - y1, x2 - x1);
		double headLen = 10;
		double ax1 = x2 - headLen * Math.cos(angle - Math.PI / 7);
		double ay1 = y2 - headLen * Math.sin(angle - Math.PI / 7);
		double ax2 = x2 - headLen * Math.cos(angle + Math.PI / 7);
		double ay2 = y2 - headLen * Math.sin(angle + Math.PI / 7);

		Polygon head = new Polygon(x2, y2, ax1, ay1, ax2, ay2);
		head.setFill(color);

		Group group = new Group(line, head);
		if (badgeText != null && !badgeText.isEmpty()) {
			Label tag = new Label(badgeText);
			tag.setStyle("-fx-font-size: 9px; -fx-font-weight: bold; -fx-padding: 0 3 0 3; "
					+ "-fx-background-color: rgba(15,23,42,0.75); -fx-text-fill: #f8fafc; -fx-background-radius: 3;");
			tag.setLayoutX((x1 + x2) / 2.0 - 8);
			tag.setLayoutY((y1 + y2) / 2.0 - 7);
			group.getChildren().add(tag);
		}
		return group;
	}
}
