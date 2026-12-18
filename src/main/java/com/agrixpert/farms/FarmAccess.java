package com.agrixpert.farms;

import java.util.UUID;

/**
 * Public API of the farms module: who may read or change a farm. Other modules call this before
 * touching anything that belongs to a farm (crop cycles, problems, the Farm Health Record).
 *
 * The expert access rule (spec section 2: accepted consultation + sharing consent) is added here
 * in M4 as {@code requireReadable}.
 */
public interface FarmAccess {

	/**
	 * Passes if the farm exists, is not archived and belongs to the user; otherwise throws
	 * FARM_NOT_FOUND (404), so other users cannot learn that the farm exists.
	 */
	void requireOwner(UUID farmId, UUID userId);
}
