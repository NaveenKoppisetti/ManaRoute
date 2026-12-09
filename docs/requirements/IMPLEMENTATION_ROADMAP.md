# P0 implementation roadmap — 25 days

Scope: one fictional rural corridor with intermediate stops, both directions and a bypass. Prove the normal reservation and demand-first flows with driver and admin operations. P1 is deferred. The approved policy and design baseline is in [MR-PLAN-003](../decisions/APPROVED_TECHNICAL_BASELINE.md). Implementation begins only when authorized.

| Days | Deliverable | Exit checks |
| --- | --- | --- |
| 1–3 | MR-BUILD-001 Spring Boot foundation and version pinning. Define local development and independent PostgreSQL verification. | Foundation checks below with genuine logs. |
| 4–7 | MR-BUILD-002 identity and vehicle persistence, MR-BUILD-003 identity services and operator provisioning, then Angular and CI foundation, driver/vehicle approval and route versions. | T-AUTH, T-ROUTE and T-DB executed against PostgreSQL 17 where applicable. |
| 8–14 | Trip schedule/confirm, OD fares, discovery, quotes, reservations, manifest, stop operations, walk-ins and exceptions. | T-SCHED, T-DISC, T-FARE, T-CAP, T-BOOK and T-STOP, including contention and rollback. |
| 15–19 | Read-only demand groups, driver commitment, offers, expiry, atomic acceptance, admin fares and reports. | T-DEMAND includes competing offers, same effective expiry and matched outcomes. |
| 20–23 | P0 OpenAPI/Postman, Playwright, mobile/accessibility, ten-client warm p95 and separate cold results. Prove full-stack local fallback. Verify cloud provider conditions and both live endpoints only when authorized. | Record T-API, T-E2E and T-RELEASE output, settings summary and local fallback instructions. |
| 24–25 | Resolve priority defects, gather genuine competition evidence and obtain release review. | Approved scope and reproducible release. Git and hosting actions require separate authorization. |

Use synthetic actors, a three-seat vehicle, A→B→C→D with planned offsets, a non-additive A→C fare, overlapping and reusable segments, a bypass/reverse direction, no-show/interruption and advance demand. Label all data as fictional. See [deployment](../architecture/DEPLOYMENT_ARCHITECTURE.md) for the fixed workload protocol and [traceability](TRACEABILITY_MATRIX.md) for named tests.

## MR-BUILD-001 — Spring Boot backend foundation

**Plan only.** After separate authorization, build a minimal package-by-feature Spring Boot service for Java 21. Prove Maven, PostgreSQL 17 connectivity, Flyway infrastructure, Hibernate validation, an RFC 9457 error foundation, a minimal health probe, and a repeatable test loop. Domain migrations, auth/business endpoint implementation, the Angular application, broad CI setup, and deployment belong to later increments.

### Prerequisites and planned changes

- Select and record a Java 21-compatible Spring Boot BOM, Maven wrapper, Flyway PostgreSQL support, driver and Testcontainers versions. Check them when implementation is authorized. Run PostgreSQL checks only against a disposable PostgreSQL 17 database. Use Docker through Testcontainers where available.
- Map runtime application and DB configuration using the existing example variable names (APP_NAME, SERVER_PORT, SPRING_PROFILES_ACTIVE, DB_URL, DB_USERNAME, DB_PASSWORD and APP_TIMEZONE). Supply secret values through the process environment. Keep timestamps in UTC and Asia/Kolkata for presentation. Spring need not read a local .env.
- Use a package-by-feature structure under the chosen base package. Keep shared API errors and bootstrap config small. Add only foundational dependencies: Web, Security, Validation, JPA, PostgreSQL, Flyway, Actuator and test tooling. Disable Swagger and unnecessary management surfaces for this task. Configure default-deny access and a minimal health probe without DB or environment details in its response.

