/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */
package org.rainbow.scheduler;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.rainbow.data.PCB;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/**
 * User-authored custom CPU scheduling policy executed via a persistent local Python 3 bridge.
 * <p>
 * Allows students, educators, and researchers to prototype new scheduling algorithms in a
 * concise Python script and execute them live inside Rainbow's JavaFX workspace, SMP core
 * engine, lock protocols, and headless CLI. A Python policy script may define:
 * <ul>
 * <li>{@code select_next(ready, tick, context) -> int | str | tuple[int|str, str]} (required):
 *     selects the next ready process by list index or process name, optionally returning a
 *     status note for the Decision Explainer strip.</li>
 * <li>{@code should_preempt(candidate, running, tick, context) -> bool} (optional, default {@code False}).</li>
 * <li>{@code time_slice(running, default_slice, tick, context) -> int} (optional; {@code <= 0} disables
 *     time slicing for batch / run-to-completion policies).</li>
 * <li>{@code policy_name() -> str} (optional friendly name).</li>
 * </ul>
 * For safety, scripts are never loaded automatically from YAML configurations; they must be
 * explicitly attached by the user via the UI or CLI ({@code --python-policy}).
 */
public class PythonScriptScheduling extends TimeSharing implements Interactive, Preemptive {

	private static final String PYTHON_WORKER_BOOTSTRAP = String.join("\n",
			"import json, sys",
			"ns = {}",
			"def run():",
			"    for raw in sys.stdin:",
			"        raw = raw.strip()",
			"        if not raw:",
			"            continue",
			"        try:",
			"            req = json.loads(raw)",
			"            op = req.get('op')",
			"            if op == 'init':",
			"                src = req.get('source', '')",
			"                ns.clear()",
			"                exec(compile(src, '<rainbow-python-policy>', 'exec'), ns)",
			"                if not callable(ns.get('select_next')):",
			"                    raise ValueError('Python policy must define select_next(ready, tick, context)')",
			"                pname = ''",
			"                if callable(ns.get('policy_name')):",
			"                    pname = str(ns['policy_name']())",
			"                out = {",
			"                    'ok': True,",
			"                    'name': pname,",
			"                    'hasPreempt': callable(ns.get('should_preempt')),",
			"                    'hasSlice': callable(ns.get('time_slice')),",
			"                }",
			"            elif op == 'select':",
			"                ready = req['ready']",
			"                tick = req['tick']",
			"                ctx = req.get('context', {})",
			"                res = ns['select_next'](ready, tick, ctx)",
			"                note = ''",
			"                if isinstance(res, (tuple, list)) and len(res) >= 2:",
			"                    res, note = res[0], str(res[1])",
			"                idx = 0",
			"                if isinstance(res, str):",
			"                    names = [p['name'] for p in ready]",
			"                    idx = names.index(res) if res in names else 0",
			"                elif isinstance(res, int) and not isinstance(res, bool):",
			"                    idx = max(0, min(len(ready) - 1, res))",
			"                out = {'ok': True, 'index': idx, 'note': note}",
			"            elif op == 'preempt':",
			"                fn = ns.get('should_preempt')",
			"                flag = bool(fn(req['candidate'], req['running'], req['tick'], req.get('context', {}))) if callable(fn) else False",
			"                out = {'ok': True, 'preempt': flag}",
			"            elif op == 'slice':",
			"                fn = ns.get('time_slice')",
			"                sl = int(fn(req['running'], req['defaultSlice'], req['tick'], req.get('context', {}))) if callable(fn) else int(req['defaultSlice'])",
			"                out = {'ok': True, 'slice': sl}",
			"            else:",
			"                raise ValueError('Unknown op: ' + str(op))",
			"        except Exception as e:",
			"            out = {'ok': False, 'error': type(e).__name__ + ': ' + str(e)}",
			"        sys.stdout.write(json.dumps(out) + '\\n')",
			"        sys.stdout.flush()",
			"run()");

	private final String policyLabel;
	private final String pythonSource;
	private final LinkedList<PCB> readyQueue = new LinkedList<>();
	private ProcessDispatcherInterface dispatcher;
	private PCB lastRun;
	private boolean preemptedDuringExecute = false;
	private String statusNote = "";

	private transient Process workerProc;
	private transient BufferedWriter workerIn;
	private transient BufferedReader workerOut;
	private transient Yaml jsonReader;
	private transient boolean initialized = false;
	private transient boolean hasPreemptHook = false;
	private transient boolean hasSliceHook = false;
	private transient String resolvedName = "";
	private transient int cachedPeekIndex = -1;
	private transient int cachedPeekTick = Integer.MIN_VALUE;
	private transient int cachedPeekSize = -1;

