package com.manaroute.identity;

import java.sql.Connection;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import javax.sql.DataSource;

import com.manaroute.driver.ApprovalStatus;
import com.manaroute.user.UserAccountRepository;
import com.nimbusds.jose.JWSAlgorithm;
import fixtures.manaroute.JwtTestKeys;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.util.PSQLException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static com.manaroute.driver.DriverManagementController.AVAILABILITY;
import static com.manaroute.driver.DriverManagementController.PROFILE;
import static com.manaroute.vehicle.VehicleManagementController.VEHICLES;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("dev")
@Testcontainers
class PostgresDriverManagementTest {

    private static final String ORIGIN = "http://localhost:4200";
    private static final AtomicInteger SEQUENCE = new AtomicInteger();

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17")
            .withDatabaseName("manaroute_driver_management_test")
            .withUsername("management_test")
            .withPassword(UUID.randomUUID().toString());

    @Autowired private WebApplicationContext web;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private DataSource dataSource;
    @Autowired private JsonMapper json;
    @Autowired private JwtTokens tokens;
    @Autowired private UserAccountRepository users;

    private MockMvc mvc;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        JwtTestKeys.configure(registry);
    }

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(web).apply(springSecurity()).build();
    }

    @AfterEach
    void ownerOperationsNeverWriteAdministratorAudit() {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_logs", Long.class)).isZero();
    }

    @Test
    void allFiveOperationsUseCurrentAccountAuthenticationAndDriverRole() throws Exception {
        var driver = driver(ApprovalStatus.PENDING);
        String passenger = token(account("PASSENGER"));
        String admin = token(account("ADMIN"));
        for (var route : managementRoutes()) {
            problem(mvc.perform(route), 401, "AUTH_REQUIRED");
        }
        for (String nonDriver : List.of(passenger, admin)) {
            for (var route : managementRoutes()) {
                problem(mvc.perform(bearer(route, nonDriver)), 403, "ACCESS_DENIED");
            }
        }

        problem(mvc.perform(bearer(get(PROFILE), "invalid-fixture-token")), 401, "INVALID_TOKEN");
        var claims = JwtTokensTest.claims();
        claims.put("sub", Long.toString(driver.userId()));
        claims.put("iat", Instant.now().getEpochSecond() - 100);
        claims.put("exp", Instant.now().getEpochSecond() - 1);
        String expired = JwtTokensTest.sign(JwtTestKeys.ACTIVE_KEY_ID, JwtTestKeys.ACTIVE_KEY,
                JWSAlgorithm.HS256, claims);
        problem(mvc.perform(bearer(get(PROFILE), expired)), 401, "TOKEN_EXPIRED");

        jdbc.update("UPDATE users SET role = 'PASSENGER' WHERE id = ?", driver.userId());
        problem(mvc.perform(bearer(get(PROFILE), driver.token())), 403, "ACCESS_DENIED");
        jdbc.update("UPDATE users SET role = 'DRIVER', is_active = false WHERE id = ?", driver.userId());
        problem(mvc.perform(bearer(get(PROFILE), driver.token())), 401, "INVALID_TOKEN");
    }

    @Test
    void methodAndPathDenialAndCorsRemainExact() throws Exception {
        var driver = driver(ApprovalStatus.PENDING);
        for (var route : List.of(get(VEHICLES + "/1"), delete(VEHICLES + "/1"), put(AVAILABILITY),
                post(PROFILE), patch(VEHICLES + "/1/extra"), get(PROFILE + "/dashboard"), get("/api/v1/admin/audit-logs"),
                get("/actuator/env"))) {
            problem(mvc.perform(bearer(route, driver.token())), 403, "ACCESS_DENIED");
        }
        for (var preflight : List.of(preflight(PROFILE, "GET", ORIGIN), preflight(AVAILABILITY, "PATCH", ORIGIN),
                preflight(VEHICLES, "GET", ORIGIN), preflight(VEHICLES, "POST", ORIGIN),
                preflight(VEHICLES + "/1", "PATCH", ORIGIN))) {
            mvc.perform(preflight).andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ORIGIN))
                    .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS));
        }
        for (var preflight : List.of(preflight(VEHICLES + "/1", "GET", ORIGIN),
                preflight(VEHICLES + "/1/extra", "PATCH", ORIGIN), preflight(VEHICLES, "PUT", ORIGIN),
                preflight(PROFILE, "GET", "https://unapproved.example.test"))) {
            problem(mvc.perform(preflight).andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)),
                    403, "ACCESS_DENIED");
        }
    }

    @Test
    void readsOwnProfileInAllStatesWithOnlyManagementFields() throws Exception {
        var unrelated = driver(ApprovalStatus.PENDING);
        for (var approval : ApprovalStatus.values()) {
            var driver = driver(approval);
            var response = body(mvc.perform(bearer(get(PROFILE).param("userId", Long.toString(unrelated.userId())),
                            driver.token()))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                    .andExpect(jsonPath("$.driverId").value(Long.toString(driver.profileId())))
                    .andExpect(jsonPath("$.userId").value(Long.toString(driver.userId())))
                    .andExpect(jsonPath("$.approvalStatus").value(approval.name()))
                    .andExpect(jsonPath("$.available").value(false))
                    .andExpect(jsonPath("$.revision").value("0")));
            assertThat(response.properties().stream().map(Map.Entry::getKey))
                    .containsExactlyInAnyOrder("driverId", "userId", "approvalStatus", "available", "approvedAt",
                            "revision");
            assertThat(response.get("approvedAt").isNull()).isEqualTo(approval != ApprovalStatus.APPROVED);
        }
        String noProfile = token(account("DRIVER"));
        problem(mvc.perform(bearer(get(PROFILE), noProfile)), 404, "RESOURCE_NOT_FOUND");
        problem(mvc.perform(bearer(get(VEHICLES), noProfile)), 404, "RESOURCE_NOT_FOUND");
    }

    @Test
    void availabilityRequiresApprovalToEnableAndPreservesMetadataAndRevisions() throws Exception {
        for (var approval : List.of(ApprovalStatus.PENDING, ApprovalStatus.REJECTED, ApprovalStatus.SUSPENDED)) {
            var driver = driver(approval);
            problem(availability(driver, true), 403, "DRIVER_NOT_APPROVED");
            availability(driver, false).andExpect(status().isOk()).andExpect(jsonPath("$.revision").value("0"));
        }
        var approved = driver(ApprovalStatus.APPROVED);
        var metadata = approvalMetadata(approved.profileId());
        availability(approved, true).andExpect(status().isOk()).andExpect(jsonPath("$.revision").value("1"));
        var afterEnable = profileRow(approved.profileId());
        availability(approved, true).andExpect(status().isOk()).andExpect(jsonPath("$.revision").value("1"));
        assertThat(profileRow(approved.profileId())).isEqualTo(afterEnable);
        availability(approved, false).andExpect(status().isOk()).andExpect(jsonPath("$.revision").value("2"));
        assertThat(approvalMetadata(approved.profileId())).isEqualTo(metadata);

        jdbc.update("UPDATE driver_profiles SET revision = ? WHERE id = ?", Long.MAX_VALUE, approved.profileId());
        availability(approved, false).andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(Long.toString(Long.MAX_VALUE)));
        var exhausted = profileRow(approved.profileId());
        problem(availability(approved, true), 500, "INTERNAL_ERROR");
        assertThat(profileRow(approved.profileId())).isEqualTo(exhausted);
    }

    @Test
    void vehicleListIncludesAllOwnedStatesInAscendingOrderAndKeepsLargeStringsExact() throws Exception {
        var driver = driver(ApprovalStatus.REJECTED);
        var foreign = driver(ApprovalStatus.PENDING);
        mvc.perform(bearer(get(VEHICLES), driver.token())).andExpect(status().isOk()).andExpect(content().json("[]"));
        long first = vehicle(driver, "PENDING", true, false);
        vehicle(foreign, "PENDING", true, false);
        long last = vehicle(driver, "REJECTED", false, true);
        long largeId = 9007199254740993L;
        jdbc.update("""
                INSERT INTO vehicles (id, driver_id, registration_number, vehicle_type, passenger_capacity,
                     verification_status, is_active, revision, created_at, updated_at)
                OVERRIDING SYSTEM VALUE
                VALUES (?, ?, 'LARGE-FIXTURE', 'AUTO', 3, 'VERIFIED', false, ?, now(), now())
                """, largeId, driver.profileId(), largeId);
        var response = body(mvc.perform(bearer(get(VEHICLES), driver.token())).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].vehicleId").value(Long.toString(first)))
                .andExpect(jsonPath("$[1].vehicleId").value(Long.toString(last)))
                .andExpect(jsonPath("$[1].active").value(false))
                .andExpect(jsonPath("$[1].verificationStatus").value("REJECTED"))
                .andExpect(jsonPath("$[1].administrativeHold").value(true))
                .andExpect(jsonPath("$[2].vehicleId").value(Long.toString(largeId)))
                .andExpect(jsonPath("$[2].revision").value(Long.toString(largeId))));
        assertThat(response.get(0).properties().stream().map(Map.Entry::getKey)).containsExactlyInAnyOrder(
                "vehicleId", "driverId", "registrationNumber", "passengerCapacity", "verificationStatus", "active",
                "administrativeHold", "revision");
        edit(driver, largeId, "{\"active\":true}").andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(Long.toString(largeId + 1)));
    }

    @Test
    void createsOnlyForPermittedDriverStatesUsingCanonicalRegistrationAndServerDefaults() throws Exception {
        for (var approval : List.of(ApprovalStatus.PENDING, ApprovalStatus.APPROVED, ApprovalStatus.REJECTED)) {
            var driver = driver(approval);
            String registration = "café  " + approval.name().toLowerCase(java.util.Locale.ROOT) + "-fixture";
            var created = body(create(driver, " \t" + registration + "\n", Integer.MAX_VALUE)
                    .andExpect(status().isCreated()).andExpect(header().doesNotExist(HttpHeaders.LOCATION))
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                    .andExpect(jsonPath("$.driverId").value(Long.toString(driver.profileId())))
                    .andExpect(jsonPath("$.verificationStatus").value("PENDING"))
                    .andExpect(jsonPath("$.active").value(true))
                    .andExpect(jsonPath("$.administrativeHold").value(false))
                    .andExpect(jsonPath("$.revision").value("0")));
            var stored = vehicleRow(Long.parseLong(created.get("vehicleId").asString()));
            assertThat(stored).containsEntry("driver_id", driver.profileId()).containsEntry("vehicle_type", "AUTO")
                    .containsEntry("passenger_capacity", Integer.MAX_VALUE)
                    .containsEntry("registration_number", jdbc.queryForObject("SELECT upper(?)", String.class, registration));
            problem(create(driver, registration, 3), 409, "VEHICLE_ALREADY_EXISTS");
            assertThat(vehicleCount(driver)).isEqualTo(1);
        }
        var suspended = driver(ApprovalStatus.SUSPENDED);
        problem(create(suspended, "SUSPENDED-NOT-CREATED", 3), 403, "ACCESS_DENIED");
        assertThat(vehicleCount(suspended)).isZero();
    }

    @Test
    void ownerEditAppliesCombinedMaterialAndActiveChangesOnceAndPreservesHold() throws Exception {
        var driver = driver(ApprovalStatus.PENDING);
        long id = vehicle(driver, "VERIFIED", true, true);
        String original = (String) vehicleRow(id).get("registration_number");
        var snapshot = vehicleRow(id);
        edit(driver, id, json.writeValueAsString(Map.of("registrationNumber", " " + original + "\t",
                        "passengerCapacity", 3, "active", true))).andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("VERIFIED"))
                .andExpect(jsonPath("$.revision").value("0"));
        assertThat(vehicleRow(id)).isEqualTo(snapshot);

        edit(driver, id, "{\"registrationNumber\":\"  revised-fixture \",\"passengerCapacity\":4,\"active\":false}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.registrationNumber").value("REVISED-FIXTURE"))
                .andExpect(jsonPath("$.passengerCapacity").value(4)).andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.verificationStatus").value("PENDING"))
                .andExpect(jsonPath("$.administrativeHold").value(true)).andExpect(jsonPath("$.revision").value("1"));
        assertThat(vehicleRow(id)).containsEntry("driver_id", driver.profileId()).containsEntry("vehicle_type", "AUTO")
                .containsEntry("has_administrative_hold", true).containsEntry("revision", 1L);
        edit(driver, id, "{\"passengerCapacity\":5}").andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false)).andExpect(jsonPath("$.registrationNumber").value("REVISED-FIXTURE"))
                .andExpect(jsonPath("$.verificationStatus").value("PENDING")).andExpect(jsonPath("$.revision").value("2"));

        long rejected = vehicle(driver, "REJECTED", false, true);
        edit(driver, rejected, "{\"active\":true}").andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("REJECTED"))
                .andExpect(jsonPath("$.administrativeHold").value(true));
        edit(driver, rejected, "{\"passengerCapacity\":4}").andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("PENDING"))
                .andExpect(jsonPath("$.active").value(true)).andExpect(jsonPath("$.revision").value("2"));

        long verified = vehicle(driver, "VERIFIED", false, false);
        edit(driver, verified, "{\"passengerCapacity\":4}").andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("PENDING"))
                .andExpect(jsonPath("$.active").value(false)).andExpect(jsonPath("$.revision").value("1"));
    }

    @Test
    void deniedSuspendedFieldsAreCheckedBeforeNoOpAndCannotPartiallyDeactivate() throws Exception {
        var driver = driver(ApprovalStatus.SUSPENDED);
        long id = vehicle(driver, "VERIFIED", true, true);
        jdbc.update("UPDATE driver_profiles SET is_available = true WHERE id = ?", driver.profileId());
        var original = vehicleRow(id);
        for (String patch : List.of("{\"active\":true}", "{\"passengerCapacity\":4}",
                "{\"passengerCapacity\":3,\"active\":false}", "{\"registrationNumber\":\"SUSPENDED-EDIT\"}",
                "{\"administrativeHold\":false,\"active\":false}")) {
            problem(edit(driver, id, patch), patch.contains("administrativeHold") ? 400 : 403,
                    patch.contains("administrativeHold") ? "VALIDATION_FAILED" : "ACCESS_DENIED");
            assertThat(vehicleRow(id)).isEqualTo(original);
        }
        availability(driver, false).andExpect(status().isOk()).andExpect(jsonPath("$.revision").value("1"));
        edit(driver, id, "{\"active\":false}").andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value("1")).andExpect(jsonPath("$.administrativeHold").value(true))
                .andExpect(jsonPath("$.verificationStatus").value("VERIFIED"));
        edit(driver, id, "{\"active\":false}").andExpect(status().isOk()).andExpect(jsonPath("$.revision").value("1"));
    }

    @Test
    void foreignAndMissingVehiclesHaveTheSameProblemAndInvalidIdsAreRejected() throws Exception {
        var driver = driver(ApprovalStatus.PENDING);
        long foreignId = vehicle(driver(ApprovalStatus.APPROVED), "VERIFIED", true, false);
        var foreignBefore = vehicleRow(foreignId);
        var foreign = problem(edit(driver, foreignId, "{\"active\":false}"), 404, "RESOURCE_NOT_FOUND");
        var missing = problem(edit(driver, Long.MAX_VALUE, "{\"active\":false}"), 404, "RESOURCE_NOT_FOUND");
        for (String property : List.of("status", "code", "detail", "title", "type")) {
            assertThat(foreign.get(property)).isEqualTo(missing.get(property));
        }
        assertThat(vehicleRow(foreignId)).isEqualTo(foreignBefore);
        for (String id : List.of("0", "01", "-1", "+1", "abc", "1.2", "1e3", "9223372036854775808", "１２")) {
            problem(write(patch(VEHICLES + "/{id}", id), driver, "{\"active\":false}"), 400, "VALIDATION_FAILED");
        }
    }

    @Test
    void conflictAndOverflowRollBackEveryVehicleFieldAndTimestamp() throws Exception {
        var driver = driver(ApprovalStatus.APPROVED);
        long id = vehicle(driver, "VERIFIED", true, true);
        long other = vehicle(driver(ApprovalStatus.APPROVED), "PENDING", true, false);
        var original = vehicleRow(id);
        String registration = (String) vehicleRow(other).get("registration_number");
        var command = json.writeValueAsString(Map.of("registrationNumber", " " + registration + " ",
                "passengerCapacity", 4, "active", false));
        problem(edit(driver, id, command), 409, "VEHICLE_ALREADY_EXISTS");
        assertThat(vehicleRow(id)).isEqualTo(original);

        jdbc.update("UPDATE vehicles SET revision = ? WHERE id = ?", Long.MAX_VALUE, id);
        var exhausted = vehicleRow(id);
        edit(driver, id, "{\"active\":true}").andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(Long.toString(Long.MAX_VALUE)));
        problem(edit(driver, id, "{\"active\":false,\"passengerCapacity\":4}"), 500, "INTERNAL_ERROR");
        assertThat(vehicleRow(id)).isEqualTo(exhausted);
    }

    @Test
    void strictJsonRejectsInvalidBodiesAndSizeAcrossWrites() throws Exception {
        var driver = driver(ApprovalStatus.APPROVED);
        long id = vehicle(driver, "VERIFIED", true, true);
        var original = vehicleRow(id);
        for (String payload : List.of("", "{", "{}", "null", "{\"available\":null}", "{\"available\":\"true\"}",
                "{\"available\":1}", "{\"available\":0.0}", "{\"available\":true,\"available\":false}",
                "{\"available\":false}{\"available\":true}", "{\"available\":true,\"revision\":\"0\"}",
                "{\"available\":true}" + " ".repeat(8192))) {
            problem(write(patch(AVAILABILITY), driver, payload), 400, "VALIDATION_FAILED");
        }
        for (String payload : List.of("{\"registrationNumber\":\"VALIDATION-FIXTURE\"}",
                "{\"registrationNumber\":null,\"passengerCapacity\":3}",
                "{\"registrationNumber\":\"ABC\",\"passengerCapacity\":3,\"ownerId\":\"2\"}",
                "{\"registrationNumber\":\"ABC\",\"passengerCapacity\":3}" + " ".repeat(8192))) {
            problem(write(post(VEHICLES), driver, payload), 400, "VALIDATION_FAILED");
        }
        for (String invalid : List.of("null", "0", "-1", "3.0", "\"3\"", "\"\"", "true", "2147483648")) {
            problem(write(post(VEHICLES), driver, "{\"registrationNumber\":\"ABC\",\"passengerCapacity\":" + invalid + "}"),
                    400, "VALIDATION_FAILED");
            problem(edit(driver, id, "{\"passengerCapacity\":" + invalid + "}"), 400, "VALIDATION_FAILED");
        }
        for (String patch : List.of("{}", "{\"registrationNumber\":null}", "{\"active\":null}", "{\"active\":\"false\"}",
                "{\"active\":false,\"active\":true}", "{\"active\":true}{}", "{\"active\":1}",
                "{\"active\":false}" + " ".repeat(8192))) {
            problem(edit(driver, id, patch), 400, "VALIDATION_FAILED");
        }
        for (String forbidden : List.of("driverId", "userId", "vehicleType", "verificationStatus", "administrativeHold",
                "revision", "expectedRevision")) {
            problem(edit(driver, id, "{\"active\":false,\"" + forbidden + "\":\"value\"}"), 400, "VALIDATION_FAILED");
        }
        for (String registration : List.of(" \t ", "X".repeat(33), "X".repeat(1025), "X\0Y")) {
            problem(create(driver, registration, 3), 400, "VALIDATION_FAILED");
            problem(edit(driver, id, json.writeValueAsString(Map.of("registrationNumber", registration))),
                    400, "VALIDATION_FAILED");
        }
        assertThat(vehicleCount(driver)).isEqualTo(1);
        assertThat(vehicleRow(id)).isEqualTo(original);
        assertThat(profileRow(driver.profileId())).containsEntry("revision", 0L).containsEntry("is_available", false);
    }

    @Test
    void availabilityRechecksStateAfterWaitingOnTheProfileLock() throws Exception {
        var driver = driver(ApprovalStatus.APPROVED);
        try (var requests = Executors.newVirtualThreadPerTaskExecutor(); var blocker = dataSource.getConnection()) {
            blocker.setAutoCommit(false);
            int pid = backendPid(blocker);
            lock(blocker, "driver_profiles", driver.profileId());
            var enable = requests.submit(() -> availability(driver, true));
            awaitWaiters(pid, 1);
            try (var statement = blocker.prepareStatement("""
                    UPDATE driver_profiles SET approval_status = 'SUSPENDED', approved_at = NULL,
                           approved_by_user_id = NULL, revision = revision + 1 WHERE id = ?
                    """)) {
                statement.setLong(1, driver.profileId());
                statement.executeUpdate();
            }
            blocker.commit();
            problem(enable.get(10, TimeUnit.SECONDS), 403, "DRIVER_NOT_APPROVED");
        }
        assertThat(profileRow(driver.profileId())).containsEntry("approval_status", "SUSPENDED")
                .containsEntry("is_available", false).containsEntry("revision", 1L);
    }

    @Test
    void vehicleWriterHoldsTheProfileLockWhileWaitingOnItsVehicle() throws Exception {
        var driver = driver(ApprovalStatus.APPROVED);
        long id = vehicle(driver, "VERIFIED", true, true);
        try (var requests = Executors.newVirtualThreadPerTaskExecutor(); var blocker = dataSource.getConnection()) {
            blocker.setAutoCommit(false);
            int pid = backendPid(blocker);
            lock(blocker, "vehicles", id);
            var edit = requests.submit(() -> edit(driver, id, "{\"active\":false}"));
            awaitWaiters(pid, 1);
            assertThatThrownBy(() -> jdbc.queryForObject(
                    "SELECT id FROM driver_profiles WHERE id = ? FOR UPDATE NOWAIT", Long.class, driver.profileId()))
                    .rootCause().isInstanceOfSatisfying(PSQLException.class,
                            cause -> assertThat(cause.getSQLState()).isEqualTo("55P03"));
            blocker.commit();
            edit.get(10, TimeUnit.SECONDS).andExpect(status().isOk()).andExpect(jsonPath("$.revision").value("1"));
        }
    }

    @Test
    void boundedLockWaitReturnsSanitizedRetryableFailureWithoutMutation() throws Exception {
        var driver = driver(ApprovalStatus.APPROVED);
        var original = profileRow(driver.profileId());
        try (var blocker = dataSource.getConnection()) {
            blocker.setAutoCommit(false);
            lock(blocker, "driver_profiles", driver.profileId());
            var response = problem(availability(driver, true), 503, "RETRYABLE_TRANSACTION");
            assertThat(response.toString()).doesNotContain("lock timeout", "driver_profiles", "SELECT");
            blocker.rollback();
        }
        assertThat(profileRow(driver.profileId())).isEqualTo(original);
    }

    @Test
    void concurrentCanonicalDuplicatesAcrossOwnersProduceOneCreationAndOneConflict() throws Exception {
        var first = driver(ApprovalStatus.APPROVED);
        var second = driver(ApprovalStatus.PENDING);
        try (var requests = Executors.newVirtualThreadPerTaskExecutor(); var blocker = dataSource.getConnection()) {
            blocker.setAutoCommit(false);
            int pid = backendPid(blocker);
            lock(blocker, "driver_profiles", first.profileId());
            lock(blocker, "driver_profiles", second.profileId());
            var a = requests.submit(() -> create(first, " mr-contention ", 3).andReturn().getResponse());
            var b = requests.submit(() -> create(second, "MR-CONTENTION", 4).andReturn().getResponse());
            awaitWaiters(pid, 2);
            blocker.commit();
            var outcomes = List.of(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS));
            assertThat(outcomes).extracting(response -> response.getStatus()).containsExactlyInAnyOrder(201, 409);
            for (var response : outcomes) {
                if (response.getStatus() == 409) {
                    assertThat(json.readTree(response.getContentAsString()).get("code").asString())
                            .isEqualTo("VEHICLE_ALREADY_EXISTS");
                }
            }
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM vehicles WHERE registration_number = 'MR-CONTENTION'",
                Long.class)).isEqualTo(1);
        assertThat(vehicleCount(first) + vehicleCount(second)).isEqualTo(1);
    }

    @Test
    void concurrentEditsAdvanceExactlyForEffectiveChanges() throws Exception {
        var driver = driver(ApprovalStatus.APPROVED);
        long id = vehicle(driver, "VERIFIED", true, true);
        assertThat(competingEdits(driver, id, "{\"passengerCapacity\":4}", "{\"active\":false}"))
                .containsExactlyInAnyOrder("1", "2");
        assertThat(vehicleRow(id)).containsEntry("passenger_capacity", 4).containsEntry("is_active", false)
                .containsEntry("revision", 2L).containsEntry("verification_status", "PENDING")
                .containsEntry("has_administrative_hold", true);
        assertThat(competingEdits(driver, id, "{\"active\":true}", "{\"active\":true}"))
                .containsExactly("3", "3");
        assertThat(vehicleRow(id)).containsEntry("revision", 3L);
    }

    private List<String> competingEdits(Driver driver, long id, String first, String second) throws Exception {
        try (var requests = Executors.newVirtualThreadPerTaskExecutor(); var blocker = dataSource.getConnection()) {
            blocker.setAutoCommit(false);
            int pid = backendPid(blocker);
            lock(blocker, "driver_profiles", driver.profileId());
            var a = requests.submit(() -> edit(driver, id, first));
            var b = requests.submit(() -> edit(driver, id, second));
            awaitWaiters(pid, 2);
            blocker.commit();
            return List.of(body(a.get(10, TimeUnit.SECONDS).andExpect(status().isOk())).get("revision").asString(),
                    body(b.get(10, TimeUnit.SECONDS).andExpect(status().isOk())).get("revision").asString());
        }
    }

    private void awaitWaiters(int pid, int expected) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        do {
            int waiters = jdbc.queryForObject("""
                    WITH RECURSIVE waiting(pid) AS (
                        SELECT a.pid FROM pg_stat_activity a WHERE ? = ANY(pg_blocking_pids(a.pid))
                        UNION
                        SELECT a.pid FROM pg_stat_activity a
                        JOIN waiting w ON w.pid = ANY(pg_blocking_pids(a.pid))
                    )
                    SELECT count(*) FROM waiting
                    """, Integer.class, pid);
            if (waiters == expected) {
                return;
            }
            Thread.sleep(20);
        } while (System.nanoTime() < deadline);
        throw new AssertionError("Expected PostgreSQL requests waiting for the controlled lock: " + expected);
    }

    private static int backendPid(Connection connection) throws java.sql.SQLException {
        try (var statement = connection.createStatement(); var rows = statement.executeQuery("SELECT pg_backend_pid()")) {
            rows.next();
            return rows.getInt(1);
        }
    }

    private static void lock(Connection connection, String table, long id) throws java.sql.SQLException {
        try (var statement = connection.prepareStatement("SELECT id FROM " + table + " WHERE id = ? FOR UPDATE")) {
            statement.setLong(1, id);
            assertThat(statement.executeQuery().next()).isTrue();
        }
    }

    private Driver driver(ApprovalStatus approval) {
        long userId = account("DRIVER");
        Long approver = approval == ApprovalStatus.APPROVED ? account("ADMIN") : null;
        long profileId = jdbc.queryForObject("""
                INSERT INTO driver_profiles (user_id, approval_status, is_available, approved_by_user_id,
                    approved_at, created_at, updated_at)
                VALUES (?, ?, false, ?, CASE WHEN ? = 'APPROVED' THEN now() END, now(), now()) RETURNING id
                """, Long.class, userId, approval.name(), approver, approval.name());
        return new Driver(userId, profileId, token(userId));
    }

    private long account(String role) {
        return jdbc.queryForObject("""
                INSERT INTO users (full_name, email, password_hash, role, is_active, created_at, updated_at)
                VALUES ('Fictional management fixture', ?, 'fixture-only', ?, true, now(), now()) RETURNING id
                """, Long.class, "management-" + SEQUENCE.incrementAndGet() + "@example.test", role);
    }

    private String token(long userId) {
        return tokens.issue(users.findById(userId).orElseThrow()).accessToken();
    }

    private long vehicle(Driver driver, String verification, boolean active, boolean hold) {
        return jdbc.queryForObject("""
                INSERT INTO vehicles (driver_id, registration_number, vehicle_type, passenger_capacity,
                    verification_status, is_active, has_administrative_hold, created_at, updated_at)
                VALUES (?, ?, 'AUTO', 3, ?, ?, ?, now(), now()) RETURNING id
                """, Long.class, driver.profileId(), "MANAGEMENT-FIXTURE-" + SEQUENCE.incrementAndGet(),
                verification, active, hold);
    }

    private long vehicleCount(Driver driver) {
        return jdbc.queryForObject("SELECT count(*) FROM vehicles WHERE driver_id = ?", Long.class, driver.profileId());
    }

    private Map<String, Object> vehicleRow(long id) {
        return jdbc.queryForMap("SELECT * FROM vehicles WHERE id = ?", id);
    }

    private Map<String, Object> profileRow(long id) {
        return jdbc.queryForMap("SELECT * FROM driver_profiles WHERE id = ?", id);
    }

    private Map<String, Object> approvalMetadata(long id) {
        return jdbc.queryForMap("""
                SELECT approval_status, approved_at, approved_by_user_id FROM driver_profiles WHERE id = ?
                """, id);
    }

    private ResultActions availability(Driver driver, boolean available) throws Exception {
        return write(patch(AVAILABILITY), driver, "{\"available\":" + available + "}");
    }

    private ResultActions create(Driver driver, String registration, int capacity) throws Exception {
        return write(post(VEHICLES), driver, json.writeValueAsString(
                Map.of("registrationNumber", registration, "passengerCapacity", capacity)));
    }

    private ResultActions edit(Driver driver, long id, String payload) throws Exception {
        return write(patch(VEHICLES + "/{id}", id), driver, payload);
    }

    private ResultActions write(MockHttpServletRequestBuilder request, Driver driver, String payload) throws Exception {
        return mvc.perform(bearer(request, driver.token()).contentType(MediaType.APPLICATION_JSON).content(payload));
    }

    private JsonNode problem(ResultActions result, int statusCode, String code) throws Exception {
        return body(result.andExpect(status().is(statusCode))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(jsonPath("$.code").value(code)));
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private static MockHttpServletRequestBuilder bearer(MockHttpServletRequestBuilder request, String token) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private static List<MockHttpServletRequestBuilder> managementRoutes() {
        return List.of(get(PROFILE), patch(AVAILABILITY), get(VEHICLES), post(VEHICLES), patch(VEHICLES + "/1"));
    }

    private static MockHttpServletRequestBuilder preflight(String path, String method, String origin) {
        return options(path).header(HttpHeaders.ORIGIN, origin)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, method)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization, Content-Type");
    }

    private record Driver(long userId, long profileId, String token) {
    }
}
