package com.agrixpert;

import static org.assertj.core.api.Assertions.assertThat;

import com.agrixpert.support.Api;
import com.agrixpert.support.IntegrationTest;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.context.WebApplicationContext;

/**
 * Checks the OpenAPI document builds, and with {@code ./gradlew test -Popenapi.export} writes it to
 * docs/openapi.yaml. CI runs the export and fails if the committed file differs.
 */
@IntegrationTest
class OpenApiExportTest {

	@Autowired
	WebApplicationContext context;

	@Test
	void exportOpenApi() throws Exception {
		Api.Response yaml = new Api(context).get("/v3/api-docs.yaml", null);
		assertThat(yaml.status()).isEqualTo(200);
		assertThat(yaml.body()).contains("/api/v1/auth/otp/request");
		if (Boolean.getBoolean("openapi.export")) {
			Path out = Path.of(System.getProperty("openapi.output"));
			Files.createDirectories(out.getParent());
			Files.writeString(out, yaml.body(), StandardCharsets.UTF_8);
		}
	}
}