	/**
	 * Creates a custom Python scheduling policy instance.
	 *
	 * @param timeSlice    default quantum in ticks (may be overridden by {@code time_slice()})
	 * @param policyLabel  optional display label or filename
	 * @param pythonSource Python 3 source code defining {@code select_next(ready, tick, context)}
	 */
	public PythonScriptScheduling(int timeSlice, String policyLabel, String pythonSource) {
		super(Math.max(1, timeSlice));
		this.policyLabel = (policyLabel != null) ? policyLabel.trim() : "";
		this.pythonSource = (pythonSource != null) ? pythonSource : "";
	}

	@Override
	public void setProcessDispatcherInterface(ProcessDispatcherInterface dispatcher) {
		this.dispatcher = dispatcher;
	}

	private boolean hasScript() {
		return !pythonSource.isBlank();
	}

	private void ensureInitialized() {
		if (initialized || !hasScript()) {
			return;
		}
		LoaderOptions opts = new LoaderOptions();
		opts.setAllowDuplicateKeys(false);
		this.jsonReader = new Yaml(new SafeConstructor(opts));
		this.workerProc = startPythonProcess();
		this.workerIn = new BufferedWriter(new OutputStreamWriter(
				workerProc.getOutputStream(), StandardCharsets.UTF_8));
		this.workerOut = new BufferedReader(new InputStreamReader(
				workerProc.getInputStream(), StandardCharsets.UTF_8));

		Map<String, Object> initResp = rpc("{\"op\":\"init\",\"source\":" + jsonString(pythonSource) + "}");
		this.hasPreemptHook = Boolean.TRUE.equals(initResp.get("hasPreempt"));
		this.hasSliceHook = Boolean.TRUE.equals(initResp.get("hasSlice"));
		Object nameObj = initResp.get("name");
		if (nameObj instanceof String s && !s.isBlank()) {
			this.resolvedName = s.trim();
		}
		this.initialized = true;
	}

	private static Process startPythonProcess() {
		List<String> candidates = List.of("python3", "python");
		IOException lastError = null;
		for (String exe : candidates) {
			try {
				ProcessBuilder pb = new ProcessBuilder(exe, "-u", "-c", PYTHON_WORKER_BOOTSTRAP);
				pb.redirectErrorStream(false);
				return pb.start();
			} catch (IOException ex) {
				lastError = ex;
			}
		}
		throw new IllegalStateException(
				"Python 3 interpreter ('python3' or 'python') not found on PATH: "
						+ (lastError != null ? lastError.getMessage() : "unavailable"),
				lastError);
	}

	@SuppressWarnings("unchecked")
	private Map<String, Object> rpc(String requestJson) {
		try {
			workerIn.write(requestJson);
			workerIn.newLine();
			workerIn.flush();
			String responseLine = workerOut.readLine();
			if (responseLine == null) {
				String stderr = readRemainingStderr();
				close();
				throw new IllegalStateException("Python policy worker terminated unexpectedly"
						+ (stderr.isEmpty() ? "" : ": " + stderr));
			}
			Object parsed = jsonReader.load(responseLine);
			if (!(parsed instanceof Map<?, ?> map)) {
				throw new IllegalStateException("Invalid response from Python policy worker: " + responseLine);
			}
			Map<String, Object> resp = (Map<String, Object>) map;
			if (!Boolean.TRUE.equals(resp.get("ok"))) {
				String err = String.valueOf(resp.getOrDefault("error", "Unknown Python policy error"));
				close();
				throw new IllegalStateException("Python policy error: " + err);
			}
			return resp;
		} catch (IOException ex) {
			close();
			throw new IllegalStateException("I/O error communicating with Python policy: " + ex.getMessage(), ex);
		}
	}

	private String readRemainingStderr() {
		if (workerProc == null) {
			return "";
		}
		try {
			byte[] bytes = workerProc.getErrorStream().readAllBytes();
			return new String(bytes, StandardCharsets.UTF_8).trim();
		} catch (IOException ignored) {
			return "";
		}
	}

