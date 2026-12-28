package com.laundry;

import org.flywaydb.core.Flyway;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Base class for integration tests that need PostgreSQL 18 + PostGIS.
 *
 * <p>One container is started per test JVM (a static singleton shared by every subclass) from the
 * same image as {@code infra/compose.yaml}, so the tests never touch the developer's local database
 * and no extra image has to be pulled. Flyway applies the production migrations once against that
 * container; Spring tests then boot with {@code @DynamicPropertySource} pointing at it.
 *
 * <p>Tests are deliberately not wrapped in a test-level transaction: the concurrency tests must
 * really commit so that row locks and unique indexes behave as they do in production. Each test
 * creates its own random UUIDs instead of relying on shared fixtures.
 */
public abstract class PostgresTestSupport {

  private static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer(
              DockerImageName.parse("postgis/postgis:18-3.7").asCompatibleSubstituteFor("postgres"))
          .withDatabaseName("laundry")
          .withUsername("laundry")
          .withPassword("change-me-local");

  static {
    POSTGRES.start();
    Flyway.configure()
        .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
        .locations("classpath:db/migration")
        .load()
        .migrate();
  }

  @DynamicPropertySource
  static void datasourceProperties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRES::getUsername);
    registry.add("spring.datasource.password", POSTGRES::getPassword);
  }

  protected static PostgreSQLContainer postgres() {
    return POSTGRES;
  }
}
