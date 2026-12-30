/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */
package org.rainbow.scheduler.assignment;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import org.rainbow.data.Request;

/**
 * <b>Dominant Resource Fairness (DRF)</b> blocked-queue resource assignment policy
 * (Ghodsi et al., NSDI 2011; used in Apache Mesos, Ray, and Kubernetes GPU clusters).
 * <p>
 * Allocates contended multi-unit resources (GPUs, HBM/VRAM pools, KV-cache blocks, NVLink)
 * to the waiting process with the lowest dominant resource share — computed as the maximum
 * of its normalized accumulated CPU share and prior resource allocation share — breaking
 * ties by fewer grants, highest active priority, and FIFO order.
 */
public class DominantResourceFairnessAssign extends AbstractOrderedAssign {

	private static final long serialVersionUID = -5207L;

	private final Map<Integer, Integer> grantCounts = new HashMap<Integer, Integer>();
	private int totalGrants = 0;

	/** Creates a Dominant Resource Fairness (DRF) blocked-queue assignment policy. */
	public DominantResourceFairnessAssign() {
	}

	private double dominantShare(Request req) {
		double resourceShare = (totalGrants > 0)
				? (double) grantCounts.getOrDefault(req.getId(), 0) / totalGrants
				: 0.0;
		double cpuShare = req.getExecutedTime()
				/ (double) Math.max(1, req.getExecutedTime() + req.getRemainingTime());
		return Math.max(resourceShare, cpuShare);
	}

	@Override
	protected Comparator<Request> requestComparator() {
		return (a, b) -> {
			int cmpShare = Double.compare(dominantShare(a), dominantShare(b));
			if (cmpShare != 0) {
				return cmpShare;
			}
			int cmpGrants = Integer.compare(
					grantCounts.getOrDefault(a.getId(), 0),
					grantCounts.getOrDefault(b.getId(), 0));
			if (cmpGrants != 0) {
				return cmpGrants;
			}
			return Integer.compare(b.getPriority(), a.getPriority());
		};
	}

	@Override
	public Request extract() {
		if (requestsQueue.isEmpty()) {
			return null;
		}
		requestsQueue.sort(requestComparator());
		Request granted = requestsQueue.removeFirst();
		if (granted != null) {
			grantCounts.merge(granted.getId(), 1, Integer::sum);
			totalGrants++;
		}
		return granted;
	}

	@Override
	public String toString() {
		return "AI Dominant Resource Fairness (DRF)";
	}
}
