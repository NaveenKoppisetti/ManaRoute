package com.manaroute.identity;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import javax.sql.DataSource;

import com.manaroute.user.UserAccountRepository;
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

import static com.manaroute.location.LocationCatalogController.ADMIN_LOCATION;
import static com.manaroute.location.LocationCatalogController.ADMIN_LOCATIONS;
import static com.manaroute.location.LocationCatalogController.LOCATION;
import static com.manaroute.location.LocationCatalogController.LOCATIONS;
import static com.manaroute.route.RouteCatalogController.ADMIN_ROUTES;
import static com.manaroute.route.RouteCatalogController.RETIRE;
import static com.manaroute.route.RouteCatalogController.ROUTE;
import static com.manaroute.route.RouteCatalogController.ROUTES;
import static com.manaroute.route.RouteCatalogController.VERSIONS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("dev")
@Testcontainers
class PostgresCatalogApiTest {

    private static final String ORIGIN = "http://localhost:4200";
    private static final AtomicInteger ACCOUNTS = new AtomicInteger();

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17")
            .withDatabaseName("manaroute_catalog_api_test")
            .withUsername("catalog_api_test")
            .withPassword(UUID.randomUUID().toString());

    @Autowired private WebApplicationContext web;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private DataSource dataSource;
    @Autowired private JsonMapper json;
    @Autowired private JwtTokens tokens;
    @Autowired private UserAccountRepository users;

