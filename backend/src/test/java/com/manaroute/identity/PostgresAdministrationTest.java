package com.manaroute.identity;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import javax.sql.DataSource;

import com.manaroute.user.UserAccountRepository;
import com.nimbusds.jose.JWSAlgorithm;
import fixtures.manaroute.JwtTestKeys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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

import static com.manaroute.driver.AdminDriverController.APPROVAL;
import static com.manaroute.driver.AdminDriverController.DRIVERS;
import static com.manaroute.driver.DriverManagementController.AVAILABILITY;
import static com.manaroute.vehicle.AdminVehicleController.VEHICLES;
import static com.manaroute.vehicle.AdminVehicleController.VERIFICATION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("dev")
@Testcontainers
class PostgresAdministrationTest {

    private static final String ORIGIN = "http://localhost:4200";
    private static final AtomicInteger SEQUENCE = new AtomicInteger();
    private static final String REASON = "Fictional administrative review";

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17")
            .withDatabaseName("manaroute_admin_test")
            .withUsername("admin_test")
            .withPassword(UUID.randomUUID().toString());

    @Autowired private WebApplicationContext web;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private DataSource dataSource;
    @Autowired private JsonMapper json;
    @Autowired private JwtTokens tokens;
    @Autowired private UserAccountRepository users;

