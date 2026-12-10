# P0 implementation roadmap — 25 days

Scope: one fictional rural corridor with intermediate stops, both directions and a bypass. Prove the normal reservation and demand-first flows with driver and admin operations. P1 is deferred. The approved policy and design baseline is in [MR-PLAN-003](../decisions/APPROVED_TECHNICAL_BASELINE.md). Implementation begins only when authorized.

The current roadmap window is days 4–7. MR-BUILD-004 is independently accepted and published at `19ca288c2c38ef98c2fad6957f2cc2ad0922a709`. MR-BUILD-005-D independently accepted route catalog persistence and all nine catalog APIs. MR-BUILD-005 publication is pending developer review and manual commit and push. The Angular and CI foundations remain in this window. The day ranges are planning estimates. [Publication status](../../evidence/07-ship/README.md) · [MR-BUILD-005-D acceptance](../../evidence/05-review/MR-BUILD-005-D.md)

| Days | Deliverable | Exit checks |
| --- | --- | --- |
| 1–3 | MR-BUILD-001 Spring Boot foundation and version pinning. Define local development and independent PostgreSQL verification. | Foundation checks below with genuine logs. |
| 4–7 | MR-BUILD-002 identity and vehicle persistence, MR-BUILD-003 identity and bootstrap, then MR-BUILD-004-A through D for reconciliation, early audit, driver and vehicle management, followed by route versions and the planned Angular and CI foundation. | T-AUTH, T-API, T-ROUTE and T-DB executed against PostgreSQL 17 where applicable. |
| 8–14 | Trip schedule/confirm, OD fares, discovery, quotes, reservations, manifest, stop operations, walk-ins and exceptions. | T-SCHED, T-DISC, T-FARE, T-CAP, T-BOOK and T-STOP, including contention and rollback. Trip enablement requires MR4-D08 safety integration. |
| 15–19 | Read-only demand groups, driver commitment, offers, expiry, atomic acceptance, admin fares and reports. | T-DEMAND includes competing offers, same effective expiry and matched outcomes. Demand enablement requires MR4-D08 safety integration. |
| 20–23 | P0 OpenAPI/Postman, Playwright, mobile/accessibility, ten-client warm p95 and separate cold results. Prove full-stack local fallback. Verify cloud provider conditions and both live endpoints only when authorized. | Record T-API, T-E2E and T-RELEASE output, settings summary and local fallback instructions. |
| 24–25 | Resolve priority defects, gather genuine competition evidence and obtain release review. | Approved scope and reproducible release. Git and hosting actions require separate authorization. |

Use synthetic actors, a three-seat vehicle, A→B→C→D with planned offsets, a non-additive A→C fare, overlapping and reusable segments, a bypass/reverse direction, no-show/interruption and advance demand. Label all data as fictional. See [deployment](../architecture/DEPLOYMENT_ARCHITECTURE.md) for the fixed workload protocol and [traceability](TRACEABILITY_MATRIX.md) for named tests.

## MR-BUILD-001 — Spring Boot backend foundation

**Status** — Implemented and published at `b2bc600`. The foundation established Java 21 and Maven, PostgreSQL 17 verification, Flyway infrastructure, Hibernate validation, RFC 9457 problems and a minimal health probe. The original scope and verification plan follow. [Build evidence](../../evidence/03-build/MR-BUILD-001.md) · [Test evidence](../../evidence/04-test/MR-BUILD-001.md)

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

Implemented and published at `209a37e`. V1 implements the first three domain tables and their JPA mappings and repositories. This increment covers the V1 portion of T-DB. See [build evidence](../../evidence/03-build/MR-BUILD-002.md), [test evidence](../../evidence/04-test/MR-BUILD-002.md) and [review evidence](../../evidence/05-review/MR-BUILD-002.md).

## MR-BUILD-003 — Identity and JWT authentication

**Status** — Independently verified and published at `a0cf18e`. The developer confirmed live GitHub `main` and the matching local `HEAD` and `origin/main`. Earlier evidence records the verification and pre-commit state at the time it was collected.

Implements the five identity operations, current-account authorization, bounded single-instance throttling and the operator-only first-administrator command on V1. See the [backend guide](../../backend/README.md) and [build](../../evidence/03-build/MR-BUILD-003.md), [test](../../evidence/04-test/MR-BUILD-003.md) and [review](../../evidence/05-review/MR-BUILD-003.md) evidence.

