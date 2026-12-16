package org.rainbow.data;

import java.util.ArrayList;
import java.util.Random;
import org.rainbow.config.RainbowConfig;
import org.rainbow.config.SystemBounds;

/**
 * Generates valid random {@link Configuration} instances without any UI or global
 * identifier counter dependency.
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
	 * Generates a valid random simulation configuration bounded by {@link RainbowConfig#getBounds()}.
	 *
	 * @param random the pseudorandom generator to use
	 * @return a newly generated {@link Configuration}
	 */
	public static Configuration generate(Random random) {
		return generate(random, RainbowConfig.getBounds());
	}

	/**
	 * Generates a valid random simulation configuration bounded by explicit {@link SystemBounds}.
	 *
	 * @param random the pseudorandom generator to use
	 * @param bounds configuration validation bounds
	 * @return a newly generated {@link Configuration}
	 */
	public static Configuration generate(Random random, SystemBounds bounds) {
		SystemBounds effectiveBounds = bounds != null ? bounds : SystemBounds.defaults();
		Random rng = random != null ? random : new Random();

		int maxProcs = Math.min(8, effectiveBounds.maxProcessesNumber());
		int numProcesses = 2 + rng.nextInt(Math.max(1, maxProcs - 1));
		int maxRes = Math.min(5, effectiveBounds.maxResourcesNumber());
		int numResources = 1 + rng.nextInt(Math.max(1, maxRes));

		boolean icpp = rng.nextBoolean();
		String[] schedPolicies = icpp
				? RainbowConfig.getSchedulingPoliciesICPP()
				: RainbowConfig.getSchedulingPolicies();
		String schedulingPolicy = schedPolicies[rng.nextInt(schedPolicies.length)];
		String[] assignPolicies = RainbowConfig.getAssignmentPolicies();
		String assignmentPolicy = assignPolicies[rng.nextInt(assignPolicies.length)];
		int quantum = 1 + rng.nextInt(Math.min(5, effectiveBounds.maxQuantum()));

		int minPrio = effectiveBounds.minPriority();
		int maxPrio = effectiveBounds.maxPriority();
		int prioRange = Math.max(1, maxPrio - minPrio + 1);

		ArrayList<SimulatedProcess> processes = new ArrayList<SimulatedProcess>(numProcesses);
		for (int i = 0; i < numProcesses; i++) {
			int activation = (i == 0) ? 0 : rng.nextInt(Math.min(12, effectiveBounds.maxActivationTime() + 1));
			int execution = 2 + rng.nextInt(Math.min(12, Math.max(1, effectiveBounds.maxExecutionTime() - 1)));
			int priority = minPrio + rng.nextInt(prioRange);
			processes.add(new SimulatedProcess(i + 1, "P" + i, activation, execution, priority));
		}

		int minCeil = effectiveBounds.minCeilingPriority();
		int maxCeil = effectiveBounds.maxCeilingPriority();
		int ceilRange = Math.max(1, maxCeil - minCeil + 1);

		ArrayList<Resource> resources = new ArrayList<Resource>(numResources);
		for (int i = 0; i < numResources; i++) {
			boolean preemptive = rng.nextBoolean();
			int multiplicity = 1 + rng.nextInt(Math.min(3, effectiveBounds.maxMultiplicity()));
			if (preemptive) {
				resources.add(new PreemptiveResource("R" + i, multiplicity));
			} else {
				int ceiling = minCeil + rng.nextInt(ceilRange);
				resources.add(new NoPreemptiveResource("R" + i, multiplicity, ceiling));
			}
		}

		int maxAccesses = Math.min(numProcesses * 2, effectiveBounds.maxAccessesNumber());
		int attempts = 0;
		int added = 0;
		while (added < maxAccesses && attempts < maxAccesses * 6) {
			attempts++;
			SimulatedProcess proc = processes.get(rng.nextInt(processes.size()));
			Resource res = resources.get(rng.nextInt(resources.size()));
			int exec = proc.getExecutionTime();
			if (exec < 2) {
				continue;
			}
			int reqTime = rng.nextInt(exec);
			int maxDur = Math.max(1, exec - reqTime);
			int duration = 1 + rng.nextInt(maxDur);
			if (proc.addNewAccessRequest(res, reqTime, duration)) {
				added++;
			}
		}

		Configuration cfg = new Configuration(assignmentPolicy, schedulingPolicy, processes, resources, quantum);
		cfg.setICPP(icpp);
		return cfg;
	}
}
