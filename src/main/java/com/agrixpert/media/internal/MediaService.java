package com.agrixpert.media.internal;

import com.agrixpert.media.MediaLibrary;
import com.agrixpert.media.MediaPurpose;
import com.agrixpert.media.StorageBucket;
import com.agrixpert.shared.web.ApiException;
import com.agrixpert.users.Role;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.apache.tika.Tika;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

interface MediaRepository extends JpaRepository<MediaEntity, UUID> {

	@Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
	java.util.Optional<MediaEntity> findWithLockById(UUID id);
}

@Service
class MediaService implements MediaLibrary {

	static final Duration UPLOAD_URL_TTL = Duration.ofMinutes(15);
	static final Duration DOWNLOAD_URL_TTL = Duration.ofMinutes(10);
	/** Verification documents (ID, certificates) get shorter links than crop photos. */
	static final Duration DOCUMENT_URL_TTL = Duration.ofMinutes(5);
	private static final int SNIFF_BYTES = 8192;
	private static final Map<String, String> EXTENSIONS = Map.of("image/jpeg", "jpg", "image/png", "png",
			"image/webp", "webp", "application/pdf", "pdf");

	private final MediaRepository media;
	private final ObjectStorage storage;
	private final Clock clock;
	private final Tika tika = new Tika();

	MediaService(MediaRepository media, ObjectStorage storage, Clock clock) {
		this.media = media;
		this.storage = storage;
		this.clock = clock;
	}

	@Transactional
	PresignResponse presign(UUID userId, Role role, PresignRequest request) {
		MediaPurpose purpose = request.purpose();
		if (role != purpose.uploaderRole()) {
			throw ApiException.forbidden("UPLOAD_NOT_ALLOWED", "This account cannot upload files for " + purpose);
		}
		String type = request.contentType().toLowerCase();
		if (!purpose.allowedTypes().contains(type)) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "UPLOAD_INVALID_TYPE", "File type not allowed",
					Map.of("allowedTypes", purpose.allowedTypes()));
		}
		if (request.sizeBytes() > purpose.maxBytes()) {
			throw tooLarge(purpose);
		}
		MediaEntity entity = media.save(new MediaEntity(userId, purpose, type, EXTENSIONS.get(type)));
		URI url = storage.presignPut(purpose.bucket(), entity.getObjectKey(), type, UPLOAD_URL_TTL);
		return new PresignResponse(entity.getId(), url, "PUT", Map.of("Content-Type", type),
				Instant.now(clock).plus(UPLOAD_URL_TTL));
	}

	@Override
	@Transactional
	public AttachedMedia attach(UUID uploadId, UUID ownerUserId, MediaPurpose purpose) {
		MediaEntity entity = media.findWithLockById(uploadId)
			.filter(m -> m.getOwnerUserId().equals(ownerUserId) && m.getPurpose() == purpose)
			.orElseThrow(() -> ApiException.badRequest("UPLOAD_NOT_FOUND", "Upload not found"));
		if (entity.getStatus() == MediaEntity.Status.ATTACHED) {
			throw ApiException.conflict("UPLOAD_ALREADY_USED", "This upload is already attached to a record");
		}
		long size = storage.size(purpose.bucket(), entity.getObjectKey())
			.filter(s -> s > 0)
			.orElseThrow(() -> ApiException.badRequest("UPLOAD_MISSING", "The file has not been uploaded yet"));
		if (size > purpose.maxBytes()) {
			throw tooLarge(purpose);
		}
		String detected = tika.detect(
				storage.readPrefix(purpose.bucket(), entity.getObjectKey(), (int) Math.min(size, SNIFF_BYTES)));
		if (!purpose.allowedTypes().contains(detected)) {
			throw ApiException.badRequest("UPLOAD_INVALID_TYPE", "The uploaded file is not an allowed type");
		}
		entity.markAttached(detected, size, Instant.now(clock));
		return new AttachedMedia(entity.getId(), detected, size);
	}

	@Override
	@Transactional(readOnly = true)
	public URI downloadUrl(UUID mediaId) {
		MediaEntity entity = media.findById(mediaId).orElseThrow();
		StorageBucket bucket = entity.getPurpose().bucket();
		return storage.presignGet(bucket, entity.getObjectKey(),
				bucket == StorageBucket.DOCUMENTS ? DOCUMENT_URL_TTL : DOWNLOAD_URL_TTL);
	}

	private static ApiException tooLarge(MediaPurpose purpose) {
		return new ApiException(HttpStatus.BAD_REQUEST, "UPLOAD_TOO_LARGE", "File is too large",
				Map.of("maxBytes", purpose.maxBytes()));
	}
}
