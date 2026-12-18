package com.agrixpert.experts;

import java.util.UUID;

/** Public API of the experts module, for consultations (M4): only verified experts take requests. */
public interface ExpertDirectory {

	boolean isVerified(UUID expertId);
}
