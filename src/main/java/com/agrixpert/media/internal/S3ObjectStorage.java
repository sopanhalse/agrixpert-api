package com.agrixpert.media.internal;

import com.agrixpert.media.StorageBucket;
import java.net.URI;
import java.time.Duration;
import java.util.Optional;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@Component
class S3ObjectStorage implements ObjectStorage {

	private final StorageProperties props;
	private final S3Client client;
	private final S3Presigner presigner;

	S3ObjectStorage(StorageProperties props) {
		this.props = props;
		Region region = Region.of(props.region());
		S3Configuration s3Config = S3Configuration.builder().pathStyleAccessEnabled(props.pathStyle()).build();
		AwsCredentialsProvider credentials = credentials(props);

		var clientBuilder = S3Client.builder().region(region).credentialsProvider(credentials)
			.serviceConfiguration(s3Config);
		var presignerBuilder = S3Presigner.builder().region(region).credentialsProvider(credentials)
			.serviceConfiguration(s3Config);
		if (props.hasEndpoint()) {
			clientBuilder.endpointOverride(URI.create(props.endpoint()));
			presignerBuilder.endpointOverride(URI.create(props.presignEndpoint()));
		}
		this.client = clientBuilder.build();
		this.presigner = presignerBuilder.build();
	}

	/** Explicit keys (Google Cloud Storage), else dummy keys for the local stand-in, else the AWS task role. */
	private static AwsCredentialsProvider credentials(StorageProperties props) {
		if (props.hasStaticKeys()) {
			return StaticCredentialsProvider.create(AwsBasicCredentials.create(props.accessKey(), props.secretKey()));
		}
		if (props.hasEndpoint()) {
			return StaticCredentialsProvider.create(AwsBasicCredentials.create("local", "local"));
		}
		return DefaultCredentialsProvider.builder().build();
	}

	@Override
	public URI presignPut(StorageBucket which, String key, String contentType, Duration ttl) {
		String bucket = props.bucketName(which);
		return URI.create(presigner
			.presignPutObject(r -> r.signatureDuration(ttl).putObjectRequest(p -> p.bucket(bucket).key(key)
				.contentType(contentType)))
			.url()
			.toString());
	}

	@Override
	public URI presignGet(StorageBucket which, String key, Duration ttl) {
		String bucket = props.bucketName(which);
		return URI.create(presigner
			.presignGetObject(r -> r.signatureDuration(ttl).getObjectRequest(g -> g.bucket(bucket).key(key)))
			.url()
			.toString());
	}

	@Override
	public Optional<Long> size(StorageBucket which, String key) {
		String bucket = props.bucketName(which);
		try {
			return Optional.of(client.headObject(h -> h.bucket(bucket).key(key)).contentLength());
		}
		catch (NoSuchKeyException e) {
			return Optional.empty();
		}
		catch (S3Exception e) {
			if (e.statusCode() == 404) {
				return Optional.empty();
			}
			throw e;
		}
	}

	@Override
	public byte[] readPrefix(StorageBucket which, String key, int length) {
		String bucket = props.bucketName(which);
		ResponseBytes<GetObjectResponse> bytes = client
			.getObjectAsBytes(g -> g.bucket(bucket).key(key).range("bytes=0-" + (length - 1)));
		return bytes.asByteArray();
	}
}
