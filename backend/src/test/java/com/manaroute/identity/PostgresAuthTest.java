package com.manaroute.identity;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import com.manaroute.ManaRouteApplication;
import com.manaroute.user.UserAccountRepository;
import com.nimbusds.jose.JWSAlgorithm;
import fixtures.manaroute.JwtTestKeys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.InvalidDataAccessResourceUsageException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static com.manaroute.identity.IdentityController.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.doThrow;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("dev")
@Testcontainers
class PostgresAuthTest {

    private static final String PASSWORD = "Fictional integration password";
    private static final String OTHER_PASSWORD = "Different fictional password";
    private static final AtomicInteger CLIENT_NUMBER = new AtomicInteger();

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17")
            .withDatabaseName("manaroute_auth_test")
            .withUsername("identity_test")
            .withPassword(UUID.randomUUID().toString());

    @Autowired
    private WebApplicationContext web;
    @Autowired
    private ApplicationContext application;
    @Autowired
    private JsonMapper json;
    @Autowired
    private JdbcTemplate jdbc;
    @MockitoSpyBean
    private UserAccountRepository users;
    @Autowired
    private PasswordEncoder passwords;
    @Autowired
    private CurrentAccountAuthentication authentication;
    @Autowired
    private JwtTokens tokens;

    private MockMvc mvc;
    private String ip;

