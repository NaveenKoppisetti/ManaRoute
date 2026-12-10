package com.manaroute.route;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

import com.manaroute.location.Location;
import com.manaroute.location.LocationRepository;
import com.manaroute.location.LocationType;
import fixtures.manaroute.JwtTestKeys;
import org.junit.jupiter.api.Test;
import org.postgresql.util.PSQLException;
import org.springframework.beans.factory.annotation.Autowired;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class PostgresRouteCatalogTest {

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17")
            .withDatabaseName("manaroute_route_catalog_test")
            .withUsername("route_catalog_test")
            .withPassword(UUID.randomUUID().toString());

    private static final String INSERT_LOCATION = """
            INSERT INTO locations (location_code, name, name_telugu, district, location_type, latitude, longitude)
            VALUES (?, ?, ?, ?, ?, CAST(? AS numeric), CAST(? AS numeric)) RETURNING id
            """;
    private static final String INSERT_ROUTE = """
            INSERT INTO routes (route_code, version, route_name, route_type, estimated_distance_km,
                                estimated_duration_minutes, is_active)
            VALUES (?, ?, ?, ?, CAST(? AS numeric), ?, ?) RETURNING id
            """;
    private static final String INSERT_STOP = """
            INSERT INTO route_stops (route_id, location_id, stop_sequence, distance_from_origin_km, travel_offset_minutes)
            VALUES (?, ?, ?, CAST(? AS numeric), ?) RETURNING id
            """;

    private final JdbcTemplate jdbc;
    private final LocationRepository locations;
    private final RouteRepository routes;
    private final RouteStopRepository stops;
    private final TransactionTemplate transactions;

    @Autowired
    PostgresRouteCatalogTest(JdbcTemplate jdbc, LocationRepository locations, RouteRepository routes,
                             RouteStopRepository stops, PlatformTransactionManager manager) {
        this.jdbc = jdbc;
        this.locations = locations;
        this.routes = routes;
        this.stops = stops;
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
    void catalogSchemaUsesNamedConstraintsIdentityAndIndexes() {
        var constraints = jdbc.queryForList("""
                SELECT conname FROM pg_constraint
                 WHERE conrelid IN ('locations'::regclass, 'routes'::regclass, 'route_stops'::regclass)
                """, String.class);
        assertThat(constraints).containsExactlyInAnyOrder(
                "pk_locations", "uq_locations_code", "ck_locations_code_canonical", "ck_locations_name_nonblank",
                "ck_locations_name_telugu_nonblank", "ck_locations_district_nonblank", "ck_locations_type",
                "ck_locations_coordinate_pair", "ck_locations_latitude_range", "ck_locations_longitude_range",
                "pk_routes", "uq_routes_code_version", "ck_routes_code_canonical", "ck_routes_version_positive",
                "ck_routes_name_nonblank", "ck_routes_type", "ck_routes_estimated_distance_positive",
                "ck_routes_estimated_duration_positive", "pk_route_stops", "fk_route_stops_route",
                "fk_route_stops_location", "uq_route_stops_sequence", "uq_route_stops_location",
                "ck_route_stops_sequence_nonnegative", "ck_route_stops_offset_nonnegative",
                "ck_route_stops_origin_offset", "ck_route_stops_distance_range", "ck_route_stops_origin_distance");
        assertThat(jdbc.queryForList("""
                SELECT table_name FROM information_schema.columns
                 WHERE table_schema = 'public' AND table_name IN ('locations', 'routes', 'route_stops')
                   AND column_name = 'id' AND data_type = 'bigint' AND is_nullable = 'NO'
                   AND identity_generation = 'ALWAYS'
                """, String.class)).containsExactlyInAnyOrder("locations", "routes", "route_stops");
        assertThat(jdbc.queryForObject("""
                SELECT indexdef FROM pg_indexes WHERE schemaname = 'public' AND indexname = 'idx_routes_active_family'
                """, String.class)).contains("CREATE UNIQUE INDEX", "(route_code) WHERE is_active");
        assertThat(jdbc.queryForObject("""
                SELECT indexdef FROM pg_indexes
                 WHERE schemaname = 'public' AND indexname = 'idx_route_stops_location_route'
                """, String.class)).contains("(location_id, route_id)");
        assertThat(jdbc.queryForList("""
                SELECT c.relname || '.' || a.attname || ' ' || format_type(a.atttypid, a.atttypmod)
                  FROM pg_attribute a JOIN pg_class c ON c.oid = a.attrelid
                 WHERE (c.relname, a.attname) IN (('locations', 'latitude'), ('locations', 'longitude'),
                        ('routes', 'estimated_distance_km'), ('route_stops', 'distance_from_origin_km'),
                        ('locations', 'created_at'), ('routes', 'created_at'))
                """, String.class)).containsExactlyInAnyOrder(
                "locations.latitude numeric(8,6)", "locations.longitude numeric(9,6)",
                "routes.estimated_distance_km numeric(9,3)", "route_stops.distance_from_origin_km numeric(9,3)",
                "locations.created_at timestamp with time zone", "routes.created_at timestamp with time zone");
    }

    @Test
    void normalizesCodesPreservesDisplayTextAndPersistsLocationDefaultsAndTypes() {
        var first = locations.save(new Location("\t \u000b\f demo-abcd \r\n", " Fictional A ", "గ్రామం",
                "Fictional District", LocationType.VILLAGE, decimal("-90.000000"), decimal("180.000000"),
                false, true));
        var same = locations.findByLocationCode("DEMO-ABCD").orElseThrow();
        assertThat(first.getId()).isPositive().isEqualTo(same.getId());
        assertThat(same.getName()).isEqualTo(" Fictional A ");
        assertThat(same.getNameTelugu()).isEqualTo("గ్రామం");
        assertThat(same.getLatitude()).isEqualByComparingTo("-90");
        assertThat(same.getLongitude()).isEqualByComparingTo("180");
        assertThat(same.isActive()).isFalse();
        assertThat(same.isDemo()).isTrue();
        assertThat(first.getCreatedAt()).isNotNull();
        assertThat(same.getCreatedAt()).isEqualTo(first.getCreatedAt());
        rejected(() -> locations.save(location(" Demo-Abcd ")), "23505", "uq_locations_code");

        for (LocationType type : List.of(LocationType.TOWN, LocationType.JUNCTION, LocationType.BUS_STOP)) {
            long id = insertLocation("DEMO-" + type, "Fictional " + type, null, "Fictional District",
                    type.name(), null, null);
            var persisted = locations.findById(id).orElseThrow();
            assertThat(persisted.isActive()).isTrue();
            assertThat(persisted.isDemo()).isFalse();
            assertThat(persisted.getLocationType()).isEqualTo(type);
            assertThat(persisted.getLatitude()).isNull();
            assertThat(persisted.getLongitude()).isNull();
            assertThat(persisted.getCreatedAt()).isNotNull();
        }
    }

    @Test
    void rejectsInvalidCodeTextAndPrecisionAtJavaConstructionBoundary() {
        for (String code : List.of("", " \t ", "A B", "A.B", "é", "_START", "A".repeat(33), "A\u001c")) {
            assertThatThrownBy(() -> location(code)).isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(location("a" + "b".repeat(31)).getLocationCode()).isEqualTo("A" + "B".repeat(31));
        assertThatThrownBy(() -> new Location("DEMO-JAVA", "A", null, "District", LocationType.VILLAGE,
                decimal("1.1234567"), decimal("2"), true, false)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Location("DEMO-JAVA", "A", null, "District", LocationType.VILLAGE,
                decimal("1"), decimal("2.1234567"), true, false)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Location("DEMO-JAVA", " ", null, "District", LocationType.VILLAGE,
                null, null, true, false)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Location("DEMO-JAVA", "A", "గ్ర".repeat(61), "District", LocationType.VILLAGE,
                null, null, true, false)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Route("DEMO-JAVA", 1, "Fictional", RouteType.DIRECT,
                decimal("1.1234"), 20, true, false)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RouteStop(route("DEMO-JAVA", 1, true), location("DEMO-JAVA"), 1,
                decimal("1.1234"), 20)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsInvalidLocationRowsAndNonfiniteCoordinates() {
        for (String code : List.of("demo-sql", "DEMO SPACE", "DEMO.1", "", "DEMO-É", "_DEMO", "DEMO\n")) {
            rejected(() -> insertLocation(code, "Fictional", null, "Fictional District", "VILLAGE", null, null),
                    "23514", "ck_locations_code_canonical");
        }
        rejected(() -> insertLocation("A".repeat(33), "Fictional", null, "District", "VILLAGE", null, null),
                "22001", null);
        rejected(() -> insertLocation("DEMO-SQL", "\t ", null, "District", "VILLAGE", null, null),
                "23514", "ck_locations_name_nonblank");
        rejected(() -> insertLocation("DEMO-SQL", null, null, "District", "VILLAGE", null, null), "23502", null);
        rejected(() -> insertLocation("DEMO-SQL", "Fictional", " ", "District", "VILLAGE", null, null),
                "23514", "ck_locations_name_telugu_nonblank");
        rejected(() -> insertLocation("DEMO-SQL", "Fictional", null, "\t ", "VILLAGE", null, null),
                "23514", "ck_locations_district_nonblank");
        rejected(() -> insertLocation("DEMO-SQL", "Fictional", null, "District", "OTHER", null, null),
                "23514", "ck_locations_type");
        rejected(() -> insertLocation("DEMO-SQL", "Fictional", null, "District", "VILLAGE", decimal("1"), null),
                "23514", "ck_locations_coordinate_pair");
        rejected(() -> insertLocation("DEMO-SQL", "Fictional", null, "District", "VILLAGE", decimal("90.000001"),
                decimal("0")), "23514", "ck_locations_latitude_range");
        rejected(() -> insertLocation("DEMO-SQL", "Fictional", null, "District", "VILLAGE", decimal("0"),
                decimal("-180.000001")), "23514", "ck_locations_longitude_range");
        rejected(() -> insertLocation("DEMO-SQL", "Fictional", null, "District", "VILLAGE", "NaN", decimal("0")),
                "23514", "ck_locations_latitude_range");
        rejected(() -> insertLocation("DEMO-SQL", "Fictional", null, "District", "VILLAGE", decimal("0"), "NaN"),
                "23514", "ck_locations_longitude_range");
        rejected(() -> insertLocation("DEMO-SQL", "Fictional", null, "District", "VILLAGE", "Infinity", decimal("0")),
                "22003", null);
    }

    @Test
    void retainsFictionalForwardReverseAndBypassVersionsWithExactStopIds() {
        var a = locations.save(location("DEMO-A"));
        var b = locations.save(location("DEMO-B"));
        var c = locations.save(location("DEMO-C"));
        var d = locations.save(location("DEMO-D"));
        var oldForward = routes.save(route(" Demo-A-B-C-D ", 1, false));
        var forward = routes.save(new Route("DEMO-A-B-C-D", 2, "Fictional forward", RouteType.VIA_VILLAGES,
                decimal("24.125"), 35, true, true));
        var reverse = routes.save(route("DEMO-D-C-B-A", 1, true));
        var bypass = routes.save(route("DEMO-A-B-D", 1, true));
        var origin = stops.save(new RouteStop(oldForward, a, 0, decimal("0"), 0));
        var destination = stops.save(new RouteStop(oldForward, d, 3, null, 35));
        var middleB = stops.save(new RouteStop(oldForward, b, 1, decimal("9.125"), 10));
        var middleC = stops.save(new RouteStop(oldForward, c, 2, null, 20));
        saveDefinition(forward, List.of(a, b, c, d));
        saveDefinition(reverse, List.of(d, c, b, a));
        saveDefinition(bypass, List.of(a, b, d));

        assertThat(oldForward.getRouteCode()).isEqualTo("DEMO-A-B-C-D");
        assertThat(forward.getCreatedAt()).isNotNull();
        assertThat(routes.findById(reverse.getId()).orElseThrow().getEstimatedDistanceKm()).isNull();
        assertThat(routes.findById(reverse.getId()).orElseThrow().getEstimatedDurationMinutes()).isNull();
        assertThat(routes.findByRouteCodeAndVersion(oldForward.getRouteCode(), 1).orElseThrow().getId())
                .isEqualTo(oldForward.getId());
        assertThat(routes.findFirstByRouteCodeOrderByVersionDesc(oldForward.getRouteCode()).orElseThrow().getId())
                .isEqualTo(forward.getId());
        assertThat(routes.findByRouteCodeAndActiveTrue(oldForward.getRouteCode()).orElseThrow().getId())
                .isEqualTo(forward.getId());
        assertThat(stops.findAllByRoute_IdOrderByStopSequence(oldForward.getId())).extracting(RouteStop::getId)
                .containsExactly(origin.getId(), middleB.getId(), middleC.getId(), destination.getId());
        assertThat(stopLocationIds(reverse)).containsExactly(d.getId(), c.getId(), b.getId(), a.getId());
        assertThat(stopLocationIds(bypass)).containsExactly(a.getId(), b.getId(), d.getId());
        assertThat(stops.existsByLocation_Id(b.getId())).isTrue();
        assertThat(stops.existsByLocation_Id(Long.MAX_VALUE)).isFalse();
        assertThat(stops.findAllByRoute_IdOrderByStopSequence(oldForward.getId()).getLast()
                .getDistanceFromOriginKm()).isNull();
    }

    @Test
    void enforcesRouteUniquenessAndRowChecksWhileAllowingZeroActiveVersions() {
        insertRoute("DEMO-ZERO-ACTIVE", 1, "DIRECT", null, null, false);
        insertRoute("DEMO-ZERO-ACTIVE", 2, "VIA_VILLAGES", null, null, false);
        assertThat(routes.findByRouteCodeAndActiveTrue("DEMO-ZERO-ACTIVE")).isEmpty();
        insertRoute("DEMO-ACTIVE", 1, "DIRECT", null, null, true);
        rejected(() -> insertRoute("DEMO-ACTIVE", 2, "DIRECT", null, null, true),
                "23505", "idx_routes_active_family");
        rejected(() -> insertRoute("DEMO-ACTIVE", 1, "DIRECT", null, null, false),
                "23505", "uq_routes_code_version");
        for (int version : List.of(-1, 0)) {
            rejected(() -> insertRoute("DEMO-INVALID-ROUTE", version, "DIRECT", null, null, false),
                    "23514", "ck_routes_version_positive");
        }
        rejected(() -> insertRoute("demo-route", 1, "DIRECT", null, null, false),
                "23514", "ck_routes_code_canonical");
        rejected(() -> insertRoute("DEMO-INVALID-ROUTE", 1, "OTHER", null, null, false),
                "23514", "ck_routes_type");
        for (String distance : List.of("-0.001", "0", "NaN")) {
            rejected(() -> insertRoute("DEMO-INVALID-ROUTE", 1, "DIRECT", distance, null, false),
                    "23514", "ck_routes_estimated_distance_positive");
        }
        rejected(() -> insertRoute("DEMO-INVALID-ROUTE", 1, "DIRECT", "Infinity", null, false), "22003", null);
        for (int duration : List.of(-1, 0)) {
            rejected(() -> insertRoute("DEMO-INVALID-ROUTE", 1, "DIRECT", null, duration, false),
                    "23514", "ck_routes_estimated_duration_positive");
        }
        rejected(() -> jdbc.update("""
                INSERT INTO routes (route_code, version, route_name, route_type, is_active)
                VALUES ('DEMO-INVALID-ROUTE', 1, ' ', 'DIRECT', true)
                """), "23514", "ck_routes_name_nonblank");
        rejected(() -> jdbc.update("""
                INSERT INTO routes (route_code, version, route_name, route_type)
                VALUES ('DEMO-INVALID-ROUTE', 1, 'Fictional', 'DIRECT')
                """), "23502", null);
    }

    @Test
    void enforcesRouteStopRowChecksUniqueKeysAndRestrictedForeignKeys() {
        long route = routes.save(route("DEMO-FK-ROUTE", 1, true)).getId();
        long a = locations.save(location("DEMO-FK-A")).getId();
        long b = locations.save(location("DEMO-FK-B")).getId();
        insertStop(route, a, 0, null, 0);
        rejected(() -> insertStop(route, b, 0, null, 0), "23505", "uq_route_stops_sequence");
        rejected(() -> insertStop(route, a, 1, null, 5), "23505", "uq_route_stops_location");
        rejected(() -> insertStop(Long.MAX_VALUE, b, 1, null, 5), "23503", "fk_route_stops_route");
        rejected(() -> insertStop(route, Long.MAX_VALUE, 1, null, 5), "23503", "fk_route_stops_location");
        rejected(() -> insertStop(route, b, -1, null, 5), "23514", "ck_route_stops_sequence_nonnegative");
        rejected(() -> insertStop(route, b, 1, null, -1), "23514", "ck_route_stops_offset_nonnegative");
        rejected(() -> insertStop(route, b, 0, null, 5), "23514", "ck_route_stops_origin_offset");
        rejected(() -> insertStop(route, b, 0, "1.000", 0), "23514", "ck_route_stops_origin_distance");
        for (String distance : List.of("-0.001", "NaN")) {
            rejected(() -> insertStop(route, b, 1, distance, 5), "23514", "ck_route_stops_distance_range");
        }
        rejected(() -> insertStop(route, b, 1, "Infinity", 5), "22003", null);
        rejected(() -> jdbc.update("DELETE FROM routes WHERE id = ?", route), "23503", "fk_route_stops_route");
        rejected(() -> jdbc.update("DELETE FROM locations WHERE id = ?", a), "23503", "fk_route_stops_location");
    }

    @Test
    void databaseArbitratesConcurrentCanonicalLocationAndFamilyInserts() throws Exception {
        contend(() -> locations.save(location(" Demo-Race-Location ")),
                () -> locations.save(location("demo-race-location")), "uq_locations_code");
        contend(() -> routes.save(route("DEMO-RACE-ROUTE", 1, false)),
                () -> routes.save(route("demo-race-route", 1, false)), "uq_routes_code_version");
    }

    @Test
    void lockPrimitivesRequireOwningTransactionsAndLockInactiveVersionOneAndLocations() throws Exception {
        var a = locations.save(location("DEMO-LOCK-A"));
        var b = locations.save(location("DEMO-LOCK-B"));
        var anchor = routes.save(route("DEMO-LOCK-ROUTE", 1, false));
        var active = routes.save(route("DEMO-LOCK-ROUTE", 2, true));
        var ids = List.of(b.getId(), a.getId());
        assertThatThrownBy(() -> locations.findAllByIdForUpdate(ids))
                .isInstanceOf(IllegalTransactionStateException.class);
        assertThatThrownBy(() -> routes.findFamilyAnchorForUpdate(anchor.getRouteCode()))
                .isInstanceOf(IllegalTransactionStateException.class);

        try (var executor = Executors.newSingleThreadExecutor()) {
            var pid = new CompletableFuture<Integer>();
            var waiter = transactions.execute(status -> {
                assertThat(locations.findAllByIdForUpdate(ids)).extracting(Location::getId)
                        .containsExactly(a.getId(), b.getId());
                assertThat(routes.findFamilyAnchorForUpdate(anchor.getRouteCode()).orElseThrow().getId())
                        .isEqualTo(anchor.getId());
                int holder = backendPid();
                // KEY SHARE conflicts with FOR UPDATE, so this also checks the lock strength.
                var blocked = submit(executor, pid, () -> jdbc.queryForObject(
                        "SELECT id FROM locations WHERE id = ? FOR KEY SHARE", Long.class, b.getId()));
                awaitBlocked(pid, holder);
                return blocked;
            });
            assertThat(waiter.get(8, TimeUnit.SECONDS)).isEqualTo(b.getId());

            var anchorPid = new CompletableFuture<Integer>();
            var anchorWaiter = transactions.execute(status -> {
                routes.findFamilyAnchorForUpdate(anchor.getRouteCode()).orElseThrow();
                int holder = backendPid();
                var blocked = submit(executor, anchorPid, () -> {
                    assertThat(jdbc.queryForObject("SELECT id FROM routes WHERE id = ? FOR UPDATE NOWAIT",
                            Long.class, active.getId())).isEqualTo(active.getId());
                    return jdbc.queryForObject("SELECT id FROM routes WHERE id = ? FOR KEY SHARE",
                            Long.class, anchor.getId());
                });
                awaitBlocked(anchorPid, holder);
                return blocked;
            });
            assertThat(anchorWaiter.get(8, TimeUnit.SECONDS)).isEqualTo(anchor.getId());
        }
    }

    private void contend(Supplier<?> winner, Supplier<?> loser, String constraint) throws Exception {
        try (var executor = Executors.newSingleThreadExecutor()) {
            var pid = new CompletableFuture<Integer>();
            var blocked = transactions.execute(status -> {
                int holder = backendPid();
                winner.get();
                var result = executor.submit(() -> catchThrowable(() -> transactions.execute(other -> {
                    jdbc.execute("SET LOCAL lock_timeout = '10s'");
                    pid.complete(backendPid());
                    return loser.get();
                })));
                awaitBlocked(pid, holder);
                return result;
            });
            assertPostgresFailure(blocked.get(8, TimeUnit.SECONDS), "23505", constraint);
        }
    }

    private <T> Future<T> submit(ExecutorService executor, CompletableFuture<Integer> pid, Supplier<T> work) {
        return executor.submit(() -> transactions.execute(status -> {
            jdbc.execute("SET LOCAL lock_timeout = '10s'");
            pid.complete(backendPid());
            return work.get();
        }));
    }

    private int backendPid() {
        return jdbc.queryForObject("SELECT pg_backend_pid()", Integer.class);
    }

    private void awaitBlocked(CompletableFuture<Integer> waiter, int holder) {
        try {
            int pid = waiter.get(5, TimeUnit.SECONDS);
            Instant deadline = Instant.now().plus(Duration.ofSeconds(5));
            while (Instant.now().isBefore(deadline)) {
                if (Boolean.TRUE.equals(jdbc.queryForObject("SELECT ? = ANY(pg_blocking_pids(?))",
                        Boolean.class, holder, pid))) {
                    return;
                }
                Thread.sleep(20);
            }
            throw new AssertionError("PostgreSQL did not observe the competing transaction waiting on the holder.");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError("Interrupted while observing the competing transaction.", exception);
        } catch (ExecutionException | TimeoutException exception) {
            throw new AssertionError("The competing transaction did not report its PostgreSQL backend.", exception);
        }
    }

    private void saveDefinition(Route route, List<Location> members) {
        for (int index = 0; index < members.size(); index++) {
            stops.save(new RouteStop(route, members.get(index), index, null, index * 10));
        }
    }

    private List<Long> stopLocationIds(Route route) {
        return stops.findAllByRoute_IdOrderByStopSequence(route.getId()).stream()
                .map(stop -> stop.getLocation().getId()).toList();
    }

    private long insertLocation(String code, String name, String telugu, String district, String type,
                                Object latitude, Object longitude) {
        return jdbc.queryForObject(INSERT_LOCATION, Long.class, code, name, telugu, district, type, latitude, longitude);
    }

    private long insertRoute(String code, int version, String type, String distance, Integer duration, boolean active) {
        return jdbc.queryForObject(INSERT_ROUTE, Long.class, code, version, "Fictional Route", type,
                distance, duration, active);
    }

    private long insertStop(long route, long location, int sequence, String distance, int offset) {
        return jdbc.queryForObject(INSERT_STOP, Long.class, route, location, sequence, distance, offset);
    }

    private static void rejected(Runnable statement, String state, String constraint) {
        assertPostgresFailure(catchThrowable(statement::run), state, constraint);
    }

    private static void assertPostgresFailure(Throwable failure, String state, String constraint) {
        assertThat(failure).isNotNull();
        while (failure.getCause() != null) {
            failure = failure.getCause();
        }
        assertThat(failure).isInstanceOfSatisfying(PSQLException.class, error -> {
            assertThat(error.getSQLState()).isEqualTo(state);
            if (constraint != null) {
                assertThat(error.getServerErrorMessage().getConstraint()).isEqualTo(constraint);
            }
        });
    }

    private static Location location(String code) {
        return new Location(code, "Fictional Location", null, "Fictional District", LocationType.VILLAGE,
                null, null, true, true);
    }

    private static Route route(String code, int version, boolean active) {
        return new Route(code, version, "Fictional Route", RouteType.VIA_VILLAGES, null, null, active, true);
    }

    private static BigDecimal decimal(String value) {
        return new BigDecimal(value);
    }
}
