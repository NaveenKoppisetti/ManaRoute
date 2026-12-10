package com.manaroute;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.manaroute.config.ApplicationProperties;
import fixtures.manaroute.FoundationProbeEntity;
import fixtures.manaroute.JwtTestKeys;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.tool.schema.spi.SchemaManagementException;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers
class PostgresFoundationTest {

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17")
            .withDatabaseName("manaroute_foundation_test")
            .withUsername("foundation_test")
            .withPassword(UUID.randomUUID().toString());

    @Test
    void migratesFreshPostgresAndRestartsWithoutReapplyingTheFixture() {
        List<Map<String, Object>> installedMigrations;
        try (var first = start("migration_check")) {
            var jdbc = first.getBean(JdbcTemplate.class);
            assertThat(jdbc.queryForObject("SHOW server_version_num", Integer.class))
                    .isBetween(170000, 179999);
            assertThat(jdbc.queryForObject("SELECT id FROM migration_check.foundation_probe", Long.class))
                    .isEqualTo(1L);
            installedMigrations = migrationHistory(jdbc);
            assertThat(installedMigrations).satisfiesExactly(
                    production -> assertThat(production)
                            .containsEntry("version", "1")
                            .containsEntry("script", "V1__identity_and_vehicles.sql")
                            .containsEntry("success", true),
                    audit -> assertThat(audit)
                            .containsEntry("version", "1.1")
                            .containsEntry("script", "V1_1__audit_foundation.sql")
                            .containsEntry("success", true),
                    catalog -> assertThat(catalog)
                            .containsEntry("version", "2")
                            .containsEntry("script", "V2__route_catalog_and_versioning.sql")
                            .containsEntry("success", true),
                    fixture -> assertThat(fixture)
                            .containsEntry("version", null)
                            .containsEntry("script", "R__foundation_probe.sql")
                            .containsEntry("success", true));

            var entities = first.getBean(EntityManagerFactory.class);
            assertThat(entities.getProperties().get("hibernate.hbm2ddl.auto")).isEqualTo("validate");
            assertThat(entities.getMetamodel().entity(FoundationProbeEntity.class)).isNotNull();
            assertThat(first.getBean(ApplicationProperties.class).presentationZone())
                    .isEqualTo(ZoneId.of("Asia/Kolkata"));
        }
        try (var restarted = start("migration_check")) {
            assertThat(migrationHistory(restarted.getBean(JdbcTemplate.class))).isEqualTo(installedMigrations);
        }
    }

    @Test
    void hibernateRejectsAnUnmigratedSchema() {
        assertThatThrownBy(() -> start("missing_fixture", "--spring.flyway.enabled=false",
                "--logging.level.org.springframework.boot.SpringApplication=OFF").close())
                .hasRootCauseInstanceOf(SchemaManagementException.class)
                .hasStackTraceContaining("missing table");
    }

    @Test
    void publicHealthReturnsOnlyStatusAndOtherRequestsAreDenied() throws Exception {
        try (var application = start("security_check", "--manaroute.presentation-zone=UTC");
             var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()) {
            assertThat(application.getBeansOfType(UserDetailsService.class)).isEmpty();
            assertThat(application.getBean(ApplicationProperties.class).presentationZone())
                    .isEqualTo(ZoneId.of("UTC"));

            int port = ((ServletWebServerApplicationContext) application).getWebServer().getPort();
            var health = request(client, port, "GET", "/actuator/health");
            assertThat(health.statusCode()).isEqualTo(200);
            var json = JsonMapper.builder().build();
            assertThat(json.readTree(health.body())).isEqualTo(json.readTree("{\"status\":\"UP\"}"));

            assertDenied(request(client, port, "GET", "/actuator/env"), json);
            assertDenied(request(client, port, "GET", "/actuator/health/liveness"), json);
            assertDenied(request(client, port, "GET", "/api/v1/bookings?secret=sample"), json);
            assertDenied(request(client, port, "POST", "/actuator/health"), json);
            assertThat(request(client, port, "GET", "/api/v1/users/me").statusCode()).isEqualTo(401);
            assertThat(request(client, port, "POST", "/api/v1/auth/login").statusCode()).isEqualTo(400);
            assertDenied(request(client, port, "POST", "/api/v1/auth/register/admin"), json);
        }
    }

    private ConfigurableApplicationContext start(String schema, String... overrides) {
        var args = new ArrayList<>(List.of(
                "--server.port=0",
                "--server.address=127.0.0.1",
                "--spring.datasource.url=" + postgres.getJdbcUrl(),
                "--spring.datasource.username=" + postgres.getUsername(),
                "--spring.datasource.password=" + postgres.getPassword(),
                "--spring.flyway.locations=classpath:db/migration,classpath:db/foundation-test-migration",
                "--spring.flyway.default-schema=" + schema,
                "--spring.jpa.properties.hibernate.default_schema=" + schema
        ));
        args.addAll(JwtTestKeys.ARGUMENTS);
        Collections.addAll(args, overrides);
        return new SpringApplicationBuilder(ManaRouteApplication.class, ProbeConfiguration.class)
                .run(args.toArray(String[]::new));
    }

    private List<Map<String, Object>> migrationHistory(JdbcTemplate jdbc) {
        return jdbc.queryForList("""
                SELECT installed_rank, version, script, checksum, installed_on, success
                  FROM migration_check.flyway_schema_history
                 WHERE type = 'SQL'
                 ORDER BY installed_rank
                """);
    }

    private HttpResponse<String> request(HttpClient client, int port, String method, String path)
            throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .method(method, HttpRequest.BodyPublishers.noBody())
                .timeout(Duration.ofSeconds(5))
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private void assertDenied(HttpResponse<String> response, JsonMapper json) {
        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(response.headers().firstValue("Content-Type").orElseThrow())
                .startsWith(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        assertThat(response.headers().firstValue("Set-Cookie")).isEmpty();
        var problem = json.readTree(response.body());
        assertThat(problem.path("status").asInt()).isEqualTo(403);
        assertThat(problem.path("code").asString()).isEqualTo("ACCESS_DENIED");
        String traceId = problem.path("traceId").asString();
        assertThat(UUID.fromString(traceId)).isNotNull();
        assertThat(problem.path("instance").asString()).isEqualTo("urn:manaroute:request:" + traceId);
        assertThat(response.body()).doesNotContain("secret", "StackTrace", "sample");
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EntityScan(basePackageClasses = {ManaRouteApplication.class, FoundationProbeEntity.class})
    static class ProbeConfiguration {
    }
}
