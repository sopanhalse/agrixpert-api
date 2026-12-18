package com.agrixpert.farms.internal;

import com.agrixpert.audit.AuditEntry;
import com.agrixpert.audit.AuditLog;
import com.agrixpert.farms.FarmAccess;
import com.agrixpert.farms.FarmEvents.FarmArchived;
import com.agrixpert.farms.FarmEvents.FarmCreated;
import com.agrixpert.farms.FarmEvents.FarmUpdated;
import com.agrixpert.farms.FarmEvents.SoilReportAdded;
import com.agrixpert.media.MediaLibrary;
import com.agrixpert.media.MediaPurpose;
import com.agrixpert.shared.web.ApiException;
import com.agrixpert.users.ConsentType;
import com.agrixpert.users.Consents;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

interface FarmRepository extends JpaRepository<FarmEntity, UUID> {

	List<FarmEntity> findByOwnerUserIdAndDeletedAtIsNullOrderByCreatedAtAsc(UUID ownerUserId);

	@Query(value = "select nextval('farm_code_seq')", nativeQuery = true)
	long nextFarmNumber();
}

interface SoilReportRepository extends JpaRepository<SoilReportEntity, UUID> {

	List<SoilReportEntity> findByFarmIdOrderByReportDateDesc(UUID farmId);
}

@Service
class FarmService implements FarmAccess {

	private final FarmRepository farms;
	private final SoilReportRepository soilReports;
	private final Consents consents;
	private final MediaLibrary media;
	private final AuditLog auditLog;
	private final ApplicationEventPublisher events;
	private final Clock clock;

	FarmService(FarmRepository farms, SoilReportRepository soilReports, Consents consents, MediaLibrary media,
			AuditLog auditLog, ApplicationEventPublisher events, Clock clock) {
		this.farms = farms;
		this.soilReports = soilReports;
		this.consents = consents;
		this.media = media;
		this.auditLog = auditLog;
		this.events = events;
		this.clock = clock;
	}

	@Override
	@Transactional(readOnly = true)
	public void requireOwner(UUID farmId, UUID userId) {
		owned(farmId, userId);
	}

	/** Returns the farm and whether it was newly created (false = idempotent retry). */
	@Transactional
	Created create(UUID userId, FarmRequest request) {
		if (request.id() != null) {
			Optional<FarmEntity> existing = farms.findById(request.id());
			if (existing.isPresent()) {
				if (!existing.get().getOwnerUserId().equals(userId)) {
					throw ApiException.conflict("ID_CONFLICT", "This id is already in use");
				}
				return new Created(existing.get().toResponse(), false);
			}
		}
		checkLocationConsent(userId, request);
		String code = "FRM-%06d".formatted(farms.nextFarmNumber());
		FarmEntity farm = new FarmEntity(request.id(), userId, code);
		farm.apply(request);
		farms.saveAndFlush(farm);
		events.publishEvent(new FarmCreated(farm.getId(), userId, code, request.name()));
		return new Created(farm.toResponse(), true);
	}

	@Transactional(readOnly = true)
	List<FarmResponse> list(UUID userId) {
		return farms.findByOwnerUserIdAndDeletedAtIsNullOrderByCreatedAtAsc(userId)
			.stream()
			.map(FarmEntity::toResponse)
			.toList();
	}

	@Transactional(readOnly = true)
	FarmResponse get(UUID farmId, UUID userId) {
		return owned(farmId, userId).toResponse();
	}

	@Transactional
	FarmResponse update(UUID farmId, UUID userId, FarmRequest request) {
		FarmEntity farm = owned(farmId, userId);
		checkLocationConsent(userId, request);
		farm.apply(request);
		events.publishEvent(new FarmUpdated(farmId, userId));
		return farm.toResponse();
	}

	/** Soft delete: the farm and its history stay for the Farm Health Record and audit. */
	@Transactional
	void archive(UUID farmId, UUID userId) {
		FarmEntity farm = owned(farmId, userId);
		farm.archive(Instant.now(clock));
		auditLog.record(AuditEntry.of(userId, "FARMER", "farm.archived", "farm", farmId));
		events.publishEvent(new FarmArchived(farmId, userId));
	}

	@Transactional
	SoilReportResponse addSoilReport(UUID farmId, UUID userId, SoilReportRequest request) {
		owned(farmId, userId);
		MediaLibrary.AttachedMedia file = media.attach(request.uploadId(), userId, MediaPurpose.SOIL_REPORT);
		SoilReportEntity report = soilReports
			.saveAndFlush(new SoilReportEntity(farmId, file.id(), request.reportDate(), blankToNull(request.notes())));
		events.publishEvent(new SoilReportAdded(farmId, report.getId(), userId, request.reportDate()));
		return toResponse(report);
	}

	@Transactional(readOnly = true)
	List<SoilReportResponse> soilReports(UUID farmId, UUID userId) {
		owned(farmId, userId);
		return soilReports.findByFarmIdOrderByReportDateDesc(farmId).stream().map(this::toResponse).toList();
	}

	private SoilReportResponse toResponse(SoilReportEntity r) {
		return new SoilReportResponse(r.getId(), r.getReportDate(), r.getNotes(), media.downloadUrl(r.getMediaId()));
	}

	private FarmEntity owned(UUID farmId, UUID userId) {
		return farms.findById(farmId)
			.filter(f -> !f.isArchived() && f.getOwnerUserId().equals(userId))
			.orElseThrow(() -> ApiException.notFound("FARM_NOT_FOUND", "Farm not found"));
	}

	private void checkLocationConsent(UUID userId, FarmRequest request) {
		boolean hasCoordinates = request.latitude() != null || request.longitude() != null;
		if (hasCoordinates && (request.latitude() == null || request.longitude() == null)) {
			throw ApiException.badRequest("LOCATION_INCOMPLETE", "Send both latitude and longitude, or neither");
		}
		if (hasCoordinates && !consents.isGranted(userId, ConsentType.LOCATION)) {
			throw ApiException.forbidden("LOCATION_CONSENT_REQUIRED", "Allow location access to save GPS coordinates");
		}
	}

	private static String blankToNull(String s) {
		return s == null || s.isBlank() ? null : s.strip();
	}

	record Created(FarmResponse farm, boolean isNew) {
	}
}
