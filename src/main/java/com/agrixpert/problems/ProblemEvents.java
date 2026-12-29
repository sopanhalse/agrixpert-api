package com.agrixpert.problems;

import java.util.UUID;

/**
 * Events published by the problems module inside the transaction that made the change. The records
 * module turns them into Farm Health Record entries (spec 3.13).
 */
public final class ProblemEvents {

	private ProblemEvents() {
	}

	public record ProblemReported(UUID farmId, UUID problemId, UUID cycleId, UUID actorId, String categoryCode,
			int photoCount) {
	}
}
