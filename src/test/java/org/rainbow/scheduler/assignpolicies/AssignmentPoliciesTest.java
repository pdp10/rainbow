package org.rainbow.scheduler.assignpolicies;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.rainbow.data.Id;
import org.rainbow.data.PCB;
import org.rainbow.data.Request;
import org.rainbow.data.SimulatedProcess;

/**
 * Unit tests for {@code org.rainbow.scheduler.assignpolicies}.
 */
class AssignmentPoliciesTest {

	@BeforeEach
	void resetIds() {
		Id.resetCounter();
	}

	private static Request makeRequest(String name, int priority) {
		SimulatedProcess proc = new SimulatedProcess(name, 0, 5, priority);
		return new Request(new PCB(proc));
	}

	@Test
	void fifoAssignPreservesInsertionOrder() {
		FIFOAssign policy = new FIFOAssign();
		assertEquals("First In First Out", policy.toString());
		assertEquals(0, policy.size());
		assertNull(policy.extract());

		Request r1 = makeRequest("P1", 1);
		Request r2 = makeRequest("P2", 10);
		Request r3 = makeRequest("P3", 5);
		policy.insert(r1);
		policy.insert(r2);
		policy.insert(r3);

		assertEquals(3, policy.size());
		assertEquals(3, policy.getRequestsQueue().size());
		assertSame(r1, policy.extract());
		assertSame(r2, policy.extract());
		assertSame(r3, policy.extract());
		assertEquals(0, policy.size());
		assertNull(policy.extract());
	}

	@Test
	void hpfAssignOrdersByHighestPriorityAndBreaksTiesFifo() {
		HPFAssign policy = new HPFAssign();
		assertEquals("Highest Priority First", policy.toString());
		assertEquals(0, policy.size());
		assertNull(policy.extract());

		Request low = makeRequest("Low", 1);
		Request high1 = makeRequest("High1", 10);
		Request mid = makeRequest("Mid", 5);
		Request high2 = makeRequest("High2", 10);

		policy.insert(low);
		policy.insert(high1);
		policy.insert(mid);
		policy.insert(high2);

		assertEquals(4, policy.size());
		assertEquals(4, policy.getRequestsQueue().size());
		assertSame(high1, policy.extract());
		assertSame(high2, policy.extract());
		assertSame(mid, policy.extract());
		assertSame(low, policy.extract());
		assertNull(policy.extract());
	}

	@Test
	void randomAssignExtractsAllInsertedRequests() {
		RandomAssign policy = new RandomAssign();
		assertEquals("Random", policy.toString());
		assertEquals(0, policy.size());
		assertNull(policy.extract());

		Request r1 = makeRequest("P1", 1);
		Request r2 = makeRequest("P2", 2);
		Request r3 = makeRequest("P3", 3);
		policy.insert(r1);
		policy.insert(r2);
		policy.insert(r3);

		assertEquals(3, policy.size());
		assertEquals(3, policy.getRequestsQueue().size());

		Set<Integer> extractedIds = new HashSet<>();
		while (policy.size() > 0) {
			Request next = policy.extract();
			assertNotNull(next);
			extractedIds.add(next.getId());
		}
		assertEquals(3, extractedIds.size());
		assertNull(policy.extract());
	}

	@Test
	void assignmentPoliciesIgnoreNullInsertions() {
		FIFOAssign fifo = new FIFOAssign();
		HPFAssign hpf = new HPFAssign();
		RandomAssign rnd = new RandomAssign();

		fifo.insert(null);
		hpf.insert(null);
		rnd.insert(null);

		assertEquals(0, fifo.size());
		assertEquals(0, hpf.size());
		assertEquals(0, rnd.size());
	}
}
