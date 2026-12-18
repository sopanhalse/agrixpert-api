package com.agrixpert.media.internal;

import com.agrixpert.media.StorageBucket;
import java.net.URI;
import java.time.Duration;
import java.util.Optional;

/** Thin port over S3 so tests can use an in-memory fake. */
public interface ObjectStorage {

	URI presignPut(StorageBucket bucket, String key, String contentType, Duration ttl);

	URI presignGet(StorageBucket bucket, String key, Duration ttl);

	/** Size in bytes, or empty if the object does not exist. */
	Optional<Long> size(StorageBucket bucket, String key);

	/** First {@code length} bytes, for content-type detection. */
	byte[] readPrefix(StorageBucket bucket, String key, int length);
}
