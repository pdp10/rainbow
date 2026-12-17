package org.rainbow.fx.views;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.Slider;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.fx.util.I18n;
import org.rainbow.fx.util.ProcessColorPalette;
import org.rainbow.language.Language;

/**
 * Virtualized interactive JavaFX Gantt timeline for process execution over discrete ticks.
 * Renders only the visible viewport window onto a bounded {@link Canvas} so arbitrarily long
 * timelines (up to 15,000+ ticks) never exceed GPU maximum texture dimensions.
 */
public class RunningGraphPane extends BorderPane {

	private static final double MAX_CANVAS_DIM = 4096.0;

	private final Label statusBanner = new Label();
	private final Slider zoomSlider = new Slider(0.6, 2.5, 1.0);
	private final Label zoomLabel = new Label("100%");

	private final Pane canvasHolder = new Pane();
	private final Canvas canvas = new Canvas(600, 260);
	private final ScrollBar hScroll = new ScrollBar();
	private final ScrollBar vScroll = new ScrollBar();
	private final Tooltip hoverTooltip = new Tooltip();

	private List<String> processNames = new ArrayList<String>();
	private Map<Integer, Integer> idToRow = new HashMap<Integer, Integer>();
	private int[] timeline = new int[0];
	private List<int[]> multiCoreRows = new ArrayList<int[]>();
	private int configuredCores = 1;
	private boolean darkMode = false;
	private boolean updatingScrollBars = false;

	private double leftMargin = 100;
	private double rowHeight = 28;
	private double tickWidth = 26;
	private final double topMargin = 20;
	private final double bottomMargin = 34;

	/**
	 * Creates the Gantt timeline pane with zoom slider, virtualized scrollbars,
	 * and hover inspection tooltips.
	 */
	public RunningGraphPane() {
		getStyleClass().add("card-pane");
		statusBanner.setStyle("-fx-font-weight: bold;");

		Region spacer = new Region();
		HBox.setHgrow(spacer, Priority.ALWAYS);

		zoomSlider.setPrefWidth(130);
		zoomSlider.valueProperty().addListener((obs, o, n) -> {
			zoomLabel.setText(Math.round(n.doubleValue() * 100) + "%");
			redraw();
		});

		Label zoomTitle = new Label();
		I18n.bind(zoomTitle.textProperty(), Language::getZoom);
		HBox header = new HBox(10, statusBanner, spacer, zoomTitle, zoomSlider, zoomLabel);
		header.setAlignment(Pos.CENTER_LEFT);
		header.setPadding(new Insets(0, 0, 8, 0));
		setTop(header);

		hScroll.setOrientation(Orientation.HORIZONTAL);
		vScroll.setOrientation(Orientation.VERTICAL);
		hScroll.valueProperty().addListener((obs, o, n) -> {
			if (!updatingScrollBars) {
				redraw();
			}
		});
		vScroll.valueProperty().addListener((obs, o, n) -> {
			if (!updatingScrollBars) {
				redraw();
			}
		});

		canvasHolder.setMinSize(0, 0);
		canvasHolder.getChildren().add(canvas);
		canvasHolder.widthProperty().addListener((obs, o, n) -> redraw());
		canvasHolder.heightProperty().addListener((obs, o, n) -> redraw());

		canvasHolder.setOnScroll(e -> {
			double dx = e.getDeltaX();
			double dy = e.getDeltaY();
			if (e.isShiftDown() || Math.abs(dx) > Math.abs(dy)) {
				double delta = Math.abs(dx) > 0 ? -dx : -dy;
				adjustScroll(hScroll, delta);
			} else if (vScroll.isVisible()) {
				adjustScroll(vScroll, -dy);
			} else {
				adjustScroll(hScroll, -dy);
			}
			e.consume();
		});

		BorderPane chartArea = new BorderPane();
		chartArea.setCenter(canvasHolder);
		chartArea.setBottom(hScroll);
		chartArea.setRight(vScroll);
		setCenter(chartArea);

		Tooltip.install(canvas, hoverTooltip);
		canvas.setOnMouseMoved(e -> updateHoverTooltip(e.getX(), e.getY()));
		canvas.setOnMouseExited(e -> hoverTooltip.hide());
	}