    @DynamicPropertySource
    static void runtimeProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        JwtTestKeys.configure(registry);
    }

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(web).apply(springSecurity()).build();
        ip = "2001:db8::" + CLIENT_NUMBER.incrementAndGet();
    }

    @Test
    void passengerRegistrationSaltsHashesAndReturnsOnlyApprovedFields() throws Exception {
        var response = node(write(PASSENGER_REGISTRATION, passenger(" \tPAssenger.1@Example.TEST\r ", PASSWORD))
                .andExpect(status().isCreated()).andExpect(header().string(HttpHeaders.LOCATION, SELF))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE)));
        assertThat(response.properties().stream().map(Map.Entry::getKey)).containsExactlyInAnyOrder(
                "userId", "fullName", "email", "phone", "role", "active");
        assertThat(response.get("userId").isString()).isTrue();
        assertThat(response.get("email").asString()).isEqualTo("passenger.1@example.test");
        assertThat(response.get("phone").isNull()).isTrue();
        assertThat(response.get("role").asString()).isEqualTo("PASSENGER");
        assertThat(response.get("active").asBoolean()).isTrue();

        register("passenger.2@example.test");
        String first = users.findByEmail("passenger.1@example.test").orElseThrow().getPasswordHash();
        String second = users.findByEmail("passenger.2@example.test").orElseThrow().getPasswordHash();
        assertThat(!first.equals(second) && !first.equals(PASSWORD)
                && passwords.matches(PASSWORD, first) && passwords.matches(PASSWORD, second)).isTrue();
    }

    @Test
    void driverRegistrationReturnsPendingStatesAndCanLogin() throws Exception {
        var response = node(write(DRIVER_REGISTRATION, driver("driver@example.test", " \tap-01-demo\r "))
                .andExpect(status().isCreated()).andExpect(header().string(HttpHeaders.LOCATION, SELF))
                .andExpect(jsonPath("$.user.role").value("DRIVER"))
                .andExpect(jsonPath("$.user.active").value(true))
                .andExpect(jsonPath("$.driver.approvalStatus").value("PENDING"))
                .andExpect(jsonPath("$.driver.available").value(false))
                .andExpect(jsonPath("$.vehicle.registrationNumber").value("AP-01-DEMO"))
                .andExpect(jsonPath("$.vehicle.passengerCapacity").value(3))
                .andExpect(jsonPath("$.vehicle.verificationStatus").value("PENDING"))
                .andExpect(jsonPath("$.vehicle.active").value(true)));
        var user = response.get("user");
        var driver = response.get("driver");
        var vehicle = response.get("vehicle");
        assertThat(driver.get("approvedAt").isNull()).isTrue();
        assertThat(List.of(user.get("userId"), driver.get("driverId"), driver.get("userId"),
                vehicle.get("vehicleId"), vehicle.get("driverId"))).allMatch(JsonNode::isString);
        assertThat(driver.get("userId")).isEqualTo(user.get("userId"));
        assertThat(vehicle.get("driverId")).isEqualTo(driver.get("driverId"));
        assertThat(vehicle.has("vehicleType")).isFalse();
        assertThat(jdbc.queryForObject("SELECT vehicle_type FROM vehicles WHERE registration_number = ?",
                String.class, "AP-01-DEMO")).isEqualTo("AUTO");
        assertThat(login("DRIVER@EXAMPLE.TEST", PASSWORD).get("role").asString()).isEqualTo("DRIVER");
    }

    @Test
    void mapsNormalizedDuplicatesAndRollsBackTheCompleteDriverRegistration() throws Exception {
        register("duplicate@example.test");
        problem(write(PASSENGER_REGISTRATION, passenger(" DUPLICATE@example.test ", PASSWORD)),
                409, "EMAIL_ALREADY_EXISTS");
        write(DRIVER_REGISTRATION, driver("vehicle-owner@example.test", "MR-DUPLICATE"))
                .andExpect(status().isCreated());
        Long before = jdbc.queryForObject("SELECT count(*) FROM driver_profiles", Long.class);
        var failure = problem(write(DRIVER_REGISTRATION, driver("rolled-back@example.test", " mr-duplicate ")),
                409, "VEHICLE_ALREADY_EXISTS");
        assertThat(failure.toString()).doesNotContain("MR-DUPLICATE", "rolled-back", PASSWORD, "uq_vehicles");
        assertThat(users.findByEmail("rolled-back@example.test")).isEmpty();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM driver_profiles", Long.class)).isEqualTo(before);
    }

    @Test
    void concurrentDuplicateRegistrationHasOnlyOneWinner() throws Exception {
        var results = concurrently(() -> write(PASSENGER_REGISTRATION,
                        passenger(" Race@Example.TEST ", PASSWORD)).andReturn().getResponse().getStatus(),
                () -> write(PASSENGER_REGISTRATION,
                        passenger("race@example.test", PASSWORD)).andReturn().getResponse().getStatus());
        assertThat(results).containsExactlyInAnyOrder(201, 409);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE email = ?", Integer.class,
                "race@example.test")).isEqualTo(1);
    }

    @Test
    void rejectsMalformedOversizedCoercedDuplicateAndUnknownWriteFields() throws Exception {
        for (String body : List.of("{", "{\"role\":\"ADMIN\"}", "{\"active\":true}", "{\"id\":2}",
                "{\"passwordHash\":\"fictional\"}", "{\"fullName\":4}", "{\"phone\":false}",
                "{\"email\":\"one\",\"email\":\"two\"}", "{} {}", "[]", "null")) {
            write(PASSENGER_REGISTRATION, body, nextIp()).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        }
        var invalidDriver = driver("bad-driver@example.test", "MR-INVALID");
        for (Object capacity : List.of("3", 3.5, 0, -1, true)) {
            invalidDriver.put("vehicle", Map.of("registrationNumber", "MR-INVALID", "passengerCapacity", capacity));
            problem(write(DRIVER_REGISTRATION, invalidDriver, nextIp()), 400, "VALIDATION_FAILED");
        }
        invalidDriver.put("vehicle", Map.of("registrationNumber", "MR-INVALID", "passengerCapacity", 3,
                "verificationStatus", "VERIFIED"));
        problem(write(DRIVER_REGISTRATION, invalidDriver), 400, "VALIDATION_FAILED");
        String paddedBody = " ".repeat(8192) + "{}";
        problem(write(PASSENGER_REGISTRATION, paddedBody), 400, "VALIDATION_FAILED");
        problem(mvc.perform(post(PASSENGER_REGISTRATION).with(request -> {
            request.setRemoteAddr(nextIp());
            request.removeHeader(HttpHeaders.CONTENT_LENGTH);
            return request;
        }).contentType(MediaType.APPLICATION_JSON).content(paddedBody)), 400, "VALIDATION_FAILED");
        assertThat(users.findByEmail("bad-driver@example.test")).isEmpty();
    }

    @Test
    void enforcesInputLimitsAndCountsExactUnmodifiedUtf8PasswordBytes() throws Exception {
        String exact = "😀".repeat(17) + " ab ";
        write(PASSENGER_REGISTRATION, passenger("utf-ok@example.test", exact)).andExpect(status().isCreated());
        assertThat(login("utf-ok@example.test", exact).get("role").asString()).isEqualTo("PASSENGER");
        problem(write(LOGIN, Map.of("email", "utf-ok@example.test", "password", exact.strip())),
                401, "INVALID_CREDENTIALS");

        int index = 0;
        for (String password : List.of("😀".repeat(18) + "x", "😀".repeat(7), "x".repeat(73))) {
            String email = "utf-invalid" + index++ + "@example.test";
            problem(write(PASSENGER_REGISTRATION, passenger(email, password)), 400, "VALIDATION_FAILED");
            problem(write(LOGIN, Map.of("email", "utf-ok@example.test", "password", password)),
                    400, "VALIDATION_FAILED");
        }
        problem(write(LOGIN, "{\"email\":\"utf-ok@example.test\",\"password\":\"fictional\\ud800password\"}"),
                400, "VALIDATION_FAILED");

        var invalid = passenger("limits@example.test", PASSWORD);
        invalid.put("phone", "x".repeat(33));
        problem(write(PASSENGER_REGISTRATION, invalid), 400, "VALIDATION_FAILED");
        invalid.put("phone", null);
        invalid.put("fullName", "x".repeat(101));
        problem(write(PASSENGER_REGISTRATION, invalid), 400, "VALIDATION_FAILED");
        invalid.put("fullName", "");
        problem(write(PASSENGER_REGISTRATION, invalid), 400, "VALIDATION_FAILED");
        invalid.put("email", "invalid-email");
        problem(write(PASSENGER_REGISTRATION, invalid), 400, "VALIDATION_FAILED");
        problem(write(DRIVER_REGISTRATION, driver("limits-driver@example.test", "X".repeat(33))),
                400, "VALIDATION_FAILED");
    }

    @Test
    void validLoginAndGenericFailureResponsesHaveNoSessionOrCredentialDisclosure() throws Exception {
        var registered = register("login-valid@example.test");
        register("login-inactive@example.test");
        jdbc.update("UPDATE users SET is_active = false WHERE email = ?", "login-inactive@example.test");

        var login = login(" LOGIN-VALID@example.test ", PASSWORD);
        assertThat(login.properties().stream().map(Map.Entry::getKey)).containsExactlyInAnyOrder(
                "accessToken", "tokenType", "expiresInSeconds", "userId", "fullName", "role");
        assertThat(login.get("userId")).isEqualTo(registered.get("userId"));
        assertThat(login.get("tokenType").asString()).isEqualTo("Bearer");
        assertThat(login.get("expiresInSeconds").asInt()).isEqualTo(1800);
        assertThat(login.get("role").asString()).isEqualTo("PASSENGER");

        var errors = new ArrayList<JsonNode>();
        for (var input : Map.of("login-valid@example.test", OTHER_PASSWORD, "login-unknown@example.test", PASSWORD,
                "login-inactive@example.test", PASSWORD).entrySet()) {
            errors.add(problem(write(LOGIN, Map.of("email", input.getKey(), "password", input.getValue())),
                    401, "INVALID_CREDENTIALS"));
        }
        assertThat(errors).extracting(error -> error.get("detail").asString()).containsOnly(
                "The email or password is incorrect.");
        assertThat(errors.toString()).doesNotContain(PASSWORD, OTHER_PASSWORD, "example.test", "accessToken");
    }

    @Test
    void protectedProfileUsesOnlyTheCurrentAccountAndSupportsPartialChanges() throws Exception {
        var owner = register("profile-owner@example.test");
        var other = register("profile-other@example.test");
        String accessToken = login("profile-owner@example.test", PASSWORD).get("accessToken").asString();

        mvc.perform(bearer(get(SELF).param("userId", other.get("userId").asString()), accessToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.userId").value(owner.get("userId").asString()))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
        mvc.perform(bearer(patch(SELF), accessToken).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Edited name\",\"phone\":\"+0000000\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.fullName").value("Edited name"))
                .andExpect(jsonPath("$.phone").value("+0000000"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")));
        var patched = node(mvc.perform(bearer(patch(SELF), accessToken).contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":null}")).andExpect(status().isOk()));
        assertThat(patched.get("phone").isNull()).isTrue();
        assertThat(patched.get("fullName").asString()).isEqualTo("Edited name");
        assertThat(users.findByEmail("profile-owner@example.test").orElseThrow().getPhone()).isNull();
        assertThat(users.findByEmail("profile-other@example.test").orElseThrow().getFullName()).isEqualTo("Test Rider");

        for (String patch : List.of("{}", "{\"fullName\":null}", "{\"role\":\"ADMIN\"}", "{\"active\":false}",
                "{\"email\":\"change@example.test\"}", "{\"password\":\"different\"}", "{\"passwordHash\":true}",
                "{\"userId\":\"" + other.get("userId").asString() + "\"}")) {
            problem(mvc.perform(bearer(patch(SELF), accessToken).contentType(MediaType.APPLICATION_JSON)
                    .content(patch)), 400, "VALIDATION_FAILED");
        }
    }

    @Test
    void checksCurrentRoleDeactivationAndAccountExistenceOnProtectedRequests() throws Exception {
        var registered = register("current-state@example.test");
        String userId = registered.get("userId").asString();
        String accessToken = login("current-state@example.test", PASSWORD).get("accessToken").asString();
        jdbc.update("UPDATE users SET role = 'DRIVER' WHERE id = ?", Long.valueOf(userId));
        mvc.perform(bearer(get(SELF), accessToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("DRIVER"));
        assertThat(authentication.convert(tokens.decoder().decode(accessToken)).getAuthorities())
                .extracting(authority -> authority.getAuthority()).containsExactly("ROLE_DRIVER");

        jdbc.update("UPDATE users SET is_active = false WHERE id = ?", Long.valueOf(userId));
        problem(mvc.perform(bearer(get(SELF), accessToken)), 401, "INVALID_TOKEN");
        jdbc.update("DELETE FROM users WHERE id = ?", Long.valueOf(userId));
        problem(mvc.perform(bearer(get(SELF), accessToken)), 401, "INVALID_TOKEN");
    }

    @Test
    void bearerFailuresAreSanitizedAndUnapprovedOperationsRemainForbidden() throws Exception {
        problem(mvc.perform(get(SELF)).andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer")),
                401, "AUTH_REQUIRED");
        problem(mvc.perform(get(SELF).param("access_token", "ignored-query-secret")), 401, "AUTH_REQUIRED");
        var invalid = problem(mvc.perform(bearer(get(SELF), "malformed-token-value").header("X-Trace-Id", "untrusted")),
                401, "INVALID_TOKEN");
        assertThat(invalid.toString()).doesNotContain("malformed-token-value", "untrusted");
        problem(mvc.perform(get(SELF).header(HttpHeaders.AUTHORIZATION, "Bearer token with spaces")),
                401, "INVALID_TOKEN");
        var claims = JwtTokensTest.claims();
        claims.put("iat", Instant.now().getEpochSecond() - 100);
        claims.put("exp", Instant.now().getEpochSecond() - 1);
        String expired = JwtTokensTest.sign(JwtTestKeys.ACTIVE_KEY_ID, JwtTestKeys.ACTIVE_KEY,
                JWSAlgorithm.HS256, claims);
        problem(mvc.perform(bearer(get(SELF), expired)), 401, "TOKEN_EXPIRED");

        for (String route : List.of("/actuator/env", "/actuator/health/liveness", "/api/v1/auth/refresh",
                "/api/v1/drivers/me/dashboard", "/api/v1/admin/locations")) {
            problem(mvc.perform(get(route)), 403, "ACCESS_DENIED");
        }
        problem(mvc.perform(post("/api/v1/auth/register/admin")), 403, "ACCESS_DENIED");
        problem(mvc.perform(post(SELF)), 403, "ACCESS_DENIED");
        mvc.perform(get("/api/v1/locations")).andExpect(status().isOk());
        mvc.perform(get("/actuator/health")).andExpect(status().isOk())
                .andExpect(content().json("{\"status\":\"UP\"}"));
    }

    @Test
    void protectedRequestFailsClosedWithASanitizedProblemWhenAccountLookupIsUnavailable() throws Exception {
        String email = "lookup-unavailable@example.test";
        Long userId = Long.valueOf(register(email).get("userId").asString());
        String token = login(email, PASSWORD).get("accessToken").asString();
        doThrow(new DataAccessResourceFailureException("fixture-only-database-detail")).when(users).findById(userId);

        var unavailable = problem(mvc.perform(bearer(get(SELF), token)), 503, "TEMPORARILY_UNAVAILABLE");
        assertThat(unavailable.toString()).doesNotContain("fixture-only-database-detail");
    }

    @Test
    void profilePatchReturnsUnavailableWhenItsTransactionCannotStart() throws Exception {
        String email = "patch-transaction-unavailable@example.test";
        Long userId = Long.valueOf(register(email).get("userId").asString());
        String token = login(email, PASSWORD).get("accessToken").asString();
        doThrow(new CannotCreateTransactionException("fixture-only transaction data",
                new DataAccessResourceFailureException("fixture-only jdbc:postgresql://fixture.invalid")))
                .when(users).findByIdForUpdate(userId);

        var denied = problem(mvc.perform(bearer(patch(SELF), token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"fullName\":\"Discard this update\"}")),
                503, "TEMPORARILY_UNAVAILABLE");
        assertThat(denied.toString()).doesNotContain("fixture-only", "jdbc:postgresql", "Discard this update");
    }

    @Test
    void unexpectedPersistenceFailureDuringBearerLookupRemainsAnInternalError() throws Exception {
        String email = "lookup-failed@example.test";
        Long userId = Long.valueOf(register(email).get("userId").asString());
        String token = login(email, PASSWORD).get("accessToken").asString();
        doThrow(new InvalidDataAccessResourceUsageException("fixture-only unexpected SQL failure"))
                .when(users).findById(userId);

        var denied = problem(mvc.perform(bearer(get(SELF), token)), 500, "INTERNAL_ERROR");
        assertThat(denied.toString()).doesNotContain("fixture-only");
    }

    @Test
    void identityProblemsPreserveCorsAndBearerHeadersWithNoStore() throws Exception {
        String origin = "http://localhost:4200";
        problem(mvc.perform(client(post(PASSENGER_REGISTRATION), ip).header(HttpHeaders.ORIGIN, origin)
                        .contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, origin)),
                400, "VALIDATION_FAILED");

        problem(mvc.perform(client(post(LOGIN), ip).header(HttpHeaders.ORIGIN, origin)
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(
                                Map.of("email", "missing-cache-check@example.test", "password", PASSWORD))))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, origin)),
                401, "INVALID_CREDENTIALS");

        problem(mvc.perform(bearer(get(SELF), "malformed-fixture-bearer").header(HttpHeaders.ORIGIN, origin))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, origin))
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer error=\"invalid_token\"")),
                401, "INVALID_TOKEN");
    }

    @Test
    void corsAllowsOnlyConfiguredOriginsAndImplementedMethodsWithoutCredentials() throws Exception {
        String origin = "http://localhost:4200";
        mvc.perform(options(SELF).header(HttpHeaders.ORIGIN, origin)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "PATCH")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization,Content-Type,Idempotency-Key"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, origin))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS, "GET,PATCH"))
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS));
        mvc.perform(get(SELF).header(HttpHeaders.ORIGIN, origin)).andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, "Location, Retry-After"));
        for (var request : List.of(options(SELF).header(HttpHeaders.ORIGIN, "https://unapproved.example.test")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "PATCH"),
                options(SELF).header(HttpHeaders.ORIGIN, origin).header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "DELETE"),
                options("/api/v1/admin/users").header(HttpHeaders.ORIGIN, origin)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))) {
            problem(mvc.perform(request).andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)),
                    403, "ACCESS_DENIED");
        }
    }

    @Test
    void loginAndRegistrationThrottleConnectionIpDespiteSpoofedForwardingHeaders() throws Exception {
        String origin = "http://localhost:4200";
        for (var entry : Map.of(LOGIN, 30, PASSENGER_REGISTRATION, 10).entrySet()) {
            for (int i = 0; i <= entry.getValue(); i++) {
                var result = mvc.perform(client(post(entry.getKey()), ip)
                        .header("X-Forwarded-For", "192.0.2." + i)
                        .header("Forwarded", "for=198.51.100." + i)
                        .header(HttpHeaders.ORIGIN, origin)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"));
                if (i == entry.getValue()) {
                    problem(result.andExpect(header().string(HttpHeaders.RETRY_AFTER,
                                    org.hamcrest.Matchers.matchesPattern("[1-9][0-9]*")))
                                    .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, origin)),
                            429, "RATE_LIMIT_EXCEEDED");
                } else {
                    result.andExpect(status().isBadRequest());
                }
            }
        }
    }

    @Test
    void normalizedAccountThrottlesAcrossIpsAndBothRegistrationEndpoints() throws Exception {
        for (int i = 0; i < 10; i++) {
            problem(write(LOGIN, Map.of("email", "throttle@example.test", "password", "short"), nextIp()),
                    400, "VALIDATION_FAILED");
        }
        problem(write(LOGIN, Map.of("email", " THROTTLE@EXAMPLE.TEST ", "password", PASSWORD), nextIp())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER)), 429, "RATE_LIMIT_EXCEEDED");

        for (int i = 0; i < 3; i++) {
            problem(write(PASSENGER_REGISTRATION, Map.of("email", "limited-reg@example.test"), nextIp()),
                    400, "VALIDATION_FAILED");
        }
        problem(write(DRIVER_REGISTRATION, driver(" LIMITED-REG@EXAMPLE.TEST ", "MR-QUOTA"), nextIp())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER)), 429, "RATE_LIMIT_EXCEEDED");
    }

    @Test
    void bootstrapIsOperatorOnlyProtectsExistingAccountsAndSerializesFirstAdminCreation() throws Exception {
        assertThat(application.getBeansOfType(AdminProvisioningService.class)).isEmpty();
        register("bootstrap-passenger@example.test");
        write(DRIVER_REGISTRATION, driver("bootstrap-driver@example.test", "MR-BOOTSTRAP-DRIVER"))
                .andExpect(status().isCreated());

        var runtime = new ArrayList<>(JwtTestKeys.ARGUMENTS);
        runtime.addAll(List.of("--spring.datasource.url=" + postgres.getJdbcUrl(),
                "--spring.datasource.username=" + postgres.getUsername(),
                "--spring.datasource.password=" + postgres.getPassword()));
        try (var operator = new SpringApplicationBuilder(ManaRouteApplication.class, AdminProvisioningService.class)
                .web(WebApplicationType.NONE).run(runtime.toArray(String[]::new))) {
            var bootstrap = operator.getBean(AdminProvisioningService.class);
            for (String identity : Set.of("bootstrap-passenger@example.test", "bootstrap-driver@example.test")) {
                assertThatThrownBy(() -> bootstrap.provision(identity, PASSWORD))
                        .isInstanceOf(AdminProvisioningService.ProvisioningRefused.class);
            }

            var results = concurrently(() -> tryProvision(bootstrap, "admin-one@example.test"),
                    () -> tryProvision(bootstrap, "admin-two@example.test"));
            assertThat(results).containsExactlyInAnyOrder(true, false);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE role = 'ADMIN'", Integer.class))
                    .isEqualTo(1);
            String winner = jdbc.queryForObject("SELECT email FROM users WHERE role = 'ADMIN'", String.class);
            String hash = users.findByEmail(winner).orElseThrow().getPasswordHash();
            assertThat(bootstrap.provision(" " + winner.toUpperCase(java.util.Locale.ROOT) + " ", OTHER_PASSWORD)
                    .created()).isFalse();
            assertThat(hash.equals(users.findByEmail(winner).orElseThrow().getPasswordHash())).isTrue();
            assertThatThrownBy(() -> bootstrap.provision("second-admin@example.test", PASSWORD))
                    .isInstanceOf(AdminProvisioningService.ProvisioningRefused.class);
            assertThat(login(winner, PASSWORD).get("role").asString()).isEqualTo("ADMIN");
            problem(write(LOGIN, Map.of("email", winner, "password", OTHER_PASSWORD)), 401, "INVALID_CREDENTIALS");
        }
    }

    private boolean tryProvision(AdminProvisioningService bootstrap, String email) {
        try {
            return bootstrap.provision(email, PASSWORD).created();
        } catch (AdminProvisioningService.ProvisioningRefused exception) {
            return false;
        }
    }

    private <T> List<T> concurrently(Callable<T> first, Callable<T> second) throws Exception {
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var firstResult = executor.submit(() -> awaitAndRun(ready, start, first));
            var secondResult = executor.submit(() -> awaitAndRun(ready, start, second));
            boolean bothReady = ready.await(5, TimeUnit.SECONDS);
            start.countDown();
            assertThat(bothReady).isTrue();
            return List.of(firstResult.get(10, TimeUnit.SECONDS), secondResult.get(10, TimeUnit.SECONDS));
        }
    }

    private <T> T awaitAndRun(CountDownLatch ready, CountDownLatch start, Callable<T> operation) throws Exception {
        ready.countDown();
        start.await();
        return operation.call();
    }

    private JsonNode register(String email) throws Exception {
        return node(write(PASSENGER_REGISTRATION, passenger(email, PASSWORD)).andExpect(status().isCreated()));
    }

    private JsonNode login(String email, String password) throws Exception {
        return node(write(LOGIN, Map.of("email", email, "password", password))
                .andExpect(status().isOk()).andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE)));
    }

    private static Map<String, Object> passenger(String email, String password) {
        return new java.util.HashMap<>(Map.of("email", email, "password", password, "fullName", "Test Rider"));
    }

    private static Map<String, Object> driver(String email, String registrationNumber) {
        var payload = passenger(email, PASSWORD);
        payload.put("vehicle", Map.of("registrationNumber", registrationNumber, "passengerCapacity", 3));
        return payload;
    }

    private ResultActions write(String path, Object body) throws Exception {
        return write(path, body, ip);
    }

    private ResultActions write(String path, Object body, String remoteAddress) throws Exception {
        String payload = body instanceof String raw ? raw : json.writeValueAsString(body);
        return mvc.perform(client(post(path), remoteAddress).contentType(MediaType.APPLICATION_JSON).content(payload));
    }

    private static String nextIp() {
        return "2001:db8::" + CLIENT_NUMBER.incrementAndGet();
    }

    private static MockHttpServletRequestBuilder client(MockHttpServletRequestBuilder builder, String remoteAddress) {
        return builder.with(request -> {
            request.setRemoteAddr(remoteAddress);
            return request;
        });
    }

    private static MockHttpServletRequestBuilder bearer(MockHttpServletRequestBuilder request, String token) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private JsonNode node(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private JsonNode problem(ResultActions result, int statusCode, String code) throws Exception {
        return node(result.andExpect(status().is(statusCode))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andExpect(jsonPath("$.instance").isNotEmpty()));
    }
}
