package com.ecommerce.project;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

@TestConfiguration
public class TestDatabaseConfig {

    /** Drops everything and migrates from V1, but only ever on a database whose name ends in _test. */
    @Bean
    FlywayMigrationStrategy cleanMigrate(@Value("${spring.datasource.url}") String url) {
        return flyway -> {
            String dbName = url.replaceFirst("\\?.*$", "").replaceFirst("^.*/", "");
            if (!dbName.endsWith("_test")) {
                throw new IllegalStateException("Refusing to clean " + dbName + ": tests only run on a *_test database");
            }
            flyway.clean();
            flyway.migrate();
        };
    }
}
