package org.rainbow.io;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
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
 * configurations (YAML v2.0 conforming to {@code schemas/rainbow-configuration.schema.json}
 * and Markdown summary export).
 */
public class ConfigurationFileService {

	private static final String SCHEMA_VERSION = "2.0";

	private static final Set<String> ROOT_KEYS = Set.of(
			"version", "metadata", "schedulingPolicy", "assignmentPolicy", "timeSlice",
			"concurrencyProtocol", "cpuCores", "periodicHorizon",
			"contextSwitchCost", "migrationCost",
			"processes", "resources", "accesses");

	private static final Set<String> METADATA_KEYS = Set.of("title", "category", "description");

	private static final Set<String> PROCESS_KEYS = Set.of(
			"name", "activationTime", "executionTime", "basePriority",
			"schedulingClass", "deadline", "period", "runtime", "cpuAffinity");

	private static final Set<String> RESOURCE_KEYS = Set.of(
			"name", "preemptive", "multiplicity", "ceilingPriority");

	private static final Set<String> ACCESS_KEYS = Set.of(
			"processName", "resourceName", "requestTime", "requestDuration", "mode");

	private static final Set<String> PROTOCOL_TOKENS = Set.of(
			"NONE", "ICPP", "PRIORITY_INHERITANCE",
			"WINDOWS_AUTOBOOST", "SRP", "NPCS");