	private static void adjustScroll(ScrollBar bar, double delta) {
		if (!bar.isVisible() || bar.getMax() <= bar.getMin()) {
			return;
		}
		double next = Math.max(bar.getMin(), Math.min(bar.getMax(), bar.getValue() + delta));
		bar.setValue(next);
	}

	/**
	 * Switches canvas styling between light and dark theme palettes.
	 *
	 * @param darkMode {@code true} for dark mode, {@code false} for light mode
	 */
	public void setDarkMode(boolean darkMode) {
		this.darkMode = darkMode;
		redraw();
	}

	/**
	 * Updates the banner label and inline CSS style displayed above the Gantt chart.
	 *
	 * @param text  status message, or {@code null} to clear
	 * @param style optional inline CSS string, or {@code null} for default bold style
	 */
	public void setStatusText(String text, String style) {
		statusBanner.setText(text == null ? "" : text);
		statusBanner.setStyle(style == null ? "-fx-font-weight: bold;" : style);
	}

	/**
	 * Initializes row labels and color mapping for the configured processes.
	 *
	 * @param processes configured simulation processes
	 */
	public void initialize(List<SimulatedProcess> processes) {
		processNames = new ArrayList<String>();
		idToRow = new HashMap<Integer, Integer>();
		if (processes != null) {
			for (int i = 0; i < processes.size(); i++) {
				SimulatedProcess p = processes.get(i);
				processNames.add(p.getName());
				idToRow.put(p.getId(), i);
			}
		}
		timeline = new int[0];
		multiCoreRows = new ArrayList<int[]>();
		configuredCores = 1;
		updatingScrollBars = true;
		hScroll.setValue(0);
		vScroll.setValue(0);
		updatingScrollBars = false;
		redraw();
	}

	/**
	 * Redraws the Gantt chart from the tick-by-tick list of executed processes.
	 *
	 * @param executed ordered execution timeline (entries may be {@code null} for idle CPU ticks)
	 */
	public void updateTimeline(List<SimulatedProcess> executed) {
		if (executed == null) {
			timeline = new int[0];
		} else {
			int[] next = new int[executed.size()];
			int idx = 0;
			for (SimulatedProcess p : executed) {
				if (p == null) {
					next[idx++] = -1;
				} else {
					Integer row = idToRow.get(p.getId());
					next[idx++] = (row != null) ? row : -1;
				}
			}
			timeline = next;
		}
		if (configuredCores <= 1) {
			multiCoreRows.clear();
		}
		redraw();
		if (hScroll.isVisible()) {
			hScroll.setValue(hScroll.getMax());
		}
	}

	/**
	 * Redraws the Gantt chart from multi-core SMP execution traces where multiple
	 * processes run simultaneously on distinct CPU cores.
	 *
	 * @param perTickRunning tick-ordered list of active processes per core
	 */
	public void updateMultiCoreTimeline(List<List<SimulatedProcess>> perTickRunning) {
		if (perTickRunning == null || perTickRunning.isEmpty()) {
			multiCoreRows = new ArrayList<int[]>();
			configuredCores = 1;
			return;
		}
		int maxCores = 1;
		List<int[]> rowsPerTick = new ArrayList<int[]>(perTickRunning.size());
		for (List<SimulatedProcess> slot : perTickRunning) {
			if (slot == null || slot.isEmpty()) {
				rowsPerTick.add(new int[0]);
				continue;
			}
			maxCores = Math.max(maxCores, slot.size());
			int[] rowIdx = new int[slot.size()];
			for (int c = 0; c < slot.size(); c++) {
				SimulatedProcess p = slot.get(c);
				Integer row = (p != null) ? idToRow.get(p.getId()) : null;
				rowIdx[c] = (row != null) ? row : -1;
			}
			rowsPerTick.add(rowIdx);
		}
		this.configuredCores = maxCores;
		this.multiCoreRows = rowsPerTick;
		redraw();
		if (hScroll.isVisible()) {
			hScroll.setValue(hScroll.getMax());
		}
	}

