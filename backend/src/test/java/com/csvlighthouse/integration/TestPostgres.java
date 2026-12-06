package com.csvlighthouse.integration;

import org.testcontainers.containers.PostgreSQLContainer;

public final class TestPostgres {

    public static final PostgreSQLContainer<?> CONTAINER =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("csvlighthouse_test")
                    .withUsername("csv")
                    .withPassword("csv");

    static {
        CONTAINER.start();
    }

    private TestPostgres() { }
}
