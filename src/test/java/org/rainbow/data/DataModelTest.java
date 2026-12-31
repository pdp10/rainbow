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
package org.rainbow.data;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for the {@code org.rainbow.data} package.
 */
class DataModelTest {

	@BeforeEach
	void resetIds() {
		Id.resetCounter();
	}

	@Test
	void idCounterLifecycleWorks() {
		assertEquals(0, Id.getCurrentId());
		assertEquals(1, Id.nextId());
		assertEquals(2, Id.nextId());
		assertEquals(2, Id.getCurrentId());

		Id.decrementId();
		assertEquals(1, Id.getCurrentId());

		Id.setCurrentId(42);
		assertEquals(42, Id.getCurrentId());
		assertEquals(43, Id.nextId());

		Id.resetCounter();
		assertEquals(0, Id.getCurrentId());
	}

	@Test
	void resourcesClampMultiplicityAndPreserveFields() {
		PreemptiveResource disk = new PreemptiveResource("Disk", 3);
		PreemptiveResource clamped = new PreemptiveResource("Clamped", 0);
		NoPreemptiveResource mutex = new NoPreemptiveResource("Mutex", -2, 15);
		CPU cpu = new CPU(4);

		assertEquals("Disk", disk.getName());
		assertEquals(3, disk.getMultiplicity());
		assertEquals("Disk", disk.toString());
		assertEquals(1, clamped.getMultiplicity());

		assertEquals("Mutex", mutex.getName());
		assertEquals(1, mutex.getMultiplicity());
		assertEquals(15, mutex.getCeilingPriority());
		mutex.setCeilingPriority(25);
		mutex.setMultiplicity(2);
		mutex.setName("Mutex2");
		assertEquals(25, mutex.getCeilingPriority());
		assertEquals(2, mutex.getMultiplicity());
		assertEquals("Mutex2", mutex.getName());

		assertEquals("CPU", cpu.getName());
		assertEquals(4, cpu.getMultiplicity());
		assertTrue(cpu instanceof PreemptiveResource);

		assertEquals(disk, disk);
		assertNotEquals(disk, mutex);
		assertFalse(disk.equals("Disk"));
	}

	@Test
	void accessUseResourceRequestAndAttributionWork() {
		NoPreemptiveResource printer = new NoPreemptiveResource("Printer", 1, 10);
		Access access = new Access(printer, 2, 5);
		assertSame(printer, access.getResource());
		assertEquals(2, access.getRequestTime());
		assertEquals(5, access.getDuration());

		UseResource use = new UseResource(printer, 5);
		assertSame(printer, use.getResource());
		assertEquals(5, use.getRemainingTime());
		assertFalse(use.decreaseRemainingTime(2));
		assertEquals(3, use.getRemainingTime());
		assertTrue(use.decreaseRemainingTime(3));
		assertEquals(0, use.getRemainingTime());

		UseResource over = new UseResource(printer, 2);
		assertTrue(over.decreaseRemainingTime(10));
		assertEquals(0, over.getRemainingTime());

		SimulatedProcess p = new SimulatedProcess("P1", 0, 10, 7);
		PCB pcb = new PCB(p);
		pcb.setActivePriority(12);
		Request req = new Request(pcb);
		assertEquals(p.getId(), req.getId());
		assertEquals(12, req.getPriority());

		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		procs.add(p);
		ResourceAttribution attr = new ResourceAttribution(printer, procs);
		assertSame(printer, attr.getResource());
		assertEquals(procs, attr.getProcessList());
		assertThrows(UnsupportedOperationException.class, () -> attr.getProcessList().add(p));
		procs.clear();
		assertEquals(1, attr.getProcessList().size());
	}

