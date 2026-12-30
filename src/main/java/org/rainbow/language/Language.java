/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006. E-mail: piero.dallepezze@gmail.com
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
 *
 * You should have received a copy of the GNU General Public License along
 * with this program; if not, write to the Free Software Foundation, Inc.,
 * 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301 USA.
 */
package org.rainbow.language;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/**
 * Internationalization dictionary for Rainbow.
 *
 * @author Dalle Pezze Piero
 * @version 2.0
 */
public final class Language {

	private Language() {
	}

	private static final System.Logger LOG = System.getLogger(Language.class.getName());
	private static final Map<String, String> words = new HashMap<String, String>();
	private static final Map<String, String> nativeNames = new HashMap<String, String>();

	static {
		setEnglishDefaults();
	}

	/** Represents a supported language entry. */
	public static final class LanguageItem {
		private final String name;
		private final String iconID;
		private final String fileName;
		private final String languageNamesKey;

		private LanguageItem(String name, String iconID, String fileName, String languageNamesKey) {
			this.name = name;
			this.iconID = iconID;
			this.fileName = fileName;
			this.languageNamesKey = languageNamesKey;
		}

		/**
		 * Returns the English identifier name of this language entry.
		 *
		 * @return canonical language name
		 */
		public String getName() {
			return name;
		}

		/**
		 * Returns the flag icon resource identifier associated with this language.
		 *
		 * @return flag icon code (for example {@code "gb"} or {@code "it"})
		 */
		public String getIconID() {
			return iconID;
		}

		/**
		 * Returns the YAML translation filename under {@code language/}.
		 *
		 * @return translation YAML filename
		 */
		public String getFileName() {
			return fileName;
		}

		/**
		 * Returns the localized native language display name if available.
		 *
		 * @return native language display name, falling back to {@link #getName()}
		 */
		public String getDisplayName() {
			String nativeName = nativeNames.get(languageNamesKey);
			return (nativeName != null && !nativeName.isEmpty()) ? nativeName : name;
		}
	}

	private static final LanguageItem[] languageContainer = {
			new LanguageItem("English", "gb", "english.yaml", "english"),
			new LanguageItem("Italian", "it", "italian.yaml", "italian"),
			new LanguageItem("German", "de", "german.yaml", "german"),
			new LanguageItem("French", "fr", "french.yaml", "french"),
			new LanguageItem("Spanish", "es", "spanish.yaml", "spanish"),
			new LanguageItem("Portuguese", "pt", "portuguese.yaml", "portuguese"),
			new LanguageItem("Dutch", "nl", "nederlands.yaml", "dutch"),
			new LanguageItem("Norwegian", "no", "norwegian.yaml", "norwegian"),
			new LanguageItem("Swedish", "se", "swedish.yaml", "swedish"),
			new LanguageItem("Finnish", "fi", "finnish.yaml", "finnish"),
			new LanguageItem("Danish", "dk", "danish.yaml", "danish"),
			new LanguageItem("Russian", "ru", "russian.yaml", "russian"),
			new LanguageItem("Ukrainian", "ua", "ukrainian.yaml", "ukrainian"),
			new LanguageItem("Polish", "pl", "polish.yaml", "polish"),
			new LanguageItem("Greek", "gr", "greek.yaml", "greek"),
			new LanguageItem("Japanese", "jp", "japanese.yaml", "japanese"),
			new LanguageItem("Korean", "kr", "korean.yaml", "korean"),
			new LanguageItem("Chinese (simp)", "cn", "chinese-simp.yaml", "chinese_simp"),
			new LanguageItem("Chinese (trad)", "cn", "chinese-trad.yaml", "chinese_trad"),
			new LanguageItem("Arabic", "sa", "arabic.yaml", "arabic"),
			new LanguageItem("Hungarian", "hu", "hungarian.yaml", "hungarian"),
			new LanguageItem("Indonesia", "id", "indonesia.yaml", "indonesia"),
			new LanguageItem("Persian", "ir", "persian.yaml", "persian"),
			new LanguageItem("Esperanto", "esp", "esperanto.yaml", "esperanto"),
			new LanguageItem("Hindi", "in", "hindi.yaml", "hindi"),
			new LanguageItem("Turkish", "tr", "turkish.yaml", "turkish"),
			new LanguageItem("Vietnamese", "vn", "vietnamese.yaml", "vietnamese")
	};

	/**
	 * Returns all supported language descriptors configured in Rainbow.
	 *
	 * @return array of available {@link LanguageItem} entries
	 */
	public static final LanguageItem[] getLanguages() {
		return languageContainer;
	}

	/**
	 * Loads the translations for the chosen language. Falls back to English
	 * defaults if the language is unknown or cannot be read.
	 *
	 * @param newLanguage language name (matching {@link LanguageItem#getName()})
	 * @return true if loaded from its YAML file, false otherwise
	 */
	public static boolean setLanguage(String newLanguage) {
		setEnglishDefaults();
		loadNativeLanguageNames("language/languageNames.yaml");

		LanguageItem matched = null;
		if (newLanguage != null) {
			for (LanguageItem item : languageContainer) {
				if (newLanguage.equals(item.getName())
						|| newLanguage.equalsIgnoreCase(item.getDisplayName())) {
					matched = item;
					break;
				}
			}
		}
		if (matched == null) {
			LOG.log(System.Logger.Level.DEBUG, "Language bundle not found: {0}", newLanguage);
			return false;
		}

		File yamlFile = new File("language", matched.getFileName());
		try {
			Object parsed = loadYamlDocument(yamlFile, "/language/" + matched.getFileName());
			if (parsed == null) {
				LOG.log(System.Logger.Level.WARNING, "Language bundle missing: {0}", yamlFile.getPath());
				return false;
			}
			if (!(parsed instanceof Map<?, ?> root)
					|| !"2.0".equals(root.get("version"))
					|| !(root.get("words") instanceof Map<?, ?> entries)) {
				LOG.log(System.Logger.Level.WARNING, "Corrupted language bundle: {0}", yamlFile.getPath());
				setEnglishDefaults();
				return false;
			}
			for (Map.Entry<?, ?> entry : entries.entrySet()) {
				if (entry.getKey() instanceof String k && entry.getValue() instanceof String v) {
					words.put(k, v);
				}
			}
			return true;
		} catch (Exception ex) {
			LOG.log(System.Logger.Level.WARNING, "Failed to parse language bundle {0}: {1}",
					yamlFile.getPath(), ex.getMessage());
			setEnglishDefaults();
			return false;
		}
	}

