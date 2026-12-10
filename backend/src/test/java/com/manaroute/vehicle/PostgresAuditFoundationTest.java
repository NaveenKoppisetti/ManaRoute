package com.manaroute.vehicle;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.manaroute.ManaRouteApplication;
import com.manaroute.audit.AuditSnapshots.DriverApproval;
import com.manaroute.audit.AuditSnapshots.VehicleAdministration;
import com.manaroute.audit.AuditWriter;
import com.manaroute.driver.ApprovalStatus;
import com.manaroute.driver.DriverProfileRepository;
import fixtures.manaroute.JwtTestKeys;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.postgresql.util.PSQLException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(classes = ManaRouteApplication.class)
@Testcontainers
class PostgresAuditFoundationTest {

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17")
            .withDatabaseName("manaroute_audit_foundation_test")
            .withUsername("audit_foundation_test")
            .withPassword(UUID.randomUUID().toString());

    private final JdbcTemplate jdbc;
    private final EntityManager entities;
    private final DriverProfileRepository drivers;
    private final VehicleRepository vehicles;
    private final AuditWriter audit;
    private final TransactionTemplate transactions;
    private final JsonMapper json = JsonMapper.builder().build();

    @Autowired
    PostgresAuditFoundationTest(JdbcTemplate jdbc, EntityManager entities, DriverProfileRepository drivers,
                               VehicleRepository vehicles, AuditWriter audit, PlatformTransactionManager manager) {
        this.jdbc = jdbc;
        this.entities = entities;
        this.drivers = drivers;
        this.vehicles = vehicles;
        this.audit = audit;
        this.transactions = new TransactionTemplate(manager);
    }

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        JwtTestKeys.configure(registry);
    }

    @Test
    void recordsTheNewColumnTypesDefaultsAndAuditIndexes() {
        assertThat(jdbc.queryForList("""
                SELECT concat_ws('|', table_name, column_name, data_type, is_nullable,
                                 coalesce(column_default, '-'), coalesce(character_maximum_length::text, '-'))
                  FROM information_schema.columns
                 WHERE table_schema = 'public'
                   AND (table_name = 'audit_logs' OR (table_name, column_name) IN
                        (('driver_profiles', 'revision'), ('vehicles', 'revision'),
                         ('vehicles', 'has_administrative_hold')))
                """, String.class)).containsExactlyInAnyOrder(
                "driver_profiles|revision|bigint|NO|0|-",
                "vehicles|revision|bigint|NO|0|-",
                "vehicles|has_administrative_hold|boolean|NO|false|-",
                "audit_logs|id|bigint|NO|-|-",
                "audit_logs|actor_user_id|bigint|YES|-|-",
                "audit_logs|action|character varying|NO|-|64",
                "audit_logs|entity_type|character varying|NO|-|64",
                "audit_logs|entity_id|bigint|NO|-|-",
                "audit_logs|metadata|jsonb|NO|-|-",
                "audit_logs|created_at|timestamp with time zone|NO|clock_timestamp()|-");
        assertThat(jdbc.queryForList("""
                SELECT indexdef FROM pg_indexes WHERE schemaname = 'public' AND tablename = 'audit_logs'
                """, String.class)).hasSize(3)
                .anySatisfy(index -> assertThat(index).contains("idx_audit_logs_target_history",
                        "(entity_type, entity_id, created_at DESC, id DESC)"))
                .anySatisfy(index -> assertThat(index).contains("idx_audit_logs_actor_history",
                        "(actor_user_id, created_at DESC, id DESC)", "WHERE (actor_user_id IS NOT NULL)"))
                .anySatisfy(index -> assertThat(index).contains("pk_audit_logs", "(id)"));
    }

    @Test
    void constrainsRevisionsAndPersistsIndependentHoldAndActiveStates() {
        var fixture = fixture("revision");
        assertThat(vehicles.findById(fixture.vehicleId()).orElseThrow().hasAdministrativeHold()).isFalse();
        rejectsSql("23514", "ck_driver_profiles_revision_nonnegative", () -> jdbc.update(
                "UPDATE driver_profiles SET revision = -1 WHERE id = ?", fixture.driverId()));
        rejectsSql("23514", "ck_vehicles_revision_nonnegative", () -> jdbc.update(
                "UPDATE vehicles SET revision = -1 WHERE id = ?", fixture.vehicleId()));
        jdbc.update("UPDATE driver_profiles SET revision = ? WHERE id = ?", Long.MAX_VALUE, fixture.driverId());
        assertThat(drivers.findById(fixture.driverId()).orElseThrow().getRevision()).isEqualTo(Long.MAX_VALUE);

        jdbc.update("UPDATE vehicles SET has_administrative_hold = true WHERE id = ?", fixture.vehicleId());
        transactions.executeWithoutResult(status -> {
            var vehicle = lockVehicle(fixture);
            assertThat(vehicle.isActive()).isTrue();
            assertThat(vehicle.hasAdministrativeHold()).isTrue();
            Instant updatedAt = vehicle.getUpdatedAt();
            vehicle.changeActive(true);
            entities.flush();
            assertThat(vehicle.getRevision()).isZero();
            assertThat(vehicle.getUpdatedAt()).isEqualTo(updatedAt);
            vehicle.changeActive(false);
            entities.flush();
            vehicle.changeActive(false);
            assertThat(vehicle.getRevision()).isEqualTo(1);
        });
        var updated = vehicles.findById(fixture.vehicleId()).orElseThrow();
        assertThat(updated.isActive()).isFalse();
        assertThat(updated.hasAdministrativeHold()).isTrue();
        assertThat(updated.getVerificationStatus()).isEqualTo(VerificationStatus.PENDING);
        assertThat(updated.getRevision()).isEqualTo(1);

        jdbc.update("UPDATE vehicles SET revision = ?, has_administrative_hold = false WHERE id = ?",
                Long.MAX_VALUE, fixture.vehicleId());
        transactions.executeWithoutResult(status -> {
            var vehicle = lockVehicle(fixture);
            assertThat(vehicle.hasAdministrativeHold()).isFalse();
            vehicle.changeActive(false);
            assertThatThrownBy(() -> vehicle.changeActive(true)).isInstanceOf(ArithmeticException.class);
            assertThat(vehicle.isActive()).isFalse();
            assertThat(vehicle.getRevision()).isEqualTo(Long.MAX_VALUE);
        });
    }

    @Test
    void requiresAnOwningTransactionAndRejectsInvalidEventsWithoutWriting() {
        var fixture = fixture("validation");
        var before = new VehicleAdministration(VerificationStatus.PENDING, 3, true, false, 0);
        var after = new VehicleAdministration(VerificationStatus.PENDING, 3, false, false, 1);
        assertThatThrownBy(() -> audit.vehicleAdministrationChanged(fixture.actorId(), fixture.vehicleId(),
                before, after, "Fixture reason")).isInstanceOf(IllegalTransactionStateException.class);

        for (String reason : List.of(" \t", "a".repeat(301), "contains\0nul")) {
            invalidEvent(() -> audit.vehicleAdministrationChanged(fixture.actorId(), fixture.vehicleId(),
                    before, after, reason));
        }
        invalidEvent(() -> audit.vehicleAdministrationChanged(0, fixture.vehicleId(), before, after, "Fixture"));
        invalidEvent(() -> audit.vehicleAdministrationChanged(fixture.actorId(), -1, before, after, "Fixture"));
        invalidEvent(() -> audit.vehicleAdministrationChanged(fixture.actorId(), fixture.vehicleId(),
                before, new VehicleAdministration(VerificationStatus.PENDING, 3, true, false, 1), "Fixture"));
        invalidEvent(() -> audit.vehicleAdministrationChanged(fixture.actorId(), fixture.vehicleId(),
                before, new VehicleAdministration(VerificationStatus.PENDING, 3, false, false, 2), "Fixture"));
        invalidEvent(() -> new VehicleAdministration(VerificationStatus.PENDING, 0, true, false, 0));
        invalidEvent(() -> new DriverApproval(ApprovalStatus.PENDING, false, null, null, -1));
        assertThat(eventCount(fixture.vehicleId())).isZero();
    }

    @Test
    void commitsAFlushedVehicleChangeAndItsTypedAuditEventTogether() {
        var fixture = fixture("commit");
        jdbc.update("UPDATE vehicles SET revision = ?, has_administrative_hold = true WHERE id = ?",
                9007199254740992L, fixture.vehicleId());
        transactions.executeWithoutResult(status -> {
            applyAndAudit(fixture, fixture.actorId());
            assertThat(eventCount(fixture.vehicleId())).isEqualTo(1);
        });
        var row = jdbc.queryForMap("""
                SELECT id, actor_user_id, action, entity_type, entity_id, metadata::text, created_at
                  FROM audit_logs WHERE entity_type = 'VEHICLE' AND entity_id = ?
                """, fixture.vehicleId());
        assertThat((Long) row.get("id")).isPositive();
        assertThat(row).containsEntry("actor_user_id", fixture.actorId())
                .containsEntry("entity_id", fixture.vehicleId())
                .containsEntry("action", "VEHICLE_ADMINISTRATION_CHANGED").containsEntry("entity_type", "VEHICLE");
        assertThat(row.get("created_at")).isNotNull();
        assertThat(json.readTree(row.get("metadata").toString())).isEqualTo(json.readTree("""
                {
                  "before":{"verificationStatus":"PENDING","passengerCapacity":3,
                            "active":true,"administrativeHold":true,"revision":"9007199254740992"},
                  "after":{"verificationStatus":"PENDING","passengerCapacity":3,
                           "active":false,"administrativeHold":true,"revision":"9007199254740993"},
                  "reason":"Fixture ordinary deactivation"
                }
                """));
        assertThat(vehicleState(fixture.vehicleId())).containsExactly(false, 9007199254740993L, true);
    }

    @Test
    void driverSnapshotsKeepNullableFieldsAndLargeIdsAsDecimalStrings() {
        var fixture = fixture("driver");
        long preciseActorId = 9007199254740993L;
        jdbc.update("""
                INSERT INTO users (id, full_name, email, password_hash, role, is_active, created_at, updated_at)
                OVERRIDING SYSTEM VALUE
                VALUES (?, 'Fixture administrator', 'precise-admin@example.test', 'fixture-only', 'ADMIN',
                        true, clock_timestamp(), clock_timestamp())
                """, preciseActorId);
        Instant approvalTime = Instant.parse("2026-12-09T05:30:00Z");
        transactions.executeWithoutResult(status -> {
            var profile = drivers.findByIdForUpdate(fixture.driverId()).orElseThrow();
            var before = DriverApproval.from(profile);
            // The fixture supplies an approval update until the owning admin command is implemented.
            jdbc.update("""
                    UPDATE driver_profiles SET approval_status = 'APPROVED', approved_by_user_id = ?,
                                               approved_at = ?, revision = 1 WHERE id = ?
                    """, preciseActorId, OffsetDateTime.parse(approvalTime.toString()), fixture.driverId());
            entities.refresh(profile);
            audit.driverApprovalChanged(preciseActorId, fixture.driverId(), before, DriverApproval.from(profile),
                    "Fixture approval");
        });
        JsonNode metadata = json.readTree(jdbc.queryForObject("""
                SELECT metadata::text FROM audit_logs
                 WHERE entity_type = 'DRIVER_PROFILE' AND entity_id = ? AND actor_user_id = ?
                   AND action = 'DRIVER_APPROVAL_CHANGED'
                """, String.class, fixture.driverId(), preciseActorId));
        assertThat(metadata).isEqualTo(json.readTree("""
                {
                  "before":{"approvalStatus":"PENDING","available":false,"approvedByUserId":null,
                            "approvedAt":null,"revision":"0"},
                  "after":{"approvalStatus":"APPROVED","available":false,"approvedByUserId":"9007199254740993",
                           "approvedAt":"2026-12-09T05:30:00Z","revision":"1"},
                  "reason":"Fixture approval"
                }
                """));
    }

    @Test
    void rollsBackBothTheFlushedChangeAndInsertedAuditWhenTheOwnerFails() {
        var fixture = fixture("explicit-rollback");
        var original = vehicleState(fixture.vehicleId());
        assertThatThrownBy(() -> transactions.executeWithoutResult(status -> {
            applyAndAudit(fixture, fixture.actorId());
            assertThat(eventCount(fixture.vehicleId())).isEqualTo(1);
            throw new IllegalStateException("Fixture transaction failure");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(vehicleState(fixture.vehicleId())).isEqualTo(original);
        assertThat(eventCount(fixture.vehicleId())).isZero();
    }

    @Test
    void databaseRejectionOfAnAuditInsertRollsBackTheAlreadyFlushedVehicleChange() {
        var fixture = fixture("audit-failure");
        var original = vehicleState(fixture.vehicleId());
        rejectsSql("23503", "fk_audit_logs_actor", () -> transactions.executeWithoutResult(
                status -> applyAndAudit(fixture, Long.MAX_VALUE)));
        assertThat(vehicleState(fixture.vehicleId())).isEqualTo(original);
        assertThat(eventCount(fixture.vehicleId())).isZero();
    }

    @Test
    void auditConstraintsPermitNullActorsForSchemaFixturesOnlyAndRejectInvalidRows() {
        var fixture = fixture("audit-integrity");
        long eventId = insertAuditFixture(null, "SCHEMA_FIXTURE", "VEHICLE", fixture.vehicleId(), "{}");
        assertThat(eventId).isPositive();
        assertThat(jdbc.queryForMap("SELECT actor_user_id, created_at FROM audit_logs WHERE id = ?", eventId))
                .containsEntry("actor_user_id", null).hasEntrySatisfying("created_at", value -> assertThat(value).isNotNull());
        insertAuditFixture(fixture.actorId(), "SCHEMA_FIXTURE", "VEHICLE", fixture.vehicleId(), "{}");
        rejectsSql("23503", "fk_audit_logs_actor", () ->
                jdbc.update("DELETE FROM users WHERE id = ?", fixture.actorId()));
        rejectsSql("23514", "ck_audit_logs_entity_id_positive", () ->
                insertAuditFixture(null, "SCHEMA_FIXTURE", "VEHICLE", 0, "{}"));
        rejectsSql("23514", "ck_audit_logs_action_nonblank", () ->
                insertAuditFixture(null, " \t", "VEHICLE", fixture.vehicleId(), "{}"));
        rejectsSql("23514", "ck_audit_logs_entity_type_nonblank", () ->
                insertAuditFixture(null, "SCHEMA_FIXTURE", "", fixture.vehicleId(), "{}"));
        for (String nonObject : List.of("[]", "42", "null", "\"value\"")) {
            rejectsSql("23514", "ck_audit_logs_metadata_object", () ->
                    insertAuditFixture(null, "SCHEMA_FIXTURE", "VEHICLE", fixture.vehicleId(), nonObject));
        }
    }

    @Test
    void applicationRestartKeepsCommittedAuditHistory() {
        var fixture = fixture("restart");
        transactions.executeWithoutResult(status -> applyAndAudit(fixture, fixture.actorId()));
        String eventQuery = "SELECT * FROM audit_logs WHERE entity_type = 'VEHICLE' AND entity_id = ?";
        var original = jdbc.queryForMap(eventQuery, fixture.vehicleId());
        var arguments = new ArrayList<>(JwtTestKeys.ARGUMENTS);
        arguments.addAll(List.of("--server.port=0", "--server.address=127.0.0.1",
                "--spring.datasource.url=" + postgres.getJdbcUrl(),
                "--spring.datasource.username=" + postgres.getUsername(),
                "--spring.datasource.password=" + postgres.getPassword()));
        try (var restarted = new SpringApplicationBuilder(ManaRouteApplication.class)
                .run(arguments.toArray(String[]::new))) {
            assertThat(restarted.getBean(JdbcTemplate.class).queryForMap(eventQuery, fixture.vehicleId()))
                    .isEqualTo(original);
        }
    }

    private Fixture fixture(String label) {
        long actorId = insertUser(label + "-admin", "ADMIN");
        long userId = insertUser(label + "-driver", "DRIVER");
        long driverId = jdbc.queryForObject("""
                INSERT INTO driver_profiles (user_id, approval_status, is_available, created_at, updated_at)
                VALUES (?, 'PENDING', false, clock_timestamp(), clock_timestamp()) RETURNING id
                """, Long.class, userId);
        long vehicleId = jdbc.queryForObject("""
                INSERT INTO vehicles (driver_id, registration_number, vehicle_type, passenger_capacity,
                                      verification_status, is_active, created_at, updated_at)
                VALUES (?, upper(?), 'AUTO', 3, 'PENDING', true, clock_timestamp(), clock_timestamp()) RETURNING id
                """, Long.class, driverId, "AUDIT-" + label);
        return new Fixture(actorId, driverId, vehicleId);
    }

    private long insertUser(String label, String role) {
        return jdbc.queryForObject("""
                INSERT INTO users (full_name, email, password_hash, role, is_active, created_at, updated_at)
                VALUES ('Fictional audit fixture', ?, 'fixture-only', ?, true, clock_timestamp(), clock_timestamp())
                RETURNING id
                """, Long.class, label + "@example.test", role);
    }

    private long insertAuditFixture(Long actor, String action, String targetType, long target, String metadata) {
        return jdbc.queryForObject("""
                INSERT INTO audit_logs (actor_user_id, action, entity_type, entity_id, metadata)
                VALUES (?, ?, ?, ?, CAST(? AS jsonb)) RETURNING id
                """, Long.class, actor, action, targetType, target, metadata);
    }

    private void applyAndAudit(Fixture fixture, long actorId) {
        var vehicle = lockVehicle(fixture);
        var before = VehicleAdministration.from(vehicle);
        vehicle.changeActive(false);
        entities.flush();
        assertThat(vehicleState(fixture.vehicleId())).containsExactly(false, before.revision() + 1,
                before.administrativeHold());
        audit.vehicleAdministrationChanged(actorId, fixture.vehicleId(), before, VehicleAdministration.from(vehicle),
                "Fixture ordinary deactivation");
    }

    private Vehicle lockVehicle(Fixture fixture) {
        drivers.findByIdForUpdate(fixture.driverId()).orElseThrow();
        return vehicles.findByIdForUpdate(fixture.vehicleId()).orElseThrow();
    }

    private List<Object> vehicleState(long vehicleId) {
        return new ArrayList<>(jdbc.queryForMap("""
                SELECT is_active, revision, has_administrative_hold FROM vehicles WHERE id = ?
                """, vehicleId).values());
    }

    private long eventCount(long vehicleId) {
        return jdbc.queryForObject("SELECT count(*) FROM audit_logs WHERE entity_type = 'VEHICLE' AND entity_id = ?",
                Long.class, vehicleId);
    }

    private void invalidEvent(Runnable operation) {
        assertThatThrownBy(() -> transactions.executeWithoutResult(status -> operation.run()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static void rejectsSql(String state, String constraint, Runnable operation) {
        assertThatThrownBy(operation::run).rootCause().isInstanceOfSatisfying(PSQLException.class, failure -> {
            assertThat(failure.getSQLState()).isEqualTo(state);
            assertThat(failure.getServerErrorMessage().getConstraint()).isEqualTo(constraint);
        });
    }

    private record Fixture(long actorId, long driverId, long vehicleId) {
    }
}