    private MockMvc mvc;
    private Account admin;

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
        jdbc.execute("TRUNCATE route_stops, routes, locations, audit_logs, vehicles, driver_profiles, users RESTART IDENTITY");
        admin = account("ADMIN");
    }

    @Test
    void creationCanonicalizesCodesAndAuditsThePersistedLocationWithUnicodeAndDemo() throws Exception {
        var response = write(post(ADMIN_LOCATIONS), """
                {"locationCode":" Demo-Uni ","name":"Fictional గ్రామం","nameTelugu":"తెలుగు",
                 "district":"Fictional District","locationType":"VILLAGE","latitude":16.123456,
                 "longitude":82.300000,"demo":true}
                """).andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, LOCATIONS + "/1"))
                .andExpect(jsonPath("$.locationId").value("1"))
                .andExpect(jsonPath("$.locationCode").value("DEMO-UNI"))
                .andExpect(jsonPath("$.nameTelugu").value("తెలుగు"))
                .andExpect(jsonPath("$.coordinates.latitude").value(16.123456))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.demo").value(true));
        assertThat(read(response).get("name").asString()).isEqualTo("Fictional గ్రామం");
        var audit = event("LOCATION_CREATED", "LOCATION", 1);
        assertThat(audit.get("before").isNull()).isTrue();
        assertThat(audit.get("after").get("locationId").asString()).isEqualTo("1");
        assertThat(audit.get("reasonSource").asString()).isEqualTo("SERVER");
        assertThat(audit.get("cause").asString()).isEqualTo("LOCATION_REGISTERED");
        assertThat(audit.has("reason")).isFalse();
        problem(write(post(ADMIN_LOCATIONS), locationBody("demo-uni", "Fictional duplicate")), 409,
                "LOCATION_ALREADY_EXISTS");
        assertThat(auditCount()).isOne();
    }

    @Test
    void patchDistinguishesNullOmissionAndTrueNoOpsAndRequiresReasonsForActivity() throws Exception {
        String id = createLocation("DEMO-PATCH", "Fictional Patch");
        problem(patchLocation(id, "{\"active\":false}"), 400, "VALIDATION_FAILED");
        problem(patchLocation(id, "{\"reason\":\"No fields\"}"), 400, "VALIDATION_FAILED");
        for (String invalid : List.of("{}", "{\"locationCode\":\"OTHER\"}", "{\"demo\":false}",
                "{\"locationId\":\"1\"}", "{\"createdAt\":null}", "{\"name\":null}", "{\"active\":null}",
                "{\"latitude\":null}", "{\"latitude\":16,\"longitude\":null}", "{\"district\":\" \"}")) {
            problem(patchLocation(id, invalid), 400, "VALIDATION_FAILED");
        }
        assertThat(auditCount()).isOne();

        patchLocation(id, """
                {"nameTelugu":"తెలుగు","latitude":16.12,"longitude":82.30,"locationType":"JUNCTION"}
                """).andExpect(status().isOk()).andExpect(jsonPath("$.locationType").value("JUNCTION"));
        var stable = patchLocation(id, "{\"latitude\":16.120000,\"longitude\":82.300000,\"active\":true}");
        stable.andExpect(status().isOk());
        assertThat(auditCount()).isEqualTo(2);

        var cleared = read(patchLocation(id, "{\"nameTelugu\":null,\"latitude\":null,\"longitude\":null}")
                .andExpect(status().isOk()));
        assertThat(cleared.get("nameTelugu").isNull()).isTrue();
        assertThat(cleared.get("coordinates").isNull()).isTrue();
        var correction = event("LOCATION_UPDATED", "LOCATION", Long.parseLong(id));
        assertThat(correction.get("reasonSource").asString()).isEqualTo("SERVER");
        assertThat(correction.get("after").get("latitude").isNull()).isTrue();

        patchLocation(id, "{\"active\":false,\"reason\":\"Fictional closure\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        var closed = event("LOCATION_UPDATED", "LOCATION", Long.parseLong(id));
        assertThat(closed.get("reasonSource").asString()).isEqualTo("OPERATOR");
        assertThat(closed.get("reason").asString()).isEqualTo("Fictional closure");
        assertThat(closed.has("cause")).isFalse();
        patchLocation(id, "{\"active\":false}").andExpect(status().isOk());
        assertThat(auditCount()).isEqualTo(4);
        patchLocation(id, "{\"active\":true,\"reason\":\"Fictional reopening\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true));
        assertThat(auditCount()).isEqualTo(5);
    }

    @Test
    void historicalStopsFreezeCoordinatesAndRetainLocationMetadataAndVisibility() throws Exception {
        String a = createLocation("DEMO-A", "Fictional A");
        String b = createLocation("DEMO-B", "Fictional B");
        patchLocation(b, "{\"latitude\":16.1,\"longitude\":82.2}").andExpect(status().isOk());
        String c = createLocation("DEMO-C", "Fictional C");
        String first = createRoute("DEMO-ABC", a, b, c);
        String current = read(write(post(VERSIONS, first), versionBody(a, c)).andExpect(status().isCreated()))
                .get("routeId").asString();

        problem(patchLocation(a, "{\"latitude\":16.1,\"longitude\":82.2}"), 409, "LOCATION_GEOMETRY_CONFLICT");
        problem(patchLocation(b, "{\"latitude\":null,\"longitude\":null}"), 409, "LOCATION_GEOMETRY_CONFLICT");
        problem(patchLocation(b, "{\"latitude\":16.2,\"longitude\":82.2}"), 409, "LOCATION_GEOMETRY_CONFLICT");
        long audits = auditCount();
        patchLocation(b, "{\"latitude\":16.100000,\"longitude\":82.200000}").andExpect(status().isOk());
        assertThat(auditCount()).isEqualTo(audits);
        patchLocation(b, "{\"name\":\"Fictional B corrected\",\"active\":false,\"reason\":\"Fixture closure\"}")
                .andExpect(status().isOk());
        mvc.perform(bearer(get(ROUTE, first), admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.stops[1].name").value("Fictional B corrected"))
                .andExpect(jsonPath("$.stops[1].locationId").value(b));
        mvc.perform(get(ROUTE, current)).andExpect(status().isOk());
        problem(write(post(VERSIONS, current), versionBody(a, b, c)), 409, "LOCATION_INACTIVE");

        patchLocation(a, "{\"active\":false,\"reason\":\"Fixture closure\"}").andExpect(status().isOk());
        mvc.perform(get(ROUTE, current)).andExpect(status().isOk()).andExpect(jsonPath("$.stops[0].locationId").value(a));
        problem(mvc.perform(get(LOCATION, a)), 404, "RESOURCE_NOT_FOUND");
    }

    @Test
    void catalogsEnforceVisibilityAndLiteralSearchWithStablePagination() throws Exception {
        String a = createLocation("DEMO-A", "Fictional 100%_ Market");
        String b = createLocation("DEMO-B", "Fictional 100XY Market");
        String c = createLocation("DEMO-C", "Fictional C");
        patchLocation(c, "{\"active\":false,\"reason\":\"Fixture closure\"}").andExpect(status().isOk());

        mvc.perform(get(LOCATIONS).param("size", "1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].locationId").value(a))
                .andExpect(jsonPath("$.page").value(0)).andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalElements").value(2)).andExpect(jsonPath("$.totalPages").value(2));
        mvc.perform(get(LOCATIONS).param("size", "1").param("page", "1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].locationId").value(b));
        mvc.perform(get(LOCATIONS).param("search", "100%_ mArKeT")).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].locationId").value(a))
                .andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get(LOCATIONS).param("search", "demo-b")).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].locationId").value(b)).andExpect(jsonPath("$.size").value(20));

        for (String flag : List.of("true", "false")) {
            problem(mvc.perform(get(LOCATIONS).param("includeInactive", flag)), 403, "ACCESS_DENIED");
            problem(mvc.perform(get(ROUTES).param("includeInactive", flag)), 403, "ACCESS_DENIED");
        }
        mvc.perform(bearer(get(LOCATIONS).param("includeInactive", "true"), admin)).andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(jsonPath("$.totalElements").value(3));
        mvc.perform(bearer(get(LOCATIONS).param("includeInactive", "false"), admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
        mvc.perform(bearer(get(LOCATION, c), admin)).andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        var concealed = problem(mvc.perform(get(LOCATION, c)), 404, "RESOURCE_NOT_FOUND");
        var missing = problem(mvc.perform(get(LOCATION, "9223372036854775807")), 404, "RESOURCE_NOT_FOUND");
        assertThat(concealed.get("detail")).isEqualTo(missing.get("detail"));

        for (var request : List.of(get(LOCATIONS).param("search", " ").param("size", "20"),
                get(LOCATIONS).param("search", "x".repeat(121)), get(LOCATIONS).param("unknown", "a"),
                get(LOCATIONS).param("page", "0", "1"), get(LOCATIONS).param("size", "101"),
                get(LOCATIONS).param("page", "2147483647"), get(LOCATION, a).param("search", "x"),
                get(LOCATIONS).param("includeInactive", "True"), get(LOCATIONS).param("includeInactive", "true", "false"))) {
            problem(mvc.perform(bearer(request, admin)), 400, "VALIDATION_FAILED");
        }
    }

    @Test
    void validatesCompleteStopDefinitionsBeforeWritingAnyRouteOrAudit() throws Exception {
        String a = createLocation("DEMO-A", "Fictional A");
        String b = createLocation("DEMO-B", "Fictional B");
        String c = createLocation("DEMO-C", "Fictional C");
        List<List<Map<String, Object>>> invalid = List.of(
                List.of(stop(a, 0, 0)),
                List.of(stop(a, 0, 0), stop(b, 2, 8)),
                List.of(stop(a, 0, 0), stop(b, 0, 8)),
                List.of(stop(a, 1, 8), stop(b, 0, 0)),
                List.of(stop(a, 0, 0), stop(a, 1, 8)),
                List.of(stop(a, 0, 1), stop(b, 1, 8)),
                List.of(stop(a, 0, 0), stop(b, 1, -1)),
                List.of(stop(a, 0, 0), stop(b, 1, 0)),
                List.of(stop(a, 0, 0), stop(b, 1, 10), stop(c, 2, 9)),
                List.of(distance(a, 0, 0, 1), stop(b, 1, 5)),
                List.of(stop(a, 0, 0), distance(b, 1, 5, -1)),
                List.of(stop(a, 0, 0), distance(b, 1, 5, 1.2345)),
                List.of(stop(a, 0, 0), distance(b, 1, 5, 2), stop(c, 2, 10),
                        distance("9223372036854775807", 3, 14, 1)));
        for (var stops : invalid) {
            problem(write(post(ADMIN_ROUTES), definition("DEMO-INVALID", stops, null, null, "DIRECT")),
                    400, "INVALID_STOP_SEQUENCE");
        }
        var distances = List.of(stop(a, 0, 0), distance(b, 1, 5, 2), stop(c, 2, 10));
        problem(write(post(ADMIN_ROUTES), definition("DEMO-INVALID", distances, 1, 10, "DIRECT")), 400,
                "VALIDATION_FAILED");
        problem(write(post(ADMIN_ROUTES), definition("DEMO-INVALID", distances, 2, 9, "DIRECT")), 400,
                "VALIDATION_FAILED");
        problem(write(post(ADMIN_ROUTES), definition("DEMO-INVALID", distances, 0, 10, "DIRECT")), 400,
                "VALIDATION_FAILED");
        problem(write(post(ADMIN_ROUTES), definition("DEMO-INVALID", distances, 2, 10, "UNKNOWN")), 400,
                "VALIDATION_FAILED");
        problem(write(post(ADMIN_ROUTES), routeBody("DEMO-MISSING", a, "9223372036854775807")), 404,
                "RESOURCE_NOT_FOUND");
        assertThat(count("routes")).isZero();
        assertThat(count("route_stops")).isZero();
        assertThat(auditCount()).isEqualTo(3);
        write(post(ADMIN_ROUTES), definition("DEMO-VALID", distances, 2, 10, "DIRECT"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.routeType").value("DIRECT"))
                .andExpect(jsonPath("$.stops.length()").value(3));
    }

    @Test
    void acceptsFiftyStopsAndRejectsFiftyOne() throws Exception {
        var locations = jdbc.queryForList("""
                INSERT INTO locations (location_code, name, district, location_type)
                SELECT 'DEMO-LIMIT-' || n, 'Fictional location ' || n, 'Fictional', 'JUNCTION'
                FROM generate_series(1,51) AS n RETURNING id
                """, Long.class);
        var stops = new java.util.ArrayList<Map<String, Object>>();
        for (int i = 0; i < locations.size(); i++) {
            stops.add(stop(locations.get(i).toString(), i, i));
        }
        problem(write(post(ADMIN_ROUTES), definition("DEMO-51", stops, null, null, "VIA_VILLAGES")),
                400, "INVALID_STOP_SEQUENCE");
        write(post(ADMIN_ROUTES), definition("DEMO-50", stops.subList(0, 50), null, null, "VIA_VILLAGES"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.stops[49].sequence").value(49));
        assertThat(count("route_stops")).isEqualTo(50);
    }

    @Test
    void versionsRetainHistoricalIdsFixedTerminalsAndExactRetirement() throws Exception {
        String a = createLocation("DEMO-A", "Fictional A");
        String b = createLocation("DEMO-B", "Fictional B");
        String c = createLocation("DEMO-C", "Fictional C");
        String first = createRoute(" Demo-ABC ", a, b, c);
        var original = read(mvc.perform(get(ROUTE, first)).andExpect(status().isOk()));
        assertThat(original.get("routeCode").asString()).isEqualTo("DEMO-ABC");
        assertThat(original.get("version").asInt()).isOne();
        assertThat(original.get("demo").asBoolean()).isTrue();
        long auditTarget = Long.parseLong(first);
        var created = event("ROUTE_CREATED", "ROUTE", auditTarget);
        assertThat(created.get("before").isNull()).isTrue();
        assertThat(created.get("after").get("stops").get(0).get("routeStopId"))
                .isEqualTo(original.get("stops").get(0).get("routeStopId"));

        problem(write(post(ADMIN_ROUTES), routeBody("demo-abc", a, c)), 409, "ACTIVE_ROUTE_CONFLICT");
        problem(write(post(VERSIONS, first), versionBody(c, b, a)), 400, "VALIDATION_FAILED");
        problem(write(post(VERSIONS, first), versionBody(a, b)), 400, "VALIDATION_FAILED");
        String second = read(write(post(VERSIONS, first), versionBody(a, c))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.version").value(2))).get("routeId").asString();
        var replacement = event("ROUTE_VERSION_CREATED", "ROUTE", Long.parseLong(second));
        assertThat(replacement.get("before").get("routeId").asString()).isEqualTo(first);
        assertThat(replacement.get("before").get("active").asBoolean()).isTrue();
        assertThat(replacement.get("after").get("version").asInt()).isEqualTo(2);
        assertThat(replacement.get("cause").asString()).isEqualTo("ROUTE_SUCCESSOR_ACTIVATED");
        var history = read(mvc.perform(bearer(get(ROUTE, first), admin)).andExpect(status().isOk()));
        assertThat(history.get("stops")).isEqualTo(original.get("stops"));
        assertThat(history.get("active").asBoolean()).isFalse();
        problem(mvc.perform(get(ROUTE, first)), 404, "RESOURCE_NOT_FOUND");
        problem(write(post(RETIRE, first), "{\"reason\":\"Fixture retirement\"}"), 409, "ACTIVE_ROUTE_CONFLICT");
        mvc.perform(get(ROUTE, second)).andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true));
        problem(write(post(RETIRE, second), "{\"reason\":\" \"}"), 400, "VALIDATION_FAILED");
        write(post(RETIRE, second), "{\"reason\":\"Fixture retirement\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        var retired = event("ROUTE_RETIRED", "ROUTE", Long.parseLong(second));
        assertThat(retired.get("reason").asString()).isEqualTo("Fixture retirement");
        assertThat(retired.get("after").get("active").asBoolean()).isFalse();
        problem(write(post(RETIRE, second), "{\"reason\":\"Repeated\"}"), 409, "ACTIVE_ROUTE_CONFLICT");
        mvc.perform(get(ROUTES)).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        var reopened = read(write(post(VERSIONS, first), versionBody(a, b, c))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.version").value(3)));
        assertThat(event("ROUTE_VERSION_CREATED", "ROUTE", reopened.get("routeId").asLong()).get("before").isNull())
                .isTrue();
        assertThat(activeRoutes("DEMO-ABC")).isEqualTo(1);
    }

    @Test
    void routeSearchUsesOrderedPairsFromOneVersionWithCompleteStops() throws Exception {
        String a = createLocation("DEMO-A", "Fictional A");
        String b = createLocation("DEMO-B", "Fictional B");
        String c = createLocation("DEMO-C", "Fictional C");
        String d = createLocation("DEMO-D", "Fictional D");
        String forwardOld = createRoute("DEMO-FORWARD", a, b, d);
        String forward = read(write(post(VERSIONS, forwardOld), versionBody(a, c, d)).andExpect(status().isCreated()))
                .get("routeId").asString();
        String reverse = createRoute("DEMO-REVERSE", d, c, a);
        String bypass = createRoute("DEMO-BYPASS", a, d);

        mvc.perform(get(ROUTES).param("originId", c).param("destinationId", d))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].routeId").value(forward))
                .andExpect(jsonPath("$.items[0].stops[0].locationId").value(a))
                .andExpect(jsonPath("$.items[0].stops.length()").value(3));
        mvc.perform(get(ROUTES).param("originId", d).param("destinationId", a)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1)).andExpect(jsonPath("$.items[0].routeId").value(reverse));
        mvc.perform(get(ROUTES).param("originId", a).param("destinationId", d)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items[0].routeId").value(forward))
                .andExpect(jsonPath("$.items[1].routeId").value(bypass));
        mvc.perform(bearer(get(ROUTES).param("includeInactive", "true").param("originId", b).param("destinationId", c),
                        admin)).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(bearer(get(ROUTES).param("includeInactive", "true").param("originId", b).param("destinationId", d),
                        admin)).andExpect(status().isOk()).andExpect(jsonPath("$.items[0].routeId").value(forwardOld));
        mvc.perform(get(ROUTES).param("originId", "9223372036854775807").param("destinationId", b))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        for (var request : List.of(get(ROUTES).param("originId", a),
                get(ROUTES).param("originId", a).param("destinationId", a),
                get(ROUTES).param("originId", "01").param("destinationId", c),
                get(ROUTES).param("originId", "9223372036854775808").param("destinationId", c),
                get(ROUTES).param("originId", a, b).param("destinationId", c))) {
            problem(mvc.perform(request), 400, "VALIDATION_FAILED");
        }
    }

    @Test
    void securityAllowsExactOperationsAndRevalidatesPersistedRolesAndAccounts() throws Exception {
        var passenger = account("PASSENGER");
        var driver = account("DRIVER");
        String id = createLocation("DEMO-CURRENT", "Fictional Current");
        for (var who : List.of(passenger, driver, admin)) {
            mvc.perform(bearer(get(LOCATIONS), who)).andExpect(status().isOk());
            mvc.perform(bearer(get(LOCATION, id), who)).andExpect(status().isOk());
            mvc.perform(bearer(get(ROUTES), who)).andExpect(status().isOk());
        }
        for (var who : List.of(passenger, driver)) {
            for (var request : adminOperations()) {
                problem(mvc.perform(bearer(request, who)), 403, "ACCESS_DENIED");
            }
            problem(mvc.perform(bearer(get(LOCATIONS).param("includeInactive", "false"), who)), 403, "ACCESS_DENIED");
        }
        for (var request : adminOperations()) {
            problem(mvc.perform(request), 401, "AUTH_REQUIRED");
        }
        for (var request : List.of(post(LOCATIONS), get(ADMIN_LOCATIONS), delete(ROUTE, "1"),
                put(ADMIN_LOCATION, "1"), get(ROUTES + "/1/extra"), get(RETIRE, "1"))) {
            problem(mvc.perform(bearer(request, admin)), 403, "ACCESS_DENIED");
        }
        for (String value : List.of("Bearer invalid-catalog-fixture", "Bearer invalid value")) {
            problem(mvc.perform(get(LOCATIONS).header(HttpHeaders.AUTHORIZATION, value)), 401, "INVALID_TOKEN");
        }
        jdbc.update("UPDATE users SET role='PASSENGER' WHERE id=?", admin.id());
        problem(mvc.perform(bearer(post(ADMIN_LOCATIONS), admin)), 403, "ACCESS_DENIED");
        problem(mvc.perform(bearer(get(ROUTES).param("includeInactive", "true"), admin)), 403, "ACCESS_DENIED");
        jdbc.update("UPDATE users SET is_active=false WHERE id=?", admin.id());
        problem(mvc.perform(bearer(get(LOCATIONS), admin)), 401, "INVALID_TOKEN");
        problem(mvc.perform(bearer(post(ADMIN_LOCATIONS), admin)), 401, "INVALID_TOKEN");

        mvc.perform(options(VERSIONS, "1").header(HttpHeaders.ORIGIN, ORIGIN)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isOk()).andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ORIGIN));
        for (var preflight : List.of(options(VERSIONS, "1").header(HttpHeaders.ORIGIN, ORIGIN)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "PUT"),
                options(ROUTES).header(HttpHeaders.ORIGIN, "https://unapproved.example.test")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))) {
            problem(mvc.perform(preflight), 403, "ACCESS_DENIED");
        }
    }

    @Test
    void catalogUsesStrictJsonValidationAndSeparateByteLimit() throws Exception {
        String valid = locationBody("DEMO-LIMIT", "Fictional Limit");
        for (String bad : List.of(valid.replace("\"demo\":true", "\"demo\":\"true\""),
                valid.replace("\"demo\":true", "\"demo\":true,\"demo\":false"),
                valid.replace("\"demo\":true", "\"demo\":true,\"active\":true"),
                valid.replace("\"demo\":true", "\"demo\":true,\"latitude\":\"12\",\"longitude\":16"),
                valid.replace("\"demo\":true", "\"demo\":true,\"latitude\":1.1234567,\"longitude\":16"),
                valid.replace("\"demo\":true", "\"demo\":true,\"latitude\":91,\"longitude\":16"),
                valid.replace("\"demo\":true", "\"demo\":true,\"latitude\":12"),
                valid.replace("\"demo\":true", "\"demo\":true,\"latitude\":true,\"longitude\":16"),
                valid.replace("\"demo\":true", "\"demo\":true,\"latitude\":12,\"longitude\":181"),
                valid.replace("\"demo\":true", "\"demo\":true,\"latitude\":1e-2147483647,\"longitude\":16"),
                valid.replace("Fictional Limit", "\\u0000"), valid.replace("Fictional Limit", "\\ud800"),
                valid.replace("Fictional Limit", "a".repeat(121)),
                valid.replace("DEMO-LIMIT", " ".repeat(1024) + "A"),
                valid.replace("DEMO-LIMIT", "RÖUTE"),
                valid.replace("DEMO-LIMIT", "DEMO!".repeat(7)),
                valid.replace("VILLAGE", "village"), valid + "{}", "null")) {
            problem(write(post(ADMIN_LOCATIONS), bad), 400, "VALIDATION_FAILED");
        }
        String a = createLocation("DEMO-STRICT-A", "Fictional A");
        String b = createLocation("DEMO-STRICT-B", "Fictional B");
        String route = routeBody("DEMO-STRICT-ROUTE", a, b);
        for (String bad : List.of(route.replace("\"locationId\":\"" + a + "\"", "\"locationId\":" + a),
                route.replace("\"sequence\":0", "\"sequence\":0.0"),
                route.replace("\"travelOffsetMinutes\":0", "\"travelOffsetMinutes\":0,\"other\":true"))) {
            problem(write(post(ADMIN_ROUTES), bad), 400, "VALIDATION_FAILED");
        }
        mvc.perform(bearer(post(ADMIN_LOCATIONS).contentType(MediaType.TEXT_PLAIN).content(valid), admin))
                .andExpect(status().isUnsupportedMediaType());
        write(post(ADMIN_LOCATIONS), sized(valid, 32768)).andExpect(status().isCreated());
        problem(write(post(ADMIN_LOCATIONS), sized(locationBody("DEMO-TOO-LARGE", "Fictional"), 32769)),
                400, "VALIDATION_FAILED");
        String register = """
                {"fullName":"Fictional API Size","email":"catalog-body-test@example.test","password":"FixturePassword123"}
                """;
        mvc.perform(post("/api/v1/auth/register/passenger").contentType(MediaType.APPLICATION_JSON)
                .content(sized(register, 8192))).andExpect(status().isCreated());
        problem(mvc.perform(post("/api/v1/auth/register/passenger").contentType(MediaType.APPLICATION_JSON)
                .content(sized(register.replace("catalog-body-test@", "catalog-body-over@"), 8193))),
                400, "VALIDATION_FAILED");
    }

    @Test
    void duplicateLocationAndDisjointFamilyCreatesArbitrateAtDatabaseConstraints() throws Exception {
        var locations = orderedRace("LOCK TABLE audit_logs IN SHARE MODE",
                () -> write(post(ADMIN_LOCATIONS), locationBody(" Demo-Race ", "Fictional winner")),
                () -> write(post(ADMIN_LOCATIONS), locationBody("demo-race", "Fictional loser")));
        locations.getFirst().andExpect(status().isCreated());
        problem(locations.getLast(), 409, "LOCATION_ALREADY_EXISTS");
        assertThat(count("locations")).isOne();
        assertThat(auditCount()).isOne();

        String a = createLocation("DEMO-A", "Fictional A");
        String b = createLocation("DEMO-B", "Fictional B");
        String c = createLocation("DEMO-C", "Fictional C");
        String d = createLocation("DEMO-D", "Fictional D");
        var routes = orderedRace("LOCK TABLE audit_logs IN SHARE MODE",
                () -> write(post(ADMIN_ROUTES), routeBody(" Demo-Family ", a, b)),
                () -> write(post(ADMIN_ROUTES), routeBody("demo-family", c, d)));
        routes.getFirst().andExpect(status().isCreated());
        problem(routes.getLast(), 409, "ACTIVE_ROUTE_CONFLICT");
        assertThat(count("routes")).isOne();
        assertThat(count("route_stops")).isEqualTo(2);
        assertThat(auditCount()).isEqualTo(6);
    }

    @Test
    void locationGeometrySerializesAgainstFirstStopReferenceInBothOrders() throws Exception {
        String a = createLocation("DEMO-A", "Fictional A");
        String b = createLocation("DEMO-B", "Fictional B");
        String c = createLocation("DEMO-C", "Fictional C");
        String d = createLocation("DEMO-D", "Fictional D");
        String newCoordinates = "{\"latitude\":10.10,\"longitude\":11.11}";
        var routeFirst = orderedRace("LOCK TABLE audit_logs IN SHARE MODE",
                () -> write(post(ADMIN_ROUTES), routeBody("DEMO-ROUTE-FIRST", a, b)),
                () -> patchLocation(a, newCoordinates));
        routeFirst.getFirst().andExpect(status().isCreated());
        problem(routeFirst.getLast(), 409, "LOCATION_GEOMETRY_CONFLICT");

        var geometryFirst = orderedRace("LOCK TABLE audit_logs IN SHARE MODE",
                () -> patchLocation(c, newCoordinates),
                () -> write(post(ADMIN_ROUTES), routeBody("DEMO-GEOMETRY-FIRST", c, d)));
        geometryFirst.getFirst().andExpect(status().isOk());
        geometryFirst.getLast().andExpect(status().isCreated());
        mvc.perform(get(LOCATION, c)).andExpect(status().isOk()).andExpect(jsonPath("$.coordinates.latitude").value(10.1));
        assertThat(auditCount()).isEqualTo(7);
    }

    @Test
    void concurrentSuccessorsAndRetirementSerializeOnTheAnchor() throws Exception {
        String a = createLocation("DEMO-A", "Fictional A");
        String b = createLocation("DEMO-B", "Fictional B");
        String first = createRoute("DEMO-SUCCESSOR", a, b);
        var competing = orderedRace("SELECT 1 FROM routes WHERE id = " + first + " FOR UPDATE",
                () -> write(post(VERSIONS, first), versionBody(a, b)),
                () -> write(post(VERSIONS, first), versionBody(a, b)));
        var two = read(competing.getFirst().andExpect(status().isCreated()));
        var three = read(competing.getLast().andExpect(status().isCreated()));
        assertThat(List.of(two.get("version").asInt(), three.get("version").asInt())).containsExactlyInAnyOrder(2, 3);
        String current = jdbc.queryForObject("SELECT id::text FROM routes WHERE is_active", String.class);

        var competingRetirement = orderedRace("LOCK TABLE audit_logs IN SHARE MODE",
                () -> write(post(VERSIONS, first), versionBody(a, b)),
                () -> write(post(RETIRE, current), "{\"reason\":\"Fixture stale retirement\"}"));
        competingRetirement.getFirst().andExpect(status().isCreated()).andExpect(jsonPath("$.version").value(4));
        problem(competingRetirement.getLast(), 409, "ACTIVE_ROUTE_CONFLICT");
        assertThat(jdbc.queryForList("SELECT version FROM routes ORDER BY version", Integer.class))
                .containsExactly(1, 2, 3, 4);
        assertThat(activeRoutes("DEMO-SUCCESSOR")).isOne();
        assertThat(jdbc.queryForObject("SELECT version FROM routes WHERE is_active", Integer.class)).isEqualTo(4);
    }

    @Test
    void catalogDoesNotExposePartialVersionSwitchAndPreservesLargeDecimalIds() throws Exception {
        long largeId = 9007199254740993L;
        jdbc.update("""
                INSERT INTO locations (id, location_code, name, district, location_type, is_demo)
                OVERRIDING SYSTEM VALUE VALUES (?, 'DEMO-LARGE', 'Fictional Large', 'Fictional', 'VILLAGE', true)
                """, largeId);
        String a = Long.toString(largeId);
        String b = createLocation("DEMO-B", "Fictional B");
        String c = createLocation("DEMO-C", "Fictional C");
        String first = createRoute("DEMO-PUBLICATION", a, c);
        mvc.perform(get(LOCATION, a)).andExpect(status().isOk()).andExpect(jsonPath("$.locationId").value(a));
        try (var executor = Executors.newVirtualThreadPerTaskExecutor(); var blocker = dataSource.getConnection()) {
            blocker.setAutoCommit(false);
            int pid = hold(blocker, "LOCK TABLE audit_logs IN SHARE MODE");
            var write = executor.submit(() -> write(post(VERSIONS, first), versionBody(a, b, c)));
            awaitWaiters(pid, 1);
            mvc.perform(get(ROUTES).param("size", "1").param("originId", a).param("destinationId", c))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(1))
                    .andExpect(jsonPath("$.items[0].routeId").value(first))
                    .andExpect(jsonPath("$.items[0].stops.length()").value(2));
            blocker.commit();
            write.get(10, TimeUnit.SECONDS).andExpect(status().isCreated());
        }
        mvc.perform(get(ROUTES).param("size", "1").param("originId", a).param("destinationId", c))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].version").value(2))
                .andExpect(jsonPath("$.items[0].stops[0].locationId").value(a))
                .andExpect(jsonPath("$.items[0].stops[1].locationId").value(b))
                .andExpect(jsonPath("$.items[0].stops.length()").value(3));
    }

    @Test
    void auditAndStopFailuresRollBackAllCatalogEffects() throws Exception {
        String a = createLocation("DEMO-A", "Fictional A");
        String b = createLocation("DEMO-B", "Fictional B");
        String first = createRoute("DEMO-ATOMIC", a, b);
        var original = snapshot();
        jdbc.execute("""
                ALTER TABLE audit_logs ADD CONSTRAINT ck_catalog_test_audit_rejection
                CHECK (action NOT IN ('LOCATION_CREATED','LOCATION_UPDATED','ROUTE_CREATED','ROUTE_VERSION_CREATED',
                                      'ROUTE_RETIRED')) NOT VALID
                """);
        try {
            for (var call : List.of(
                    write(post(ADMIN_LOCATIONS), locationBody("DEMO-ROLLBACK", "Fictional")),
                    patchLocation(a, "{\"name\":\"Fictional rollback\"}"),
                    write(post(ADMIN_ROUTES), routeBody("DEMO-ROLLBACK", a, b)),
                    write(post(VERSIONS, first), versionBody(a, b)),
                    write(post(RETIRE, first), "{\"reason\":\"Fixture failed retirement\"}"))) {
                problem(call, 500, "INTERNAL_ERROR");
                assertThat(snapshot()).isEqualTo(original);
            }
        } finally {
            jdbc.execute("ALTER TABLE audit_logs DROP CONSTRAINT ck_catalog_test_audit_rejection");
        }
        jdbc.execute("""
                ALTER TABLE route_stops ADD CONSTRAINT ck_catalog_test_stop_rejection
                CHECK (travel_offset_minutes <> 99) NOT VALID
                """);
        try {
            var body = definition(null, List.of(stop(a, 0, 0), stop(b, 1, 99)), null, null, "DIRECT");
            problem(write(post(VERSIONS, first), body), 500, "INTERNAL_ERROR");
            assertThat(snapshot()).isEqualTo(original);
        } finally {
            jdbc.execute("ALTER TABLE route_stops DROP CONSTRAINT ck_catalog_test_stop_rejection");
        }
    }

    @Test
    void versionOverflowAndLockTimeoutFailClosed() throws Exception {
        String a = createLocation("DEMO-A", "Fictional A");
        String b = createLocation("DEMO-B", "Fictional B");
        String first = createRoute("DEMO-OVERFLOW", a, b);
        jdbc.update("""
                INSERT INTO routes (route_code, version, route_name, route_type, is_active)
                VALUES ('DEMO-OVERFLOW', ?, 'Fictional overflow', 'DIRECT', false)
                """, Integer.MAX_VALUE);
        var before = snapshot();
        problem(write(post(VERSIONS, first), versionBody(a, b)), 500, "INTERNAL_ERROR");
        assertThat(snapshot()).isEqualTo(before);

        try (var blocker = dataSource.getConnection()) {
            blocker.setAutoCommit(false);
            hold(blocker, "SELECT 1 FROM locations WHERE id = " + a + " FOR UPDATE");
            problem(patchLocation(a, "{\"name\":\"Fictional timeout\"}"), 503, "RETRYABLE_TRANSACTION");
            blocker.rollback();
        }
        assertThat(snapshot()).isEqualTo(before);
    }

    private List<ResultActions> orderedRace(String gate, Callable<ResultActions> first, Callable<ResultActions> second)
            throws Exception {
        try (var executor = Executors.newVirtualThreadPerTaskExecutor(); var blocker = dataSource.getConnection()) {
            blocker.setAutoCommit(false);
            int pid = hold(blocker, gate);
            var a = executor.submit(first);
            awaitWaiters(pid, 1);
            var b = executor.submit(second);
            awaitWaiters(pid, 2);
            blocker.commit();
            return List.of(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS));
        }
    }

    private static int hold(Connection connection, String sql) throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.execute(sql);
            try (var result = statement.executeQuery("SELECT pg_backend_pid()")) {
                assertThat(result.next()).isTrue();
                return result.getInt(1);
            }
        }
    }

    private void awaitWaiters(int pid, int expected) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        do {
            int actual = jdbc.queryForObject("""
                    WITH RECURSIVE waiting(pid) AS (
                        SELECT pid FROM pg_stat_activity WHERE ? = ANY(pg_blocking_pids(pid))
                        UNION
                        SELECT a.pid FROM pg_stat_activity a
                        JOIN waiting w ON w.pid = ANY(pg_blocking_pids(a.pid))
                    )
                    SELECT count(*) FROM waiting
                    """, Integer.class, pid);
            if (actual == expected) {
                return;
            }
            Thread.sleep(20);
        } while (System.nanoTime() < deadline);
        throw new AssertionError("Expected PostgreSQL waiters: " + expected);
    }

    private Account account(String role) {
        long id = jdbc.queryForObject("""
                INSERT INTO users (full_name,email,password_hash,role,is_active,created_at,updated_at)
                VALUES ('Fictional catalog user', ?, 'fixture-only', ?, true, now(), now()) RETURNING id
                """, Long.class, "catalog-" + ACCOUNTS.incrementAndGet() + "@example.test", role);
        return new Account(id, tokens.issue(users.findById(id).orElseThrow()).accessToken());
    }

    private List<MockHttpServletRequestBuilder> adminOperations() {
        return List.of(post(ADMIN_LOCATIONS), patch(ADMIN_LOCATION, "1"), post(ADMIN_ROUTES),
                post(VERSIONS, "1"), post(RETIRE, "1"));
    }

    private long count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Long.class);
    }

    private long auditCount() {
        return count("audit_logs");
    }

    private long activeRoutes(String code) {
        return jdbc.queryForObject("SELECT count(*) FROM routes WHERE route_code=? AND is_active", Long.class, code);
    }

    private List<List<String>> snapshot() {
        return List.of("locations", "routes", "route_stops", "audit_logs").stream()
                .map(table -> jdbc.queryForList("SELECT to_jsonb(row_data)::text FROM " + table
                        + " row_data ORDER BY id", String.class))
                .toList();
    }

    private JsonNode event(String action, String entityType, long id) {
        var row = jdbc.queryForMap("""
                SELECT actor_user_id, metadata::text AS body FROM audit_logs
                WHERE action=? AND entity_type=? AND entity_id=? ORDER BY id DESC LIMIT 1
                """, action, entityType, id);
        assertThat(row.get("actor_user_id")).isEqualTo(admin.id());
        return json.readTree(row.get("body").toString());
    }

    private String createLocation(String code, String name) throws Exception {
        return read(write(post(ADMIN_LOCATIONS), locationBody(code, name)).andExpect(status().isCreated()))
                .get("locationId").asString();
    }

    private String createRoute(String code, String... ids) throws Exception {
        var result = write(post(ADMIN_ROUTES), routeBody(code, ids)).andExpect(status().isCreated());
        String id = read(result).get("routeId").asString();
        result.andExpect(header().string(HttpHeaders.LOCATION, ROUTES + "/" + id));
        return id;
    }

    private ResultActions patchLocation(String id, String body) throws Exception {
        return write(patch(ADMIN_LOCATION, id), body);
    }

    private ResultActions write(MockHttpServletRequestBuilder request, String body) throws Exception {
        return mvc.perform(bearer(request, admin).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static MockHttpServletRequestBuilder bearer(MockHttpServletRequestBuilder request, Account account) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + account.token());
    }

    private JsonNode problem(ResultActions result, int http, String code) throws Exception {
        result.andExpect(status().is(http)).andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value(code)).andExpect(jsonPath("$.traceId").isString())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")));
        var body = read(result);
        assertThat(body.toString()).doesNotContain("ck_catalog_test", "INSERT INTO", "SELECT ", "lock timeout",
                "invalid-catalog-fixture", "org.hibernate");
        return body;
    }

    private JsonNode read(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsByteArray());
    }

    private String locationBody(String code, String name) {
        return json.writeValueAsString(Map.of("locationCode", code, "name", name, "district", "Fictional District",
                "locationType", "VILLAGE", "demo", true));
    }

    private String routeBody(String code, String... locations) {
        var stops = new java.util.ArrayList<Map<String, Object>>();
        for (int i = 0; i < locations.length; i++) {
            stops.add(stop(locations[i], i, i * 10));
        }
        return definition(code, stops, null, null, "VIA_VILLAGES");
    }

    private String versionBody(String... locations) {
        return routeBody(null, locations);
    }

    private String definition(String code, List<Map<String, Object>> stops, Integer distance, Integer duration,
                              String type) {
        var request = new java.util.LinkedHashMap<String, Object>();
        if (code != null) {
            request.put("routeCode", code);
        }
        request.put("routeName", "Fictional Route");
        request.put("routeType", type);
        request.put("stops", stops);
        request.put("estimatedDistanceKm", distance);
        request.put("estimatedDurationMinutes", duration);
        request.put("demo", true);
        return json.writeValueAsString(request);
    }

    private static Map<String, Object> stop(String location, int sequence, int offset) {
        return Map.of("locationId", location, "sequence", sequence, "travelOffsetMinutes", offset);
    }

    private static Map<String, Object> distance(String location, int sequence, int offset, Number distance) {
        return Map.of("locationId", location, "sequence", sequence, "travelOffsetMinutes", offset,
                "distanceFromOriginKm", distance);
    }

    private static String sized(String body, int bytes) {
        return body + " ".repeat(bytes - body.length());
    }

    private record Account(long id, String token) {
    }
}