	private static void loadNativeLanguageNames(String yamlLanguageFile) {
		File f = new File(yamlLanguageFile);
		try {
			Object parsed = loadYamlDocument(f, "/language/languageNames.yaml");
			if (!(parsed instanceof Map<?, ?> root)
					|| !(root.get("languages") instanceof Map<?, ?> entries)) {
				return;
			}
			for (Map.Entry<?, ?> entry : entries.entrySet()) {
				if (entry.getKey() instanceof String k && entry.getValue() instanceof String v) {
					nativeNames.put(k, v);
				}
			}
		} catch (Exception ignored) {
			// Fall back to English names if languageNames.yaml is unavailable
		}
	}

	private static Object loadYamlDocument(File diskFile, String classpathResource) throws Exception {
		LoaderOptions options = new LoaderOptions();
		options.setAllowDuplicateKeys(false);
		Yaml yaml = new Yaml(new SafeConstructor(options));
		if (diskFile.isFile()) {
			try (Reader reader = Files.newBufferedReader(diskFile.toPath(), StandardCharsets.UTF_8)) {
				return yaml.load(reader);
			}
		}
		try (InputStream cpStream = Language.class.getResourceAsStream(classpathResource)) {
			if (cpStream == null) {
				return null;
			}
			try (Reader reader = new InputStreamReader(cpStream, StandardCharsets.UTF_8)) {
				return yaml.load(reader);
			}
		}
	}

	private static String word(String key) {
		return words.getOrDefault(key, "");
	}

