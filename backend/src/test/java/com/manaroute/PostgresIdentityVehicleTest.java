package com.manaroute;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.manaroute.driver.ApprovalStatus;
import com.manaroute.driver.DriverProfile;
import com.manaroute.driver.DriverProfileRepository;
import com.manaroute.user.UserAccount;
import com.manaroute.user.UserAccountRepository;
import com.manaroute.user.UserRole;
import com.manaroute.vehicle.Vehicle;
import com.manaroute.vehicle.VehicleRepository;
import com.manaroute.vehicle.VehicleType;
import com.manaroute.vehicle.VerificationStatus;
import fixtures.manaroute.JwtTestKeys;
import jakarta.persistence.EntityManagerFactory;
import org.junit.jupiter.api.Test;
import org.postgresql.util.PSQLException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(classes = ManaRouteApplication.class)
@Testcontainers
class PostgresIdentityVehicleTest {

    private static final String SYNTHETIC_HASH = "fixture-password-hash-not-for-authentication";

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17")
            .withDatabaseName("manaroute_identity_test")
            .withUsername("identity_test")
            .withPassword(UUID.randomUUID().toString());

    private final JdbcTemplate jdbc;
    private final EntityManagerFactory entityManagerFactory;
    private final UserAccountRepository users;
    private final DriverProfileRepository profiles;
    private final VehicleRepository vehicles;
    private final TransactionTemplate transactions;
    private final TransactionTemplate independentTransactions;

    @Autowired
    PostgresIdentityVehicleTest(JdbcTemplate jdbc, EntityManagerFactory entityManagerFactory,
                               UserAccountRepository users, DriverProfileRepository profiles,
                               VehicleRepository vehicles, PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.entityManagerFactory = entityManagerFactory;
        this.users = users;
        this.profiles = profiles;
        this.vehicles = vehicles;
        this.transactions = new TransactionTemplate(transactionManager);
        this.independentTransactions = new TransactionTemplate(transactionManager);
        this.independentTransactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        JwtTestKeys.configure(registry);
    }

    @Test
    void migratesOnlyTheProductionSchemaAndValidatesAllSevenEntities() {
        assertThat(jdbc.queryForObject("SHOW server_version_num", Integer.class)).isBetween(170000, 179999);
        assertThat(jdbc.queryForList("""
                SELECT table_name FROM information_schema.tables
                 WHERE table_schema = 'public' AND table_type = 'BASE TABLE'
                """, String.class)).containsExactlyInAnyOrder("users", "driver_profiles", "vehicles", "audit_logs",
                "locations", "routes", "route_stops", "flyway_schema_history");
        assertThat(migrationHistory(jdbc)).satisfiesExactly(
                row -> assertThat(row).containsEntry("version", "1")
                        .containsEntry("script", "V1__identity_and_vehicles.sql")
                        .containsEntry("checksum", -449873355)
                        .containsEntry("success", true),
                row -> assertThat(row).containsEntry("version", "1.1")
                        .containsEntry("script", "V1_1__audit_foundation.sql")
                        .containsEntry("checksum", -1944534620)
                        .containsEntry("success", true),
                row -> assertThat(row).containsEntry("version", "2")
                        .containsEntry("script", "V2__route_catalog_and_versioning.sql")
                        .containsEntry("success", true));
        assertThat(entityManagerFactory.getProperties().get("hibernate.hbm2ddl.auto")).isEqualTo("validate");
        assertThat(entityManagerFactory.getMetamodel().getEntities())
                .extracting(entity -> entity.getJavaType().getName())
                .containsExactlyInAnyOrder(UserAccount.class.getName(), DriverProfile.class.getName(),
                        Vehicle.class.getName(), "com.manaroute.audit.AuditLog", "com.manaroute.location.Location",
                        "com.manaroute.route.Route", "com.manaroute.route.RouteStop");
    }

