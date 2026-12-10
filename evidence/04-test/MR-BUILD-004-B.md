# MR-BUILD-004-B — Test evidence

**9 December 2026 · OpenJDK 21.0.9 · Docker 29.10.1 · PostgreSQL 17.12**

## Clean build

Ran `./mvnw -B -ntp clean verify` from `backend/`. The initial run passed 63 tests with Java release 21 compilation but inherited Java 24 for Maven and Surefire. The final run selected OpenJDK 21.0.9 explicitly through `JAVA_HOME`, included the insert-only repository regression, and completed with **BUILD SUCCESS in 34.549 s**. Surefire reports confirmed Java 21.0.9 for all ten suites. PostgreSQL tests used disposable Testcontainers instances.

| Suite | Passed | Failures | Errors | Skipped |
| --- | ---: | ---: | ---: | ---: |
| PostgresFoundationTest | 3 | 0 | 0 | 0 |
| PostgresIdentityVehicleTest | 11 | 0 | 0 | 0 |
| PostgresAuthTest | 18 | 0 | 0 | 0 |
| ApiExceptionHandlerTest | 5 | 0 | 0 | 0 |
| AuthRateLimiterTest | 3 | 0 | 0 | 0 |
| JwtTokensTest | 10 | 0 | 0 | 0 |
| PostgresV1UpgradeTest | 1 | 0 | 0 | 0 |
| PostgresAuditFoundationTest | 9 | 0 | 0 | 0 |
| DriverProfileRevisionTest | 3 | 0 | 0 | 0 |
| AuditLogRepositoryTest | 1 | 0 | 0 | 0 |
| **Total** | **64** | **0** | **0** | **0** |

Two baseline suites needed latest-schema adjustments. `PostgresFoundationTest` expects V1.1 between V1 and the repeatable probe. `PostgresIdentityVehicleTest` expects four mapped tables and entities, both migration history rows, the published V1 checksum and the additional constraints and defaults. The earlier schema, restart, persistence, rollback and independent row-lock assertions remain. `PostgresV1UpgradeTest` retains a dedicated actual V1-only path using Flyway's target version. It compares all legacy business columns and timestamps, checks the fixture hash by SQL equality, and verifies the upgrade defaults and initially empty audit table.

## PostgreSQL transaction results

- A test-owned transaction flushed a locked vehicle change, appended an audit row, committed, and read both results on a new transaction boundary. Driver and vehicle audit metadata matched the fixed field sets, nullable approval metadata and decimal-string precision.
- A failure after the insert removed the previously flushed mutation and audit row. Separately, a positive but nonexistent actor ID caused PostgreSQL SQLSTATE `23503` on `fk_audit_logs_actor` after the vehicle write was flushed. Both the earlier state and revision survived and no audit record remained.
- Calling the writer without an owning transaction failed. SQL checks covered audit identity, database timestamp, optional actor schema capability, actor delete restriction, positive target IDs, nonblank names, JSON object shape and ordered history indexes.
- Tests covered zero, negative and null revisions, the BIGINT limit, overflow before state change, genuine no-ops, restoration of an earlier value with a higher revision, and hold persistence independently of ordinary active status. Restart retained committed audit history.

## Scripted packaged JAR smoke

Inspected the executable archive with Python `zipfile`, compared packaged SQL bytes directly with sources, and recomputed the V1 Git blob. The smoke script's first artifact check compared a sorted list to the wrong expected lexical order and stopped before Docker startup. The corrected check passed and the script completed.

The smoke used a separate `postgres:17` container with a loopback-only random port and temporary database storage, PostgreSQL 17.12, and a Java 21 packaged-JAR process on a random loopback port. It generated database credentials, a fictional account password and signing material at runtime. It used HTTP requests for the existing routes and read-only SQL inspection for migrations and persisted results. The script stopped its own processes and verified removal of its disposable container.

| Check | Observed result |
| --- | --- |
| Artifact | V1 and V1.1 matched their sources byte-for-byte. The packaged V1 Git blob was `80a91ce743994dfe5720e31551db428f5b47c4d9`. The probe migration, fixture classes, test classes and environment files were absent. Smoke credentials were generated after packaging. |
| Fresh startup | Flyway applied V1 and V1.1 in order. V1 checksum was `-449873355` and V1.1 checksum was `-1944534620`. Hibernate initialized with schema validation. |
| Legacy identity and security | Health 200. Passenger and driver registration 201 with existing response shapes. Both logins, self GET and PATCH returned 200. Missing bearer returned 401 `AUTH_REQUIRED`. The unimplemented driver route and restricted actuator returned 403 `ACCESS_DENIED`. |
| Database defaults | Both revisions zero. Driver and vehicle pending, availability false, ordinary active true, administrative hold false, capacity 3, and the audit table empty. |
| Packaged restart | Health 200, identical installed migration rows, both fictional users retained, and audit still empty. |

## Independent developer acceptance

The developer supplied the results below after independently reviewing and technically accepting MR-BUILD-004-B on 9 December 2026. The earlier build and scripted smoke above are the agent's execution records. [Build evidence](../03-build/MR-BUILD-004-B.md#independent-technical-acceptance) · [Review evidence](../05-review/MR-BUILD-004-B.md#independent-developer-acceptance)