    private MockMvc mvc;
    private Account administrator;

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
        // This is this suite's disposable database. Isolate totals, audit history and fixture IDs.
        jdbc.execute("TRUNCATE audit_logs, vehicles, driver_profiles, users RESTART IDENTITY");
        administrator = account("ADMIN");
    }

    @Test
    void allFourOperationsRequireTheCurrentActiveAdministrator() throws Exception {
        for (var request : adminRoutes()) {
            problem(mvc.perform(request), 401, "AUTH_REQUIRED");
        }
        for (String role : List.of("DRIVER", "PASSENGER")) {
            var other = account(role);
            for (var request : adminRoutes()) {
                problem(mvc.perform(bearer(request, other.token())), 403, "ACCESS_DENIED");
            }
        }
        problem(mvc.perform(bearer(get(DRIVERS), "invalid-fixture-token")), 401, "INVALID_TOKEN");
        var claims = JwtTokensTest.claims();
        claims.put("sub", Long.toString(administrator.id()));
        claims.put("iat", Instant.now().getEpochSecond() - 100);
        claims.put("exp", Instant.now().getEpochSecond() - 1);
        String expired = JwtTokensTest.sign(JwtTestKeys.ACTIVE_KEY_ID, JwtTestKeys.ACTIVE_KEY, JWSAlgorithm.HS256, claims);
        problem(mvc.perform(bearer(get(DRIVERS), expired)), 401, "TOKEN_EXPIRED");

        list(DRIVERS).param("approvalStatus", "PENDING").exec()
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")));
        jdbc.update("UPDATE users SET role='PASSENGER' WHERE id=?", administrator.id());
        problem(mvc.perform(bearer(get(DRIVERS), administrator.token())), 403, "ACCESS_DENIED");
        jdbc.update("UPDATE users SET role='ADMIN', is_active=false WHERE id=?", administrator.id());
        problem(mvc.perform(bearer(get(DRIVERS), administrator.token())), 401, "INVALID_TOKEN");
        assertThat(auditCount()).isZero();
    }

    @Test
    void corsAndDefaultDenialAreLimitedToImplementedMethodAndPathPairs() throws Exception {
        for (var request : List.of(get("/api/v1/admin/audit-logs"), post(DRIVERS), get(DRIVERS + "/1"),
                put(APPROVAL, 1), patch(VERIFICATION + "/extra", 1), get("/actuator/env"))) {
            problem(mvc.perform(bearer(request, administrator.token())), 403, "ACCESS_DENIED");
        }
        for (var request : List.of(preflight(DRIVERS, "GET", ORIGIN), preflight(DRIVERS + "/1/approval", "PATCH", ORIGIN),
                preflight(VEHICLES, "GET", ORIGIN), preflight(VEHICLES + "/1/verification", "PATCH", ORIGIN))) {
            mvc.perform(request).andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ORIGIN))
                    .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS));
        }
        for (var request : List.of(preflight(VEHICLES, "POST", ORIGIN), preflight(DRIVERS + "/1", "GET", ORIGIN),
                preflight(DRIVERS, "GET", "https://unapproved.example.test"))) {
            problem(mvc.perform(request).andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)),
                    403, "ACCESS_DENIED");
        }
    }

    @Test
    void driverListsFilterAndPageWithTheExactManagementRepresentation() throws Exception {
        list(DRIVERS).param("approvalStatus", "APPROVED").exec()
                .andExpect(status().isOk()).andExpect(content().json("""
                        {"items":[],"page":0,"size":20,"totalElements":0,"totalPages":0}
                        """));
        for (String state : List.of("PENDING", "APPROVED", "REJECTED", "SUSPENDED")) {
            var first = driver(state);
            var second = driver(state);
            jdbc.update("UPDATE driver_profiles SET revision=? WHERE id=?", 9007199254740993L, first.id());
            var page = body(list(DRIVERS).param("approvalStatus", state).param("size", "1").exec()
                    .andExpect(status().isOk()).andExpect(jsonPath("$.page").value(0))
                    .andExpect(jsonPath("$.size").value(1)).andExpect(jsonPath("$.totalElements").value(2))
                    .andExpect(jsonPath("$.totalPages").value(2)).andExpect(jsonPath("$.items.length()").value(1))
                    .andExpect(jsonPath("$.items[0].driverId").value(Long.toString(first.id())))
                    .andExpect(jsonPath("$.items[0].approvalStatus").value(state))
                    .andExpect(jsonPath("$.items[0].revision").value("9007199254740993")));
            assertFields(page.get("items").get(0), "driverId", "userId", "approvalStatus", "available",
                    "approvedAt", "revision");
            list(DRIVERS).param("approvalStatus", state).param("page", "1").param("size", "1").exec()
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items[0].driverId").value(Long.toString(second.id())));
            list(DRIVERS).param("approvalStatus", state).param("page", "2").param("size", "1").exec()
                    .andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(0))
                    .andExpect(jsonPath("$.totalElements").value(2));
        }
        problem(list(DRIVERS).exec(), 400, "VALIDATION_FAILED");
        problem(list(DRIVERS).param("approvalStatus", "approved").exec(), 400, "VALIDATION_FAILED");
        problem(list(DRIVERS).param("approvalStatus", "PENDING", "APPROVED").exec(), 400, "VALIDATION_FAILED");
        assertThat(auditCount()).isZero();
    }

    @Test
    void vehicleListsApplyOptionalFiltersConjunctivelyAndIncludeInactiveHeldVehicles() throws Exception {
        var owner = driver("APPROVED");
        var other = driver("PENDING");
        long a = vehicle(owner, "PENDING", true, false);
        long b = vehicle(owner, "REJECTED", false, true);
        long c = vehicle(other, "REJECTED", true, false);
        var page = body(list(VEHICLES).exec().andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(20)).andExpect(jsonPath("$.totalElements").value(3)));
        assertThat(ids(page, "vehicleId")).containsExactly(Long.toString(a), Long.toString(b), Long.toString(c));
        assertFields(page.get("items").get(1), "vehicleId", "driverId", "registrationNumber", "passengerCapacity",
                "verificationStatus", "active", "administrativeHold", "revision");
        assertThat(page.get("items").get(1).get("administrativeHold").asBoolean()).isTrue();
        assertThat(page.get("items").get(1).get("active").asBoolean()).isFalse();
        assertThat(ids(body(list(VEHICLES).param("driverId", Long.toString(owner.id())).exec()), "vehicleId"))
                .containsExactly(Long.toString(a), Long.toString(b));
        assertThat(ids(body(list(VEHICLES).param("verificationStatus", "REJECTED").exec()), "vehicleId"))
                .containsExactly(Long.toString(b), Long.toString(c));
        list(VEHICLES).param("driverId", Long.toString(owner.id())).param("verificationStatus", "REJECTED")
                .param("size", "100").exec().andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].vehicleId").value(Long.toString(b)));
        list(VEHICLES).param("driverId", Long.toString(Long.MAX_VALUE)).exec().andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0)).andExpect(jsonPath("$.items.length()").value(0));
        assertThat(auditCount()).isZero();
    }

    @Test
    void queryValidationRejectsInvalidPaginationIdsAndUnsupportedFilters() throws Exception {
        for (String page : List.of("-1", "1.3", "1e2", "2147483648", "9999999999999999999", "")) {
            problem(list(VEHICLES).param("page", page).exec(), 400, "VALIDATION_FAILED");
        }
        for (String size : List.of("0", "101", "-3", "abc", "")) {
            problem(list(VEHICLES).param("size", size).exec(), 400, "VALIDATION_FAILED");
        }
        problem(list(VEHICLES).param("page", "2147483647").param("size", "2").exec(), 400, "VALIDATION_FAILED");
        problem(list(VEHICLES).param("size", "1", "2").exec(), 400, "VALIDATION_FAILED");
        problem(list(VEHICLES).param("sort", "id,desc").exec(), 400, "VALIDATION_FAILED");
        problem(list(VEHICLES).param("verificationStatus", "UNKNOWN").exec(), 400, "VALIDATION_FAILED");
        for (String id : List.of("0", "01", "-1", "9223372036854775808", "1e2", "")) {
            problem(list(VEHICLES).param("driverId", id).exec(), 400, "VALIDATION_FAILED");
        }
        assertThat(auditCount()).isZero();
    }

    @Test
    void everyEffectiveDriverTransitionRecordsOneAuditWithPersistedMetadata() throws Exception {
        for (var transition : List.of(new Transition("PENDING", "APPROVED"), new Transition("PENDING", "REJECTED"),
                new Transition("APPROVED", "SUSPENDED"), new Transition("REJECTED", "APPROVED"),
                new Transition("SUSPENDED", "APPROVED"))) {
            var driver = driver(transition.from());
            var before = driverRow(driver.id());
            var response = body(approval(administrator, driver.id(), transition.to(), "0")
                    .andExpect(status().isOk()).andExpect(jsonPath("$.approvalStatus").value(transition.to()))
                    .andExpect(jsonPath("$.available").value(false)).andExpect(jsonPath("$.revision").value("1")));
            var after = driverRow(driver.id());
            var audit = event("DRIVER_PROFILE", driver.id(), administrator.id(), "DRIVER_APPROVAL_CHANGED");
            assertThat(audit.get("reason").asString()).isEqualTo(REASON);
            checkDriverSnapshot(audit.get("before"), before);
            checkDriverSnapshot(audit.get("after"), after);
            if ("APPROVED".equals(transition.to())) {
                assertThat(after.get("approved_by_user_id")).isEqualTo(administrator.id());
                assertThat(Instant.parse(response.get("approvedAt").asString()))
                        .isEqualTo(((Timestamp) after.get("approved_at")).toInstant());
            } else {
                assertThat(after).containsEntry("approved_by_user_id", null).containsEntry("approved_at", null);
                assertThat(response.get("approvedAt").isNull()).isTrue();
            }
        }
        assertThat(auditCount()).isEqualTo(5);
    }

    @Test
    void driverNoOpsAndRejectedCommandsPreserveStateAndAuditHistory() throws Exception {
        var driver = driver("APPROVED");
        var before = driverRow(driver.id());
        approval(administrator, driver.id(), "APPROVED", "0").andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(true));
        assertThat(driverRow(driver.id())).isEqualTo(before);
        problem(approval(administrator, driver.id(), "APPROVED", "1"), 409, "STALE_ADMIN_REVIEW");
        problem(approval(administrator, driver.id(), "REJECTED", "1"), 409, "STALE_ADMIN_REVIEW");
        problem(approval(administrator, driver.id(), "REJECTED", "0"), 409, "INVALID_DRIVER_APPROVAL_TRANSITION");
        problem(approval(administrator, Long.MAX_VALUE, "APPROVED", "0"), 404, "RESOURCE_NOT_FOUND");
        assertThat(driverRow(driver.id())).isEqualTo(before);
        assertThat(auditCount()).isZero();

        approval(administrator, driver.id(), "SUSPENDED", "0").andExpect(status().isOk());
        var after = driverRow(driver.id());
        problem(approval(administrator, driver.id(), "SUSPENDED", "0"), 409, "STALE_ADMIN_REVIEW");
        approval(administrator, driver.id(), "SUSPENDED", "1").andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value("1"));
        assertThat(driverRow(driver.id())).isEqualTo(after);
        assertThat(auditCount()).isEqualTo(1);
    }

    @Test
    void vehicleVerificationCapacityAndHoldRemainIndependentAndAuditTheActualSnapshots() throws Exception {
        var owner = driver("PENDING");
        long id = vehicle(owner, "PENDING", false, false);
        var before = vehicleRow(id);
        verification(administrator, id, "0", Map.of("verificationStatus", "VERIFIED",
                "verifiedPassengerCapacity", 7, "administrativeHold", true))
                .andExpect(status().isOk()).andExpect(jsonPath("$.revision").value("1"))
                .andExpect(jsonPath("$.passengerCapacity").value(7)).andExpect(jsonPath("$.active").value(false));
        var first = vehicleRow(id);
        var audit = event("VEHICLE", id, administrator.id(), "VEHICLE_ADMINISTRATION_CHANGED");
        assertThat(audit.get("reason").asString()).isEqualTo(REASON);
        checkVehicleSnapshot(audit.get("before"), before);
        checkVehicleSnapshot(audit.get("after"), first);

        verification(administrator, id, "1", Map.of("verificationStatus", "VERIFIED", "verifiedPassengerCapacity", 7))
                .andExpect(status().isOk()).andExpect(jsonPath("$.revision").value("1"));
        assertThat(vehicleRow(id)).isEqualTo(first);
        assertThat(auditCount()).isEqualTo(1);

        verification(administrator, id, "1", Map.of("verificationStatus", "VERIFIED", "verifiedPassengerCapacity", 8))
                .andExpect(status().isOk()).andExpect(jsonPath("$.revision").value("2"))
                .andExpect(jsonPath("$.administrativeHold").value(true));
        verification(administrator, id, "2", Map.of("verificationStatus", "REJECTED"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.revision").value("3"))
                .andExpect(jsonPath("$.passengerCapacity").value(8))
                .andExpect(jsonPath("$.administrativeHold").value(true));
        verification(administrator, id, "3", Map.of("administrativeHold", false))
                .andExpect(status().isOk()).andExpect(jsonPath("$.verificationStatus").value("REJECTED"))
                .andExpect(jsonPath("$.revision").value("4"));
        problem(verification(administrator, id, "4", Map.of("verificationStatus", "VERIFIED",
                "verifiedPassengerCapacity", 8)), 409, "INVALID_VEHICLE_VERIFICATION_TRANSITION");
        assertThat(vehicleRow(id)).containsEntry("has_administrative_hold", false).containsEntry("is_active", false)
                .containsEntry("driver_id", owner.id()).containsEntry("registration_number", before.get("registration_number"));
        assertThat(auditCount()).isEqualTo(4);
        long pending = vehicle(owner, "PENDING", true, false);
        verification(administrator, pending, "0", Map.of("verificationStatus", "REJECTED"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.verificationStatus").value("REJECTED"));
        assertThat(auditCount()).isEqualTo(5);
    }

    @Test
    void vehicleNoOpsStaleReviewsAndMissingTargetsHaveNoSideEffects() throws Exception {
        long id = vehicle(driver("APPROVED"), "PENDING", true, false);
        var fields = Map.<String, Object>of("administrativeHold", true);
        verification(administrator, id, "0", fields).andExpect(status().isOk());
        var first = vehicleRow(id);
        problem(verification(administrator, id, "0", fields), 409, "STALE_ADMIN_REVIEW");
        verification(administrator, id, "1", fields).andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value("1"));
        problem(verification(administrator, Long.MAX_VALUE, "0", fields), 404, "RESOURCE_NOT_FOUND");
        assertThat(vehicleRow(id)).isEqualTo(first);
        assertThat(auditCount()).isEqualTo(1);

        verification(administrator, id, "1", Map.of("verificationStatus", "VERIFIED", "verifiedPassengerCapacity", 3))
                .andExpect(status().isOk()).andExpect(jsonPath("$.administrativeHold").value(true));
        problem(verification(administrator, id, "2", Map.of("verificationStatus", "PENDING")),
                409, "INVALID_VEHICLE_VERIFICATION_TRANSITION");
        assertThat(auditCount()).isEqualTo(2);
    }

    @Test
    void structuralValidationRejectsInvalidRevisionReasonsJsonAndConditionalVehicleFields() throws Exception {
        var driver = driver("PENDING");
        long vehicle = vehicle(driver, "PENDING", true, false);
        var driverBefore = driverRow(driver.id());
        var vehicleBefore = vehicleRow(vehicle);
        for (String bad : List.of("null", "0", "\"00\"", "\"-1\"", "\"9223372036854775808\"", "\"1e2\"")) {
            problem(write(administrator, APPROVAL, driver.id(),
                    "{\"approvalStatus\":\"APPROVED\",\"reason\":\"Fixture\",\"expectedRevision\":" + bad + "}"),
                    400, "VALIDATION_FAILED");
            problem(write(administrator, VERIFICATION, vehicle,
                    "{\"administrativeHold\":true,\"reason\":\"Fixture\",\"expectedRevision\":" + bad + "}"),
                    400, "VALIDATION_FAILED");
        }
        String validDriver = "{\"approvalStatus\":\"APPROVED\",\"reason\":\"Fixture\",\"expectedRevision\":\"0\"}";
        for (String body : List.of("{}", "{", "null", validDriver + "{}", validDriver + " ".repeat(8192),
                "{\"approvalStatus\":\"APPROVED\",\"reason\":\"Fixture\"}",
                "{\"approvalStatus\":\"APPROVED\",\"expectedRevision\":\"0\"}",
                "{\"approvalStatus\":2,\"reason\":\"Fixture\",\"expectedRevision\":\"0\"}",
                "{\"approvalStatus\":\"APPROVED\",\"reason\":\"  \",\"expectedRevision\":\"0\"}",
                validDriver.replace("Fixture", "a".repeat(301)), validDriver.replace("Fixture", "\\u0000"),
                validDriver.replace("Fixture", "\\ud800"),
                validDriver.replace("\"approvalStatus\"", "\"actorId\":\"1\",\"approvalStatus\""),
                validDriver.replace("\"reason\"", "\"reason\":\"Duplicate\",\"reason\""))) {
            problem(write(administrator, APPROVAL, driver.id(), body), 400, "VALIDATION_FAILED");
        }
        String prefix = "{\"reason\":\"Fixture\",\"expectedRevision\":\"0\",";
        for (String fields : List.of("\"active\":false", "\"verificationStatus\":\"VERIFIED\"",
                "\"verificationStatus\":\"PENDING\",\"verifiedPassengerCapacity\":3",
                "\"verificationStatus\":\"VERIFIED\",\"verifiedPassengerCapacity\":\"3\"",
                "\"verificationStatus\":\"VERIFIED\",\"verifiedPassengerCapacity\":0",
                "\"verificationStatus\":\"VERIFIED\",\"verifiedPassengerCapacity\":3.4",
                "\"verificationStatus\":\"VERIFIED\",\"verifiedPassengerCapacity\":2147483648",
                "\"administrativeHold\":null", "\"administrativeHold\":1", "\"verificationStatus\":null",
                "\"verificationStatus\":\"verified\"", "\"verificationStatus\":\"PENDING\",\"verifiedPassengerCapacity\":null",
                "\"registrationNumber\":\"OWNER-FIELD\"", "\"administrativeHold\":true,\"administrativeHold\":false")) {
            problem(write(administrator, VERIFICATION, vehicle, prefix + fields + "}"), 400, "VALIDATION_FAILED");
        }
        problem(write(administrator, VERIFICATION, vehicle, "{\"reason\":\"Fixture\",\"expectedRevision\":\"0\"}"),
                400, "VALIDATION_FAILED");
        for (String id : List.of("0", "-1", "01", "1e2", "9223372036854775808")) {
            problem(write(administrator, APPROVAL, id, validDriver), 400, "VALIDATION_FAILED");
            problem(write(administrator, VERIFICATION, id, prefix + "\"administrativeHold\":true}"),
                    400, "VALIDATION_FAILED");
        }
        assertThat(driverRow(driver.id())).isEqualTo(driverBefore);
        assertThat(vehicleRow(vehicle)).isEqualTo(vehicleBefore);
        assertThat(auditCount()).isZero();
    }

    @Test
    void auditInsertConstraintFailureRollsBackBothFlushedResourceMutations() throws Exception {
        var driver = driver("PENDING");
        long vehicle = vehicle(driver, "PENDING", true, false);
        var driverBefore = driverRow(driver.id());
        var vehicleBefore = vehicleRow(vehicle);
        jdbc.execute("""
                ALTER TABLE audit_logs ADD CONSTRAINT ck_test_reject_reason CHECK (metadata ->> 'reason' <> 'reject audit')
                """);
        try {
            String reasons = "\"expectedRevision\":\"0\",\"reason\":\"reject audit\",";
            problem(write(administrator, APPROVAL, driver.id(), "{" + reasons + "\"approvalStatus\":\"APPROVED\"}"),
                    500, "INTERNAL_ERROR");
            problem(write(administrator, VERIFICATION, vehicle, "{" + reasons + "\"administrativeHold\":true}"),
                    500, "INTERNAL_ERROR");
        } finally {
            jdbc.execute("ALTER TABLE audit_logs DROP CONSTRAINT ck_test_reject_reason");
        }
        assertThat(driverRow(driver.id())).isEqualTo(driverBefore);
        assertThat(vehicleRow(vehicle)).isEqualTo(vehicleBefore);
        assertThat(auditCount()).isZero();
    }

    @Test
    void effectiveWritesAtRevisionOverflowPreserveAllFieldsAndAuditHistory() throws Exception {
        var driver = driver("PENDING");
        long vehicle = vehicle(driver, "PENDING", false, true);
        jdbc.update("UPDATE driver_profiles SET revision=? WHERE id=?", Long.MAX_VALUE, driver.id());
        jdbc.update("UPDATE vehicles SET revision=? WHERE id=?", Long.MAX_VALUE, vehicle);
        var driverBefore = driverRow(driver.id());
        var vehicleBefore = vehicleRow(vehicle);
        String revision = Long.toString(Long.MAX_VALUE);
        problem(approval(administrator, driver.id(), "APPROVED", revision), 500, "INTERNAL_ERROR");
        problem(verification(administrator, vehicle, revision, Map.of("administrativeHold", false)),
                500, "INTERNAL_ERROR");
        assertThat(driverRow(driver.id())).isEqualTo(driverBefore);
        assertThat(vehicleRow(vehicle)).isEqualTo(vehicleBefore);
        assertThat(auditCount()).isZero();
    }

    @Test
    void competingAdministratorDriverReviewsCommitOneDecisionAndOneAudit() throws Exception {
        var driver = driver("PENDING");
        var otherAdmin = account("ADMIN");
        var results = competing("driver_profiles", driver.id(),
                () -> approval(administrator, driver.id(), "APPROVED", "0"),
                () -> approval(otherAdmin, driver.id(), "REJECTED", "0"));
        assertSingleWinner(results);
        var finalRow = driverRow(driver.id());
        assertThat(finalRow).containsEntry("revision", 1L);
        long actorId = "APPROVED".equals(finalRow.get("approval_status")) ? administrator.id() : otherAdmin.id();
        checkDriverSnapshot(event("DRIVER_PROFILE", driver.id(), actorId, "DRIVER_APPROVAL_CHANGED").get("after"),
                finalRow);
    }

    @Test
    void competingAdministratorVehicleReviewsCommitOneDecisionAndOneAudit() throws Exception {
        var driver = driver("PENDING");
        long vehicle = vehicle(driver, "PENDING", true, false);
        var otherAdmin = account("ADMIN");
        var results = competing("driver_profiles", driver.id(),
                () -> verification(administrator, vehicle, "0", Map.of("administrativeHold", true)),
                () -> verification(otherAdmin, vehicle, "0", Map.of("verificationStatus", "VERIFIED",
                        "verifiedPassengerCapacity", 4)));
        assertSingleWinner(results);
        var finalRow = vehicleRow(vehicle);
        assertThat(finalRow).containsEntry("revision", 1L);
        long actorId = Boolean.TRUE.equals(finalRow.get("has_administrative_hold")) ? administrator.id() : otherAdmin.id();
        checkVehicleSnapshot(event("VEHICLE", vehicle, actorId, "VEHICLE_ADMINISTRATION_CHANGED").get("after"),
                finalRow);
    }

    @Test
    void aCommittedOwnerEditMakesTheReviewedVehicleRevisionStale() throws Exception {
        var driver = driver("APPROVED");
        long vehicle = vehicle(driver, "VERIFIED", true, false);
        ownerVehiclePatch(driver, vehicle).andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value("1")).andExpect(jsonPath("$.verificationStatus").value("PENDING"));
        var row = vehicleRow(vehicle);
        problem(verification(administrator, vehicle, "0", Map.of("verificationStatus", "VERIFIED",
                "verifiedPassengerCapacity", 3)), 409, "STALE_ADMIN_REVIEW");
        assertThat(vehicleRow(vehicle)).isEqualTo(row);
        assertThat(auditCount()).isZero();
    }

    @Test
    void administratorHoldCommitsBeforeWaitingOwnerEditAndCannotBeClearedByThatEdit() throws Exception {
        var driver = driver("APPROVED");
        long vehicle = vehicle(driver, "VERIFIED", true, false);
        try (var requests = Executors.newVirtualThreadPerTaskExecutor(); var blocker = dataSource.getConnection()) {
            blocker.setAutoCommit(false);
            int pid = lock(blocker, "vehicles", vehicle);
            var hold = requests.submit(() -> verification(administrator, vehicle, "0", Map.of("administrativeHold", true)));
            awaitWaiters(pid, 1);
            var edit = requests.submit(() -> ownerVehiclePatch(driver, vehicle));
            awaitWaiters(pid, 2);
            blocker.commit();
            hold.get(10, TimeUnit.SECONDS).andExpect(status().isOk())
                    .andExpect(jsonPath("$.revision").value("1")).andExpect(jsonPath("$.administrativeHold").value(true));
            edit.get(10, TimeUnit.SECONDS).andExpect(status().isOk())
                    .andExpect(jsonPath("$.revision").value("2")).andExpect(jsonPath("$.administrativeHold").value(true));
        }
        assertThat(vehicleRow(vehicle)).containsEntry("revision", 2L).containsEntry("has_administrative_hold", true)
                .containsEntry("verification_status", "PENDING").containsEntry("passenger_capacity", 5);
        var event = event("VEHICLE", vehicle, administrator.id(), "VEHICLE_ADMINISTRATION_CHANGED");
        assertThat(event.get("after").get("revision").asString()).isEqualTo("1");
        assertThat(event.get("after").get("verificationStatus").asString()).isEqualTo("VERIFIED");
        assertThat(auditCount()).isEqualTo(1);
    }

    @Test
    void suspensionSerializesAgainstAvailabilityAndClearsApprovalInTheAuditedCommand() throws Exception {
        var driver = driver("APPROVED");
        try (var requests = Executors.newVirtualThreadPerTaskExecutor(); var blocker = dataSource.getConnection()) {
            blocker.setAutoCommit(false);
            int pid = lock(blocker, "driver_profiles", driver.id());
            var suspend = requests.submit(() -> approval(administrator, driver.id(), "SUSPENDED", "0"));
            awaitWaiters(pid, 1);
            var available = requests.submit(() -> mvc.perform(bearer(patch(AVAILABILITY), driver.account().token())
                    .contentType(MediaType.APPLICATION_JSON).content("{\"available\":true}")));
            awaitWaiters(pid, 2);
            blocker.commit();
            suspend.get(10, TimeUnit.SECONDS).andExpect(status().isOk());
            problem(available.get(10, TimeUnit.SECONDS), 403, "DRIVER_NOT_APPROVED");
        }
        var row = driverRow(driver.id());
        assertThat(row).containsEntry("revision", 1L).containsEntry("is_available", false)
                .containsEntry("approval_status", "SUSPENDED")
                .containsEntry("approved_by_user_id", null).containsEntry("approved_at", null);
        var event = event("DRIVER_PROFILE", driver.id(), administrator.id(), "DRIVER_APPROVAL_CHANGED");
        assertThat(event.get("before").get("available").asBoolean()).isTrue();
        checkDriverSnapshot(event.get("after"), row);
        assertThat(auditCount()).isEqualTo(1);
    }

    @Test
    void administratorLockTimeoutIsSanitizedAndLeavesNoMutationOrAudit() throws Exception {
        var driver = driver("PENDING");
        var before = driverRow(driver.id());
        try (var blocker = dataSource.getConnection()) {
            blocker.setAutoCommit(false);
            lock(blocker, "driver_profiles", driver.id());
            var response = problem(approval(administrator, driver.id(), "APPROVED", "0"),
                    503, "RETRYABLE_TRANSACTION");
            assertThat(response.toString()).doesNotContain("lock timeout", "driver_profiles", "SELECT");
            blocker.rollback();
        }
        assertThat(driverRow(driver.id())).isEqualTo(before);
        assertThat(auditCount()).isZero();
    }

    private List<ResultActions> competing(String table, long id, Callable<ResultActions> first,
                                          Callable<ResultActions> second) throws Exception {
        try (var requests = Executors.newVirtualThreadPerTaskExecutor(); var blocker = dataSource.getConnection()) {
            blocker.setAutoCommit(false);
            int pid = lock(blocker, table, id);
            var a = requests.submit(first);
            var b = requests.submit(second);
            awaitWaiters(pid, 2);
            blocker.commit();
            return List.of(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS));
        }
    }

    private void assertSingleWinner(List<ResultActions> results) throws Exception {
        assertThat(results).extracting(r -> r.andReturn().getResponse().getStatus()).containsExactlyInAnyOrder(200, 409);
        for (var result : results) {
            if (result.andReturn().getResponse().getStatus() == 409) {
                problem(result, 409, "STALE_ADMIN_REVIEW");
            } else {
                result.andExpect(jsonPath("$.revision").value("1"));
            }
        }
        assertThat(auditCount()).isEqualTo(1);
    }

    private static int lock(Connection connection, String table, long id) throws SQLException {
        try (var statement = connection.prepareStatement(
                "SELECT pg_backend_pid() FROM " + table + " WHERE id=? FOR UPDATE")) {
            statement.setLong(1, id);
            try (var rows = statement.executeQuery()) {
                assertThat(rows.next()).isTrue();
                return rows.getInt(1);
            }
        }
    }

    private void awaitWaiters(int pid, int count) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        do {
            int waiting = jdbc.queryForObject("""
                    WITH RECURSIVE waiting(pid) AS (
                        SELECT a.pid FROM pg_stat_activity a WHERE ? = ANY(pg_blocking_pids(a.pid))
                        UNION
                        SELECT a.pid FROM pg_stat_activity a
                        JOIN waiting w ON w.pid = ANY(pg_blocking_pids(a.pid))
                    )
                    SELECT count(*) FROM waiting
                    """, Integer.class, pid);
            if (waiting == count) {
                return;
            }
            Thread.sleep(20);
        } while (System.nanoTime() < deadline);
        throw new AssertionError("Expected controlled PostgreSQL waiter count: " + count);
    }

    private Account account(String role) {
        long id = jdbc.queryForObject("""
                INSERT INTO users (full_name,email,password_hash,role,is_active,created_at,updated_at)
                VALUES ('Fictional admin API fixture', ?, 'fixture-only', ?, true, now(), now()) RETURNING id
                """, Long.class, "admin-api-" + SEQUENCE.incrementAndGet() + "@example.test", role);
        return new Account(id, tokens.issue(users.findById(id).orElseThrow()).accessToken());
    }

    private Driver driver(String approval) {
        var owner = account("DRIVER");
        boolean approved = "APPROVED".equals(approval);
        Long approver = approved ? account("ADMIN").id() : null;
        long id = jdbc.queryForObject("""
                INSERT INTO driver_profiles (user_id,approval_status,is_available,approved_by_user_id,approved_at,
                    created_at,updated_at)
                VALUES (?, ?, ?, ?, CASE WHEN ? THEN now() END, now(), now()) RETURNING id
                """, Long.class, owner.id(), approval, approved, approver, approved);
        return new Driver(id, owner);
    }

    private long vehicle(Driver driver, String verification, boolean active, boolean hold) {
        return jdbc.queryForObject("""
                INSERT INTO vehicles (driver_id,registration_number,vehicle_type,passenger_capacity,verification_status,
                    is_active,has_administrative_hold,created_at,updated_at)
                VALUES (?, ?, 'AUTO', 3, ?, ?, ?, now(), now()) RETURNING id
                """, Long.class, driver.id(), "ADMIN-FIXTURE-" + SEQUENCE.incrementAndGet(), verification, active, hold);
    }

    private Map<String, Object> driverRow(long id) {
        return jdbc.queryForMap("SELECT * FROM driver_profiles WHERE id=?", id);
    }

    private Map<String, Object> vehicleRow(long id) {
        return jdbc.queryForMap("SELECT * FROM vehicles WHERE id=?", id);
    }

    private long auditCount() {
        return jdbc.queryForObject("SELECT count(*) FROM audit_logs", Long.class);
    }

    private JsonNode event(String entity, long target, long actor, String action) {
        var row = jdbc.queryForMap("""
                SELECT actor_user_id, action, metadata::text FROM audit_logs WHERE entity_type=? AND entity_id=?
                ORDER BY id LIMIT 1
                """, entity, target);
        assertThat(row).containsEntry("actor_user_id", actor).containsEntry("action", action);
        var metadata = json.readTree(row.get("metadata").toString());
        assertFields(metadata, "before", "after", "reason");
        return metadata;
    }

    private static void checkDriverSnapshot(JsonNode snapshot, Map<String, Object> row) {
        assertFields(snapshot, "approvalStatus", "available", "approvedByUserId", "approvedAt", "revision");
        assertThat(snapshot.get("approvalStatus").asString()).isEqualTo(row.get("approval_status"));
        assertThat(snapshot.get("available").asBoolean()).isEqualTo(row.get("is_available"));
        assertThat(snapshot.get("revision").asString()).isEqualTo(row.get("revision").toString());
        if (row.get("approved_by_user_id") == null) {
            assertThat(snapshot.get("approvedByUserId").isNull()).isTrue();
            assertThat(snapshot.get("approvedAt").isNull()).isTrue();
        } else {
            assertThat(snapshot.get("approvedByUserId").asString()).isEqualTo(row.get("approved_by_user_id").toString());
            assertThat(Instant.parse(snapshot.get("approvedAt").asString()))
                    .isEqualTo(((Timestamp) row.get("approved_at")).toInstant());
        }
    }

    private static void checkVehicleSnapshot(JsonNode snapshot, Map<String, Object> row) {
        assertFields(snapshot, "verificationStatus", "passengerCapacity", "active", "administrativeHold", "revision");
        assertThat(snapshot.get("verificationStatus").asString()).isEqualTo(row.get("verification_status"));
        assertThat(snapshot.get("passengerCapacity").asInt()).isEqualTo(row.get("passenger_capacity"));
        assertThat(snapshot.get("active").asBoolean()).isEqualTo(row.get("is_active"));
        assertThat(snapshot.get("administrativeHold").asBoolean()).isEqualTo(row.get("has_administrative_hold"));
        assertThat(snapshot.get("revision").asString()).isEqualTo(row.get("revision").toString());
    }

    private static void assertFields(JsonNode object, String... fields) {
        assertThat(object.properties().stream().map(Map.Entry::getKey)).containsExactlyInAnyOrder(fields);
    }

    private static List<String> ids(JsonNode page, String idField) {
        var result = new ArrayList<String>();
        for (JsonNode item : page.get("items")) {
            result.add(item.get(idField).asString());
        }
        return result;
    }

    private ResultActions approval(Account actor, long target, String status, String revision) throws Exception {
        return write(actor, APPROVAL, target, json.writeValueAsString(
                Map.of("approvalStatus", status, "reason", REASON, "expectedRevision", revision)));
    }

    private ResultActions verification(Account actor, long target, String revision, Map<String, Object> fields)
            throws Exception {
        var request = new LinkedHashMap<>(fields);
        request.put("reason", REASON);
        request.put("expectedRevision", revision);
        return write(actor, VERIFICATION, target, json.writeValueAsString(request));
    }

    private ResultActions ownerVehiclePatch(Driver driver, long vehicle) throws Exception {
        return write(driver.account(), "/api/v1/drivers/me/vehicles/{id}", vehicle, "{\"passengerCapacity\":5}");
    }

    private ResultActions write(Account actor, String path, Object id, String value) throws Exception {
        return mvc.perform(bearer(patch(path, id), actor.token()).contentType(MediaType.APPLICATION_JSON).content(value));
    }

    private JsonNode problem(ResultActions result, int statusCode, String code) throws Exception {
        return body(result.andExpect(status().is(statusCode))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(jsonPath("$.code").value(code)).andExpect(jsonPath("$.traceId").isString()));
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private ListRequest list(String path) {
        return new ListRequest(bearer(get(path), administrator.token()));
    }

    private static MockHttpServletRequestBuilder bearer(MockHttpServletRequestBuilder request, String token) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private static List<MockHttpServletRequestBuilder> adminRoutes() {
        return List.of(get(DRIVERS), patch(APPROVAL, 1), get(VEHICLES), patch(VERIFICATION, 1));
    }

    private static MockHttpServletRequestBuilder preflight(String path, String method, String origin) {
        return options(path).header(HttpHeaders.ORIGIN, origin)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, method)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization, Content-Type");
    }

    private record Account(long id, String token) {
    }

    private record Driver(long id, Account account) {
    }

    private record Transition(String from, String to) {
    }

    private final class ListRequest {
        private final MockHttpServletRequestBuilder builder;

        private ListRequest(MockHttpServletRequestBuilder builder) {
            this.builder = builder;
        }

        private ListRequest param(String key, String... values) {
            builder.param(key, values);
            return this;
        }

        private ResultActions exec() throws Exception {
            return mvc.perform(builder);
        }
    }
}