	private static final Set<String> SCHED_CLASS_TOKENS = Set.of(
			"AUTO", "OTHER", "SCHED_OTHER", "BATCH", "SCHED_BATCH",
			"IDLE", "SCHED_IDLE", "FIFO", "SCHED_FIFO",
			"RR", "SCHED_RR", "DEADLINE", "SCHED_DEADLINE",
			"WIN_REALTIME", "WIN_FOREGROUND", "WIN_NORMAL", "WIN_ECOQOS",
			"MAC_TIME_CONSTRAINT", "MAC_USER_INTERACTIVE", "MAC_USER_INITIATED",
			"MAC_UTILITY", "MAC_BACKGROUND",
			"RT_HI_CRIT", "RT_LO_CRIT",
			"RT_PARTITION_A", "RT_PARTITION_B", "RT_PARTITION_C",
			"AI_DECODE", "AI_PREFILL", "AI_TRAIN");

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
		String content = Files.readString(file.toPath(), StandardCharsets.UTF_8);
		return parseYaml(content, file.getName());
	}

	/**
	 * Parses and validates a simulation configuration from raw YAML text conforming to
	 * {@code schemas/rainbow-configuration.schema.json}.
	 *
	 * @param yamlText YAML configuration document
	 * @return parsed and validated {@link Configuration}
	 * @throws IOException if the YAML cannot be parsed or violates schema/domain constraints
	 */
	public Configuration fromYamlString(String yamlText) throws IOException {
		if (yamlText == null || yamlText.isBlank()) {
			throw new IOException("YAML content must not be empty.");
		}
		return parseYaml(yamlText, "YAML input");
	}

	private Configuration parseYaml(String yamlText, String sourceLabel) throws IOException {
		try (Reader reader = new StringReader(yamlText)) {
			LoaderOptions loaderOptions = new LoaderOptions();
			loaderOptions.setAllowDuplicateKeys(false);
			loaderOptions.setMaxAliasesForCollections(50);
			loaderOptions.setCodePointLimit(10 * 1024 * 1024);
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

			int contextSwitchCost = 0;
			if (root.containsKey("contextSwitchCost") && root.get("contextSwitchCost") != null) {
				contextSwitchCost = requireInt(root, "contextSwitchCost", "root document");
				if (contextSwitchCost < 0) {
					throw new IOException("contextSwitchCost must be >= 0: " + contextSwitchCost);
				}
			}

			int migrationCost = 0;
			if (root.containsKey("migrationCost") && root.get("migrationCost") != null) {
				migrationCost = requireInt(root, "migrationCost", "root document");
				if (migrationCost < 0) {
					throw new IOException("migrationCost must be >= 0: " + migrationCost);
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
			conf.setContextSwitchCost(contextSwitchCost);
			conf.setMigrationCost(migrationCost);
			conf.setTitle(metaTitle);
			conf.setCategory(metaCategory);
			conf.setDescription(metaDescription);
			return conf;
		} catch (IOException e) {
			throw e;
		} catch (Exception e) {
			throw new IOException("Failed to parse YAML configuration file: " + sourceLabel, e);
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
			if (entry.containsKey("cpuAffinity") && entry.get("cpuAffinity") != null) {
				List<Object> rawAffinity = requireList(entry, "cpuAffinity", ctx);
				List<Integer> affinity = new ArrayList<Integer>(rawAffinity.size());
				for (Object elem : rawAffinity) {
					if (!(elem instanceof Integer) && !(elem instanceof Long)) {
						throw new IOException("Expected integer core index in cpuAffinity for " + name);
					}
					int coreIdx = ((Number) elem).intValue();
					if (coreIdx < 0 || coreIdx > 15) {
						throw new IOException("CPU affinity core out of range [0..15] for " + name + ": " + coreIdx);
					}
					affinity.add(coreIdx);
				}
				proc.setCpuAffinity(affinity);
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
	 * Serializes {@code configuration} into schema-compliant YAML v2.0 text.
	 *
	 * @param configuration configuration to serialize
	 * @return formatted YAML document
	 * @throws IllegalArgumentException if {@code configuration} is {@code null}
	 */
	public String toYamlString(Configuration configuration) {
		Map<String, Object> root = toYamlMap(configuration);
		DumperOptions dumperOptions = new DumperOptions();
		dumperOptions.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
		dumperOptions.setPrettyFlow(true);
		dumperOptions.setIndent(2);
		dumperOptions.setIndicatorIndent(2);
		dumperOptions.setIndentWithIndicator(true);
		dumperOptions.setSplitLines(false);
		Yaml yaml = new Yaml(dumperOptions);
		return yaml.dump(root);
	}

	/**
	 * Converts a {@link Configuration} into a schema-compliant ordered map suitable for
	 * standalone YAML serialization or embedding inside a simulation output report.
	 *
	 * @param configuration configuration to convert
	 * @return ordered key-value map representing the v2.0 configuration
	 * @throws IllegalArgumentException if {@code configuration} is {@code null}
	 */
	public Map<String, Object> toYamlMap(Configuration configuration) {
		if (configuration == null) {
			throw new IllegalArgumentException("configuration must not be null");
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
		if (configuration.getContextSwitchCost() > 0) {
			root.put("contextSwitchCost", configuration.getContextSwitchCost());
		}
		if (configuration.getMigrationCost() > 0) {
			root.put("migrationCost", configuration.getMigrationCost());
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
			if (!p.getCpuAffinity().isEmpty()) {
				item.put("cpuAffinity", new ArrayList<Integer>(p.getCpuAffinity()));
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
		return root;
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
		String yamlBody = toYamlString(configuration);
		String timestamp = ZonedDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
		try (Writer output = Files.newBufferedWriter(file.toPath(), StandardCharsets.UTF_8)) {
			output.write("# Rainbow 4.12.1 Configuration\n");
			output.write("# Created on: " + timestamp + "\n");
			output.write(yamlBody);
		}
	}

	/**
	 * Exports a formatted Markdown summary report of the simulation configuration.
	 *
	 * @param configuration configuration to export
	 * @param file          destination Markdown ({@code .md}) file
	 * @throws IOException              if an I/O error occurs while writing
	 * @throws IllegalArgumentException if {@code configuration} or {@code file} is {@code null}
	 */
	public void exportMarkdown(Configuration configuration, File file) throws IOException {
		if (configuration == null || file == null) {
			throw new IllegalArgumentException("configuration and file must not be null");
		}
		ArrayList<SimulatedProcess> processes = configuration.getProcesses();
		ArrayList<Resource> resources = configuration.getResources();
		try (Writer output = Files.newBufferedWriter(file.toPath(), StandardCharsets.UTF_8)) {
			String heading = configuration.getTitle().isEmpty()
					? "Rainbow Configuration Summary"
					: configuration.getTitle();
			output.write("# " + heading + "\n\n");
			if (!configuration.getCategory().isEmpty()) {
				output.write("**" + Language.getScenarioTitle() + " / Category:** "
						+ configuration.getCategory() + "\n\n");
			}
			if (!configuration.getDescription().isEmpty()) {
				output.write("> " + configuration.getDescription().replace("\n", " ") + "\n\n");
			}

			output.write("## " + Language.getPolicies() + "\n\n");
			output.write("- **" + Language.getSchedulingPolicy() + ":** "
					+ configuration.getSchedulingPolicy() + "\n");
			output.write("- **" + Language.getAssignmentPolicy() + ":** "
					+ configuration.getAssignmentPolicy() + "\n");
			output.write("- **" + Language.getQuantum() + ":** "
					+ configuration.getTimeSlice() + "\n");
			output.write("- **" + Language.getLockProtocol() + ":** "
					+ configuration.getConcurrencyProtocol().getDisplayName() + "\n");
			output.write("- **" + Language.getCpuCores() + ":** "
					+ configuration.getCpuCores() + "\n");
			if (configuration.getContextSwitchCost() > 0) {
				output.write("- **" + Language.getContextSwitchCost() + ":** "
						+ configuration.getContextSwitchCost() + "\n");
			}
			if (configuration.getMigrationCost() > 0) {
				output.write("- **" + Language.getMigrationCost() + ":** "
						+ configuration.getMigrationCost() + "\n");
			}
			output.write("\n");

			output.write("## " + Language.getProcessParameters() + "\n\n");
			output.write("| " + escapeMd(Language.getName()) + " | "
					+ escapeMd(Language.getActivationTime()) + " | "
					+ escapeMd(Language.getExecutionTime()) + " | "
					+ escapeMd(Language.getBasePriority()) + " | "
					+ escapeMd(Language.getSchedulingClass()) + " | "
					+ escapeMd(Language.getDeadline()) + " | "
					+ escapeMd(Language.getCpuAffinity()) + " |\n");
			output.write("| --- | --- | --- | --- | --- | --- | --- |\n");
			for (SimulatedProcess p : processes) {
				String dl = p.hasExplicitDeadline() ? String.valueOf(p.getRelativeDeadline()) : "--";
				String aff = p.getCpuAffinity().isEmpty() ? "--" : p.getCpuAffinity().toString();
				output.write("| " + escapeMd(p.getName()) + " | "
						+ p.getActivationTime() + " | "
						+ p.getExecutionTime() + " | "
						+ p.getInitialPriority() + " | "
						+ escapeMd(p.getSchedulingClass().getDisplayName()) + " | "
						+ dl + " | "
						+ escapeMd(aff) + " |\n");
			}
			output.write("\n");

			output.write("## " + Language.getResourceParameters() + "\n\n");
			output.write("| " + escapeMd(Language.getName()) + " | "
					+ escapeMd(Language.getPreemptive()) + " | "
					+ escapeMd(Language.getMultiplicity()) + " | "
					+ escapeMd(Language.getCeilingPriority()) + " |\n");
			output.write("| --- | --- | --- | --- |\n");
			for (Resource r : resources) {
				boolean preemptive = r instanceof PreemptiveResource;
				String ceiling = preemptive
						? "--"
						: String.valueOf(((NoPreemptiveResource) r).getCeilingPriority());
				output.write("| " + escapeMd(r.getName()) + " | "
						+ preemptive + " | "
						+ r.getMultiplicity() + " | "
						+ ceiling + " |\n");
			}
			output.write("\n");

			output.write("## " + Language.getAccessParameters() + "\n\n");
			output.write("| " + escapeMd(Language.getProcess()) + " | "
					+ escapeMd(Language.getResource()) + " | "
					+ escapeMd(Language.getRequestTime()) + " | "
					+ escapeMd(Language.getRequestDuration()) + " | "
					+ escapeMd(Language.getAccessMode()) + " |\n");
			output.write("| --- | --- | --- | --- | --- |\n");
			for (SimulatedProcess p : processes) {
				for (Access a : p.getAccessesList()) {
					output.write("| " + escapeMd(p.getName()) + " | "
							+ escapeMd(a.getResource().getName()) + " | "
							+ a.getRequestTime() + " | "
							+ a.getDuration() + " | "
							+ escapeMd(a.getMode().getToken()) + " |\n");
				}
			}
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

	private static String escapeMd(String s) {
		if (s == null) {
			return "";
		}
		return s.replace("|", "\\|").replace("\r", "").replace("\n", " ");
	}
}
