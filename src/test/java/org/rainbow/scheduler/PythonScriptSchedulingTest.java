/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006-2026 Rainbow Team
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
 */
package org.rainbow.scheduler;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.LinkedList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.rainbow.data.Configuration;
import org.rainbow.data.Id;
import org.rainbow.data.PCB;
import org.rainbow.data.Resource;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.data.State;

/**
 * Unit tests for {@link PythonScriptScheduling} covering both successful custom-hook
 * execution and unsuccessful/error paths (syntax errors, missing hooks, runtime
 * exceptions, invalid return values, worker termination, and blank-script fallback).
 */
class PythonScriptSchedulingTest {

	@BeforeEach
	void resetIds() {
		Id.resetCounter();
	}

	private static PCB pcb(String name, int activation, int exec, int prio) {
		return new PCB(new SimulatedProcess(name, activation, exec, prio));
	}

	@Test
	void blankScriptFallsBackToFifoAndHandlesNullOrEmptyQueueSafely() {
		try (PythonScriptScheduling policy = new PythonScriptScheduling(3, "", "   ")) {
			assertNull(policy.extract());
			assertNull(policy.peekReady());
			assertEquals(0, policy.size());
			assertTrue(policy.getStatusNote().contains("FIFO fallback"));

			policy.insert(null);
			assertEquals(0, policy.size());

			PCB p1 = pcb("P1", 0, 4, 1);
			PCB p2 = pcb("P2", 0, 4, 5);
			policy.insert(p1);
			policy.insert(p2);

			assertFalse(policy.shouldPreempt(p2, p1));
			assertFalse(policy.shouldPreempt(null, p1));
			assertFalse(policy.shouldPreempt(p2, null));
			assertEquals(3, policy.sliceFor(p1, 3));
			assertEquals(1, policy.sliceFor(p1, 0));
			assertSame(p1, policy.peekReady());
			assertSame(p1, policy.extract());
			assertSame(p2, policy.extract());
			assertNull(policy.extract());
		}
	}

	@Test
	void customScriptSupportsNameSelectionStatusNotePreemptionAndBatchSlice() {
		String src = """
				def policy_name():
				    return "Shortest Remaining Custom"

				def select_next(ready, tick, ctx):
				    best = min(ready, key=lambda p: p['remainingTime'])
				    return (best['name'], f"Picked {best['name']} at t={tick}")

				def should_preempt(candidate, running, tick, ctx):
				    return candidate['remainingTime'] < running['remainingTime']

				def time_slice(running, default_slice, tick, ctx):
				    return 0
				""";
		try (PythonScriptScheduling policy = new PythonScriptScheduling(2, "custom.py", src)) {
			PCB longJob = pcb("Long", 0, 8, 1);
			PCB shortJob = pcb("Short", 0, 2, 1);
			policy.insert(longJob);
			policy.insert(shortJob);

			assertSame(shortJob, policy.extract());
			assertTrue(policy.getStatusNote().contains("Picked Short"));
			assertTrue(policy.shouldPreempt(shortJob, longJob));
			assertFalse(policy.shouldPreempt(longJob, shortJob));
			assertEquals(Integer.MAX_VALUE, policy.sliceFor(shortJob, 2));
		}
	}

	@Test
	void syntaxErrorInPythonScriptThrowsIllegalStateException() {
		String brokenSyntax = "def select_next(ready, tick, ctx:\n    return 0\n";
		try (PythonScriptScheduling policy = new PythonScriptScheduling(2, "syntax.py", brokenSyntax)) {
			policy.insert(pcb("P1", 0, 3, 1));
			policy.insert(pcb("P2", 0, 3, 1));
			IllegalStateException ex = assertThrows(IllegalStateException.class, policy::extract);
			assertTrue(ex.getMessage().contains("SyntaxError"), "Unexpected error: " + ex.getMessage());
		}
	}

	@Test
	void missingSelectNextFunctionThrowsIllegalStateException() {
		String noSelectNext = "def helper(x):\n    return x + 1\n";
		try (PythonScriptScheduling policy = new PythonScriptScheduling(2, "missing.py", noSelectNext)) {
			policy.insert(pcb("P1", 0, 3, 1));
			policy.insert(pcb("P2", 0, 3, 1));
			IllegalStateException ex = assertThrows(IllegalStateException.class, policy::extract);
			assertTrue(ex.getMessage().contains("select_next"), "Unexpected error: " + ex.getMessage());
		}
	}

	@Test
	void runtimeExceptionInSelectNextPreemptAndTimeSliceThrowsIllegalStateException() {
		String failingSelect = """
				def select_next(ready, tick, ctx):
				    raise RuntimeError("boom in select")
				""";
		try (PythonScriptScheduling policy = new PythonScriptScheduling(2, "err1.py", failingSelect)) {
			policy.insert(pcb("P1", 0, 3, 1));
			policy.insert(pcb("P2", 0, 3, 1));
			IllegalStateException ex = assertThrows(IllegalStateException.class, policy::extract);
			assertTrue(ex.getMessage().contains("RuntimeError: boom in select"), ex.getMessage());
		}

		String failingPreempt = """
				def select_next(ready, tick, ctx):
				    return 0
				def should_preempt(candidate, running, tick, ctx):
				    return 1 / 0
				""";
		try (PythonScriptScheduling policy = new PythonScriptScheduling(2, "err2.py", failingPreempt)) {
			PCB p1 = pcb("P1", 0, 3, 1);
			PCB p2 = pcb("P2", 0, 3, 2);
			IllegalStateException ex = assertThrows(IllegalStateException.class,
					() -> policy.shouldPreempt(p2, p1));
			assertTrue(ex.getMessage().contains("ZeroDivisionError"), ex.getMessage());
		}

		String failingSlice = """
				def select_next(ready, tick, ctx):
				    return 0
				def time_slice(running, default_slice, tick, ctx):
				    raise ValueError("bad quantum")
				""";
		try (PythonScriptScheduling policy = new PythonScriptScheduling(2, "err3.py", failingSlice)) {
			PCB p1 = pcb("P1", 0, 3, 1);
			IllegalStateException ex = assertThrows(IllegalStateException.class,
					() -> policy.sliceFor(p1, 2));
			assertTrue(ex.getMessage().contains("ValueError: bad quantum"), ex.getMessage());
		}
	}