### Formal build

The developer ran `./mvnw -B -ntp clean verify` using Homebrew OpenJDK 21.0.9, Maven Wrapper 3.9.11, Spring Boot 4.2.0 and PostgreSQL 17.12. The formal run finished at **12:26:00 IST** with **BUILD SUCCESS in 34.990 s**. All **64 tests passed**, with zero failures, errors or skipped tests.

| Suite | Passed |
| --- | ---: |
| PostgresV1UpgradeTest | 1 |
| PostgresFoundationTest | 3 |
| JwtTokensTest | 10 |
| AuthRateLimiterTest | 3 |
| PostgresAuthTest | 18 |
| PostgresAuditFoundationTest | 9 |
| PostgresIdentityVehicleTest | 11 |
| DriverProfileRevisionTest | 3 |
| ApiExceptionHandlerTest | 5 |
| AuditLogRepositoryTest | 1 |
| **Total** | **64** |

A supplementary independent execution on Java 24.0.2 also passed all 64 tests in 35.557 s. The developer explicitly set `JAVA_HOME` to the installed Homebrew OpenJDK 21 directory for formal acceptance. Java 21 remains the approved runtime baseline. The environment correction required no source changes.

### Packaged artifact and startup

The developer inspected `backend/target/manaroute-backend-0.1.0-SNAPSHOT.jar`, approximately 59 MB. Both migrations matched their source files byte-for-byte. The working-tree and published V1 Git blobs matched `80a91ce743994dfe5720e31551db428f5b47c4d9`.

| Migration | Source and packaged SHA-256 |
| --- | --- |
| V1 | `0151a67535225ff4f30292665c9a0e68a4f2bd69a212ad0a3c84b2248be7a96d` |
| V1.1 | `c03b55d7e25ab54961f638702138357d0479a8a2cfe5bcb587e1fa87da99f77b` |

The targeted archive checks confirmed the absence of the test-only foundation migration, test fixtures, test classes and environment files. Comprehensive secret and dependency vulnerability scanning remain pending.

The developer launched the JAR on Java 21 against the disposable `manaroute-audit-smoke` PostgreSQL container. The first startup applied V1 and V1.1 and initialized Hibernate, then rejected a temporary JWT verification-key setting that used a colon where an equals sign was required. The developer corrected the runtime setting. The second startup validated both migrations at schema version 1.1 without reapplying them, initialized Hibernate, accepted the JWT configuration and started Tomcat on port 8080. ManaRouteApplication reported 3.526 s startup. The correction was limited to runtime configuration.

### Independent Postman smoke

| Request | Observed result | Local time |
| --- | --- | ---: |
| GET `/actuator/health` | 200 | 123 ms |
| POST `/api/v1/auth/register/passenger` | 201 | 557 ms |
| POST `/api/v1/auth/register/driver` | 201 | 430 ms |
| POST `/api/v1/auth/login` | 200 | 528 ms |
| GET `/api/v1/users/me` | 200 | 46 ms |
| PATCH `/api/v1/users/me` | 200 | 103 ms |
| GET `/actuator/env` | 403 `ACCESS_DENIED` | 14 ms |
| GET `/api/v1/users/me` without a bearer token | 401 `AUTH_REQUIRED` | 46 ms |

The seven planned checks and the additional missing-bearer check passed. The first driver registration request put vehicle fields at the top level and returned 400 `VALIDATION_FAILED` in 48 ms. The developer checked the existing DTO and OpenAPI contract and retried with those fields inside the `vehicle` object, which returned the 201 above without a source change. All five published business operations were exercised. These timings are single local observations. Concurrent-load and p95 performance verification remain pending. [Published identity API](../../docs/api/identity.openapi.yaml)

### PostgreSQL inspection and cleanup

The developer found four production tables, `users`, `driver_profiles`, `vehicles` and `audit_logs`, plus `flyway_schema_history` for infrastructure metadata. Each migration appeared exactly once.

| Version | Description | Checksum | Installed rank | Success |
| --- | --- | ---: | ---: | --- |
| 1 | identity and vehicles | -449873355 | 1 | true |
| 1.1 | audit foundation | -1944534620 | 2 | true |

The database held two users, one driver profile, one vehicle, zero administrator accounts and zero audit rows. Driver profile 1 belonged to user 2 and had status `PENDING`, availability false, a null approval timestamp and revision zero. Vehicle 1 belonged to driver profile 1 and was an active `AUTO` with capacity 3, verification `PENDING`, revision zero and administrative hold false. The name and phone changes persisted without advancing the driver or vehicle revision. The HTTP smoke exercised the published identity routes and performed no administrator mutation. Independent proof of audit insertion and rollback came from the real PostgreSQL integration tests.

The developer confirmed that the disposable `manaroute-audit-smoke` container was removed, the persistent `manaroute-postgres` container was preserved and remained stopped, and no listeners were observed on ports 5433 and 8080. The temporary JWT verification-key and database-password environment variables were cleared. The authorized implementation inventory was preserved and the tracked whitespace check passed. Cleanup of Postman credentials was outside the reported verification.
