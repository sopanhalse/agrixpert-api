package com.agrixpert.crops.internal;

import com.agrixpert.crops.CropEvents.ActivityLogged;
import com.agrixpert.crops.CropEvents.CropCycleClosed;
import com.agrixpert.crops.CropEvents.CropCycleStarted;
import com.agrixpert.crops.CycleAccess;
import com.agrixpert.farms.FarmAccess;
import com.agrixpert.media.MediaLibrary;
import com.agrixpert.media.MediaPurpose;
import com.agrixpert.shared.web.ApiException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

interface CropCycleRepository extends JpaRepository<CropCycleEntity, UUID> {

	List<CropCycleEntity> findByFarmIdOrderBySowingDateDesc(UUID farmId);
}

interface ActivityRepository extends JpaRepository<ActivityEntity, UUID> {

	/** Chronological timeline (spec 3.3). */
	List<ActivityEntity> findByCycleIdOrderByActivityDateAscCreatedAtAsc(UUID cycleId);
}

/**
 * Crop cycles and activities. Every operation first checks the farm belongs to the caller through
 * {@link FarmAccess}, so another farmer gets 404 for anything under a farm they do not own.
 */
@Service
class CycleService implements CycleAccess {

	/** Farmers are in India; "today" for date checks is the Indian calendar day. */
	static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
	/** Sowing may be planned a little ahead. */
	static final int MAX_DAYS_SOWING_AHEAD = 60;

	private final CropCycleRepository cycles;
	private final ActivityRepository activities;
	private final CropCatalog catalog;
	private final FarmAccess farmAccess;
	private final MediaLibrary media;
	private final ApplicationEventPublisher events;
	private final Clock clock;

	CycleService(CropCycleRepository cycles, ActivityRepository activities, CropCatalog catalog,
			FarmAccess farmAccess, MediaLibrary media, ApplicationEventPublisher events, Clock clock) {
		this.cycles = cycles;
		this.activities = activities;
		this.catalog = catalog;
		this.farmAccess = farmAccess;
		this.media = media;
		this.events = events;
		this.clock = clock;
	}

	@Transactional
	Result<CycleResponse> create(UUID farmId, UUID userId, CycleRequest request) {
		farmAccess.requireOwner(farmId, userId);
		if (request.id() != null) {
			Optional<CropCycleEntity> existing = cycles.findById(request.id());
			if (existing.isPresent()) {
				if (!existing.get().getFarmId().equals(farmId)) {
					throw ApiException.conflict("ID_CONFLICT", "This id is already in use");
				}
				return new Result<>(response(existing.get()), false);
			}
		}
		CropResponse crop = crop(request.cropId());
		validateDates(request);
		CropCycleEntity cycle = new CropCycleEntity(request.id(), farmId);
		cycle.apply(request);
		cycles.saveAndFlush(cycle);
		events.publishEvent(new CropCycleStarted(farmId, cycle.getId(), userId, crop.code(), request.sowingDate()));
		return new Result<>(cycle.toResponse(crop), true);
	}

	@Transactional(readOnly = true)
	List<CycleResponse> list(UUID farmId, UUID userId) {
		farmAccess.requireOwner(farmId, userId);
		return cycles.findByFarmIdOrderBySowingDateDesc(farmId).stream().map(this::response).toList();
	}

	@Transactional(readOnly = true)
	CycleResponse get(UUID cycleId, UUID userId) {
		return response(owned(cycleId, userId));
	}

	@Transactional
	CycleResponse update(UUID cycleId, UUID userId, CycleRequest request) {
		CropCycleEntity cycle = active(cycleId, userId);
		CropResponse crop = crop(request.cropId());
		validateDates(request);
		cycle.apply(request);
		return cycle.toResponse(crop);
	}

	@Transactional
	CycleResponse close(UUID cycleId, UUID userId, CloseCycleRequest request) {
		CropCycleEntity cycle = active(cycleId, userId);
		cycle.close(request, Instant.now(clock));
		CropResponse crop = crop(cycle.getCropId());
		events.publishEvent(new CropCycleClosed(cycle.getFarmId(), cycleId, userId, crop.code()));
		return cycle.toResponse(crop);
	}