	@Test
	void simulatedProcessAccessOrderingAndConflictChecks() {
		SimulatedProcess proc = new SimulatedProcess("P1", 1, 20, 3);
		assertEquals(1, proc.getId());
		assertEquals("P1", proc.getName());
		assertEquals("P1", proc.toString());
		assertEquals(1, proc.getActivationTime());
		assertEquals(20, proc.getExecutionTime());
		assertEquals(3, proc.getInitialPriority());

		PreemptiveResource r1 = new PreemptiveResource("R1", 1);
		NoPreemptiveResource r2 = new NoPreemptiveResource("R2", 1, 5);

		// Add out of order; list should stay sorted by requestTime
		assertTrue(proc.addNewAccessRequest(r1, 10, 3));
		assertTrue(proc.addNewAccessRequest(r1, 2, 4));
		assertEquals(2, proc.getAccessesList().size());
		assertEquals(2, proc.getAccessesList().get(0).getRequestTime());
		assertEquals(10, proc.getAccessesList().get(1).getRequestTime());

		// Overlapping interval on same resource is rejected
		assertFalse(proc.addNewAccessRequest(r1, 4, 3));
		// Simultaneous request or release across resources is rejected
		assertFalse(proc.addNewAccessRequest(r2, 2, 2));
		assertFalse(proc.addNewAccessRequest(r2, 1, 1)); // ends at 2 == r1 start
		assertFalse(proc.addNewAccessRequest(r2, 3, 3)); // ends at 6 == r1 end
		assertFalse(proc.addNewAccessRequest(r2, 6, 2)); // starts at 6 == r1 end

		// Non-conflicting access on r2 succeeds
		assertTrue(proc.addNewAccessRequest(r2, 7, 2));
		assertEquals(3, proc.getAccessesList().size());

		assertTrue(proc.removeRequest(r1));
		assertEquals(1, proc.getAccessesList().size());
		assertSame(r2, proc.getAccessesList().get(0).getResource());
		assertFalse(proc.removeRequest(r1));

		proc.setName("P1-renamed");
		proc.setActivationTime(4);
		proc.setExecutionTime(15);
		proc.setInitialPriority(8);
		assertEquals("P1-renamed", proc.getName());
		assertEquals(4, proc.getActivationTime());
		assertEquals(15, proc.getExecutionTime());
		assertEquals(8, proc.getInitialPriority());

		SimulatedProcess p2 = new SimulatedProcess("P2", 0, 5, 1);
		assertEquals(proc, proc);
		assertNotEquals(proc, p2);
		assertNotEquals(null, proc);
	}

	@Test
	void pcbTracksExecutionResourcesAndPriorities() {
		SimulatedProcess proc = new SimulatedProcess("P1", 0, 10, 2);
		PreemptiveResource pr = new PreemptiveResource("PR", 1);
		NoPreemptiveResource npr = new NoPreemptiveResource("NPR", 1, 9);
		assertTrue(proc.addNewAccessRequest(pr, 1, 3));
		assertTrue(proc.addNewAccessRequest(npr, 5, 2));

		PCB pcb = new PCB(proc);
		assertSame(proc, pcb.getSimulatedProcess());
		assertEquals(0, pcb.getExecutedTime());
		assertEquals(10, pcb.getRemainingTime());
		assertEquals(2, pcb.getActivePriority());
		assertEquals(1, pcb.nextRequestTime());
		assertEquals(-1, pcb.firstReleaseTime());
		assertNull(pcb.getResource());

		pcb.increaseExecutedTime(1);
		assertEquals(1, pcb.getExecutedTime());
		assertEquals(9, pcb.getRemainingTime());
		assertEquals(0, pcb.nextRequestTime());
		assertSame(pr, pcb.getResource());

		pcb.markResourceAttributed();
		assertEquals(3, pcb.firstReleaseTime());
		assertEquals(1, pcb.getUsedResources().size());
		assertEquals(1, pcb.getPreemptiveResources().size());

		pcb.increaseExecutedTime(3);
		assertEquals(0, pcb.firstReleaseTime());
		assertSame(pr, pcb.getReleasedResource());
		assertEquals(0, pcb.getUsedResources().size());

		pcb.increaseExecutedTime(1);
		assertSame(npr, pcb.getResource());
		pcb.markResourceAttributed();
		assertEquals(0, pcb.getPreemptiveResources().size());
		assertEquals(1, pcb.getUsedResources().size());

		pcb.setActivePriority(9);
		assertEquals(9, pcb.getActivePriority());
		assertEquals(pcb, new PCB(proc));
		assertFalse(pcb.equals("not-a-pcb"));
	}

