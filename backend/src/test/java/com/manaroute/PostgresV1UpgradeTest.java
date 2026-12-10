package com.manaroute;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
class PostgresV1UpgradeTest {

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17")
            .withDatabaseName("manaroute_v1_upgrade_test")
            .withUsername("v1_upgrade_test")
            .withPassword(UUID.randomUUID().toString());

    @Test
    void upgradesActualV1RowsAndKeepsMigrationAndAuditHistoryOnRepeat() {
        var dataSource = new DriverManagerDataSource(postgres.getJdbcUrl(), postgres.getUsername(),
                postgres.getPassword());
        var jdbc = new JdbcTemplate(dataSource);
        var v1 = Flyway.configure().dataSource(dataSource).target(MigrationVersion.fromVersion("1")).load();
        assertThat(v1.migrate().migrationsExecuted).isEqualTo(1);
        var originalHistory = history(jdbc);
        assertThat(originalHistory).singleElement().satisfies(row -> assertThat(row)
                .containsEntry("version", "1").containsEntry("checksum", -449873355).containsEntry("success", true));
        assertThat(jdbc.queryForList("""
                SELECT table_name FROM information_schema.tables
                 WHERE table_schema = 'public' AND table_type = 'BASE TABLE'
                """, String.class)).containsExactlyInAnyOrder("users", "driver_profiles", "vehicles",
                "flyway_schema_history");

        String fixtureHash = "fixture-only-not-a-password-hash";
        long approverId = insertUser(jdbc, "ADMIN", "approver", fixtureHash);
        long driverUserId = insertUser(jdbc, "DRIVER", "driver", fixtureHash);
        long driverId = jdbc.queryForObject("""
                INSERT INTO driver_profiles (user_id, approval_status, is_available, approved_by_user_id,
                                             approved_at, created_at, updated_at)
                VALUES (?, 'APPROVED', true, ?, '2026-12-08 01:10:00Z', '2026-12-08 01:00:00Z', '2026-12-08 01:12:00Z')
                RETURNING id
                """, Long.class, driverUserId, approverId);
        long vehicleId = jdbc.queryForObject("""
                INSERT INTO vehicles (driver_id, registration_number, vehicle_type, passenger_capacity,
                                      verification_status, is_active, created_at, updated_at)
                VALUES (?, 'MR-V1-UPGRADE', 'AUTO', 4, 'VERIFIED', false, '2026-12-08 01:00:00Z', '2026-12-08 01:30:00Z')
                RETURNING id
                """, Long.class, driverId);
        var originalRows = businessRows(jdbc);

        var current = Flyway.configure().dataSource(dataSource).target(MigrationVersion.fromVersion("1.1")).load();
        assertThat(current.migrate().migrationsExecuted).isEqualTo(1);
        current.validate();
        assertThat(businessRows(jdbc)).isEqualTo(originalRows);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE password_hash = ?", Long.class, fixtureHash))
                .isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT revision FROM driver_profiles WHERE id = ?", Long.class, driverId))
                .isZero();
        assertThat(jdbc.queryForMap("SELECT revision, has_administrative_hold FROM vehicles WHERE id = ?", vehicleId))
                .containsEntry("revision", 0L).containsEntry("has_administrative_hold", false);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_logs", Long.class)).isZero();
        var upgradedHistory = history(jdbc);
        assertThat(upgradedHistory).satisfiesExactly(
                row -> assertThat(row).isEqualTo(originalHistory.getFirst()),
                row -> assertThat(row).containsEntry("version", "1.1").containsEntry("success", true)
                        .containsEntry("script", "V1_1__audit_foundation.sql"));

        long eventId = jdbc.queryForObject("""
                INSERT INTO audit_logs (actor_user_id, action, entity_type, entity_id, metadata)
                VALUES (?, 'MIGRATION_TEST_FIXTURE', 'DRIVER_PROFILE', ?, '{"fixture":true}')
                RETURNING id
                """, Long.class, approverId, driverId);
        var event = jdbc.queryForMap("SELECT * FROM audit_logs WHERE id = ?", eventId);
        assertThat(current.migrate().migrationsExecuted).isZero();
        current.validate();
        assertThat(history(jdbc)).isEqualTo(upgradedHistory);
        assertThat(businessRows(jdbc)).isEqualTo(originalRows);
        assertThat(jdbc.queryForList("SELECT * FROM audit_logs")).containsExactly(event);
    }

    private static long insertUser(JdbcTemplate jdbc, String role, String name, String hash) {
        return jdbc.queryForObject("""
                INSERT INTO users (full_name, email, password_hash, phone, role, is_active, created_at, updated_at)
                VALUES (?, ?, ?, '+0000000000', ?, true, '2026-12-08 01:00:00Z', '2026-12-08 01:05:00Z')
                RETURNING id
                """, Long.class, "Fictional " + name, name + "@example.test", hash, role);
    }

    private static List<Map<String, Object>> history(JdbcTemplate jdbc) {
        return jdbc.queryForList("""
                SELECT installed_rank, version, script, checksum, installed_on, success
                  FROM flyway_schema_history ORDER BY installed_rank
                """);
    }

    private static List<List<String>> businessRows(JdbcTemplate jdbc) {
        return List.of(
                jdbc.queryForList("SELECT (to_jsonb(users) - 'password_hash')::text FROM users ORDER BY id",
                        String.class),
                jdbc.queryForList("SELECT (to_jsonb(driver_profiles) - 'revision')::text FROM driver_profiles",
                        String.class),
                jdbc.queryForList("""
                        SELECT (to_jsonb(vehicles) - 'revision' - 'has_administrative_hold')::text FROM vehicles
                        """, String.class));
    }
}
