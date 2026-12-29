package com.agrixpert.media;

import com.agrixpert.users.Role;
import java.util.Set;

/**
 * What an upload is for. Each purpose fixes who may upload, which file types are accepted (checked
 * from the file's bytes, not its name) and the maximum size. Photos are compressed to about 1 MB on
 * the phone (spec section 6); the limits leave headroom.
 */
public enum MediaPurpose {

	CROP_ACTIVITY_PHOTO(Role.FARMER, Set.of("image/jpeg", "image/png", "image/webp"), 5L * 1024 * 1024,
			StorageBucket.MEDIA),
	PROBLEM_PHOTO(Role.FARMER, Set.of("image/jpeg", "image/png", "image/webp"), 5L * 1024 * 1024,
			StorageBucket.MEDIA),
	SOIL_REPORT(Role.FARMER, Set.of("application/pdf", "image/jpeg", "image/png"), 10L * 1024 * 1024,
			StorageBucket.MEDIA),
	EXPERT_PHOTO(Role.EXPERT, Set.of("image/jpeg", "image/png", "image/webp"), 5L * 1024 * 1024,
			StorageBucket.MEDIA),
	EXPERT_DOCUMENT(Role.EXPERT, Set.of("application/pdf", "image/jpeg", "image/png"), 10L * 1024 * 1024,
			StorageBucket.DOCUMENTS);

	private final Role uploaderRole;
	private final Set<String> allowedTypes;
	private final long maxBytes;
	private final StorageBucket bucket;

	MediaPurpose(Role uploaderRole, Set<String> allowedTypes, long maxBytes, StorageBucket bucket) {
		this.uploaderRole = uploaderRole;
		this.allowedTypes = allowedTypes;
		this.maxBytes = maxBytes;
		this.bucket = bucket;
	}

	public StorageBucket bucket() {
		return bucket;
	}

	public Role uploaderRole() {
		return uploaderRole;
	}

	public Set<String> allowedTypes() {
		return allowedTypes;
	}

	public long maxBytes() {
		return maxBytes;
	}
}
