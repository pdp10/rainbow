package org.rainbow.io;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.ObjectInputStream;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.rainbow.config.InputControl;
import org.rainbow.data.Access;
import org.rainbow.data.AccessMode;
import org.rainbow.data.ConcurrencyProtocol;
import org.rainbow.data.Configuration;
import org.rainbow.data.NoPreemptiveResource;
import org.rainbow.data.PreemptiveResource;
import org.rainbow.data.Resource;
import org.rainbow.data.SchedulingClass;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.language.Language;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/**
 * UI-independent persistence service for reading and writing Rainbow
 * configurations (YAML v2.0 conforming to {@code schemas/rainbow-configuration.schema.json},
 * HTML export, and legacy FCS import).
 */
public class ConfigurationFileService {

	private static final String SCHEMA_VERSION = "2.0";

	private static final Set<String> ROOT_KEYS = Set.of(
			"version", "metadata", "schedulingPolicy", "assignmentPolicy", "timeSlice",
			"concurrencyProtocol", "cpuCores", "periodicHorizon",
			"processes", "resources", "accesses");

	private static final Set<String> METADATA_KEYS = Set.of("title", "category", "description");

	private static final Set<String> PROCESS_KEYS = Set.of(
			"name", "activationTime", "executionTime", "basePriority",
			"schedulingClass", "deadline", "period", "runtime");

	private static final Set<String> RESOURCE_KEYS = Set.of(
			"name", "preemptive", "multiplicity", "ceilingPriority");

	private static final Set<String> ACCESS_KEYS = Set.of(
			"processName", "resourceName", "requestTime", "requestDuration", "mode");

	private static final Set<String> PROTOCOL_TOKENS = Set.of(
			"NONE", "ICPP", "PRIORITY_INHERITANCE");

	private static final Set<String> SCHED_CLASS_TOKENS = Set.of(
			"AUTO", "OTHER", "SCHED_OTHER", "BATCH", "SCHED_BATCH",
			"IDLE", "SCHED_IDLE", "FIFO", "SCHED_FIFO",
			"RR", "SCHED_RR", "DEADLINE", "SCHED_DEADLINE");

	private static final Set<String> ACCESS_MODE_TOKENS = Set.of(
			"WRITE", "EXCLUSIVE", "READ", "SHARED");

	/**
	 * Creates a new configuration persistence service.
	 */
	public ConfigurationFileService() {
	}