	private void redraw() {
		double zoom = zoomSlider.getValue();
		rowHeight = Math.max(22, 28 * zoom);
		tickWidth = Math.max(16, 26 * zoom);

		double maxLabelWidth = 60;
		Font labelFont = Font.font("SansSerif", FontWeight.SEMI_BOLD, 12);
		for (String name : processNames) {
			Text probe = new Text(truncate(name, 18));
			probe.setFont(labelFont);
			maxLabelWidth = Math.max(maxLabelWidth, probe.getLayoutBounds().getWidth() + 24);
		}
		leftMargin = maxLabelWidth;

		double viewW = canvasHolder.getWidth() > 1 ? canvasHolder.getWidth() : 600;
		double viewH = canvasHolder.getHeight() > 1 ? canvasHolder.getHeight() : 260;
		double canvasW = Math.min(MAX_CANVAS_DIM, Math.max(1, Math.floor(viewW)));
		double canvasH = Math.min(MAX_CANVAS_DIM, Math.max(1, Math.floor(viewH)));
		if (canvas.getWidth() != canvasW) {
			canvas.setWidth(canvasW);
		}
		if (canvas.getHeight() != canvasH) {
			canvas.setHeight(canvasH);
		}

		int rows = Math.max(1, processNames.size());
		int totalTicks = (configuredCores > 1 && !multiCoreRows.isEmpty())
				? multiCoreRows.size()
				: timeline.length;
		int ticks = Math.max(12, totalTicks + 2);
		double plotW = Math.max(40, canvasW - leftMargin);
		double plotH = Math.max(40, canvasH - topMargin - bottomMargin);
		double contentW = ticks * tickWidth + 32;
		double contentH = rows * rowHeight;

		updateScrollBarRanges(plotW, contentW, plotH, contentH);
		double scrollX = hScroll.isVisible() ? hScroll.getValue() : 0;
		double scrollY = vScroll.isVisible() ? vScroll.getValue() : 0;

		GraphicsContext gc = canvas.getGraphicsContext2D();
		Color bg = darkMode ? Color.web("#0f172a") : Color.web("#ffffff");
		Color rowAlt = darkMode ? Color.web("#162033") : Color.web("#f8fafc");
		Color gridColor = darkMode ? Color.web("#334155") : Color.web("#e2e8f0");
		Color axisColor = darkMode ? Color.web("#94a3b8") : Color.web("#475569");
		Color textColor = darkMode ? Color.web("#e2e8f0") : Color.web("#0f172a");

		gc.setFill(bg);
		gc.fillRect(0, 0, canvasW, canvasH);

		double visibleContentH = Math.min(plotH, contentH);
		double plotBottom = topMargin + visibleContentH;
		double plotRight = Math.min(canvasW, leftMargin + plotW);

		int firstTick = Math.max(0, (int) Math.floor(scrollX / tickWidth) - 1);
		int lastTick = Math.min(ticks, (int) Math.ceil((scrollX + plotW) / tickWidth) + 1);
		int labelStep = tickWidth < 22 ? 5 : (tickWidth < 30 ? 2 : 1);

		// Draw plot grid, vertical tick guides, and process bars clipped to plot viewport
		gc.save();
		gc.beginPath();
		gc.rect(leftMargin, topMargin, Math.max(0, plotRight - leftMargin), visibleContentH);
		gc.clip();

		for (int r = 0; r < rows; r++) {
			double y = topMargin + (rows - 1 - r) * rowHeight - scrollY;
			if (y + rowHeight < topMargin || y > plotBottom) {
				continue;
			}
			if (r % 2 == 1) {
				gc.setFill(rowAlt);
				gc.fillRect(leftMargin, y, plotRight - leftMargin, rowHeight);
			}
			gc.setStroke(gridColor);
			gc.setLineWidth(1);
			gc.strokeLine(leftMargin, y, plotRight, y);
		}

		for (int t = firstTick; t <= lastTick; t++) {
			double x = leftMargin + t * tickWidth - scrollX;
			gc.setStroke(gridColor);
			gc.setLineWidth(t % 5 == 0 ? 1.2 : 0.7);
			gc.strokeLine(x, topMargin, x, plotBottom);
		}

		// Merge contiguous ticks for smooth execution blocks within visible range
		if (configuredCores > 1 && !multiCoreRows.isEmpty()) {
			for (int r = 0; r < processNames.size(); r++) {
				int i = 0;
				while (i < multiCoreRows.size()) {
					int core = coreForRowAtTick(r, i);
					if (core < 0) {
						i++;
						continue;
					}
					int start = i;
					while (i < multiCoreRows.size() && coreForRowAtTick(r, i) == core) {
						i++;
					}
					int end = i;
					drawExecutionBlock(gc, r, rows, start, end, firstTick, lastTick,
							scrollX, scrollY, plotBottom, "C" + core);
				}
			}
		} else {
			int i = 0;
			while (i < timeline.length) {
				int row = timeline[i];
				if (row < 0 || row >= processNames.size()) {
					i++;
					continue;
				}
				int start = i;
				while (i < timeline.length && timeline[i] == row) {
					i++;
				}
				int end = i;
				drawExecutionBlock(gc, row, rows, start, end, firstTick, lastTick,
						scrollX, scrollY, plotBottom, null);
			}
		}
		gc.restore();

		// Draw tick axis labels below the plot area
		gc.save();
		gc.beginPath();
		gc.rect(leftMargin - 8, plotBottom, Math.max(0, canvasW - leftMargin + 8), bottomMargin);
		gc.clip();
		gc.setFont(Font.font("SansSerif", 11));
		gc.setFill(axisColor);
		for (int t = firstTick; t <= lastTick; t++) {
			if (t % labelStep == 0) {
				double x = leftMargin + t * tickWidth - scrollX;
				String ts = String.valueOf(t);
				gc.fillText(ts, x - ts.length() * 3.0, plotBottom + 18);
			}
		}
		gc.restore();

		// Draw pinned left process-name column
		gc.save();
		gc.beginPath();
		gc.rect(0, topMargin, leftMargin, visibleContentH);
		gc.clip();
		gc.setFill(textColor);
		gc.setFont(labelFont);
		for (int r = 0; r < rows; r++) {
			double y = topMargin + (rows - 1 - r) * rowHeight - scrollY;
			if (y + rowHeight < topMargin || y > plotBottom) {
				continue;
			}
			if (r < processNames.size()) {
				gc.fillText(truncate(processNames.get(r), 18), 10, y + rowHeight * 0.63);
			}
		}
		gc.restore();

		// Axes
		gc.setStroke(axisColor);
		gc.setLineWidth(1.6);
		gc.strokeLine(leftMargin, topMargin, leftMargin, plotBottom);
		gc.strokeLine(leftMargin, plotBottom, plotRight, plotBottom);
	}