	@Transactional
	Result<ActivityResponse> logActivity(UUID cycleId, UUID userId, ActivityRequest request) {
		CropCycleEntity cycle = owned(cycleId, userId);
		if (request.id() != null) {
			Optional<ActivityEntity> existing = activities.findById(request.id());
			if (existing.isPresent()) {
				if (!existing.get().getCycleId().equals(cycleId)) {
					throw ApiException.conflict("ID_CONFLICT", "This id is already in use");
				}
				return new Result<>(response(existing.get()), false);
			}
		}
		if (!cycle.isActive()) {
			throw ApiException.conflict("CYCLE_CLOSED", "This crop cycle is closed");
		}
		if (request.activityDate().isAfter(today())) {
			throw ApiException.badRequest("DATE_INVALID", "The activity date cannot be in the future");
		}
		UUID mediaId = request.photoUploadId() == null ? null
				: media.attach(request.photoUploadId(), userId, MediaPurpose.CROP_ACTIVITY_PHOTO).id();
		String notes = request.notes() == null || request.notes().isBlank() ? null : request.notes().strip();
		ActivityEntity activity = activities.saveAndFlush(new ActivityEntity(request.id(), cycleId, request.type(),
				request.activityDate(), notes, mediaId, userId));
		events.publishEvent(new ActivityLogged(cycle.getFarmId(), cycleId, activity.getId(), userId, request.type(),
				request.activityDate(), mediaId != null));
		return new Result<>(response(activity), true);
	}

	@Transactional(readOnly = true)
	List<ActivityResponse> activities(UUID cycleId, UUID userId) {
		owned(cycleId, userId);
		return activities.findByCycleIdOrderByActivityDateAscCreatedAtAsc(cycleId).stream().map(this::response).toList();
	}

	@Override
	@Transactional(readOnly = true)
	public CycleRef requireOwned(UUID cycleId, UUID userId) {
		CropCycleEntity cycle = owned(cycleId, userId);
		return new CycleRef(cycle.getId(), cycle.getFarmId(), cycle.getCropId());
	}

	private CropCycleEntity owned(UUID cycleId, UUID userId) {
		CropCycleEntity cycle = cycles.findById(cycleId)
			.orElseThrow(() -> ApiException.notFound("CYCLE_NOT_FOUND", "Crop cycle not found"));
		try {
			farmAccess.requireOwner(cycle.getFarmId(), userId);
		}
		catch (ApiException notOwner) {
			throw ApiException.notFound("CYCLE_NOT_FOUND", "Crop cycle not found");
		}
		return cycle;
	}

	private CropCycleEntity active(UUID cycleId, UUID userId) {
		CropCycleEntity cycle = owned(cycleId, userId);
		if (!cycle.isActive()) {
			throw ApiException.conflict("CYCLE_CLOSED", "This crop cycle is closed");
		}
		return cycle;
	}

	private CropResponse crop(UUID cropId) {
		return catalog.find(cropId).orElseThrow(() -> ApiException.badRequest("CROP_NOT_FOUND", "Unknown crop"));
	}

	private void validateDates(CycleRequest r) {
		if (r.sowingDate().isAfter(today().plusDays(MAX_DAYS_SOWING_AHEAD))) {
			throw ApiException.badRequest("DATE_INVALID", "The sowing date is too far in the future");
		}
		if (r.expectedHarvestDate() != null && r.expectedHarvestDate().isBefore(r.sowingDate())) {
			throw ApiException.badRequest("DATE_INVALID", "The harvest date must be after the sowing date");
		}
	}

	private LocalDate today() {
		return LocalDate.now(clock.withZone(INDIA));
	}

	private CycleResponse response(CropCycleEntity cycle) {
		return cycle.toResponse(crop(cycle.getCropId()));
	}

	private ActivityResponse response(ActivityEntity a) {
		return new ActivityResponse(a.getId(), a.getCycleId(), a.getType(), a.getActivityDate(), a.getNotes(),
				a.getMediaId() == null ? null : media.downloadUrl(a.getMediaId()), a.getCreatedAt());
	}

	record Result<T>(T body, boolean isNew) {
	}
}