	/**
	 * Loads and validates a simulation configuration from a YAML file conforming to
	 * {@code schemas/rainbow-configuration.schema.json}.
	 *
	 * @param file source YAML configuration file
	 * @return the parsed {@link Configuration}
	 * @throws IOException if the file does not exist, cannot be parsed, or violates schema/domain constraints
	 */
	public Configuration loadYaml(File file) throws IOException {
		if (file == null || !file.isFile()) {
			throw new IOException("Configuration file does not exist.");
		}
		try (Reader reader = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
			LoaderOptions loaderOptions = new LoaderOptions();
			loaderOptions.setAllowDuplicateKeys(false);
			loaderOptions.setMaxAliasesForCollections(50);
			Yaml yaml = new Yaml(new SafeConstructor(loaderOptions));
			Object parsed = yaml.load(reader);
			Map<String, Object> root = requireMap(parsed, "root document");
			rejectUnknownKeys(root, ROOT_KEYS, "root document");

			String version = requireString(root, "version", "root document");
			if (!SCHEMA_VERSION.equals(version)) {
				throw new IOException("Unsupported configuration version: " + version
						+ " (expected " + SCHEMA_VERSION + ")");
			}

			String schedulingPolicy = requireString(root, "schedulingPolicy", "root document");
			if (InputControl.isSchedulingPolicyWrong(schedulingPolicy)) {
				throw new IOException("Scheduling policy is not valid: " + schedulingPolicy);
			}
			String assignmentPolicy = requireString(root, "assignmentPolicy", "root document");
			if (InputControl.isAssignmentPolicyWrong(assignmentPolicy)) {
				throw new IOException("Assignment policy is not valid: " + assignmentPolicy);
			}
			int timeSlice = requireInt(root, "timeSlice", "root document");
			if (InputControl.isQuantumWrong(String.valueOf(timeSlice))) {
				throw new IOException("Time slice is not valid: " + timeSlice);
			}

			ConcurrencyProtocol protocol = ConcurrencyProtocol.NONE;
			if (root.containsKey("concurrencyProtocol") && root.get("concurrencyProtocol") != null) {
				String rawProto = requireString(root, "concurrencyProtocol", "root document");
				if (!PROTOCOL_TOKENS.contains(rawProto)) {
					throw new IOException("Invalid concurrencyProtocol: " + rawProto);
				}
				protocol = ConcurrencyProtocol.fromName(rawProto);
			}

			int cpuCores = 1;
			if (root.containsKey("cpuCores") && root.get("cpuCores") != null) {
				cpuCores = requireInt(root, "cpuCores", "root document");
				if (cpuCores < 1 || cpuCores > 16) {
					throw new IOException("cpuCores must be between 1 and 16: " + cpuCores);
				}
			}

			int periodicHorizon = 0;
			if (root.containsKey("periodicHorizon") && root.get("periodicHorizon") != null) {
				periodicHorizon = requireInt(root, "periodicHorizon", "root document");
				if (periodicHorizon < 0) {
					throw new IOException("periodicHorizon must be >= 0: " + periodicHorizon);
				}
			}

			String metaTitle = "";
			String metaCategory = "";
			String metaDescription = "";
			if (root.containsKey("metadata") && root.get("metadata") != null) {
				Map<String, Object> meta = requireMap(root.get("metadata"), "metadata");
				rejectUnknownKeys(meta, METADATA_KEYS, "metadata");
				metaTitle = optionalString(meta, "title", "metadata");
				metaCategory = optionalString(meta, "category", "metadata");
				metaDescription = optionalString(meta, "description", "metadata");
			}

			List<Object> rawProcesses = requireList(root, "processes", "root document");
			if (rawProcesses.isEmpty()) {
				throw new IOException("Configuration must declare at least one process.");
			}
			ArrayList<SimulatedProcess> processes = parseProcesses(rawProcesses);
			ArrayList<Resource> resources = parseResources(optionalList(root, "resources", "root document"));
			parseAccesses(optionalList(root, "accesses", "root document"), processes, resources);

			Configuration conf = new Configuration(
					assignmentPolicy, schedulingPolicy, processes, resources, timeSlice);
			conf.setConcurrencyProtocol(protocol);
			conf.setCpuCores(cpuCores);
			conf.setPeriodicHorizon(periodicHorizon);
			conf.setTitle(metaTitle);
			conf.setCategory(metaCategory);
			conf.setDescription(metaDescription);
			return conf;
		} catch (IOException e) {
			throw e;
		} catch (Exception e) {
			throw new IOException("Failed to parse YAML configuration file: " + file.getName(), e);
		}
	}

