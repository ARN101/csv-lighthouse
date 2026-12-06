package com.csvlighthouse.integration;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

public abstract class PostgresTestBase {

    @DynamicPropertySource
    static void registerPgProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", TestPostgres.CONTAINER::getJdbcUrl);
        registry.add("spring.datasource.username", TestPostgres.CONTAINER::getUsername);
        registry.add("spring.datasource.password", TestPostgres.CONTAINER::getPassword);
        registry.add("spring.flyway.enabled", () -> "true");
    }
}
