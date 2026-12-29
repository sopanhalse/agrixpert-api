package com.agrixpert.crops;

import java.util.UUID;

/** Ownership check on crop cycles for other modules. */
public interface CycleAccess {

	/**
	 * The cycle, if it exists on a farm of this user; otherwise throws CYCLE_NOT_FOUND (404), so other
	 * users cannot learn that it exists.
	 */
	CycleRef requireOwned(UUID cycleId, UUID userId);

	record CycleRef(UUID id, UUID farmId, UUID cropId) {
	}
}