	private static ArrayList<SimulatedProcess> parseProcesses(List<Object> rawProcesses) throws IOException {
		ArrayList<SimulatedProcess> processes = new ArrayList<SimulatedProcess>();
		int nextProcessId = 1;
		for (int i = 0; i < rawProcesses.size(); i++) {
			String ctx = "processes[" + i + "]";
			Map<String, Object> entry = requireMap(rawProcesses.get(i), ctx);
			rejectUnknownKeys(entry, PROCESS_KEYS, ctx);

			String name = requireString(entry, "name", ctx);
			int at = requireInt(entry, "activationTime", ctx);
			int et = requireInt(entry, "executionTime", ctx);
			int prio = requireInt(entry, "basePriority", ctx);

			for (SimulatedProcess existing : processes) {
				if (existing.getName().equals(name)) {
					throw new IOException("Duplicate process name: " + name);
				}
			}
			if (InputControl.isProcessWrong(String.valueOf(at), String.valueOf(et), String.valueOf(prio))) {
				throw new IOException("Invalid process parameters for: " + name);
			}

			SimulatedProcess proc = new SimulatedProcess(nextProcessId++, name, at, et, prio);
			if (entry.containsKey("schedulingClass") && entry.get("schedulingClass") != null) {
				String rawClass = requireString(entry, "schedulingClass", ctx);
				if (!SCHED_CLASS_TOKENS.contains(rawClass.toUpperCase(Locale.ROOT))) {
					throw new IOException("Invalid schedulingClass for " + name + ": " + rawClass);
				}
				proc.setSchedulingClass(SchedulingClass.fromName(rawClass));
			}
			if (entry.containsKey("deadline") && entry.get("deadline") != null) {
				int dl = requireInt(entry, "deadline", ctx);
				if (dl < 0) {
					throw new IOException("Negative deadline for " + name + ": " + dl);
				}
				proc.setRelativeDeadline(dl);
			}
			if (entry.containsKey("period") && entry.get("period") != null) {
				int period = requireInt(entry, "period", ctx);
				if (period < 0) {
					throw new IOException("Negative period for " + name + ": " + period);
				}
				proc.setPeriod(period);
			}
			if (entry.containsKey("runtime") && entry.get("runtime") != null) {
				int runtime = requireInt(entry, "runtime", ctx);
				if (runtime < 0) {
					throw new IOException("Negative runtime for " + name + ": " + runtime);
				}
				proc.setRuntimeBudget(runtime);
			}
			processes.add(proc);
		}
		return processes;
	}

	private static ArrayList<Resource> parseResources(List<Object> rawResources) throws IOException {
		ArrayList<Resource> resources = new ArrayList<Resource>();
		for (int i = 0; i < rawResources.size(); i++) {
			String ctx = "resources[" + i + "]";
			Map<String, Object> entry = requireMap(rawResources.get(i), ctx);
			rejectUnknownKeys(entry, RESOURCE_KEYS, ctx);

			String name = requireString(entry, "name", ctx);
			boolean preemptive = requireBoolean(entry, "preemptive", ctx);
			int mult = requireInt(entry, "multiplicity", ctx);

			for (Resource existing : resources) {
				if (existing.getName().equals(name)) {
					throw new IOException("Duplicate resource name: " + name);
				}
			}
			if (preemptive) {
				if (InputControl.isPreemptiveResourceWrong(String.valueOf(mult))) {
					throw new IOException("Invalid preemptive resource: " + name);
				}
				resources.add(new PreemptiveResource(name, mult));
			} else {
				int ceil = requireInt(entry, "ceilingPriority", ctx);
				if (InputControl.isNoPreemptiveResourceWrong(String.valueOf(mult), String.valueOf(ceil))) {
					throw new IOException("Invalid non-preemptive resource: " + name);
				}
				resources.add(new NoPreemptiveResource(name, mult, ceil));
			}
		}
		return resources;
	}