The developer independently passed all 50 automated tests, started the packaged JAR on disposable PostgreSQL, verified all five business operations and seven planned negative cases in Postman, and confirmed V1 and persisted data integrity. This verifies the identity portion of T-AUTH and the covered T-API and T-DB checks. MR-BUILD-004 delivers driver and vehicle management and the early audit storage for administrator review. Transactional bootstrap auditing remains separately scoped. Comprehensive dependency vulnerability scanning, the full P0 performance workload and production operational security remain pending. Mockito dynamic agent compatibility remains a maintenance item. See the [independent verification](../../evidence/04-test/MR-BUILD-003.md#independent-developer-acceptance) and [open items](../../evidence/05-review/MR-BUILD-003.md#remaining-release-gates-and-maintenance).

## MR-BUILD-004 — Driver and vehicle management

The [architecture addendum](../decisions/MR-BUILD-004-ARCHITECTURE-ADDENDUM.md) is the decision record. All four increments below received separate authorization and are technically accepted.

| Increment | Scope and exit evidence |
| --- | --- |
| MR-BUILD-004-A | Accepted architecture reconciliation and developer review of the proposed physical and wire contracts. Documentation only. |
| MR-BUILD-004-B | Independently technically accepted on 9 December 2026. The developer passed all 64 tests on Java 21 and verified the packaged JAR, published identity operations, V1/V1.1 migration history and persisted defaults on disposable PostgreSQL 17. Publication was pending at that checkpoint. [Independent acceptance](../../evidence/04-test/MR-BUILD-004-B.md#independent-developer-acceptance) |
| MR-BUILD-004-C | Independently technically accepted. The developer passed all 82 tests on Java 21 twice, completed the 24 numbered manual objectives, and verified PostgreSQL revisions and state, migration integrity, packaged startup and restart, and disposable runtime cleanup. [Independent acceptance](../../evidence/04-test/MR-BUILD-004-C.md#independent-developer-acceptance) |
| MR-BUILD-004-D | Independently technically accepted on 10 December 2026. The developer accepted all four administrator operations after 102 passing tests, 36 of 36 selected packaged runtime scenarios, nine inspected audit events across two disposable sessions, and four of four restart checks. [Independent acceptance](../../evidence/04-test/MR-BUILD-004-D.md#independent-developer-acceptance) |
| Final acceptance | Technical acceptance is complete for A through D, with zero confirmed blocking defects. The combined evidence covers regressions, PostgreSQL concurrency and rollback, packaged API smoke and database integrity. The developer confirmed publication at `19ca288c2c38ef98c2fad6957f2cc2ad0922a709`. [Independent review](../../evidence/05-review/MR-BUILD-004-D.md#independent-developer-acceptance) |

The published MR-BUILD-004 baseline covers 14 independently accepted P0 APIs and four of 18 domain tables. The driver dashboard depends on genuine trip and booking data and remains outside this increment. A trip-free management release is possible. Enabling trip or demand workflows requires the [MR4-D08 eligibility and revocation proof](../architecture/IMPLEMENTATION_READINESS_CHECKLIST.md#mr-build-004-and-trip-release-gates). [Acceptance scope](ACCEPTANCE_CRITERIA.md#mr-build-004-planned-acceptance)

## MR-BUILD-005 — Route catalog and versioning

| Increment | Scope and status |
| --- | --- |
| A | Read-only architecture and contract reconciliation. The developer subsequently approved MR5-D01 and MR5-D02. |
| B | Independently technically accepted on 10 December 2026 after eight of eight verification stages, 113 passing Java 21 tests, 30 of 30 packaged smoke checks, and matching fingerprints for all eight tables across restart. Acceptance covers the additive V2 schema, legacy migration preservation, location and route-version persistence, ordered stops, row constraints and locking primitives. [Architecture decisions](../decisions/MR-BUILD-005-ARCHITECTURE-ADDENDUM.md) · [Independent test evidence](../../evidence/04-test/MR-BUILD-005-B.md#independent-developer-acceptance) |
| C | Authorized with MR5-D03 through MR5-D07 approval on 10 December 2026. Implements the nine catalog APIs, including complete route definitions, immutable directional versions, public catalog search, exact authorization and transactional audit. Codex verification passed. [C execution evidence](../../evidence/04-test/MR-BUILD-005-C.md) |
| D | Independently technically accepted on 10 December 2026 after 12 of 12 technical verification stages and 8 of 8 runtime stages. The developer passed 129 automated tests across 17 suites and 120 numbered runtime scenarios. Journey search depends on later trip and fare functionality. [D independent evidence](../../evidence/04-test/MR-BUILD-005-D.md) |

The developer independently accepted all 23 implemented P0 business APIs and seven implemented domain tables. Forty-two APIs and 11 domain tables remain. There are three production migrations.
