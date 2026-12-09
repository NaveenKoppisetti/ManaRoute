# MR-BUILD-003 — Test evidence

**8 December 2026 · OpenJDK 21.0.9 · Docker 29.10.1 · PostgreSQL 17.12**

The original build and R1 verification sections record Codex runs. The final section records the developer's independent acceptance results.

## Maven and PostgreSQL

Executed `java -version`, `docker info --format '{{.ServerVersion}}'`, `./mvnw -B -ntp dependency:resolve`, `./mvnw -o -B -ntp compile` and `./mvnw -B -ntp clean verify`. Maven ran from the backend directory. The final clean build completed in 28.423 seconds and reported **39 passed, 0 failures, 0 errors, 0 skipped**, including all 16 baseline tests.

| Suite | Passed | Verified |
| --- | ---: | --- |
| PostgresFoundationTest | 3 | Fresh migrations and restart, Hibernate rejection of unmigrated schema, minimal health, explicit auth paths and deny-by-default. |
| PostgresIdentityVehicleTest | 11 | V1 migration integrity, constraints, indexes, entity mapping, positive and negative lookups, rollback and row locks. |
| ApiExceptionHandlerTest | 2 | Safe validation and internal error problems. |
| PostgresAuthTest | 15 | Registration and rollback, normalized duplicate races, correct DTOs and states, UTF-8 password limits, login and account changes, profile access, rate limits, CORS, and standalone admin behavior with concurrent transactions. Includes a fault-injection check for the account-lookup 503. |
| JwtTokensTest | 6 | HS256, signature and trusted key ID, exact issuer and audience, required claim types, zero-skew expiration, key rotation overlap/removal and unsafe key configuration. |
| AuthRateLimiterTest | 2 | Concurrent quota consumption, bounded state and deterministic expiry. |

The first clean run exposed a numeric JWT subject accepted after library coercion and a preflight to an unimplemented path returning 200. A follow-up run confirmed both fixes and exposed a test assertion tied to the distinction between two JWT exception subclasses. The revised decoder keeps raw type rejection separate from verified claim equality. The final build passed the full suite.

## Packaged JAR smoke test

Ran a one-off local Python smoke harness from the backend directory. It invoked `docker run --rm` with `postgres:17`, a random loopback port and a temporary data filesystem, checked readiness with `pg_isready`, then started `java -jar target/manaroute-backend-0.1.0-SNAPSHOT.jar --server.address=127.0.0.1` with a random port and generated runtime secrets. Requests used Python's HTTP client. The harness queried only the disposable database with `docker exec … psql`, terminated the JAR and stopped its own container with `docker stop`. Docker removed that container.

| Check | Actual result | Safe response excerpt |
| --- | ---: | --- |
| Health | 200 | `status=UP` |
| Passenger registration | 201 | `userId="1", role=PASSENGER, active=true`, self-profile Location |
| Driver registration | 201 | `role=DRIVER, approvalStatus=PENDING, available=false, verificationStatus=PENDING` |
| Duplicate normalized email | 409 | `EMAIL_ALREADY_EXISTS` |
| Passenger login | 200 | `tokenType=Bearer, expiresInSeconds=1800, role=PASSENGER`, no-store |
| Pending driver and operator-provisioned admin login | 200 each | `role=DRIVER` and `role=ADMIN` |
| Authenticated self GET and PATCH | 200 each | Self `userId="1"`, PATCH cleared `phone` |
| Self-profile role injection | 400 | `VALIDATION_FAILED` |
| Missing bearer | 401 | `AUTH_REQUIRED` |
| Malformed bearer and existing JWT after account deactivation | 401 each | `INVALID_TOKEN` |
| Wrong password and unknown account | 401 each | `INVALID_CREDENTIALS` |
| Restricted Actuator and public admin registration | 403 each | `ACCESS_DENIED` |
| Approved and unapproved CORS preflights | 200 and 403 | Unapproved origin returned `ACCESS_DENIED` |

The packaged bootstrap command exited 0 on initial creation, 0 on repeat with different supplied credentials and 1 for a second account. No web listener opened even when the environment selected servlet mode. The original admin password still authenticated. Startup also rejected absent JWT key material, absent production CORS origins and a non-HTTPS production origin.

A warm login sample sent one login per account across ten concurrent local clients using BCrypt cost 12. All returned 200 and nearest-rank p95 was **529 ms**. This sample covers the login endpoint, while the full P0 workload and cold-start measurements remain pending.

## V1 and artifact verification

The JAR contained production V1 and excluded the foundation probe and JWT fixtures. Flyway recorded exactly one successful V1 migration on PostgreSQL 17.12. The test suite verified migration stability on restart and Hibernate schema validation. The packaged database held exactly one fictional administrator and had no `audit_logs` table.

`git diff --exit-code HEAD -- backend/src/main/resources/db/migration/V1__identity_and_vehicles.sql` passed. Both the working-tree and baseline blob IDs are `80a91ce743994dfe5720e31551db428f5b47c4d9`. Test and smoke database connections targeted disposable instances. The persistent development database, its Docker resources and the confidential environment file were outside verification.

OpenAPI and the Postman collection parsed successfully. Local references resolved, the collection contained all five identity operations plus the health probe, and secret variables were empty. Codex executed this HTTP smoke through the Python harness and checked the Postman collection structurally.

## Independent review verification

Codex ran `./mvnw -B -ntp clean verify` from `backend/` with disposable PostgreSQL 17 Testcontainers and generated test secrets. Maven reported **50 passed, 0 failures, 0 errors, 0 skipped**, including the original 39 checks and 11 new regression tests. The run completed in 31.507 seconds. The original packaged smoke results above belong to the initial implementation run.