    @Test
    void recordsTheExpectedConstraintsIndexesIdentitiesAndTimestamps() {
        var constraints = jdbc.queryForList("""
                SELECT conname, pg_get_constraintdef(oid) AS definition
                  FROM pg_constraint
                 WHERE conrelid IN ('users'::regclass, 'driver_profiles'::regclass, 'vehicles'::regclass,
                                    'audit_logs'::regclass)
                   AND contype IN ('p', 'u', 'c', 'f')
                """);
        assertThat(constraints).extracting(row -> row.get("conname")).containsExactlyInAnyOrder(
                "pk_users", "uq_users_email", "ck_users_email_normalized", "ck_users_role",
                "pk_driver_profiles", "uq_driver_profiles_user", "fk_driver_profiles_user",
                "fk_driver_profiles_approver", "ck_driver_profiles_approval_status",
                "ck_driver_profiles_revision_nonnegative",
                "pk_vehicles", "uq_vehicles_registration", "uq_vehicles_id_driver", "fk_vehicles_driver",
                "ck_vehicles_registration_normalized", "ck_vehicles_type", "ck_vehicles_passenger_capacity",
                "ck_vehicles_verification_status", "ck_vehicles_revision_nonnegative",
                "pk_audit_logs", "fk_audit_logs_actor", "ck_audit_logs_action_nonblank",
                "ck_audit_logs_entity_type_nonblank", "ck_audit_logs_entity_id_positive",
                "ck_audit_logs_metadata_object");
        assertThat(constraints).contains(Map.of("conname", "uq_vehicles_id_driver",
                "definition", "UNIQUE (id, driver_id)"));
        assertThat(jdbc.queryForList("""
                SELECT indexdef FROM pg_indexes WHERE schemaname = 'public'
                 AND indexname IN ('idx_driver_profiles_approver', 'idx_vehicles_driver_id')
                """, String.class)).anySatisfy(index -> assertThat(index)
                .contains("(approved_by_user_id)", "WHERE (approved_by_user_id IS NOT NULL)"))
                .anySatisfy(index -> assertThat(index).contains("(driver_id, id)"));
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM information_schema.columns
                 WHERE table_schema = 'public' AND table_name IN ('users', 'driver_profiles', 'vehicles', 'audit_logs')
                   AND column_name = 'id' AND data_type = 'bigint' AND is_nullable = 'NO'
                   AND identity_generation = 'ALWAYS'
                """, Integer.class)).isEqualTo(4);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM information_schema.columns
                 WHERE table_schema = 'public' AND table_name IN ('users', 'driver_profiles', 'vehicles', 'audit_logs')
                   AND column_name IN ('created_at', 'updated_at', 'approved_at')
                   AND data_type = 'timestamp with time zone'
                """, Integer.class)).isEqualTo(8);
    }

    @Test
    void subsequentApplicationStartupKeepsTheSameMigrationHistory() {
        var history = migrationHistory(jdbc);
        var arguments = new ArrayList<>(JwtTestKeys.ARGUMENTS);
        arguments.addAll(List.of(
                "--server.port=0",
                "--server.address=127.0.0.1",
                "--spring.datasource.url=" + postgres.getJdbcUrl(),
                "--spring.datasource.username=" + postgres.getUsername(),
                "--spring.datasource.password=" + postgres.getPassword()));
        try (var restarted = new SpringApplicationBuilder(ManaRouteApplication.class)
                .run(arguments.toArray(String[]::new))) {
            assertThat(migrationHistory(restarted.getBean(JdbcTemplate.class))).isEqualTo(history);
        }
    }

    @Test
    void persistsAndReloadsEntitiesWithOwnerScopedLookupsAndOptionalFields() {
        var approvedAt = Instant.parse("2026-12-08T04:00:00Z");
        var approved = transactions.execute(status -> {
            var user = saveUser("approved", UserRole.DRIVER, "+0000000000");
            var approver = saveUser("approver", UserRole.ADMIN, null);
            var profile = profiles.save(new DriverProfile(user, ApprovalStatus.APPROVED, true, approver, approvedAt));
            return new Fleet(user, profile, saveVehicle(profile, "MR-PERSISTENCE-A"));
        });
        var pending = saveFleet("pending", "MR-PERSISTENCE-OTHER");
        var secondVehicle = transactions.execute(status -> saveVehicle(
                profiles.findById(approved.profile().getId()).orElseThrow(), "MR-PERSISTENCE-B"));

        transactions.executeWithoutResult(status -> {
            var user = users.findByEmail("approved@example.test").orElseThrow();
            assertThat(user.getId()).isEqualTo(approved.user().getId()).isPositive();
            assertThat(user.getFullName()).isEqualTo("Fictional approved");
            assertThat(user.getRole()).isEqualTo(UserRole.DRIVER);
            assertThat(user.getPhone()).isEqualTo("+0000000000");
            assertThat(user.isActive()).isTrue();
            assertThat(user.getPasswordHash()).isEqualTo(SYNTHETIC_HASH);
            assertThat(user.toString()).doesNotContain(SYNTHETIC_HASH);
            assertThat(JsonMapper.builder().build().writeValueAsString(user))
                    .contains("approved@example.test").doesNotContain("passwordHash", SYNTHETIC_HASH);
            assertThat(user.getCreatedAt()).isNotNull().isEqualTo(user.getUpdatedAt());
            assertThat(users.findByEmail("missing@example.test")).isEmpty();

            var profile = profiles.findByUser_Id(user.getId()).orElseThrow();
            assertThat(profile.getId()).isEqualTo(approved.profile().getId()).isPositive();
            assertThat(profile.getUser().getId()).isEqualTo(user.getId());
            assertThat(profile.getApprovalStatus()).isEqualTo(ApprovalStatus.APPROVED);
            assertThat(profile.isAvailable()).isTrue();
            assertThat(profile.getRevision()).isZero();
            assertThat(profile.getApprovedBy().getRole()).isEqualTo(UserRole.ADMIN);
            assertThat(profile.getApprovedAt()).isEqualTo(approvedAt);
            assertThat(profile.getCreatedAt()).isNotNull().isEqualTo(profile.getUpdatedAt());
            assertThat(profiles.findByUser_Id(profile.getApprovedBy().getId())).isEmpty();

            var pendingProfile = profiles.findByUser_Id(pending.user().getId()).orElseThrow();
            assertThat(pendingProfile.getUser().getPhone()).isNull();
            assertThat(pendingProfile.getApprovedBy()).isNull();
            assertThat(pendingProfile.getApprovedAt()).isNull();

            var vehicle = vehicles.findByRegistrationNumber("MR-PERSISTENCE-A").orElseThrow();
            assertThat(vehicle.getId()).isEqualTo(approved.vehicle().getId()).isPositive();
            assertThat(vehicle.getDriver().getId()).isEqualTo(profile.getId());
            assertThat(vehicle.getVehicleType()).isEqualTo(VehicleType.AUTO);
            assertThat(vehicle.getPassengerCapacity()).isEqualTo(3);
            assertThat(vehicle.getVerificationStatus()).isEqualTo(VerificationStatus.PENDING);
            assertThat(vehicle.isActive()).isTrue();
            assertThat(vehicle.getRevision()).isZero();
            assertThat(vehicle.hasAdministrativeHold()).isFalse();
            assertThat(vehicle.getCreatedAt()).isNotNull().isEqualTo(vehicle.getUpdatedAt());
            assertThat(vehicles.findByRegistrationNumber("MR-MISSING")).isEmpty();
            assertThat(vehicles.findAllByDriver_IdOrderByIdAsc(profile.getId())).extracting(Vehicle::getId)
                    .containsExactly(vehicle.getId(), secondVehicle.getId());
            assertThat(vehicles.findAllByDriver_IdOrderByIdAsc(pendingProfile.getId())).extracting(Vehicle::getId)
                    .containsExactly(pending.vehicle().getId());
        });
    }

    @Test
    void rejectsDuplicateAndNoncanonicalEmailsInSql() {
        var user = transactions.execute(status -> saveUser("unique", UserRole.PASSENGER, null));
        assertDatabaseRejection("23505", "uq_users_email", () -> jdbc.update("""
                INSERT INTO users (full_name, email, password_hash, role, is_active, created_at, updated_at)
                SELECT full_name, email, password_hash, role, is_active, created_at, updated_at
                  FROM users WHERE id = ?
                """, user.getId()));
        for (String email : List.of("Unique@example.test", "unique@example.test ", "\tunique@example.test")) {
            assertDatabaseRejection("23514", "ck_users_email_normalized",
                    () -> jdbc.update("UPDATE users SET email = ? WHERE id = ?", email, user.getId()));
        }
    }

    @Test
    void rejectsDuplicateAndNoncanonicalRegistrationsAndMultipleProfilesPerUser() {
        var fleet = saveFleet("unique-driver", "MR-UNIQUE-REG");
        assertDatabaseRejection("23505", "uq_vehicles_registration", () -> jdbc.update("""
                INSERT INTO vehicles (driver_id, registration_number, vehicle_type, passenger_capacity,
                                      verification_status, is_active, created_at, updated_at)
                SELECT driver_id, registration_number, vehicle_type, passenger_capacity,
                       verification_status, is_active, created_at, updated_at
                  FROM vehicles WHERE id = ?
                """, fleet.vehicle().getId()));
        for (String registration : List.of("mr-unique-reg", " MR-UNIQUE-REG", "MR-UNIQUE-REG\n")) {
            assertDatabaseRejection("23514", "ck_vehicles_registration_normalized", () -> jdbc
                    .update("UPDATE vehicles SET registration_number = ? WHERE id = ?",
                            registration, fleet.vehicle().getId()));
        }
        assertDatabaseRejection("23505", "uq_driver_profiles_user", () -> jdbc.update("""
                INSERT INTO driver_profiles (user_id, approval_status, is_available, created_at, updated_at)
                SELECT user_id, approval_status, is_available, created_at, updated_at
                  FROM driver_profiles WHERE id = ?
                """, fleet.profile().getId()));
    }

    @Test
    void rejectsInvalidReferencesAndPreservesReferencedRowsOnDeletion() {
        var fleet = saveFleet("referenced-driver", "MR-REFERENCED");
        var approver = transactions.execute(status -> saveUser("referenced-admin", UserRole.ADMIN, null));
        assertThat(jdbc.update("UPDATE driver_profiles SET approved_by_user_id = ? WHERE id = ?",
                approver.getId(), fleet.profile().getId())).isEqualTo(1);
        assertDatabaseRejection("23503", "fk_driver_profiles_user", () -> jdbc
                .update("UPDATE driver_profiles SET user_id = -1 WHERE id = ?", fleet.profile().getId()));
        assertDatabaseRejection("23503", "fk_driver_profiles_approver", () -> jdbc
                .update("UPDATE driver_profiles SET approved_by_user_id = -1 WHERE id = ?", fleet.profile().getId()));
        assertDatabaseRejection("23503", "fk_vehicles_driver", () -> jdbc
                .update("UPDATE vehicles SET driver_id = -1 WHERE id = ?", fleet.vehicle().getId()));
        assertDatabaseRejection("23503", "fk_driver_profiles_user",
                () -> jdbc.update("DELETE FROM users WHERE id = ?", fleet.user().getId()));
        assertDatabaseRejection("23503", "fk_driver_profiles_approver",
                () -> jdbc.update("DELETE FROM users WHERE id = ?", approver.getId()));
        assertDatabaseRejection("23503", "fk_vehicles_driver",
                () -> jdbc.update("DELETE FROM driver_profiles WHERE id = ?", fleet.profile().getId()));
        assertThat(users.findById(fleet.user().getId())).isPresent();
        assertThat(users.findById(approver.getId())).isPresent();
        assertThat(profiles.findById(fleet.profile().getId())).isPresent();
        assertThat(vehicles.findById(fleet.vehicle().getId())).isPresent();
    }

    @Test
    void rejectsUnknownEnumerationsAndNonpositiveCapacityInSql() {
        var fleet = saveFleet("invalid-state", "MR-INVALID-STATE");
        assertDatabaseRejection("23514", "ck_users_role",
                () -> jdbc.update("UPDATE users SET role = 'OPERATOR' WHERE id = ?", fleet.user().getId()));
        assertDatabaseRejection("23514", "ck_driver_profiles_approval_status", () -> jdbc
                .update("UPDATE driver_profiles SET approval_status = 'RETIRED' WHERE id = ?", fleet.profile().getId()));
        assertDatabaseRejection("23514", "ck_vehicles_type",
                () -> jdbc.update("UPDATE vehicles SET vehicle_type = 'CAR' WHERE id = ?", fleet.vehicle().getId()));
        assertDatabaseRejection("23514", "ck_vehicles_verification_status", () -> jdbc
                .update("UPDATE vehicles SET verification_status = 'EXPIRED' WHERE id = ?", fleet.vehicle().getId()));
        for (int capacity : List.of(0, -1)) {
            assertDatabaseRejection("23514", "ck_vehicles_passenger_capacity", () -> jdbc
                    .update("UPDATE vehicles SET passenger_capacity = ? WHERE id = ?", capacity, fleet.vehicle().getId()));
        }
    }

    @Test
    void rejectsNullsInEveryRequiredNonIdentityColumn() {
        var fleet = saveFleet("required-fields", "MR-REQUIRED");
        assertRequiredColumns("users", fleet.user().getId(),
                "full_name", "email", "password_hash", "role", "is_active", "created_at", "updated_at");
        assertRequiredColumns("driver_profiles", fleet.profile().getId(),
                "user_id", "approval_status", "is_available", "created_at", "updated_at", "revision");
        assertRequiredColumns("vehicles", fleet.vehicle().getId(),
                "driver_id", "registration_number", "vehicle_type", "passenger_capacity", "verification_status",
                "is_active", "created_at", "updated_at", "revision", "has_administrative_hold");
    }

    @Test
    void rollsBackEarlierEntityWritesWhenTheDatabaseRejectsTheVehicle() {
        var user = new UserAccount("Fictional rollback", "rollback@example.test", SYNTHETIC_HASH, null,
                UserRole.DRIVER, true);
        var profile = new DriverProfile(user, ApprovalStatus.PENDING, false, null, null);
        assertDatabaseRejection("23514", "ck_vehicles_passenger_capacity", () -> {
            users.save(user);
            profiles.save(profile);
            vehicles.save(new Vehicle(profile, "MR-ROLLBACK", VehicleType.AUTO, 0, VerificationStatus.PENDING, true));
        });
        assertThat(user.getId()).isPositive();
        assertThat(profile.getId()).isPositive();
        assertThat(users.findByEmail("rollback@example.test")).isEmpty();
        assertThat(profiles.findById(profile.getId())).isEmpty();
        assertThat(vehicles.findByRegistrationNumber("MR-ROLLBACK")).isEmpty();
    }

    @Test
    void pessimisticLookupsHoldOnlyTheRequestedRowsUntilTheTransactionEnds() {
        var first = saveFleet("locked-driver", "MR-LOCKED");
        var other = saveFleet("other-driver", "MR-UNLOCKED");
        transactions.executeWithoutResult(status -> {
            assertThat(profiles.findByIdForUpdate(first.profile().getId())).isPresent();
            assertThat(vehicles.findByIdForUpdate(first.vehicle().getId())).isPresent();
            assertDatabaseRejection("55P03", null,
                    () -> lockRowNowait("driver_profiles", first.profile().getId()));
            assertDatabaseRejection("55P03", null, () -> lockRowNowait("vehicles", first.vehicle().getId()));
            independentTransactions.executeWithoutResult(otherStatus -> {
                lockRowNowait("driver_profiles", other.profile().getId());
                lockRowNowait("vehicles", other.vehicle().getId());
            });
        });
        transactions.executeWithoutResult(status -> {
            lockRowNowait("driver_profiles", first.profile().getId());
            lockRowNowait("vehicles", first.vehicle().getId());
            assertThat(profiles.findByIdForUpdate(Long.MAX_VALUE)).isEmpty();
            assertThat(vehicles.findByIdForUpdate(Long.MAX_VALUE)).isEmpty();
        });
    }

    private List<Map<String, Object>> migrationHistory(JdbcTemplate connection) {
        return connection.queryForList("""
                SELECT installed_rank, version, script, checksum, installed_on, success
                  FROM flyway_schema_history ORDER BY installed_rank
                """);
    }

    private Fleet saveFleet(String name, String registration) {
        return transactions.execute(status -> {
            var user = saveUser(name, UserRole.DRIVER, null);
            var profile = profiles.save(new DriverProfile(user, ApprovalStatus.PENDING, false, null, null));
            return new Fleet(user, profile, saveVehicle(profile, registration));
        });
    }

    private UserAccount saveUser(String name, UserRole role, String phone) {
        return users.save(new UserAccount("Fictional " + name, name + "@example.test", SYNTHETIC_HASH, phone, role, true));
    }

    private Vehicle saveVehicle(DriverProfile profile, String registration) {
        return vehicles.save(new Vehicle(profile, registration, VehicleType.AUTO, 3, VerificationStatus.PENDING, true));
    }

    private void assertRequiredColumns(String table, long id, String... columns) {
        for (String column : columns) {
            assertDatabaseRejection("23502", column,
                    () -> jdbc.update("UPDATE " + table + " SET " + column + " = NULL WHERE id = ?", id));
        }
    }

    private void lockRowNowait(String table, long id) {
        assertThat(jdbc.queryForObject("SELECT id FROM " + table + " WHERE id = ? FOR UPDATE NOWAIT",
                Long.class, id)).isEqualTo(id);
    }

    private void assertDatabaseRejection(String sqlState, String constraintOrColumn, Runnable statement) {
        assertThatThrownBy(() -> independentTransactions.executeWithoutResult(status -> statement.run()))
                .rootCause().isInstanceOfSatisfying(PSQLException.class, failure -> {
                    assertThat(failure.getSQLState()).isEqualTo(sqlState);
                    assertThat(failure.getMessage()).doesNotContain("Detail:", SYNTHETIC_HASH);
                    if ("23502".equals(sqlState)) {
                        assertThat(failure.getServerErrorMessage().getColumn()).isEqualTo(constraintOrColumn);
                    } else if (constraintOrColumn != null) {
                        assertThat(failure.getServerErrorMessage().getConstraint()).isEqualTo(constraintOrColumn);
                    }
                });
    }

    private record Fleet(UserAccount user, DriverProfile profile, Vehicle vehicle) {
    }
}
