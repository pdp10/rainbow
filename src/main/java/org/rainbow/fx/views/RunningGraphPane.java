package org.rainbow.fx.views;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Slider;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.fx.ProcessColorPalette;
import org.rainbow.language.Language;

/**
 * Interactive JavaFX Gantt timeline for process execution over discrete ticks.
 */
public class RunningGraphPane extends BorderPane {

	private final Label statusBanner = new Label();
	private final Slider zoomSlider = new Slider(0.6, 2.5, 1.0);
	private final Label zoomLabel = new Label("100%");
	private final Canvas canvas = new Canvas(600, 260);
	private final ScrollPane scrollPane = new ScrollPane(canvas);
	private final Tooltip hoverTooltip = new Tooltip();

	private List<String> processNames = new ArrayList<String>();
	private Map<Integer, Integer> idToRow = new HashMap<Integer, Integer>();
	private int[] timeline = new int[0];
	private boolean darkMode = false;

	private double leftMargin = 100;
	private double rowHeight = 28;
	private double tickWidth = 26;
	private final double topMargin = 20;
	private final double bottomMargin = 34;

	/**
	 * Creates the Gantt timeline pane with zoom slider and hover inspection tooltips.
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

		HBox header = new HBox(10, statusBanner, spacer, new Label("Zoom:"), zoomSlider, zoomLabel);
		header.setAlignment(Pos.CENTER_LEFT);
		header.setPadding(new Insets(0, 0, 8, 0));
		setTop(header);

		scrollPane.setPannable(true);
		scrollPane.setFitToHeight(false);
		scrollPane.setFitToWidth(false);
		setCenter(scrollPane);

		Tooltip.install(canvas, hoverTooltip);
		canvas.setOnMouseMoved(e -> updateHoverTooltip(e.getX(), e.getY()));
		canvas.setOnMouseExited(e -> hoverTooltip.hide());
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
		redraw();
	}

	/**
	 * Redraws the Gantt chart from the tick-by-tick list of executed processes.
	 *
	 * @param executed ordered execution timeline (entries may be {@code null} for idle CPU ticks)
	 */
	public void updateTimeline(LinkedList<SimulatedProcess> executed) {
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
		redraw();
		scrollPane.setHvalue(1.0);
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

		int rows = Math.max(1, processNames.size());
		int ticks = Math.max(12, timeline.length + 2);
		double width = Math.max(560, leftMargin + ticks * tickWidth + 32);
		double height = Math.max(200, topMargin + rows * rowHeight + bottomMargin);

		canvas.setWidth(width);
		canvas.setHeight(height);

		GraphicsContext gc = canvas.getGraphicsContext2D();
		Color bg = darkMode ? Color.web("#0f172a") : Color.web("#ffffff");
		Color rowAlt = darkMode ? Color.web("#162033") : Color.web("#f8fafc");
		Color gridColor = darkMode ? Color.web("#334155") : Color.web("#e2e8f0");
		Color axisColor = darkMode ? Color.web("#94a3b8") : Color.web("#475569");
		Color textColor = darkMode ? Color.web("#e2e8f0") : Color.web("#0f172a");

		gc.setFill(bg);
		gc.fillRect(0, 0, width, height);

		double plotBottom = topMargin + rows * rowHeight;
		double plotRight = leftMargin + ticks * tickWidth;

		// Alternating row bands and horizontal grid lines
		for (int r = 0; r < rows; r++) {
			double y = topMargin + (rows - 1 - r) * rowHeight;
			if (r % 2 == 1) {
				gc.setFill(rowAlt);
				gc.fillRect(leftMargin, y, plotRight - leftMargin, rowHeight);
			}
			gc.setStroke(gridColor);
			gc.setLineWidth(1);
			gc.strokeLine(leftMargin, y, plotRight, y);

			if (r < processNames.size()) {
				gc.setFill(textColor);
				gc.setFont(labelFont);
				String label = truncate(processNames.get(r), 18);
				gc.fillText(label, 10, y + rowHeight * 0.63);
			}
		}

		// Vertical tick lines and labels
		int labelStep = tickWidth < 22 ? 5 : (tickWidth < 30 ? 2 : 1);
		gc.setFont(Font.font("SansSerif", 11));
		for (int t = 0; t <= ticks; t++) {
			double x = leftMargin + t * tickWidth;
			gc.setStroke(gridColor);
			gc.setLineWidth(t % 5 == 0 ? 1.2 : 0.7);
			gc.strokeLine(x, topMargin, x, plotBottom);
			if (t % labelStep == 0) {
				gc.setFill(axisColor);
				String ts = String.valueOf(t);
				gc.fillText(ts, x - ts.length() * 3.0, plotBottom + 18);
			}
		}

		// Axes
		gc.setStroke(axisColor);
		gc.setLineWidth(1.6);
		gc.strokeLine(leftMargin, topMargin, leftMargin, plotBottom);
		gc.strokeLine(leftMargin, plotBottom, plotRight, plotBottom);

		// Process execution bars (merge contiguous ticks for smooth rounded blocks)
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

			double x = leftMargin + start * tickWidth + 1;
			double w = (end - start) * tickWidth - 2;
			double y = topMargin + (rows - 1 - row) * rowHeight + 3;
			double h = Math.max(8, rowHeight - 6);

			Color barColor = ProcessColorPalette.colorForIndex(row, processNames.size());
			gc.setFill(barColor);
			gc.fillRoundRect(x, y, Math.max(4, w), h, 6, 6);

			gc.setStroke(barColor.darker());
			gc.setLineWidth(1);
			gc.strokeRoundRect(x, y, Math.max(4, w), h, 6, 6);
		}
	}

	private void updateHoverTooltip(double mx, double my) {
		if (mx < leftMargin || my < topMargin) {
			hoverTooltip.hide();
			return;
		}
		int tick = (int) ((mx - leftMargin) / tickWidth);
		int rows = processNames.size();
		int visualRow = (int) ((my - topMargin) / rowHeight);
		int procRow = rows - 1 - visualRow;
		if (tick < 0 || tick >= timeline.length || procRow < 0 || procRow >= rows) {
			hoverTooltip.hide();
			return;
		}
		int runningRow = timeline[tick];
		if (runningRow == procRow) {
			hoverTooltip.setText(processNames.get(procRow) + "  •  Tick " + tick
					+ "  •  " + Language.getExecutingState());
		} else if (runningRow >= 0 && runningRow < rows) {
			hoverTooltip.setText("Tick " + tick + "  •  " + Language.getExecutingState()
					+ ": " + processNames.get(runningRow));
		} else {
			hoverTooltip.setText("Tick " + tick + "  •  CPU Idle");
		}
	}

	private static String truncate(String s, int max) {
		if (s == null || s.length() <= max) {
			return s == null ? "" : s;
		}
		return s.substring(0, max - 2) + "..";
	}
}