	private static void setEnglishDefaults() {
		words.clear();
		words.put("assignment", "Held");
		words.put("averageResponseTime", "Average response time");
		words.put("averageTurnAround", "Average turn around");
		words.put("averageWaitingTime", "Average waiting time");
		words.put("blockedProcesses", "Queue");
		words.put("configurationFile", "Configuration file (*.yaml, *.yml)");
		words.put("cpuUsage", "CPU Usage");
		words.put("cpuUsagePercentage", "CPU Usage (%)");
		words.put("deadlock", "Deadlock");
		words.put("deadlockSimulationTerminated", "Deadlock. Simulation terminated");
		words.put("delay", "Delay (tenth of seconds)");
		words.put("graphOfResourcesAssignment", "Resource assignment");
		words.put("graphOfRunningProcesses", "Execution timeline");
		words.put("hideStatistics", "Hide statistics");
		words.put("noQueue", "No queue");
		words.put("process", "Process");
		words.put("processes", "Processes");
		words.put("readyQueue", "Ready queue");
		words.put("resource", "Resource");
		words.put("resources", "Resources");
		words.put("responseTime", "Response time");
		words.put("showStatistics", "Show statistics");
		words.put("simulationAtInitialState", "Simulation at the initial state");
		words.put("simulationCompleted", "Simulation completed");
		words.put("state", "State");
		words.put("statistics", "Statistics");
		words.put("statisticsOfProcesses", "Process statistics");
		words.put("statisticsOfTheSimulation", "Simulation statistics");
		words.put("terminated", "Terminated");
		words.put("throughput", "Throughput");
		words.put("turnAround", "Turn around");
		words.put("waitingTime", "Waiting time");

		words.put("blockedState", "Blocked");
		words.put("executingState", "Running");
		words.put("readyState", "Ready");
		words.put("terminatedState", "Terminated");
		words.put("toActivateState", "About to be active");

		words.put("about", "About ");
		words.put("configurationSummary", "Configuration summary");
		words.put("defaultLayout", "Default layout");
		words.put("maximumLayout", "Maximum layout");
		words.put("exit", "Exit");
		words.put("file", "File");
		words.put("help", "Help");
		words.put("modifyConfiguration", "Modify");
		words.put("newConfiguration", "New");
		words.put("openConfiguration", "Open");
		words.put("save", "Save");
		words.put("simulation", "Simulation");
		words.put("views", "Views");
		words.put("exportMD", "Export (md)");
		words.put("exportYAML", "Export (yaml)");
		words.put("themes", "Themes");

		words.put("loadSavedConfigurationTT", "Load a saved configuration");
		words.put("modifyConfigurationTT", "Open the configuration panel to modify the current configuration");
		words.put("moveBackwardStepTT", "Move a step backward");
		words.put("moveForwardStepTT", "Move a step forward");
		words.put("moveToFinalStateTT", "Move to the final state");
		words.put("moveToInitialStateTT", "Move to the initial state");
		words.put("openConfigurationTT", "Open the configuration panel to start a new simulation");
		words.put("openHelpWindowTT", "Open the help window");
		words.put("playAutomaticAdvancementTT", "Play automatic simulation");
		words.put("saveConfigurationTT", "Save the configuration");
		words.put("setDelaySimulationTT", "Set the step size for simulation advancement");
		words.put("stopAutomaticAdvancementTT", "Pause automatic simulation");
		words.put("lafTT", "Theme applied immediately");

		words.put("abort", "Abort");
		words.put("no", "No");
		words.put("saveQ", "Do you want to save the configuration?");
		words.put("submit", "Submit");
		words.put("yes", "Yes");

		words.put("activationTime", "Activation time");
		words.put("assignmentPolicy", "Assignment policy");
		words.put("basePriority", "Base priority");
		words.put("ceilingPriority", "Ceiling priority");
		words.put("chooseTheSchedulingPolicy", "Choose the scheduling policy");
		words.put("executionTime", "Execution time");
		words.put("multiplicity", "Multiplicity");
		words.put("name", "Name");
		words.put("processName", "Process name");
		words.put("preemption", "Preemption");
		words.put("requestTime", "Request time");
		words.put("schedulingPolicy", "Scheduling policy");
		words.put("timeSlice", "Time slice");
		words.put("dataInput", "Data input");
		words.put("accessesToResources", "Resource usage");
		words.put("policies", "Policies");
		words.put("defaultName", "Default name");
		words.put("add", "Add");
		words.put("modify", "Modify");
		words.put("remove", "Remove");
		words.put("accept", "Accept");
		words.put("processParameters", "Process parameters");
		words.put("resourceParameters", "Resource parameters");
		words.put("preemptive", "Preemptive");
		words.put("ICPP", "ICPP");
		words.put("accessParameters", "Resource usage parameters");
		words.put("quantum", "Quantum");
		words.put("requestDuration", "Request duration");

		words.put("addNewRowTT", "Add new row");
		words.put("removeSelectedRowTT", "Remove the selected row");
		words.put("modifySelectedRowTT", "Modify the selected row");
		words.put("ICPPTT", "Immediate Ceiling Priority Protocol");
		words.put("onlyForTimeSharingPoliciesTT", "Only for time sharing scheduling policies");

		words.put("ER000", "Error000 - Rainbow configuration file not found or corrupted.\nInitialize default configuration");
		words.put("ER001", "Error001 - Opened file corrupted");
		words.put("ER002", "Error002 - File not saved");
		words.put("ER003", "Error003 - Simulation duration greater than 15000 ticks");
		words.put("ER004", "Error004 - Priority out of range");
		words.put("ER005", "Error005 - Execution time not positive");
		words.put("ER006", "Error006 - Resource request time not valid");
		words.put("ER007", "Error007 - Multiplicity not positive");
		words.put("ER008", "Error008 - Ceiling priority out of range");
		words.put("ER009", "Error009 - Access duration not valid");
		words.put("ER010", "Error010 - Incompatible access. See the table");
		words.put("error", "Error");
		words.put("language", "Language");
		words.put("zoom", "Zoom:");
		words.put("attributedHeld", "Attributed (Held)");
		words.put("requestBlocked", "Request (Blocked)");
		words.put("cpuIdle", "CPU Idle");
		words.put("noContentConfigured", "No content to display");
		words.put("lockProtocol", "Lock protocol");
		words.put("scenarioTitle", "Scenario title");
		words.put("scenarioDescription", "Description");
		words.put("schedClass", "Class");
		words.put("deadline", "Deadline");
		words.put("period", "Period");
		words.put("runtimeBudget", "Runtime");
		words.put("accessMode", "Mode");
		words.put("cpuCores", "CPU cores");
		words.put("periodicHorizon", "Periodic horizon");
		words.put("priorityBoosted", "Priority Boosted");
		words.put("icppViolation", "ICPP Violation");
		words.put("comparePolicies", "Compare policies...");
		words.put("pythonPolicy", "Python Policy...");
		words.put("openExample", "Open Example");
		words.put("playSpeed", "Interval (s)");
		words.put("userManual", "User Manual");
		words.put("openExternally", "Open Externally");
		words.put("linuxExamples", "Linux Real-World");
		words.put("windowsExamples", "Windows Real-World");
		words.put("macosExamples", "macOS Real-World");
		words.put("freebsdExamples", "FreeBSD Real-World");
		words.put("minixExamples", "MINIX 3 Microkernel");
		words.put("realtimeExamples", "Real-Time & Safety-Critical");
		words.put("classicExamples", "Classic CPU Scheduling");
		words.put("resourceExamples", "Resource Assignment & Deadlock");
		words.put("icppExamples", "ICPP (Priority Ceiling)");
		words.put("tickWord", "Tick");
		words.put("ticksUnit", "Ticks");
		words.put("benchmarkDimension", "Benchmark Dimension:");
		words.put("variantLabel", "Variant");
		words.put("coreLanes", "By Core");
		words.put("processLanes", "By Process");
		words.put("deadlinesOverlay", "Deadlines & Wait");
		words.put("systemTheme", "System");
		words.put("lightTheme", "Light");
		words.put("darkTheme", "Dark");
		words.put("colorblindPalette", "Colorblind-Safe Palette");
		words.put("exportCsv", "Export Statistics (csv)");
		words.put("exportGanttPng", "Save Workspace Screenshot (png)");
		words.put("yamlEditor", "YAML");
		words.put("applyYaml", "Apply YAML");
		words.put("dragDropHint", "Drop .yaml configuration file to load");
		words.put("chooseLanguage", "Select Language...");
		words.put("stepLabel", "Step:");
		words.put("randomLabel", "Random");
		words.put("statusInitial", "Initial");
		words.put("statusRunning", "Running");
		words.put("statusCompleted", "Completed");
		words.put("statusLoaded", "Loaded");
		words.put("statusSaved", "Saved");
		words.put("statusExported", "Exported");
		words.put("deadlineMet", "Met");
		words.put("deadlineMissed", "Missed");
		words.put("statusOk", "OK");
		words.put("nextEvent", "Next Event");
		words.put("eventAny", "Any Event");
		words.put("eventPriorityBoost", "Priority Boost");
		words.put("eventIcppViolation", "ICPP Violation");
		words.put("eventDeadlineMiss", "Deadline Miss");
		words.put("eventDeadlock", "Deadlock");
		words.put("exportCsvShort", "Export CSV");
		words.put("exportMarkdownShort", "Export Markdown");
		words.put("contextSwitchCost", "Context Switch Cost");
		words.put("migrationCost", "Migration Cost");
		words.put("cpuAffinity", "CPU Affinity");
		words.put("eventLog", "Event Log");
		words.put("priorityChartTitle", "Active Priority Over Time");
		words.put("browseExamples", "Browse Examples...");
		words.put("openRecent", "Open Recent");
		words.put("exportMenu", "Export");
		words.put("exportYamlOutput", "Export Simulation Data (YAML)...");
		words.put("keyboardShortcuts", "Keyboard Shortcuts");
		words.put("yamlSource", "YAML Source");
		words.put("copyYaml", "Copy YAML");
		words.put("applySelected", "Apply Selected");
		words.put("visualGanttDiff", "Visual Gantt Diff (A vs. B)");
		words.put("cpuUtilization", "CPU Utilization");
		words.put("jainsFairness", "Jain's Fairness");
		words.put("contextSwitches", "Context Switches");
		words.put("readyWait", "Ready Wait");
		words.put("blockedWait", "Blocked Wait");
		words.put("slowdown", "Slowdown");
		words.put("preemptions", "Preemptions");
		words.put("aiExamples", "AI & GPU Clusters");
		words.put("diagnosticsExamples", "Diagnostics & Edge Cases");
		words.put("perfExamples", "Performance & Stress Testing");
		words.put("fourQuadrantLayout", "4-Quadrant Layout");
	}

