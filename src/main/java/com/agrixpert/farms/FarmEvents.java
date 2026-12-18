package com.agrixpert.farms;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Events published by the farms module inside the transaction that made the change. The records
 * module turns them into Farm Health Record entries (spec 3.13).
 */
public final class FarmEvents {

	private FarmEvents() {
	}

	public record FarmCreated(UUID farmId, UUID actorId, String farmCode, String name) {
	}

	public record FarmUpdated(UUID farmId, UUID actorId) {
	}

	public record FarmArchived(UUID farmId, UUID actorId) {
	}

	public record SoilReportAdded(UUID farmId, UUID reportId, UUID actorId, LocalDate reportDate) {
	}
}