	private static void parseAccesses(
			List<Object> rawAccesses,
			List<SimulatedProcess> processes,
			List<Resource> resources) throws IOException {
		for (int i = 0; i < rawAccesses.size(); i++) {
			String ctx = "accesses[" + i + "]";
			Map<String, Object> entry = requireMap(rawAccesses.get(i), ctx);
			rejectUnknownKeys(entry, ACCESS_KEYS, ctx);

			String pName = requireString(entry, "processName", ctx);
			String rName = requireString(entry, "resourceName", ctx);
			int reqTime = requireInt(entry, "requestTime", ctx);
			int reqDur = requireInt(entry, "requestDuration", ctx);
			AccessMode mode = AccessMode.EXCLUSIVE;
			if (entry.containsKey("mode") && entry.get("mode") != null) {
				String rawMode = requireString(entry, "mode", ctx);
				if (!ACCESS_MODE_TOKENS.contains(rawMode.toUpperCase(Locale.ROOT))) {
					throw new IOException("Invalid access mode for " + pName + " -> " + rName + ": " + rawMode);
				}
				mode = AccessMode.fromName(rawMode);
			}

			SimulatedProcess targetProc = null;
			for (SimulatedProcess p : processes) {
				if (p.getName().equals(pName)) {
					targetProc = p;
					break;
				}
			}
			Resource targetRes = null;
			for (Resource r : resources) {
				if (r.getName().equals(rName)) {
					targetRes = r;
					break;
				}
			}
			if (targetProc == null || targetRes == null) {
				throw new IOException("Access references unknown process or resource: " + pName + " -> " + rName);
			}
			if (InputControl.isAccessWrong(
					String.valueOf(targetProc.getActivationTime()),
					String.valueOf(targetProc.getExecutionTime()),
					String.valueOf(reqTime),
					String.valueOf(reqDur))) {
				throw new IOException("Invalid access timing for " + pName + " -> " + rName);
			}
			if (!targetProc.addNewAccessRequest(targetRes, reqTime, reqDur, mode)) {
				throw new IOException("Conflicting access for " + pName + " -> " + rName);
			}
		}
	}

	/**
	 * Writes a simulation configuration to a schema-compliant YAML file.
	 *
	 * @param configuration configuration to serialize
	 * @param file          destination YAML file
	 * @throws IOException              if an I/O error occurs while writing
	 * @throws IllegalArgumentException if {@code configuration} or {@code file} is {@code null}
	 */
	public void saveYaml(Configuration configuration, File file) throws IOException {
		if (configuration == null || file == null) {
			throw new IllegalArgumentException("configuration and file must not be null");
		}
		Map<String, Object> root = new LinkedHashMap<String, Object>();
		root.put("version", SCHEMA_VERSION);

		if (!configuration.getTitle().isEmpty()
				|| !configuration.getCategory().isEmpty()
				|| !configuration.getDescription().isEmpty()) {
			Map<String, Object> meta = new LinkedHashMap<String, Object>();
			if (!configuration.getTitle().isEmpty()) {
				meta.put("title", configuration.getTitle());
			}
			if (!configuration.getCategory().isEmpty()) {
				meta.put("category", configuration.getCategory());
			}
			if (!configuration.getDescription().isEmpty()) {
				meta.put("description", configuration.getDescription());
			}
			root.put("metadata", meta);
		}

		root.put("schedulingPolicy", configuration.getSchedulingPolicy());
		root.put("assignmentPolicy", configuration.getAssignmentPolicy());
		root.put("timeSlice", configuration.getTimeSlice());
		root.put("concurrencyProtocol", configuration.getConcurrencyProtocol().name());
		if (configuration.getCpuCores() > 1) {
			root.put("cpuCores", configuration.getCpuCores());
		}
		if (configuration.getPeriodicHorizon() > 0) {
			root.put("periodicHorizon", configuration.getPeriodicHorizon());
		}

		List<Map<String, Object>> processList = new ArrayList<Map<String, Object>>();
		for (SimulatedProcess p : configuration.getProcesses()) {
			Map<String, Object> item = new LinkedHashMap<String, Object>();
			item.put("name", p.getName());
			item.put("activationTime", p.getActivationTime());
			item.put("executionTime", p.getExecutionTime());
			item.put("basePriority", p.getInitialPriority());
			if (p.getSchedulingClass() != SchedulingClass.AUTO) {
				item.put("schedulingClass", p.getSchedulingClass().getDisplayName());
			}
			if (p.hasExplicitDeadline()) {
				item.put("deadline", p.getRelativeDeadline());
			}
			if (p.getPeriod() > 0) {
				item.put("period", p.getPeriod());
			}
			if (p.getRuntimeBudget() > 0) {
				item.put("runtime", p.getRuntimeBudget());
			}
			processList.add(item);
		}
		root.put("processes", processList);

		List<Map<String, Object>> resourceList = new ArrayList<Map<String, Object>>();
		for (Resource r : configuration.getResources()) {
			boolean preemptive = r instanceof PreemptiveResource;
			Map<String, Object> item = new LinkedHashMap<String, Object>();
			item.put("name", r.getName());
			item.put("preemptive", preemptive);
			item.put("multiplicity", r.getMultiplicity());
			if (!preemptive) {
				item.put("ceilingPriority", ((NoPreemptiveResource) r).getCeilingPriority());
			}
			resourceList.add(item);
		}
		root.put("resources", resourceList);

		List<Map<String, Object>> accessList = new ArrayList<Map<String, Object>>();
		for (SimulatedProcess p : configuration.getProcesses()) {
			for (Access access : p.getAccessesList()) {
				Map<String, Object> item = new LinkedHashMap<String, Object>();
				item.put("processName", p.getName());
				item.put("resourceName", access.getResource().getName());
				item.put("requestTime", access.getRequestTime());
				item.put("requestDuration", access.getDuration());
				if (access.getMode() != AccessMode.EXCLUSIVE) {
					item.put("mode", access.getMode().getToken());
				}
				accessList.add(item);
			}
		}
		root.put("accesses", accessList);

		DumperOptions dumperOptions = new DumperOptions();
		dumperOptions.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
		dumperOptions.setPrettyFlow(true);
		dumperOptions.setIndent(2);
		dumperOptions.setIndicatorIndent(2);
		dumperOptions.setIndentWithIndicator(true);
		dumperOptions.setSplitLines(false);
		Yaml yaml = new Yaml(dumperOptions);

		try (Writer output = new BufferedWriter(new OutputStreamWriter(
				new FileOutputStream(file), StandardCharsets.UTF_8))) {
			output.write("# Rainbow 4.0.0 Configuration\n");
			output.write("# Created on: " + Calendar.getInstance().getTime().toString() + "\n");
			yaml.dump(root, output);
		}
	}