	private int selectIndexFromPython() {
		if (readyQueue.size() <= 1 || !hasScript()) {
			return 0;
		}
		ensureInitialized();
		int now = (dispatcher != null) ? dispatcher.getCurrentTime() : 0;
		StringBuilder sb = new StringBuilder(256);
		sb.append("{\"op\":\"select\",\"tick\":").append(now).append(",\"ready\":[");
		for (int i = 0; i < readyQueue.size(); i++) {
			if (i > 0) {
				sb.append(',');
			}
			appendPcbJson(sb, readyQueue.get(i));
		}
		sb.append("],\"context\":{\"timeSlice\":").append(getTimeSlice())
				.append(",\"readyCount\":").append(readyQueue.size()).append("}}");
		Map<String, Object> resp = rpc(sb.toString());
		Object noteObj = resp.get("note");
		if (noteObj instanceof String s && !s.isBlank()) {
			statusNote = s;
		}
		int idx = (resp.get("index") instanceof Number n) ? n.intValue() : 0;
		return Math.max(0, Math.min(readyQueue.size() - 1, idx));
	}

	@Override
	public int sliceFor(PCB pcb, int defaultSlice) {
		int base = Math.max(1, defaultSlice);
		if (!hasScript()) {
			return base;
		}
		ensureInitialized();
		if (!hasSliceHook) {
			return base;
		}
		int now = (dispatcher != null) ? dispatcher.getCurrentTime() : 0;
		StringBuilder sb = new StringBuilder(192);
		sb.append("{\"op\":\"slice\",\"tick\":").append(now).append(",\"running\":");
		appendPcbJson(sb, pcb);
		sb.append(",\"defaultSlice\":").append(base)
				.append(",\"context\":{\"readyCount\":").append(readyQueue.size()).append("}}");
		Map<String, Object> resp = rpc(sb.toString());
		int slice = (resp.get("slice") instanceof Number n) ? n.intValue() : base;
		return (slice <= 0) ? Integer.MAX_VALUE : slice;
	}

	@Override
	public boolean shouldPreempt(PCB candidate, PCB running) {
		if (!hasScript() || candidate == null || running == null) {
			return false;
		}
		ensureInitialized();
		if (!hasPreemptHook) {
			return false;
		}
		int now = (dispatcher != null) ? dispatcher.getCurrentTime() : 0;
		StringBuilder sb = new StringBuilder(256);
		sb.append("{\"op\":\"preempt\",\"tick\":").append(now).append(",\"candidate\":");
		appendPcbJson(sb, candidate);
		sb.append(",\"running\":");
		appendPcbJson(sb, running);
		sb.append(",\"context\":{\"timeSlice\":").append(getTimeSlice())
				.append(",\"readyCount\":").append(readyQueue.size()).append("}}");
		Map<String, Object> resp = rpc(sb.toString());
		return Boolean.TRUE.equals(resp.get("preempt"));
	}

	@Override
	public boolean isHigherUrgency(PCB candidate, PCB running) {
		return shouldPreempt(candidate, running);
	}

	@Override
	public void insert(PCB ready) {
		if (ready == null) {
			return;
		}
		invalidatePeekCache();
		int now = (dispatcher != null) ? dispatcher.getCurrentTime() : 0;
		ready.setReadySinceTick(now);
		PCB running = (dispatcher != null) ? dispatcher.getCurrentPcb() : null;
		if (running != null && shouldPreempt(ready, running) && dispatcher.canPreemptCurrent(ready)) {
			preemptedDuringExecute = true;
			dispatcher.preemptCurrentPcb();
			running.setReadySinceTick(now);
			readyQueue.addFirst(running);
		}
		readyQueue.addLast(ready);
	}

	@Override
	public PCB extract() {
		if (readyQueue.isEmpty()) {
			invalidatePeekCache();
			return null;
		}
		int idx = resolveSelectionIndex(true);
		PCB chosen = readyQueue.remove(idx);
		chosen.setReadySinceTick(-1);
		return chosen;
	}

	@Override
	public PCB peekReady() {
		if (readyQueue.isEmpty()) {
			invalidatePeekCache();
			return null;
		}
		int idx = resolveSelectionIndex(false);
		return readyQueue.get(idx);
	}

	private int resolveSelectionIndex(boolean consume) {
		int now = (dispatcher != null) ? dispatcher.getCurrentTime() : 0;
		int sz = readyQueue.size();
		if (cachedPeekIndex >= 0 && cachedPeekIndex < sz
				&& cachedPeekTick == now && cachedPeekSize == sz) {
			int idx = cachedPeekIndex;
			if (consume) {
				invalidatePeekCache();
			}
			return idx;
		}
		int idx = selectIndexFromPython();
		if (consume) {
			invalidatePeekCache();
		} else {
			cachedPeekIndex = idx;
			cachedPeekTick = now;
			cachedPeekSize = sz;
		}
		return idx;
	}

	private void invalidatePeekCache() {
		cachedPeekIndex = -1;
		cachedPeekTick = Integer.MIN_VALUE;
		cachedPeekSize = -1;
	}

