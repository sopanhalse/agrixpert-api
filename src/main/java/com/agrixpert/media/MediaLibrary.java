package com.agrixpert.media;

import java.net.URI;
import java.util.UUID;

/**
 * Public API of the media module. The owning module decides who may see a file; this module only
 * hands out short-lived signed URLs for files the caller has already authorized.
 */
public interface MediaLibrary {

	/**
	 * Marks an uploaded file as used by a record. Checks the caller uploaded it for this purpose, the
	 * object exists in storage, is within the size limit, and its real type (from its first bytes) is
	 * allowed. Call inside the transaction that saves the record. Each upload can be attached once.
	 */
	AttachedMedia attach(UUID uploadId, UUID ownerUserId, MediaPurpose purpose);

	/** Signed download URL, valid for a few minutes. Authorize the caller before calling this. */
	URI downloadUrl(UUID mediaId);

	record AttachedMedia(UUID id, String contentType, long sizeBytes) {
	}
}