| Suite | Passed |
| --- | ---: |
| PostgresFoundationTest | 3 |
| PostgresIdentityVehicleTest | 11 |
| ApiExceptionHandlerTest | 5 |
| PostgresAuthTest | 18 |
| JwtTokensTest | 10 |
| AuthRateLimiterTest | 3 |

### New regression tests

| Finding | Test names |
| --- | --- |
| RV-018 | `acceptsExactlyThirtyMinutesAndRejectsOneSecondMore`, `rejectsExpirationAtOrBeforeIssuedAt`, `rejectsFutureAndMalformedNotBeforeClaims`, `rejectsMalformedAndOverflowingTimestampsBeforeConversion` |
| RV-029 | `identityProblemsPreserveCorsAndBearerHeadersWithNoStore`. Existing profile, throttling and generic problem checks now also assert cache protection and relevant response headers. |
| RV-032 | `wrappedDatabaseConnectionFailureReturnsSanitizedUnavailableProblem`, `lockAndSerializationFailuresKeepTheRetryableTransactionProblem`, `unrelatedPersistenceAndTransactionFailuresRemainInternalErrors`, `profilePatchReturnsUnavailableWhenItsTransactionCannotStart`, `unexpectedPersistenceFailureDuringBearerLookupRemainsAnInternalError` |
| RV-035 | `backwardClockMovementDoesNotResetOrShortenActiveQuotas` |

The database failure cases use injected exceptions in MVC and in the PostgreSQL-backed HTTP suite. They cover recognizable connectivity and transaction-start failures, retryable PostgreSQL conflicts, and persistence failures that must remain internal errors. Error response assertions check for sanitized bodies and no-store while preserving CORS, WWW-Authenticate and Retry-After where applicable. PostgreSQL-backed registration and bootstrap coverage still runs against disposable databases.

The final diff passed whitespace and index checks. Production V1 matches the authorized Git blob `80a91ce743994dfe5720e31551db428f5b47c4d9` byte-for-byte in both the working tree and the repackaged JAR. The JAR contains only the existing V1 production migration. The correction set is unstaged on `main` at `209a37eb7cec9f1081cda32e6bf67d6edd890c11`.

## Independent developer acceptance

The developer supplied these results after completing independent source review, automated testing, manual verification and cleanup.

### Automated verification · 8 December 2026

The developer ran `./mvnw -B -ntp clean verify` with Java 21.0.9, Spring Boot 4.2.0, Docker Engine 29.10.1 and PostgreSQL 17.12. Maven compiled 30 production Java files and 8 test Java files, generated the executable Spring Boot JAR and completed in **33.076 seconds**. All R1 corrections were independently reviewed and tested.

| Suite | Passed |
| --- | ---: |
| PostgresFoundationTest | 3 |
| PostgresIdentityVehicleTest | 11 |
| ApiExceptionHandlerTest | 5 |
| PostgresAuthTest | 18 |
| JwtTokensTest | 10 |
| AuthRateLimiterTest | 3 |
| **Total** | **50** |

Maven reported **0 failures, 0 errors and 0 skipped**.

### Packaged application startup · 9 December 2026

The packaged application started in **3.729 seconds** with the `dev` profile, bound to `127.0.0.1:8080`. It used the disposable PostgreSQL container `manaroute-auth-smoke`, database `manaroute_auth_smoke`, and database port `5433`. The developer used ephemeral database credentials and generated JWT signing material with a cryptographically secure source. Flyway recorded exactly one successful V1 migration and Hibernate schema validation succeeded. The persistent development database stayed stopped and untouched.

### Manual HTTP verification · 9 December 2026

| Developer-operated Postman request | Observed status and error code | Local response time |
| --- | --- | ---: |
| Health check | 200 | 127 ms |
| Passenger registration | 201 | 465 ms |
| Driver registration | 201 | 390 ms |
| Passenger login | 200 | 493 ms |
| Pending driver login | 200 | 367 ms |
| Authenticated driver profile GET | 200 | 80 ms |
| Authenticated profile PATCH | 200 | 105 ms |
| Explicit null phone PATCH | 200 | 44 ms |
| Missing JWT | 401 AUTH_REQUIRED | 50 ms |
| Invalid JWT | 401 INVALID_TOKEN | 35 ms |
| Incorrect password | 401 INVALID_CREDENTIALS | 414 ms |
| Normalized duplicate email | 409 EMAIL_ALREADY_EXISTS | 430 ms |
| Unauthorized role modification | 400 VALIDATION_FAILED | 53 ms |
| Public administrator registration | 403 ACCESS_DENIED | 73 ms |
| Restricted Actuator env endpoint | 403 ACCESS_DENIED | 17 ms |

All five business operations returned the expected successful responses. All seven planned negative security checks passed. A separate browser request to the root endpoint returned `403 ACCESS_DENIED`. Each recorded latency is a single local observation. Full P0 performance verification remains pending.

### PostgreSQL integrity and cleanup · 9 December 2026

The developer's read-only PostgreSQL queries confirmed:

- The database held two users, one passenger and one driver, one driver profile and one vehicle. It held zero administrator accounts, and the duplicate registration created no extra account.
- The driver role stayed `DRIVER` after the attempted change. The edited name persisted, and PostgreSQL stored the cleared phone as SQL `NULL`. Approval remained `PENDING` and availability remained `false`.
- The vehicle remained an `AUTO` with `PENDING` verification and a submitted passenger capacity of 3. Its registration number was normalized.
- Both password hashes had the BCrypt prefix `$2a$12$` and length 60. Flyway showed exactly one successful V1 migration.

The developer stopped Spring Boot and verified that port `8080` had no listener. The disposable PostgreSQL container was removed, the original persistent PostgreSQL container was preserved and stopped, and the signing material was no longer in use by a running application. All implementation changes were retained locally.