	/**
	 * Exports a formatted HTML summary of the simulation configuration.
	 *
	 * @param configuration configuration to export
	 * @param file          destination HTML file
	 * @throws IOException              if an I/O error occurs while writing
	 * @throws IllegalArgumentException if {@code configuration} or {@code file} is {@code null}
	 */
	public void exportHtml(Configuration configuration, File file) throws IOException {
		if (configuration == null || file == null) {
			throw new IllegalArgumentException("configuration and file must not be null");
		}
		ArrayList<SimulatedProcess> processes = configuration.getProcesses();
		ArrayList<Resource> resources = configuration.getResources();
		try (Writer output = new BufferedWriter(new OutputStreamWriter(
				new FileOutputStream(file), StandardCharsets.UTF_8))) {
			output.write("<!DOCTYPE html><html><head><meta charset=\"UTF-8\">");
			output.write("<title>Rainbow Configuration Summary</title>");
			output.write("<style>body{font-family:sans-serif;margin:24px;background:#f8fafc;color:#1e293b;}"
					+ "table{border-collapse:collapse;width:100%;margin-bottom:24px;background:#fff;}"
					+ "th,td{border:1px solid #cbd5e1;padding:8px 12px;text-align:left;}"
					+ "th{background:#e2e8f0;}</style></head><body>");
			if (!configuration.getTitle().isEmpty()) {
				output.write("<h1>" + escapeHtml(configuration.getTitle()) + "</h1>");
			}
			if (!configuration.getDescription().isEmpty()) {
				output.write("<p>" + escapeHtml(configuration.getDescription()) + "</p>");
			}
			output.write("<h2>" + escapeHtml(Language.getPolicies()) + "</h2><ul>");
			output.write("<li><b>" + escapeHtml(Language.getSchedulingPolicy()) + ":</b> "
					+ escapeHtml(configuration.getSchedulingPolicy()) + "</li>");
			output.write("<li><b>" + escapeHtml(Language.getAssignmentPolicy()) + ":</b> "
					+ escapeHtml(configuration.getAssignmentPolicy()) + "</li>");
			output.write("<li><b>" + escapeHtml(Language.getQuantum()) + ":</b> "
					+ configuration.getTimeSlice() + "</li>");
			output.write("<li><b>Protocol:</b> "
					+ escapeHtml(configuration.getConcurrencyProtocol().getDisplayName()) + "</li>");
			output.write("<li><b>CPU Cores:</b> " + configuration.getCpuCores() + "</li></ul>");

			output.write("<h3>" + escapeHtml(Language.getProcessParameters()) + "</h3><table><tr><th>"
					+ escapeHtml(Language.getName()) + "</th><th>"
					+ escapeHtml(Language.getActivationTime()) + "</th><th>"
					+ escapeHtml(Language.getExecutionTime()) + "</th><th>"
					+ escapeHtml(Language.getBasePriority()) + "</th><th>Class</th><th>Deadline</th></tr>");
			for (SimulatedProcess p : processes) {
				String dl = p.hasExplicitDeadline() ? String.valueOf(p.getRelativeDeadline()) : "--";
				output.write("<tr><td>" + escapeHtml(p.getName()) + "</td><td>"
						+ p.getActivationTime() + "</td><td>"
						+ p.getExecutionTime() + "</td><td>"
						+ p.getInitialPriority() + "</td><td>"
						+ escapeHtml(p.getSchedulingClass().getDisplayName()) + "</td><td>"
						+ dl + "</td></tr>");
			}
			output.write("</table>");

			output.write("<h3>" + escapeHtml(Language.getResourceParameters()) + "</h3><table><tr><th>"
					+ escapeHtml(Language.getName()) + "</th><th>"
					+ escapeHtml(Language.getPreemptive()) + "</th><th>"
					+ escapeHtml(Language.getMultiplicity()) + "</th><th>"
					+ escapeHtml(Language.getCeilingPriority()) + "</th></tr>");
			for (Resource r : resources) {
				boolean preemptive = r instanceof PreemptiveResource;
				String ceiling = preemptive
						? "--"
						: String.valueOf(((NoPreemptiveResource) r).getCeilingPriority());
				output.write("<tr><td>" + escapeHtml(r.getName()) + "</td><td>"
						+ preemptive + "</td><td>"
						+ r.getMultiplicity() + "</td><td>"
						+ ceiling + "</td></tr>");
			}
			output.write("</table>");

			output.write("<h3>" + escapeHtml(Language.getAccessParameters()) + "</h3><table><tr><th>"
					+ escapeHtml(Language.getProcess()) + "</th><th>"
					+ escapeHtml(Language.getResource()) + "</th><th>"
					+ escapeHtml(Language.getRequestTime()) + "</th><th>"
					+ escapeHtml(Language.getRequestDuration()) + "</th><th>Mode</th></tr>");
			for (SimulatedProcess p : processes) {
				for (Access a : p.getAccessesList()) {
					output.write("<tr><td>" + escapeHtml(p.getName()) + "</td><td>"
							+ escapeHtml(a.getResource().getName()) + "</td><td>"
							+ a.getRequestTime() + "</td><td>"
							+ a.getDuration() + "</td><td>"
							+ escapeHtml(a.getMode().getToken()) + "</td></tr>");
				}
			}
			output.write("</table></body></html>");
		}
	}

