package com.agrixpert.users;

import java.util.UUID;

/**
 * Public API for consent checks. The expert data access rule (spec section 2) calls
 * {@code isGranted(farmerUserId, DATA_SHARING_WITH_EXPERTS)}.
 */
public interface Consents {

	boolean isGranted(UUID userId, ConsentType type);
}
