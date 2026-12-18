package com.agrixpert.crops;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Public read access to crop master data for other modules (experts list the crops they cover). */
public interface CropDirectory {

	/** The crops with these ids that exist, in catalogue order. Unknown ids are left out. */
	List<CropSummary> findAll(Collection<UUID> ids);

	record CropSummary(UUID id, String code, Map<String, String> names) {
	}
}
