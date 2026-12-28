package com.agrixpert.media.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.agrixpert.media.StorageBucket;
import java.net.URI;
import java.time.Duration;
import org.junit.jupiter.api.Test;

/** Signed URLs are computed offline, so no storage server is needed. */
class S3ObjectStorageTest {

	private static final String GCS = "https://storage.googleapis.com";

	private static StorageProperties props(String endpoint, String accessKey, String secretKey) {
		return new StorageProperties("media", "docs", "asia-south1", endpoint, "", true, accessKey, secretKey);
	}

	@Test
	void signsGoogleStorageUploadsWithTheConfiguredKey() {
		URI url = new S3ObjectStorage(props(GCS, "GOOGTESTKEY", "test-secret")).presignPut(StorageBucket.DOCUMENTS,
				"expert/a.jpg", "image/jpeg", Duration.ofMinutes(5));

		assertThat(url.toString()).startsWith(GCS + "/docs/expert/a.jpg?");
		assertThat(url.getRawQuery()).contains("X-Amz-Credential=GOOGTESTKEY%2F")
			.contains("X-Amz-SignedHeaders=content-type%3Bhost")
			// The phone sends only Content-Type, so nothing else may be required by the signature.
			.doesNotContainIgnoringCase("checksum");
	}

	@Test
	void localStandInStillUsesDummyKeys() {
		URI url = new S3ObjectStorage(props("http://localhost:9090", "", "")).presignGet(StorageBucket.MEDIA, "a.jpg",
				Duration.ofMinutes(5));

		assertThat(url.getRawQuery()).contains("X-Amz-Credential=local%2F");
	}

	@Test
	void refusesHalfAKeyPairAndHidesTheSecret() {
		assertThatThrownBy(() -> props(GCS, "GOOGTESTKEY", " ")).isInstanceOf(IllegalArgumentException.class);
		assertThat(props(GCS, "GOOGTESTKEY", "test-secret").toString()).doesNotContain("test-secret");
	}
}
