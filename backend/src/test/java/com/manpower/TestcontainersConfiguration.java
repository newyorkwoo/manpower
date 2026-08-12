package com.manpower;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@TestConfiguration(proxyBeanMethods = false)
class TestcontainersConfiguration {

	@Bean
	@ServiceConnection
	PostgreSQLContainer postgresContainer() {
		// Same image as docker-compose's db service -- PostGIS extension + geography
		// types must be present for Hibernate Spatial mappings to resolve in tests.
		DockerImageName postgisImage = DockerImageName.parse("postgis/postgis:16-3.4")
				.asCompatibleSubstituteFor("postgres");
		return new PostgreSQLContainer(postgisImage);
	}

	@Bean
	@ServiceConnection(name = "redis")
	GenericContainer<?> redisContainer() {
		return new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);
	}

}
