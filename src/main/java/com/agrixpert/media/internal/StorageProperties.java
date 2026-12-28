package com.agrixpert.media.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * S3 settings. In AWS only {@code bucket} and {@code region} are set and credentials come from the
 * ECS task role. Locally, {@code endpoint} points at the S3 stand-in inside Docker and
 * {@code publicEndpoint} is the address phones use, so signed URLs work from a device. On Google
 * Cloud Storage, {@code endpoint} is https://storage.googleapis.com and {@code accessKey} and
 * {@code secretKey} are an HMAC key of a service account that can only use these buckets.
 */
@ConfigurationProperties("agrixpert.storage")
record StorageProperties(String bucket, String documentsBucket, String region, String endpoint,
		String publicEndpoint, boolean pathStyle, String accessKey, String secretKey) {

	String bucketName(com.agrixpert.media.StorageBucket which) {
		return switch (which) {
			case MEDIA -> bucket;
			case DOCUMENTS -> documentsBucket;
		};
	}

	StorageProperties {
		if (isSet(accessKey) != isSet(secretKey)) {
			throw new IllegalArgumentException("Set both S3_ACCESS_KEY and S3_SECRET_KEY, or neither");
		}
	}

	/** Never print the secret key. */
	@Override
	public String toString() {
		return "StorageProperties[bucket=" + bucket + ", documentsBucket=" + documentsBucket + ", endpoint=" + endpoint
				+ "]";
	}

	private static boolean isSet(String value) {
		return value != null && !value.isBlank();
	}

	boolean hasStaticKeys() {
		return isSet(accessKey);
	}

	boolean hasEndpoint() {
		return endpoint != null && !endpoint.isBlank();
	}

	String presignEndpoint() {
		return publicEndpoint != null && !publicEndpoint.isBlank() ? publicEndpoint : endpoint;
	}
}