	@Test
	void outOfBoundsNegativeUnknownNameAndNoneReturnValuesClampSafely() {
		String outOfBounds = """
				calls = 0
				def select_next(ready, tick, ctx):
				    global calls
				    calls += 1
				    if calls == 1:
				        return 999
				    if calls == 2:
				        return -5
				    if calls == 3:
				        return "NonExistentProcess"
				    return None
				""";
		try (PythonScriptScheduling policy = new PythonScriptScheduling(2, "clamp.py", outOfBounds)) {
			PCB p1 = pcb("P1", 0, 3, 1);
			PCB p2 = pcb("P2", 0, 3, 1);
			PCB p3 = pcb("P3", 0, 3, 1);

			// Call 1: 999 -> clamped to last index (P3)
			policy.insert(p1);
			policy.insert(p2);
			policy.insert(p3);
			assertSame(p3, policy.extract());

			// Call 2: -5 -> clamped to 0 (P1)
			assertSame(p1, policy.extract());

			// Call 3: unknown process name -> falls back to 0 (P2)
			policy.insert(p1);
			assertSame(p2, policy.extract());

			// Call 4: None -> falls back to 0 (P1)
			policy.insert(p3);
			assertSame(p1, policy.extract());
		}
	}

	@Test
	void unexpectedWorkerExitThrowsIllegalStateExceptionWithoutHanging() {
		String crashingScript = """
				import sys
				def select_next(ready, tick, ctx):
				    sys.exit(2)
				""";
		try (PythonScriptScheduling policy = new PythonScriptScheduling(2, "crash.py", crashingScript)) {
			policy.insert(pcb("P1", 0, 3, 1));
			policy.insert(pcb("P2", 0, 3, 1));
			IllegalStateException ex = assertThrows(IllegalStateException.class, policy::extract);
			assertTrue(ex.getMessage().contains("terminated unexpectedly"), ex.getMessage());
		}
	}

	@Test
	void schedulerPropagatesPythonScriptErrorsAndRunsValidScriptEndToEnd() {
		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		procs.add(new SimulatedProcess("A", 0, 3, 1));
		procs.add(new SimulatedProcess("B", 0, 3, 5));

		Configuration badCfg = new Configuration(
				"First In First Out", "Custom Policy (Python)", procs, new ArrayList<Resource>(), 2);
		badCfg.setPythonPolicy("broken.py", "def select_next(r, t, c):\n    raise KeyError('missing')\n");

		IllegalStateException ex = assertThrows(IllegalStateException.class,
				() -> new RainbowScheduler(badCfg).run());
		assertTrue(ex.getMessage().contains("KeyError"), ex.getMessage());

		Configuration goodCfg = new Configuration(
				"First In First Out", "Custom Policy (Python)", procs, new ArrayList<Resource>(), 2);
		goodCfg.setPythonPolicy("prio.py",
				"def select_next(ready, tick, ctx):\n    return max(range(len(ready)), key=lambda i: ready[i]['activePriority'])\n");
		LinkedList<State> states = new RainbowScheduler(goodCfg).run();
		assertFalse(states.isEmpty());
		assertFalse(states.getLast().isDeadlock());
		assertEquals(2, states.getLast().getTerminated().size());
	}

	@Test
	void peekReadyCachesStatefulSelectionUntilQueueChangesAndRejectsBoolAsIndex() {
		String statefulScript = """
				calls = 0
				def select_next(ready, tick, ctx):
				    global calls
				    calls += 1
				    return (len(ready) - 1, f"calls={calls}")
				""";
		try (PythonScriptScheduling policy = new PythonScriptScheduling(2, "stateful.py", statefulScript)) {
			PCB p1 = pcb("P1", 0, 3, 1);
			PCB p2 = pcb("P2", 0, 3, 5);
			policy.insert(p1);
			policy.insert(p2);

			// Repeated peekReady() + extract() must invoke select_next ONLY ONCE
			assertSame(p2, policy.peekReady());
			assertSame(p2, policy.peekReady());
			assertEquals("calls=1", policy.getStatusNote());
			assertSame(p2, policy.extract());
			assertEquals("calls=1", policy.getStatusNote());

			// Inserting a new process invalidates the cache so next peek calls select_next again
			PCB p3 = pcb("P3", 0, 3, 9);
			policy.insert(p3);
			assertSame(p3, policy.peekReady());
			assertEquals("calls=2", policy.getStatusNote());
		}

		// Unsuccessful / edge return type: bool (True is a subclass of int in Python) must fall back to index 0
		String boolReturnScript = """
				def select_next(ready, tick, ctx):
				    return True
				""";
		try (PythonScriptScheduling policy = new PythonScriptScheduling(2, "bool.py", boolReturnScript)) {
			PCB p1 = pcb("P1", 0, 3, 1);
			PCB p2 = pcb("P2", 0, 3, 5);
			policy.insert(p1);
			policy.insert(p2);
			assertSame(p1, policy.extract());
		}
	}
}