	@Test
	void configurationStoresAndUpdatesAllProperties() {
		ArrayList<SimulatedProcess> procs = new ArrayList<>();
		procs.add(new SimulatedProcess("P1", 0, 4, 1));
		ArrayList<Resource> res = new ArrayList<>();
		res.add(new PreemptiveResource("R1", 1));

		Configuration cfg = new Configuration("First In First Out", "Round Robin", procs, res, 3);
		assertEquals("First In First Out", cfg.getAssignmentPolicy());
		assertEquals("Round Robin", cfg.getSchedulingPolicy());
		assertEquals(3, cfg.getTimeSlice());
		assertEquals(ConcurrencyProtocol.NONE, cfg.getConcurrencyProtocol());
		assertEquals(1, cfg.getProcesses().size());
		assertEquals(1, cfg.getResources().size());

		cfg.setConcurrencyProtocol(ConcurrencyProtocol.ICPP);
		cfg.setTimeSlice(5);
		cfg.setSchedulingPolicy("FIFO");
		cfg.setAssignmentPolicy("Random");
		assertEquals(ConcurrencyProtocol.ICPP, cfg.getConcurrencyProtocol());
		cfg.setConcurrencyProtocol(null);
		assertEquals(ConcurrencyProtocol.NONE, cfg.getConcurrencyProtocol());
		assertEquals(5, cfg.getTimeSlice());
		assertEquals("FIFO", cfg.getSchedulingPolicy());
		assertEquals("Random", cfg.getAssignmentPolicy());

		Configuration empty = new Configuration();
		assertEquals(-1, empty.getTimeSlice());
		assertTrue(empty.getProcesses().isEmpty());
		assertTrue(empty.getResources().isEmpty());

		Configuration nullLists = new Configuration("FIFO", "FIFO", null, null);
		assertNotNull(nullLists.getProcesses());
		assertNotNull(nullLists.getResources());
		nullLists.setProcesses(null);
		nullLists.setResources(null);
		assertTrue(nullLists.getProcesses().isEmpty());
		assertTrue(nullLists.getResources().isEmpty());
	}

	@Test
	void simulatedProcessEqualityWorksBeyondIntegerCacheAndNullInputsAreSafe() {
		Id.setCurrentId(127);
		SimulatedProcess p1 = new SimulatedProcess("HighId", 0, 5, 1);
		assertEquals(128, p1.getId());
		Id.setCurrentId(127);
		SimulatedProcess p2 = new SimulatedProcess("HighIdCopy", 0, 5, 1);
		assertEquals(128, p2.getId());

		assertEquals(p1, p2);
		assertEquals(p1.hashCode(), p2.hashCode());

		PCB pcb1 = new PCB(p1);
		PCB pcb2 = new PCB(p2);
		assertEquals(pcb1, pcb2);
		assertEquals(pcb1.hashCode(), pcb2.hashCode());
		assertDoesNotThrow(pcb1::markResourceAttributed);

		assertFalse(p1.addNewAccessRequest(null, 0, 1));
		assertFalse(p1.removeRequest(null));
	}

	@Test
	void periodicWorkloadExpanderComputesExactLcmHyperperiodWithCapAndEmptySafety() {
		assertEquals(0, PeriodicWorkloadExpander.computeHyperperiod((Configuration) null));
		assertEquals(0, PeriodicWorkloadExpander.computeHyperperiod(java.util.List.of(), 240));

		SimulatedProcess nonPeriodic = new SimulatedProcess("A", 0, 3, 1);
		assertEquals(0, PeriodicWorkloadExpander.computeHyperperiod(java.util.List.of(nonPeriodic), 240));

		SimulatedProcess p1 = new SimulatedProcess("T1", 0, 1, 10);
		p1.setPeriod(4);
		SimulatedProcess p2 = new SimulatedProcess("T2", 0, 2, 8);
		p2.setPeriod(6);
		SimulatedProcess p3 = new SimulatedProcess("T3", 0, 1, 6);
		p3.setPeriod(8);
		// lcm(4, 6, 8) = 24
		assertEquals(24, PeriodicWorkloadExpander.computeHyperperiod(java.util.List.of(p1, p2, p3), 240));

		// Coprime periods capped cleanly
		SimulatedProcess c1 = new SimulatedProcess("C1", 0, 1, 5);
		c1.setPeriod(17);
		SimulatedProcess c2 = new SimulatedProcess("C2", 0, 1, 4);
		c2.setPeriod(19);
		assertEquals(120, PeriodicWorkloadExpander.computeHyperperiod(java.util.List.of(c1, c2), 120));
	}
}
