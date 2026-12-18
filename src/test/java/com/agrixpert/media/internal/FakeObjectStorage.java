package com.agrixpert.media.internal;

import com.agrixpert.media.StorageBucket;
import java.net.URI;
import java.time.Duration;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** In-memory S3 for tests. "Upload" a file with {@link #upload(URI, byte[])} using the presigned URL. */
public class FakeObjectStorage implements ObjectStorage {

	private static final String PUT_PREFIX = "https://fake-s3.test/put/";

	private final Map<String, byte[]> objects = new ConcurrentHashMap<>();

	@Override
	public URI presignPut(StorageBucket bucket, String key, String contentType, Duration ttl) {
		return URI.create(PUT_PREFIX + key);
	}

	@Override
	public URI presignGet(StorageBucket bucket, String key, Duration ttl) {
		return URI.create("https://fake-s3.test/get/" + bucket.name().toLowerCase() + "/" + key);
	}

	@Override
	public Optional<Long> size(StorageBucket bucket, String key) {
		return Optional.ofNullable(objects.get(key)).map(b -> (long) b.length);
	}

	@Override
	public byte[] readPrefix(StorageBucket bucket, String key, int length) {
		byte[] bytes = objects.get(key);
		return Arrays.copyOf(bytes, Math.min(length, bytes.length));
	}

	public void upload(URI presignedPutUrl, byte[] content) {
		String url = presignedPutUrl.toString();
		if (!url.startsWith(PUT_PREFIX)) {
			throw new IllegalArgumentException("Not a fake upload URL: " + url);
		}
		objects.put(url.substring(PUT_PREFIX.length()), content);
	}

	@TestConfiguration(proxyBeanMethods = false)
	public static class Config {

		@Bean
		@Primary
		FakeObjectStorage fakeObjectStorage() {
			return new FakeObjectStorage();
		}
	}
}