	/**
	 * Imports a legacy serialized binary {@code .fcs} configuration file.
	 *
	 * @param file source {@code .fcs} file
	 * @return the deserialized {@link Configuration}
	 * @throws IOException if the file does not exist or cannot be deserialized
	 */
	public Configuration importFcs(File file) throws IOException {
		if (file == null || !file.isFile()) {
			throw new IOException("FCS file does not exist.");
		}
		try (ObjectInputStream in = new ObjectInputStream(new FileInputStream(file))) {
			return (Configuration) in.readObject();
		} catch (ClassNotFoundException e) {
			throw new IOException("Corrupted FCS configuration file.", e);
		}
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> requireMap(Object raw, String context) throws IOException {
		if (!(raw instanceof Map<?, ?> map)) {
			throw new IOException("Expected YAML mapping in " + context);
		}
		Map<String, Object> result = new LinkedHashMap<String, Object>();
		for (Map.Entry<?, ?> entry : map.entrySet()) {
			if (!(entry.getKey() instanceof String key)) {
				throw new IOException("Non-string key in " + context + ": " + entry.getKey());
			}
			result.put(key, entry.getValue());
		}
		return result;
	}

	private static void rejectUnknownKeys(Map<String, Object> map, Set<String> allowed, String context)
			throws IOException {
		for (String key : map.keySet()) {
			if (!allowed.contains(key)) {
				throw new IOException("Unknown field in " + context + ": " + key);
			}
		}
	}

	private static String requireString(Map<String, Object> map, String key, String context) throws IOException {
		if (!map.containsKey(key) || map.get(key) == null) {
			throw new IOException("Missing required field '" + key + "' in " + context);
		}
		Object value = map.get(key);
		if (!(value instanceof String str) || str.isBlank()) {
			throw new IOException("Expected non-empty string for '" + key + "' in " + context);
		}
		return str;
	}

	private static String optionalString(Map<String, Object> map, String key, String context) throws IOException {
		if (!map.containsKey(key) || map.get(key) == null) {
			return "";
		}
		Object value = map.get(key);
		if (!(value instanceof String str)) {
			throw new IOException("Expected string for '" + key + "' in " + context);
		}
		return str.trim();
	}

	private static int requireInt(Map<String, Object> map, String key, String context) throws IOException {
		if (!map.containsKey(key) || map.get(key) == null) {
			throw new IOException("Missing required field '" + key + "' in " + context);
		}
		Object value = map.get(key);
		if (value instanceof Integer i) {
			return i;
		}
		if (value instanceof Long l && l >= Integer.MIN_VALUE && l <= Integer.MAX_VALUE) {
			return l.intValue();
		}
		throw new IOException("Expected integer for '" + key + "' in " + context + ", got: " + value);
	}

	private static boolean requireBoolean(Map<String, Object> map, String key, String context) throws IOException {
		if (!map.containsKey(key) || map.get(key) == null) {
			throw new IOException("Missing required field '" + key + "' in " + context);
		}
		Object value = map.get(key);
		if (value instanceof Boolean b) {
			return b;
		}
		throw new IOException("Expected boolean for '" + key + "' in " + context + ", got: " + value);
	}

	@SuppressWarnings("unchecked")
	private static List<Object> requireList(Map<String, Object> map, String key, String context) throws IOException {
		if (!map.containsKey(key) || map.get(key) == null) {
			throw new IOException("Missing required list '" + key + "' in " + context);
		}
		Object value = map.get(key);
		if (!(value instanceof List<?> list)) {
			throw new IOException("Expected YAML sequence for '" + key + "' in " + context);
		}
		return (List<Object>) list;
	}

	@SuppressWarnings("unchecked")
	private static List<Object> optionalList(Map<String, Object> map, String key, String context) throws IOException {
		if (!map.containsKey(key) || map.get(key) == null) {
			return List.of();
		}
		Object value = map.get(key);
		if (!(value instanceof List<?> list)) {
			throw new IOException("Expected YAML sequence for '" + key + "' in " + context);
		}
		return (List<Object>) list;
	}

	private static String escapeHtml(String s) {
		if (s == null) {
			return "";
		}
		return s.replace("&", "&amp;")
				.replace("<", "&lt;")
				.replace(">", "&gt;")
				.replace("\"", "&quot;");
	}
}
