package com.agrixpert.records.internal;

import com.agrixpert.crops.CropEvents.ActivityLogged;
import com.agrixpert.crops.CropEvents.CropCycleClosed;
import com.agrixpert.crops.CropEvents.CropCycleStarted;
import com.agrixpert.farms.FarmEvents.FarmArchived;
import com.agrixpert.farms.FarmEvents.FarmCreated;
import com.agrixpert.farms.FarmEvents.FarmUpdated;
import com.agrixpert.farms.FarmEvents.SoilReportAdded;
import com.agrixpert.problems.ProblemEvents.ProblemReported;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Event types match spec 3.13; payloads keep only what the timeline shows. */
@Component
class FarmEventRecorder {

	private final JdbcClient jdbc;
	private final JsonMapper json;
	private final Clock clock;

	FarmEventRecorder(JdbcClient jdbc, JsonMapper json, Clock clock) {
		this.jdbc = jdbc;
		this.json = json;
		this.clock = clock;
	}

	@EventListener
	void on(FarmCreated e) {
		record(e.farmId(), "FARM_CREATED", "farm", e.farmId(), e.actorId(), Map.of("farmCode", e.farmCode(), "name", e.name()));
	}

	@EventListener
	void on(FarmUpdated e) {
		record(e.farmId(), "FARM_UPDATED", "farm", e.farmId(), e.actorId(), Map.of());
	}

	@EventListener
	void on(FarmArchived e) {
		record(e.farmId(), "FARM_ARCHIVED", "farm", e.farmId(), e.actorId(), Map.of());
	}

	@EventListener
	void on(SoilReportAdded e) {
		record(e.farmId(), "SOIL_REPORT_ADDED", "soil_report", e.reportId(), e.actorId(),
				Map.of("reportDate", e.reportDate().toString()));
	}

	@EventListener
	void on(CropCycleStarted e) {
		record(e.farmId(), "CROP_CYCLE_STARTED", "crop_cycle", e.cycleId(), e.actorId(),
				Map.of("crop", e.cropCode(), "sowingDate", e.sowingDate().toString()));
	}

	@EventListener
	void on(CropCycleClosed e) {
		record(e.farmId(), "CROP_CYCLE_CLOSED", "crop_cycle", e.cycleId(), e.actorId(), Map.of("crop", e.cropCode()));
	}

	@EventListener
	void on(ActivityLogged e) {
		Map<String, Object> payload = new LinkedHashMap<>();
		payload.put("cycleId", e.cycleId().toString());
		payload.put("type", e.type().name());
		payload.put("activityDate", e.activityDate().toString());
		payload.put("hasPhoto", e.hasPhoto());
		record(e.farmId(), "ACTIVITY_LOGGED", "crop_activity", e.activityId(), e.actorId(), payload);
	}

	@EventListener
	void on(ProblemReported e) {
		record(e.farmId(), "PROBLEM_REPORTED", "problem", e.problemId(), e.actorId(), Map.of("cycleId",
				e.cycleId().toString(), "category", e.categoryCode(), "photoCount", e.photoCount()));
	}

	/** Runs in the publisher's transaction (synchronous listener), so it commits or rolls back with it. */
	private void record(UUID farmId, String type, String entityType, UUID entityId, UUID actorId, Map<String, ?> payload) {
		Timestamp now = Timestamp.from(Instant.now(clock));
		jdbc.sql("""
				insert into farm_events (id, farm_id, event_type, entity_type, entity_id, actor_id, payload,
				                         occurred_at, created_at, updated_at)
				values (:id, :farmId, :type, :entityType, :entityId, :actorId, cast(:payload as jsonb), :now, :now, :now)
				""")
			.param("id", UUID.randomUUID())
			.param("farmId", farmId)
			.param("type", type)
			.param("entityType", entityType)
			.param("entityId", entityId)
			.param("actorId", actorId)
			.param("payload", json.writeValueAsString(payload))
			.param("now", now)
			.update();
	}
}
