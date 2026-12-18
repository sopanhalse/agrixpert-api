package com.agrixpert.crops;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Events published by the crops module inside the transaction that made the change. The records
 * module turns them into Farm Health Record entries (spec 3.13).
 */
public final class CropEvents {

	private CropEvents() {
	}

	public record CropCycleStarted(UUID farmId, UUID cycleId, UUID actorId, String cropCode, LocalDate sowingDate) {
	}

	public record CropCycleClosed(UUID farmId, UUID cycleId, UUID actorId, String cropCode) {
	}

	public record ActivityLogged(UUID farmId, UUID cycleId, UUID activityId, UUID actorId, ActivityType type,
			LocalDate activityDate, boolean hasPhoto) {
	}
}
