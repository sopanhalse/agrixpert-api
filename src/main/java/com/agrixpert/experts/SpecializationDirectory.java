package com.agrixpert.experts;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Public read access to specialization master data, for the expert-type suggestion. */
public interface SpecializationDirectory {

	/** The specializations with these ids that exist, in catalogue order. Unknown ids are left out. */
	List<SpecializationSummary> summaries(Collection<UUID> ids);

	/** The specialization for a general crop question, used when no rule matches (spec 3.5). */
	SpecializationSummary general();

	record SpecializationSummary(UUID id, String code, Map<String, String> names) {
	}
}
