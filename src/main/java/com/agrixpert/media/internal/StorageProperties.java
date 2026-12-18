package com.agrixpert.media.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * S3 settings. In AWS only {@code bucket} and {@code region} are set and credentials come from the
 * ECS task role. Locally, {@code endpoint} points at the S3 stand-in inside Docker and
 * {@code publicEndpoint} is the address phones use, so signed URLs work from a device.
 */
@ConfigurationProperties("agrixpert.storage")
record StorageProperties(String bucket, String documentsBucket, String region, String endpoint,
		String publicEndpoint, boolean pathStyle) {

	String bucketName(com.agrixpert.media.StorageBucket which) {
		return switch (which) {
			case MEDIA -> bucket;
			case DOCUMENTS -> documentsBucket;
		};
	}

	boolean hasEndpoint() {
		return endpoint != null && !endpoint.isBlank();
	}

	String presignEndpoint() {
		return publicEndpoint != null && !publicEndpoint.isBlank() ? publicEndpoint : endpoint;
	}
}