| Expected file or location | Purpose |
| --- | --- |
| backend/pom.xml, backend/mvnw, backend/mvnw.cmd, backend/.mvn/wrapper/maven-wrapper.properties | Pin compatible dependencies and compiler release 21. Provide a reproducible wrapper. |
| backend/src/main/java/com/manaroute/ManaRouteApplication.java and config/ | Bootstrap Spring Boot, component discovery, default-deny policy and minimal probe access. Base package is a proposed implementation name. |
| backend/src/main/java/com/manaroute/common/api/ | Centralized ProblemDetail/error handling with stable code, trace ID, and safe response details. |
| backend/src/main/resources/application.yml and db/migration/README.md | Map environment variables, enable Flyway, enforce Hibernate ddl-auto=validate and document the migration location. First domain migration belongs to the domain increment. |
| backend/src/test/java/com/manaroute/ and backend/src/test/resources/ | Application context, health/access and PostgreSQL Testcontainers checks. A test-only migration fixture can prove fresh migration and restart without adding a production domain migration. |
| backend/README.md | Runtime variable mapping, version selection and repeatable local verification. |

The Actuator health probe is operational and outside the 65 product API operations under /api/v1. Restrict exposure to the health response. Reserve tests for representative problems and protected/unknown surfaces. Use fixture errors or an approved later product endpoint to exercise centralized validation without adding a debug product route.

### Acceptance and future verification commands

1. Build runs on Java 21 through the wrapper from a fresh checkout. Capture `java -version`, `./mvnw --version` and, from backend, `./mvnw -B -ntp verify`.
2. Tests start isolated PostgreSQL 17, apply a test-only Flyway fixture, restart cleanly and show expected migration history with Hibernate validation enabled. Confirm no schema auto-update and no production data touched. Run with `./mvnw -B -ntp verify` and capture actual test names/results.
3. Against a separately provisioned disposable database with environment inputs supplied, use `./mvnw spring-boot:run`, then `curl --fail --silent --show-error http://127.0.0.1:8080/actuator/health` for status UP with no sensitive details. No verification is claimed from this planning task.
4. MockMvc tests verify approved health access, default-deny behavior, safe problem details and stable codes at the relevant boundary. Record dependencies, environment prerequisites, results and limitations. Keep public product routes, credentials and unnecessary P1 dependencies out of the foundation.

## MR-BUILD-002 — Identity and vehicle database foundation

V1 implements the first three domain tables and their JPA mappings and repositories. This increment covers the V1 portion of T-DB. See [build evidence](../../evidence/03-build/MR-BUILD-002.md), [test evidence](../../evidence/04-test/MR-BUILD-002.md) and [review evidence](../../evidence/05-review/MR-BUILD-002.md).

## MR-BUILD-003 — Identity and JWT authentication

**Status** — Independently verified on 9 December 2026 and ready for developer commit review. Publication is pending.

Implements the five identity operations, current-account authorization, bounded single-instance throttling and the operator-only first-administrator command on V1. See the [backend guide](../../backend/README.md) and [build](../../evidence/03-build/MR-BUILD-003.md), [test](../../evidence/04-test/MR-BUILD-003.md) and [review](../../evidence/05-review/MR-BUILD-003.md) evidence.

The developer independently passed all 50 automated tests, started the packaged JAR on disposable PostgreSQL, verified all five business operations and seven planned negative cases in Postman, and confirmed V1 and persisted data integrity. This verifies the identity portion of T-AUTH and the covered T-API and T-DB checks. Driver and vehicle onboarding, approval, verification and their owner and admin authorization checks belong to subsequent increments. Durable V7 audit recording, comprehensive dependency vulnerability scanning and the full P0 performance workload remain pending. Production operational security remains a release gate, and Mockito dynamic agent compatibility remains a maintenance item. See the [independent verification](../../evidence/04-test/MR-BUILD-003.md#independent-developer-acceptance) and [open items](../../evidence/05-review/MR-BUILD-003.md#remaining-release-gates-and-maintenance).
