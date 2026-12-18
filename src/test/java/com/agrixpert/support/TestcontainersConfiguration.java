package com.agrixpert.support;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Real PostgreSQL 16 (same major version as RDS) for every integration test.
 *
 * Set TEST_EXTERNAL_DB=true plus SPRING_DATASOURCE_URL/USERNAME/PASSWORD to use an already running
 * database instead (for environments where Testcontainers cannot reach Docker, such as a build
 * running inside a container). The database must be empty at the start of the run.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

	@Bean
	@ServiceConnection
	@ConditionalOnProperty(name = "test.external.db", havingValue = "false", matchIfMissing = true)
	PostgreSQLContainer postgresContainer() {
		return new PostgreSQLContainer(DockerImageName.parse("postgres:16-alpine"));
	}
}