	/** Returns localized {@code assignment} label.
	 * @return localized text */
	public static String getAssignment() { return word("assignment"); }
	/** Returns localized {@code averageResponseTime} label.
	 * @return localized text */
	public static String getAverageResponseTime() { return word("averageResponseTime"); }
	/** Returns localized {@code averageTurnAround} label.
	 * @return localized text */
	public static String getAverageTurnAround() { return word("averageTurnAround"); }
	/** Returns localized {@code averageWaitingTime} label.
	 * @return localized text */
	public static String getAverageWaitingTime() { return word("averageWaitingTime"); }
	/** Returns localized {@code blockedProcesses} label.
	 * @return localized text */
	public static String getBlockedProcesses() { return word("blockedProcesses"); }
	/** Returns localized {@code configurationFile} label.
	 * @return localized text */
	public static String getConfigurationFile() { return word("configurationFile"); }
	/** Returns localized {@code cpuUsage} label.
	 * @return localized text */
	public static String getCpuUsage() { return word("cpuUsage"); }
	/** Returns localized {@code cpuUsagePercentage} label.
	 * @return localized text */
	public static String getCpuUsagePercentage() { return word("cpuUsagePercentage"); }
	/** Returns localized {@code deadlock} label.
	 * @return localized text */
	public static String getDeadlock() { return word("deadlock"); }
	/** Returns localized {@code deadlockSimulationTerminated} message.
	 * @return localized text */
	public static String getDeadlockSimulationTerminated() { return word("deadlockSimulationTerminated"); }
	/** Returns localized {@code delay} label.
	 * @return localized text */
	public static String getDelay() { return word("delay"); }
	/** Returns localized {@code graphOfResourcesAssignment} title.
	 * @return localized text */
	public static String getGraphOfResourcesAssignment() { return word("graphOfResourcesAssignment"); }
	/** Returns localized {@code graphOfRunningProcesses} title.
	 * @return localized text */
	public static String getGraphOfRunningProcesses() { return word("graphOfRunningProcesses"); }
	/** Returns localized {@code hideStatistics} label.
	 * @return localized text */
	public static String getHideStatistics() { return word("hideStatistics"); }
	/** Returns localized {@code noQueue} label.
	 * @return localized text */
	public static String getNoQueue() { return word("noQueue"); }
	/** Returns localized {@code process} label.
	 * @return localized text */
	public static String getProcess() { return word("process"); }
	/** Returns localized {@code processes} label.
	 * @return localized text */
	public static String getProcesses() { return word("processes"); }
	/** Returns localized {@code readyQueue} label.
	 * @return localized text */
	public static String getReadyQueue() { return word("readyQueue"); }
	/** Returns localized {@code resource} label.
	 * @return localized text */
	public static String getResource() { return word("resource"); }
	/** Returns localized {@code resources} label.
	 * @return localized text */
	public static String getResources() { return word("resources"); }
	/** Returns localized {@code responseTime} label.
	 * @return localized text */
	public static String getResponseTime() { return word("responseTime"); }
	/** Returns localized {@code showStatistics} label.
	 * @return localized text */
	public static String getShowStatistics() { return word("showStatistics"); }
	/** Returns localized {@code simulationAtInitialState} message.
	 * @return localized text */
	public static String getSimulationAtInitialState() { return word("simulationAtInitialState"); }
	/** Returns localized {@code simulationCompleted} message.
	 * @return localized text */
	public static String getSimulationCompleted() { return word("simulationCompleted"); }
	/** Returns localized {@code state} label.
	 * @return localized text */
	public static String getState() { return word("state"); }
	/** Returns localized {@code statistics} label.
	 * @return localized text */
	public static String getStatistics() { return word("statistics"); }
	/** Returns localized {@code statisticsOfProcesses} label.
	 * @return localized text */
	public static String getStatisticsOfProcesses() { return word("statisticsOfProcesses"); }
	/** Returns localized {@code statisticsOfTheSimulation} label.
	 * @return localized text */
	public static String getStatisticsOfTheSimulation() { return word("statisticsOfTheSimulation"); }
	/** Returns localized {@code terminated} label.
	 * @return localized text */
	public static String getTerminated() { return word("terminated"); }
	/** Returns localized {@code throughput} label.
	 * @return localized text */
	public static String getThroughput() { return word("throughput"); }
	/** Returns localized {@code turnAround} label.
	 * @return localized text */
	public static String getTurnAround() { return word("turnAround"); }
	/** Returns localized {@code waitingTime} label.
	 * @return localized text */
	public static String getWaitingTime() { return word("waitingTime"); }
	/** Returns localized {@code toActivateState} label.
	 * @return localized text */
	public static String getToActivateState() { return word("toActivateState"); }
	/** Returns localized {@code blockedState} label.
	 * @return localized text */
	public static String getBlockedState() { return word("blockedState"); }
	/** Returns localized {@code executingState} label.
	 * @return localized text */
	public static String getExecutingState() { return word("executingState"); }
	/** Returns localized {@code readyState} label.
	 * @return localized text */
	public static String getReadyState() { return word("readyState"); }
	/** Returns localized {@code terminatedState} label.
	 * @return localized text */
	public static String getTerminatedState() { return word("terminatedState"); }
	/** Returns localized About prefix label.
	 * @return localized text */
	public static String getAbout() { return word("about"); }
	/** Returns localized {@code configurationSummary} label.
	 * @return localized text */
	public static String getConfigurationSummary() { return word("configurationSummary"); }
	/** Returns localized {@code defaultLayout} label.
	 * @return localized text */
	public static String getDefaultLayout() { return word("defaultLayout"); }
	/** Returns localized {@code maximumLayout} label.
	 * @return localized text */
	public static String getMaximumLayout() { return word("maximumLayout"); }
	/** Returns localized {@code exit} label.
	 * @return localized text */
	public static String getExit() { return word("exit"); }
	/** Returns localized {@code help} label.
	 * @return localized text */
	public static String getHelp() { return word("help"); }
	/** Returns localized {@code file} label.
	 * @return localized text */
	public static String getFile() { return word("file"); }
	/** Returns localized {@code exportMD} label.
	 * @return localized text */
	public static String getExportMarkdown() { return word("exportMD"); }
	/** Returns localized {@code exportYAML} label.
	 * @return localized text */
	public static String getExportYAML() { return word("exportYAML"); }
	/** Returns localized {@code modifyConfiguration} label.
	 * @return localized text */
	public static String getModifyConfiguration() { return word("modifyConfiguration"); }
	/** Returns localized {@code newConfiguration} label.
	 * @return localized text */
	public static String getNewConfiguration() { return word("newConfiguration"); }
	/** Returns localized {@code openConfiguration} label.
	 * @return localized text */
	public static String getOpenConfiguration() { return word("openConfiguration"); }
	/** Returns localized {@code save} label.
	 * @return localized text */
	public static String getSave() { return word("save"); }
	/** Returns localized {@code simulation} label.
	 * @return localized text */
	public static String getSimulation() { return word("simulation"); }
	/** Returns localized {@code views} label.
	 * @return localized text */
	public static String getViews() { return word("views"); }
	/** Returns localized {@code themes} label.
	 * @return localized text */
	public static String getThemes() { return word("themes"); }
	/** Returns localized tooltip for loading a saved configuration.
	 * @return localized text */
	public static String getLoadSavedConfigurationTT() { return word("loadSavedConfigurationTT"); }
	/** Returns localized tooltip for modifying configuration.
	 * @return localized text */
	public static String getModifyConfigurationTT() { return word("modifyConfigurationTT"); }
	/** Returns localized tooltip for moving backward.
	 * @return localized text */
	public static String getMoveBackwardStepTT() { return word("moveBackwardStepTT"); }
	/** Returns localized tooltip for moving forward.
	 * @return localized text */
	public static String getMoveForwardStepTT() { return word("moveForwardStepTT"); }
	/** Returns localized tooltip for jumping to final state.
	 * @return localized text */
	public static String getMoveToFinalStateTT() { return word("moveToFinalStateTT"); }
	/** Returns localized tooltip for resetting to initial state.
	 * @return localized text */
	public static String getMoveToInitialStateTT() { return word("moveToInitialStateTT"); }
	/** Returns localized tooltip for opening a configuration file.
	 * @return localized text */
	public static String getOpenConfigurationTT() { return word("openConfigurationTT"); }
	/** Returns localized tooltip for opening help.
	 * @return localized text */
	public static String getOpenHelpWindowTT() { return word("openHelpWindowTT"); }
	/** Returns localized tooltip for starting playback.
	 * @return localized text */
	public static String getPlayAutomaticAdvancementTT() { return word("playAutomaticAdvancementTT"); }
	/** Returns localized tooltip for saving configuration.
	 * @return localized text */
	public static String getSaveConfigurationTT() { return word("saveConfigurationTT"); }
	/** Returns localized tooltip for step size spinner.
	 * @return localized text */
	public static String getSetDelaySimulationTT() { return word("setDelaySimulationTT"); }
	/** Returns localized tooltip for stopping advancement.
	 * @return localized text */
	public static String getStopAutomaticAdvancementTT() { return word("stopAutomaticAdvancementTT"); }
	/** Returns localized {@code abort} label.
	 * @return localized text */
	public static String getAbort() { return word("abort"); }
	/** Returns localized {@code no} label.
	 * @return localized text */
	public static String getNo() { return word("no"); }
	/** Returns localized save confirmation prompt.
	 * @return localized text */
	public static String getSaveQ() { return word("saveQ"); }
	/** Returns localized {@code submit} label.
	 * @return localized text */
	public static String getSubmit() { return word("submit"); }
	/** Returns localized {@code yes} label.
	 * @return localized text */
	public static String getYes() { return word("yes"); }
	/** Returns localized {@code activationTime} label.
	 * @return localized text */
	public static String getActivationTime() { return word("activationTime"); }
	/** Returns localized {@code assignmentPolicy} label.
	 * @return localized text */
	public static String getAssignmentPolicy() { return word("assignmentPolicy"); }
	/** Returns localized {@code basePriority} label.
	 * @return localized text */
	public static String getBasePriority() { return word("basePriority"); }
	/** Returns localized {@code ceilingPriority} label.
	 * @return localized text */
	public static String getCeilingPriority() { return word("ceilingPriority"); }
	/** Returns localized {@code chooseTheSchedulingPolicy} label.
	 * @return localized text */
	public static String getChooseTheSchedulingPolicy() { return word("chooseTheSchedulingPolicy"); }
	/** Returns localized {@code executionTime} label.
	 * @return localized text */
	public static String getExecutionTime() { return word("executionTime"); }
	/** Returns localized {@code multiplicity} label.
	 * @return localized text */
	public static String getMultiplicity() { return word("multiplicity"); }
	/** Returns localized {@code name} label.
	 * @return localized text */
	public static String getName() { return word("name"); }
	/** Returns localized {@code processName} label.
	 * @return localized text */
	public static String getProcessName() { return word("processName"); }
	/** Returns localized {@code preemption} label.
	 * @return localized text */
	public static String getPreemption() { return word("preemption"); }
	/** Returns localized {@code requestTime} label.
	 * @return localized text */
	public static String getRequestTime() { return word("requestTime"); }
	/** Returns localized {@code schedulingPolicy} label.
	 * @return localized text */
	public static String getSchedulingPolicy() { return word("schedulingPolicy"); }
	/** Returns localized {@code timeSlice} label.
	 * @return localized text */
	public static String getTimeSlice() { return word("timeSlice"); }
	/** Returns localized {@code dataInput} label.
	 * @return localized text */
	public static String getDataInput() { return word("dataInput"); }
	/** Returns localized {@code accessesToResources} label.
	 * @return localized text */
	public static String getAccessesToResources() { return word("accessesToResources"); }
	/** Returns localized {@code policies} label.
	 * @return localized text */
	public static String getPolicies() { return word("policies"); }
	/** Returns localized {@code defaultName} label.
	 * @return localized text */
	public static String getDefaultName() { return word("defaultName"); }
	/** Returns localized {@code add} label.
	 * @return localized text */
	public static String getAdd() { return word("add"); }
	/** Returns localized {@code modify} label.
	 * @return localized text */
	public static String getModify() { return word("modify"); }
	/** Returns localized {@code remove} label.
	 * @return localized text */
	public static String getRemove() { return word("remove"); }
	/** Returns localized {@code accept} label.
	 * @return localized text */
	public static String getAccept() { return word("accept"); }
	/** Returns localized {@code processParameters} label.
	 * @return localized text */
	public static String getProcessParameters() { return word("processParameters"); }
	/** Returns localized {@code resourceParameters} label.
	 * @return localized text */
	public static String getResourceParameters() { return word("resourceParameters"); }
	/** Returns localized {@code preemptive} label.
	 * @return localized text */
	public static String getPreemptive() { return word("preemptive"); }
	/** Returns localized {@code ICPP} label.
	 * @return localized text */
	public static String getICPP() { return word("ICPP"); }
	/** Returns localized {@code accessParameters} label.
	 * @return localized text */
	public static String getAccessParameters() { return word("accessParameters"); }
	/** Returns localized {@code quantum} label.
	 * @return localized text */
	public static String getQuantum() { return word("quantum"); }
	/** Returns localized error {@code ER000}.
	 * @return localized text */
	public static String getER000() { return word("ER000"); }
	/** Returns localized error {@code ER001}.
	 * @return localized text */
	public static String getER001() { return word("ER001"); }
	/** Returns localized error {@code ER002}.
	 * @return localized text */
	public static String getER002() { return word("ER002"); }
	/** Returns localized error {@code ER003}.
	 * @return localized text */
	public static String getER003() { return word("ER003"); }
	/** Returns localized error {@code ER004}.
	 * @return localized text */
	public static String getER004() { return word("ER004"); }
	/** Returns localized error {@code ER005}.
	 * @return localized text */
	public static String getER005() { return word("ER005"); }
	/** Returns localized error {@code ER006}.
	 * @return localized text */
	public static String getER006() { return word("ER006"); }
	/** Returns localized error {@code ER007}.
	 * @return localized text */
	public static String getER007() { return word("ER007"); }
	/** Returns localized error {@code ER008}.
	 * @return localized text */
	public static String getER008() { return word("ER008"); }
	/** Returns localized error {@code ER009}.
	 * @return localized text */
	public static String getER009() { return word("ER009"); }
	/** Returns localized error {@code ER010}.
	 * @return localized text */
	public static String getER010() { return word("ER010"); }
	/** Returns localized {@code error} label.
	 * @return localized text */
	public static String getError() { return word("error"); }
	/** Returns localized {@code language} label.
	 * @return localized text */
	public static String getLanguage() { return word("language"); }
	/** Returns localized tooltip for adding a table row.
	 * @return localized text */
	public static String getAddNewRowTT() { return word("addNewRowTT"); }
	/** Returns localized ICPP tooltip.
	 * @return localized text */
	public static String getICPPTT() { return word("ICPPTT"); }
	/** Returns localized tooltip for modifying selected row.
	 * @return localized text */
	public static String getModifySelectedRowTT() { return word("modifySelectedRowTT"); }
	/** Returns localized tooltip noting quantum applies only to time-sharing policies.
	 * @return localized text */
	public static String getOnlyForTimeSharingPoliciesTT() { return word("onlyForTimeSharingPoliciesTT"); }
	/** Returns localized tooltip for removing selected row.
	 * @return localized text */
	public static String getRemoveSelectedRowTT() { return word("removeSelectedRowTT"); }
	/** Returns localized {@code requestDuration} label.
	 * @return localized text */
	public static String getRequestDuration() { return word("requestDuration"); }
	/** Returns localized theme/look-and-feel tooltip.
	 * @return localized text */
	public static String getLookAndFeelTT() { return word("lafTT"); }
	/** Returns localized zoom control label.
	 * @return localized text */
	public static String getZoom() { return word("zoom"); }
	/** Returns localized Resource Allocation Graph held-edge legend.
	 * @return localized text */
	public static String getAttributedHeld() { return word("attributedHeld"); }
	/** Returns localized Resource Allocation Graph blocked-request legend.
	 * @return localized text */
	public static String getRequestBlocked() { return word("requestBlocked"); }
	/** Returns localized idle CPU tooltip text.
	 * @return localized text */
	public static String getCpuIdle() { return word("cpuIdle"); }
	/** Returns localized empty-graph message.
	 * @return localized text */
	public static String getNoContentConfigured() { return word("noContentConfigured"); }
	/** Returns localized lock protocol label.
	 * @return localized text */
	public static String getLockProtocol() { return word("lockProtocol"); }
	/** Returns localized scenario title label.
	 * @return localized text */
	public static String getScenarioTitle() { return word("scenarioTitle"); }
	/** Returns localized scenario description label.
	 * @return localized text */
	public static String getScenarioDescription() { return word("scenarioDescription"); }
	/** Returns localized process scheduling class label.
	 * @return localized text */
	public static String getSchedulingClass() { return word("schedClass"); }
	/** Returns localized relative deadline label.
	 * @return localized text */
	public static String getDeadline() { return word("deadline"); }
	/** Returns localized periodic activation interval label.
	 * @return localized text */
	public static String getPeriod() { return word("period"); }
	/** Returns localized CPU runtime budget label.
	 * @return localized text */
	public static String getRuntimeBudget() { return word("runtimeBudget"); }
	/** Returns localized resource lock acquisition mode label.
	 * @return localized text */
	public static String getAccessMode() { return word("accessMode"); }
	/** Returns localized CPU core count label.
	 * @return localized text */
	public static String getCpuCores() { return word("cpuCores"); }
	/** Returns localized periodic horizon label.
	 * @return localized text */
	public static String getPeriodicHorizon() { return word("periodicHorizon"); }
	/** Returns localized priority-boost status label.
	 * @return localized text */
	public static String getPriorityBoosted() { return word("priorityBoosted"); }
	/** Returns localized ICPP violation status label.
	 * @return localized text */
	public static String getIcppViolation() { return word("icppViolation"); }
	/** Returns localized policy-comparison menu label.
	 * @return localized text */
	public static String getComparePolicies() { return word("comparePolicies"); }
	/** Returns localized custom Python policy dialog menu label.
	 * @return localized text */
	public static String getPythonPolicy() { return word("pythonPolicy"); }
	/** Returns localized open-example menu label.
	 * @return localized text */
	public static String getOpenExample() { return word("openExample"); }
	/** Returns localized auto-play interval speed label.
	 * @return localized text */
	public static String getPlaySpeed() { return word("playSpeed"); }
	/** Returns localized User Manual dialog title label.
	 * @return localized text */
	public static String getUserManual() { return word("userManual"); }
	/** Returns localized external-open button label.
	 * @return localized text */
	public static String getOpenExternally() { return word("openExternally"); }
	/** Returns localized Linux real-world examples submenu label.
	 * @return localized text */
	public static String getLinuxExamples() { return word("linuxExamples"); }
	/** Returns localized Windows real-world examples submenu label.
	 * @return localized text */
	public static String getWindowsExamples() { return word("windowsExamples"); }
	/** Returns localized macOS real-world examples submenu label.
	 * @return localized text */
	public static String getMacosExamples() { return word("macosExamples"); }
	/** Returns localized FreeBSD real-world examples submenu label.
	 * @return localized text */
	public static String getFreebsdExamples() { return word("freebsdExamples"); }
	/** Returns localized MINIX 3 microkernel examples submenu label.
	 * @return localized text */
	public static String getMinixExamples() { return word("minixExamples"); }
	/** Returns localized real-time &amp; safety-critical examples submenu label.
	 * @return localized text */
	public static String getRealtimeExamples() { return word("realtimeExamples"); }
	/** Returns localized classic CPU scheduling examples submenu label.
	 * @return localized text */
	public static String getClassicExamples() { return word("classicExamples"); }
	/** Returns localized resource assignment &amp; deadlock examples submenu label.
	 * @return localized text */
	public static String getResourceExamples() { return word("resourceExamples"); }
	/** Returns localized ICPP priority ceiling examples submenu label.
	 * @return localized text */
	public static String getIcppExamples() { return word("icppExamples"); }
	/** Returns localized singular simulation tick label.
	 * @return localized text */
	public static String getTickWord() { return word("tickWord"); }
	/** Returns localized plural simulation ticks axis/column label.
	 * @return localized text */
	public static String getTicksUnit() { return word("ticksUnit"); }
	/** Returns localized benchmark comparison selector label.
	 * @return localized text */
	public static String getBenchmarkDimension() { return word("benchmarkDimension"); }
	/** Returns localized policy variant column label.
	 * @return localized text */
	public static String getVariantLabel() { return word("variantLabel"); }
	/** Returns localized Gantt per-core view mode label.
	 * @return localized text */
	public static String getCoreLanes() { return word("coreLanes"); }
	/** Returns localized Gantt per-process view mode label.
	 * @return localized text */
	public static String getProcessLanes() { return word("processLanes"); }
	/** Returns localized Gantt deadline &amp; wait overlay toggle label.
	 * @return localized text */
	public static String getDeadlinesOverlay() { return word("deadlinesOverlay"); }
	/** Returns localized OS-following system theme label.
	 * @return localized text */
	public static String getSystemTheme() { return word("systemTheme"); }
	/** Returns localized light theme label.
	 * @return localized text */
	public static String getLightTheme() { return word("lightTheme"); }
	/** Returns localized dark theme label.
	 * @return localized text */
	public static String getDarkTheme() { return word("darkTheme"); }
	/** Returns localized colorblind-safe palette toggle label.
	 * @return localized text */
	public static String getColorblindPalette() { return word("colorblindPalette"); }
	/** Returns localized statistics CSV export menu label.
	 * @return localized text */
	public static String getExportCsv() { return word("exportCsv"); }
	/** Returns localized Gantt PNG snapshot menu label.
	 * @return localized text */
	public static String getExportGanttPng() { return word("exportGanttPng"); }
	/** Returns localized YAML editor tab label.
	 * @return localized text */
	public static String getYamlEditor() { return word("yamlEditor"); }
	/** Returns localized Apply YAML button label.
	 * @return localized text */
	public static String getApplyYaml() { return word("applyYaml"); }
	/** Returns localized YAML drag-and-drop prompt label.
	 * @return localized text */
	public static String getDragDropHint() { return word("dragDropHint"); }
	/** Returns localized language picker menu item and dialog label.
	 * @return localized text */
	public static String getChooseLanguage() { return word("chooseLanguage"); }
	/** Returns localized step-count label.
	 * @return localized text */
	public static String getStepLabel() { return word("stepLabel"); }
	/** Returns localized random configuration menu item label.
	 * @return localized text */
	public static String getRandomLabel() { return word("randomLabel"); }
	/** Returns localized initial status badge text.
	 * @return localized text */
	public static String getStatusInitial() { return word("statusInitial"); }
	/** Returns localized running status badge text.
	 * @return localized text */
	public static String getStatusRunning() { return word("statusRunning"); }
	/** Returns localized completed status badge text.
	 * @return localized text */
	public static String getStatusCompleted() { return word("statusCompleted"); }
	/** Returns localized loaded status badge text.
	 * @return localized text */
	public static String getStatusLoaded() { return word("statusLoaded"); }
	/** Returns localized saved status badge text.
	 * @return localized text */
	public static String getStatusSaved() { return word("statusSaved"); }
	/** Returns localized exported status badge text.
	 * @return localized text */
	public static String getStatusExported() { return word("statusExported"); }
	/** Returns localized deadline met indicator.
	 * @return localized text */
	public static String getDeadlineMet() { return word("deadlineMet"); }
	/** Returns localized deadline missed indicator.
	 * @return localized text */
	public static String getDeadlineMissed() { return word("deadlineMissed"); }
	/** Returns localized OK status indicator.
	 * @return localized text */
	public static String getStatusOk() { return word("statusOk"); }
	/** Returns localized run-to-next-event button label.
	 * @return localized text */
	public static String getNextEvent() { return word("nextEvent"); }
	/** Returns localized any-event filter label.
	 * @return localized text */
	public static String getEventAny() { return word("eventAny"); }
	/** Returns localized priority-boost event filter label.
	 * @return localized text */
	public static String getEventPriorityBoost() { return word("eventPriorityBoost"); }
	/** Returns localized ICPP-violation event filter label.
	 * @return localized text */
	public static String getEventIcppViolation() { return word("eventIcppViolation"); }
	/** Returns localized deadline-miss event filter label.
	 * @return localized text */
	public static String getEventDeadlineMiss() { return word("eventDeadlineMiss"); }
	/** Returns localized deadlock event filter label.
	 * @return localized text */
	public static String getEventDeadlock() { return word("eventDeadlock"); }
	/** Returns localized short CSV export button label.
	 * @return localized text */
	public static String getExportCsvShort() { return word("exportCsvShort"); }
	/** Returns localized short Markdown export button label.
	 * @return localized text */
	public static String getExportMarkdownShort() { return word("exportMarkdownShort"); }
	/** Returns localized context-switch overhead field label.
	 * @return localized text */
	public static String getContextSwitchCost() { return word("contextSwitchCost"); }
	/** Returns localized SMP migration overhead field label.
	 * @return localized text */
	public static String getMigrationCost() { return word("migrationCost"); }
	/** Returns localized CPU affinity core mask field label.
	 * @return localized text */
	public static String getCpuAffinity() { return word("cpuAffinity"); }
	/** Returns localized Event Log view label.
	 * @return localized text */
	public static String getEventLog() { return word("eventLog"); }
	/** Returns localized Active Priority Over Time chart title.
	 * @return localized text */
	public static String getPriorityChartTitle() { return word("priorityChartTitle"); }
	/** Returns localized Browse Examples dialog menu label.
	 * @return localized text */
	public static String getBrowseExamples() { return word("browseExamples"); }
	/** Returns localized Open Recent submenu label.
	 * @return localized text */
	public static String getOpenRecent() { return word("openRecent"); }
	/** Returns localized Export submenu label.
	 * @return localized text */
	public static String getExportMenu() { return word("exportMenu"); }
	/** Returns localized full YAML simulation output export label.
	 * @return localized text */
	public static String getExportYamlOutput() { return word("exportYamlOutput"); }
	/** Returns localized Keyboard Shortcuts menu and dialog title.
	 * @return localized text */
	public static String getKeyboardShortcuts() { return word("keyboardShortcuts"); }
	/** Returns localized YAML Source tab label.
	 * @return localized text */
	public static String getYamlSource() { return word("yamlSource"); }
	/** Returns localized Copy YAML button label.
	 * @return localized text */
	public static String getCopyYaml() { return word("copyYaml"); }
	/** Returns localized Apply Selected button label.
	 * @return localized text */
	public static String getApplySelected() { return word("applySelected"); }
	/** Returns localized Visual Gantt Diff tab label.
	 * @return localized text */
	public static String getVisualGanttDiff() { return word("visualGanttDiff"); }
	/** Returns localized CPU Utilization KPI card label.
	 * @return localized text */
	public static String getCpuUtilization() { return word("cpuUtilization"); }
	/** Returns localized Jain's Fairness Index KPI card label.
	 * @return localized text */
	public static String getJainsFairness() { return word("jainsFairness"); }
	/** Returns localized Context Switches KPI card label.
	 * @return localized text */
	public static String getContextSwitches() { return word("contextSwitches"); }
	/** Returns localized Ready-Queue Wait column label.
	 * @return localized text */
	public static String getReadyWait() { return word("readyWait"); }
	/** Returns localized Resource-Blocked Wait column label.
	 * @return localized text */
	public static String getBlockedWait() { return word("blockedWait"); }
	/** Returns localized Normalized Turnaround (Slowdown) column label.
	 * @return localized text */
	public static String getSlowdown() { return word("slowdown"); }
	/** Returns localized Preemptions column label.
	 * @return localized text */
	public static String getPreemptions() { return word("preemptions"); }
	/** Returns localized AI &amp; GPU Clusters examples submenu label.
	 * @return localized text */
	public static String getAiExamples() { return word("aiExamples"); }
	/** Returns localized Diagnostics &amp; Edge Cases examples submenu label.
	 * @return localized text */
	public static String getDiagnosticsExamples() { return word("diagnosticsExamples"); }
	/** Returns localized Performance &amp; Stress Testing examples submenu label.
	 * @return localized text */
	public static String getPerfExamples() { return word("perfExamples"); }
	/** Returns localized 4-Quadrant Layout preset menu label.
	 * @return localized text */
	public static String getFourQuadrantLayout() { return word("fourQuadrantLayout"); }
}