	private int coreForRowAtTick(int row, int tick) {
		if (tick < 0 || tick >= multiCoreRows.size()) {
			return -1;
		}
		int[] slots = multiCoreRows.get(tick);
		for (int c = 0; c < slots.length; c++) {
			if (slots[c] == row) {
				return c;
			}
		}
		return -1;
	}

	private void drawExecutionBlock(GraphicsContext gc, int row, int totalRows, int start, int end,
			int firstTick, int lastTick, double scrollX, double scrollY, double plotBottom, String tag) {
		if (end < firstTick || start > lastTick) {
			return;
		}
		double y = topMargin + (totalRows - 1 - row) * rowHeight - scrollY + 3;
		double h = Math.max(8, rowHeight - 6);
		if (y + h < topMargin || y > plotBottom) {
			return;
		}
		double x = leftMargin + start * tickWidth - scrollX + 1;
		double w = (end - start) * tickWidth - 2;

		Color barColor = ProcessColorPalette.colorForIndex(row, processNames.size());
		gc.setFill(barColor);
		gc.fillRoundRect(x, y, Math.max(4, w), h, 6, 6);
		gc.setStroke(barColor.darker());
		gc.setLineWidth(1);
		gc.strokeRoundRect(x, y, Math.max(4, w), h, 6, 6);

		if (tag != null && w >= 20 && h >= 14) {
			gc.setFill(Color.WHITE);
			gc.setFont(Font.font("SansSerif", FontWeight.BOLD, 10));
			gc.fillText(tag, x + 4, y + h * 0.72);
		}
	}

