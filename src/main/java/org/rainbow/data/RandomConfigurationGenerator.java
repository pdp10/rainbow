package org.rainbow.data;

import java.util.ArrayList;
import java.util.Random;
import org.rainbow.config.RainbowConfig;

/**
 * Generates valid random {@link Configuration} instances without any UI dependency.
 */
public final class RandomConfigurationGenerator {

	private RandomConfigurationGenerator() {
	}

	/**
	 * Generates a valid random simulation configuration using a default {@link Random} instance.
	 *
	 * @return a newly generated {@link Configuration}
	 */
	public static Configuration generate() {
		return generate(new Random());
	}

	/**
	 * Generates a valid random simulation configuration bounded by {@link RainbowConfig}.
	 *
	 * @param random the pseudorandom generator to use
	 * @return a newly generated {@link Configuration}
	 */
	public static Configuration generate(Random random) {
		Id.resetCounter();

		int maxProcs = Math.min(8, RainbowConfig.getMaxProcessesNumber());
		int numProcesses = 2 + random.nextInt(Math.max(1, maxProcs - 1));
		int maxRes = Math.min(5, RainbowConfig.getMaxResourcesNumber());
		int numResources = 1 + random.nextInt(Math.max(1, maxRes));

		boolean icpp = random.nextBoolean();
		String[] schedPolicies = icpp
				? RainbowConfig.getSchedulingPoliciesICPP()
				: RainbowConfig.getSchedulingPolicies();
		String schedulingPolicy = schedPolicies[random.nextInt(schedPolicies.length)];
		String[] assignPolicies = RainbowConfig.getAssignmentPolicies();
		String assignmentPolicy = assignPolicies[random.nextInt(assignPolicies.length)];
		int quantum = 1 + random.nextInt(Math.min(5, RainbowConfig.getMaxQuantum()));

		int minPrio = RainbowConfig.getMinPriority();
		int maxPrio = RainbowConfig.getMaxPriority();
		int prioRange = Math.max(1, maxPrio - minPrio + 1);

		ArrayList<SimulatedProcess> processes = new ArrayList<SimulatedProcess>(numProcesses);
		for (int i = 0; i < numProcesses; i++) {
			int activation = (i == 0) ? 0 : random.nextInt(Math.min(12, RainbowConfig.getMaxActivationTime() + 1));
			int execution = 2 + random.nextInt(Math.min(12, Math.max(1, RainbowConfig.getMaxExecutionTime() - 1)));
			int priority = minPrio + random.nextInt(prioRange);
			processes.add(new SimulatedProcess("P" + i, activation, execution, priority));
		}

		int minCeil = RainbowConfig.getMinCeilingPriority();
		int maxCeil = RainbowConfig.getMaxCeilingPriority();
		int ceilRange = Math.max(1, maxCeil - minCeil + 1);

		ArrayList<Resource> resources = new ArrayList<Resource>(numResources);
		for (int i = 0; i < numResources; i++) {
			boolean preemptive = random.nextBoolean();
			int multiplicity = 1 + random.nextInt(Math.min(3, RainbowConfig.getMaxMultiplicity()));
			if (preemptive) {
				resources.add(new PreemptiveResource("R" + i, multiplicity));
			} else {
				int ceiling = minCeil + random.nextInt(ceilRange);
				resources.add(new NoPreemptiveResource("R" + i, multiplicity, ceiling));
			}
		}

		int maxAccesses = Math.min(numProcesses * 2, RainbowConfig.getMaxAccessesNumber());
		int attempts = 0;
		int added = 0;
		while (added < maxAccesses && attempts < maxAccesses * 6) {
			attempts++;
			SimulatedProcess proc = processes.get(random.nextInt(processes.size()));
			Resource res = resources.get(random.nextInt(resources.size()));
			int exec = proc.getExecutionTime();
			if (exec < 2) {
				continue;
			}
			int reqTime = random.nextInt(exec);
			int maxDur = Math.max(1, exec - reqTime);
			int duration = 1 + random.nextInt(maxDur);
			if (proc.addNewAccessRequest(res, reqTime, duration)) {
				added++;
			}
		}

		Configuration cfg = new Configuration(assignmentPolicy, schedulingPolicy, processes, resources, quantum);
		cfg.setICPP(icpp);
		return cfg;
	}
}
