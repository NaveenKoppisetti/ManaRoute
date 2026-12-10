package com.manaroute;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import fixtures.manaroute.JwtTestKeys;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.hibernate.tool.schema.spi.SchemaManagementException;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers
class PostgresV2UpgradeTest {

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17")
            .withDatabaseName("manaroute_v2_upgrade_test")
            .withUsername("v2_upgrade_test")
            .withPassword(UUID.randomUUID().toString());

    @Test
    void upgradesActualV11RowsAndRestartsWithIdenticalDataAndHistory() {
        var dataSource = new DriverManagerDataSource(postgres.getJdbcUrl(), postgres.getUsername(),
                postgres.getPassword());
        var jdbc = new JdbcTemplate(dataSource);
        var previous = Flyway.configure().dataSource(dataSource).target(MigrationVersion.fromVersion("1.1")).load();
        assertThat(previous.migrate().migrationsExecuted).isEqualTo(2);
        jdbc.update("""
                INSERT INTO users (full_name, email, password_hash, phone, role, is_active, created_at, updated_at)
                VALUES ('Fictional Administrator', 'v2-admin@example.test', 'fixture-placeholder', NULL, 'ADMIN',
                        true, '2026-12-08 01:00:00Z', '2026-12-08 01:05:00Z'),
                       ('Fictional Driver', 'v2-driver@example.test', 'fixture-placeholder', '+0000000000',
                        'DRIVER', true, '2026-12-08 01:00:00Z', '2026-12-08 01:05:00Z')
                """);
        long actor = jdbc.queryForObject("SELECT id FROM users WHERE role = 'ADMIN'", Long.class);
        long driverUser = jdbc.queryForObject("SELECT id FROM users WHERE role = 'DRIVER'", Long.class);
        long driver = jdbc.queryForObject("""
                INSERT INTO driver_profiles (user_id, approval_status, is_available, approved_by_user_id, approved_at,
                                             created_at, updated_at, revision)
                VALUES (?, 'APPROVED', true, ?, '2026-12-08 01:10:00Z', '2026-12-08 01:00:00Z',
                        '2026-12-08 01:12:00Z', 3)
                RETURNING id
                """, Long.class, driverUser, actor);
        long vehicle = jdbc.queryForObject("""
                INSERT INTO vehicles (driver_id, registration_number, vehicle_type, passenger_capacity,
                                      verification_status, is_active, created_at, updated_at,
                                      revision, has_administrative_hold)
                VALUES (?, 'DEMO-V2-UPGRADE', 'AUTO', 3, 'VERIFIED', true, '2026-12-08 01:00:00Z',
                        '2026-12-08 01:20:00Z', 7, true)
                RETURNING id
                """, Long.class, driver);
        jdbc.update("""
                INSERT INTO audit_logs (actor_user_id, action, entity_type, entity_id, metadata, created_at)
                VALUES (?, 'VEHICLE_ADMINISTRATION_CHANGED', 'VEHICLE', ?,
                        '{"before":{"administrativeHold":false,"revision":"6"},
                          "after":{"administrativeHold":true,"revision":"7"},"reason":"Fictional migration fixture"}',
                        '2026-12-08 01:20:00Z')
                """, actor, vehicle);

        var originalRows = legacyRows(jdbc);
        var originalHistory = history(jdbc);
        assertThat(originalHistory).extracting(row -> row.get("checksum"))
                .containsExactly(-449873355, -1944534620);

        var latest = Flyway.configure().dataSource(dataSource).load();
        assertThat(latest.migrate().migrationsExecuted).isEqualTo(1);
        latest.validate();
        assertThat(legacyRows(jdbc)).isEqualTo(originalRows);
        var upgradedHistory = history(jdbc);
        assertThat(upgradedHistory.subList(0, 2)).isEqualTo(originalHistory);
        assertThat(upgradedHistory.getLast()).containsEntry("version", "2").containsEntry("success", true);
        for (String table : List.of("locations", "routes", "route_stops")) {
            assertThat(jdbc.queryForObject("SELECT count(*) FROM " + table, Long.class)).isZero();
        }

        try (var restarted = start("public")) {
            assertThat(restarted.isActive()).isTrue();
            assertThat(history(jdbc)).isEqualTo(upgradedHistory);
            assertThat(legacyRows(jdbc)).isEqualTo(originalRows);
        }
    }

    @Test
    void hibernateRejectsMissingV2ColumnOnIsolatedSchema() {
        var dataSource = new DriverManagerDataSource(postgres.getJdbcUrl(), postgres.getUsername(),
                postgres.getPassword());
        Flyway.configure().dataSource(dataSource).defaultSchema("broken_catalog").load().migrate();
        new JdbcTemplate(dataSource).execute("ALTER TABLE broken_catalog.route_stops DROP COLUMN distance_from_origin_km");

        assertThatThrownBy(() -> start("broken_catalog",
                "--logging.level.org.springframework.boot.SpringApplication=OFF").close())
                .hasRootCauseInstanceOf(SchemaManagementException.class)
                .hasStackTraceContaining("missing column [distance_from_origin_km]");
    }

    private ConfigurableApplicationContext start(String schema, String... overrides) {
        var args = new ArrayList<>(JwtTestKeys.ARGUMENTS);
        args.addAll(List.of("--server.port=0", "--server.address=127.0.0.1",
                "--spring.datasource.url=" + postgres.getJdbcUrl(),
                "--spring.datasource.username=" + postgres.getUsername(),
                "--spring.datasource.password=" + postgres.getPassword(),
                "--spring.flyway.default-schema=" + schema,
                "--spring.jpa.properties.hibernate.default_schema=" + schema));
        args.addAll(List.of(overrides));
        return new SpringApplicationBuilder(ManaRouteApplication.class).run(args.toArray(String[]::new));
    }

    private static List<Map<String, Object>> history(JdbcTemplate jdbc) {
        return jdbc.queryForList("SELECT * FROM flyway_schema_history ORDER BY installed_rank");
    }

    private static List<List<String>> legacyRows(JdbcTemplate jdbc) {
        return List.of("users", "driver_profiles", "vehicles", "audit_logs").stream()
                .map(table -> jdbc.queryForList("SELECT to_jsonb(row_data)::text FROM " + table
                        + " row_data ORDER BY id", String.class))
                .toList();
    }
}