	private void updateScrollBarRanges(double plotW, double contentW, double plotH, double contentH) {
		updatingScrollBars = true;
		try {
			double maxX = Math.max(0, contentW - plotW);
			hScroll.setMin(0);
			hScroll.setMax(maxX);
			hScroll.setVisibleAmount(maxX > 0 ? Math.max(1, maxX * (plotW / contentW)) : 0);
			hScroll.setUnitIncrement(tickWidth * 2);
			hScroll.setBlockIncrement(Math.max(tickWidth * 4, plotW * 0.8));
			if (hScroll.getValue() > maxX) {
				hScroll.setValue(maxX);
			}
			boolean showH = maxX > 0;
			hScroll.setVisible(showH);
			hScroll.setManaged(showH);

			double maxY = Math.max(0, contentH - plotH);
			vScroll.setMin(0);
			vScroll.setMax(maxY);
			vScroll.setVisibleAmount(maxY > 0 ? Math.max(1, maxY * (plotH / contentH)) : 0);
			vScroll.setUnitIncrement(rowHeight);
			vScroll.setBlockIncrement(Math.max(rowHeight * 2, plotH * 0.8));
			if (vScroll.getValue() > maxY) {
				vScroll.setValue(maxY);
			}
			boolean showV = maxY > 0;
			vScroll.setVisible(showV);
			vScroll.setManaged(showV);
		} finally {
			updatingScrollBars = false;
		}
	}

	private void updateHoverTooltip(double mx, double my) {
		double scrollX = hScroll.isVisible() ? hScroll.getValue() : 0;
		double scrollY = vScroll.isVisible() ? vScroll.getValue() : 0;
		if (mx < leftMargin || my < topMargin) {
			hoverTooltip.hide();
			return;
		}
		int tick = (int) ((mx - leftMargin + scrollX) / tickWidth);
		int rows = processNames.size();
		int visualRow = (int) ((my - topMargin + scrollY) / rowHeight);
		int procRow = rows - 1 - visualRow;
		int totalTicks = (configuredCores > 1 && !multiCoreRows.isEmpty())
				? multiCoreRows.size()
				: timeline.length;
		if (tick < 0 || tick >= totalTicks || procRow < 0 || procRow >= rows) {
			hoverTooltip.hide();
			return;
		}
		if (configuredCores > 1 && !multiCoreRows.isEmpty()) {
			int core = coreForRowAtTick(procRow, tick);
			if (core >= 0) {
				hoverTooltip.setText(processNames.get(procRow) + "  •  " + Language.getTickWord() + " " + tick
						+ "  •  Core " + core + " (" + Language.getExecutingState() + ")");
			} else {
				hoverTooltip.setText(Language.getTickWord() + " " + tick + "  •  " + processNames.get(procRow)
						+ " (" + Language.getReadyState() + ")");
			}
			return;
		}
		int runningRow = timeline[tick];
		if (runningRow == procRow) {
			hoverTooltip.setText(processNames.get(procRow) + "  •  " + Language.getTickWord() + " " + tick
					+ "  •  " + Language.getExecutingState());
		} else if (runningRow >= 0 && runningRow < rows) {
			hoverTooltip.setText(Language.getTickWord() + " " + tick + "  •  " + Language.getExecutingState()
					+ ": " + processNames.get(runningRow));
		} else {
			hoverTooltip.setText(Language.getTickWord() + " " + tick + "  •  " + Language.getCpuIdle());
		}
	}

	private static String truncate(String s, int max) {
		if (s == null || s.length() <= max) {
			return s == null ? "" : s;
		}
		return s.substring(0, max - 2) + "..";
	}
}