	@Override
	public State execute(int time) {
		invalidatePeekCache();
		preemptedDuringExecute = false;
		PCB running = dispatcher.getCurrentPcb();
		if (!running.equals(lastRun)) {
			reset();
		}
		int quantum = sliceFor(running, getTimeSlice());
		boolean sliced = (quantum < Integer.MAX_VALUE);
		int executionTime = sliced ? Math.min(Math.max(1, quantum - getTick()), time) : time;

		setTick(getTick() + executionTime);
		State state = dispatcher.increaseSchedulerTime(executionTime);

		if (sliced && getTick() >= quantum && running.getRemainingTime() != 0) {
			dispatcher.removeCurrentPcb();
			if (!preemptedDuringExecute && !readyQueue.contains(running)) {
				int now = dispatcher.getCurrentTime();
				running.setReadySinceTick(now);
				readyQueue.addLast(running);
			}
			reset();
		} else {
			lastRun = running;
		}
		return state;
	}

	@Override
	public String getStatusNote() {
		if (!statusNote.isEmpty()) {
			return statusNote;
		}
		if (!hasScript()) {
			return "Python policy (no script loaded; FIFO fallback)";
		}
		String label = !resolvedName.isEmpty() ? resolvedName : policyLabel;
		return label.isEmpty() ? "Python policy" : ("Python: " + label);
	}

	@Override
	public void close() {
		if (workerIn != null) {
			try {
				workerIn.close();
			} catch (IOException ignored) {
			}
			workerIn = null;
		}
		if (workerOut != null) {
			try {
				workerOut.close();
			} catch (IOException ignored) {
			}
			workerOut = null;
		}
		if (workerProc != null) {
			try {
				if (!workerProc.waitFor(2, TimeUnit.SECONDS)) {
					workerProc.destroyForcibly();
				}
			} catch (InterruptedException ex) {
				Thread.currentThread().interrupt();
				workerProc.destroyForcibly();
			}
			workerProc = null;
		}
		initialized = false;
		invalidatePeekCache();
	}

	@Override
	public int size() {
		return readyQueue.size();
	}

	@Override
	public ArrayList<SimulatedProcess> getReadyQueue() {
		ArrayList<SimulatedProcess> ready = new ArrayList<>(readyQueue.size());
		for (PCB p : readyQueue) {
			ready.add(p.getSimulatedProcess());
		}
		return ready;
	}

	@Override
	public String toString() {
		return "Custom Policy (Python)";
	}

	private static void appendPcbJson(StringBuilder sb, PCB pcb) {
		SimulatedProcess sp = pcb.getSimulatedProcess();
		sb.append('{');
		sb.append("\"id\":").append(sp.getId());
		sb.append(",\"name\":").append(jsonString(sp.getName()));
		sb.append(",\"activationTime\":").append(sp.getActivationTime());
		sb.append(",\"executionTime\":").append(sp.getExecutionTime());
		sb.append(",\"executedTime\":").append(pcb.getExecutedTime());
		sb.append(",\"remainingTime\":").append(pcb.getRemainingTime());
		sb.append(",\"basePriority\":").append(sp.getInitialPriority());
		sb.append(",\"activePriority\":").append(pcb.getActivePriority());
		sb.append(",\"schedulingClass\":").append(jsonString(sp.getSchedulingClass().getDisplayName()));
		sb.append(",\"deadline\":").append(sp.getRelativeDeadline());
		sb.append(",\"effectiveAbsoluteDeadline\":").append(sp.getEffectiveAbsoluteDeadline());
		sb.append(",\"period\":").append(sp.getPeriod());
		sb.append(",\"runtimeBudget\":").append(sp.getRuntimeBudget());
		sb.append(",\"virtualRuntime\":").append(pcb.getVirtualRuntime());
		sb.append(",\"readySinceTick\":").append(pcb.getReadySinceTick());
		sb.append('}');
	}

	private static String jsonString(String s) {
		if (s == null) {
			return "\"\"";
		}
		StringBuilder sb = new StringBuilder(s.length() + 2);
		sb.append('"');
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			switch (c) {
			case '"' -> sb.append("\\\"");
			case '\\' -> sb.append("\\\\");
			case '\b' -> sb.append("\\b");
			case '\f' -> sb.append("\\f");
			case '\n' -> sb.append("\\n");
			case '\r' -> sb.append("\\r");
			case '\t' -> sb.append("\\t");
			default -> {
				if (c < 0x20) {
					sb.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
				} else {
					sb.append(c);
				}
			}
			}
		}
		sb.append('"');
		return sb.toString();
	}
}
