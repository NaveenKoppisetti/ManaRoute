# MR-BUILD-004-C — Test evidence

**9 December 2026 · Homebrew OpenJDK 21.0.9 · Maven Wrapper 3.9.11 · PostgreSQL 17.12**

## Clean build

Explicitly selected `/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home` for `JAVA_HOME` and placed its `bin` on `PATH` for the command. Verified `java -version` and `./mvnw -version`. From `backend/`, ran `./mvnw -B -ntp clean verify`. The first complete run passed 79 tests. After adding a bounded-lock test and two owner-edit unit tests, the final run returned **BUILD SUCCESS in 44.613 s** with **82 passed, zero failures, zero errors and zero skipped**.

| Suite | Tests passed |
| --- | ---: |
| PostgresV1UpgradeTest | 1 |
| PostgresFoundationTest | 3 |
| JwtTokensTest | 10 |
| AuthRateLimiterTest | 3 |
| PostgresDriverManagementTest | 16 |
| PostgresAuthTest | 18 |
| PostgresAuditFoundationTest | 9 |
| VehicleOwnerEditTest | 2 |
| PostgresIdentityVehicleTest | 11 |
| DriverProfileRevisionTest | 3 |
| ApiExceptionHandlerTest | 5 |
| AuditLogRepositoryTest | 1 |
| **Total** | **82** |

The existing 64 regression behaviors were retained. The baseline authorization test now checks denial of the still unimplemented dashboard where it previously checked denial of the newly authorized driver profile. No other baseline test changed. The new integration suite exercises all five management routes, database-backed role and state checks, CORS, ownership, strict JSON and byte limits, revision defaults, no-ops and overflow, registration normalization and conflicts, material resets and hold preservation. The owner-edit unit tests verify combined changes advance once and overflow leaves all values intact.

### Real PostgreSQL contention and rollback

The test owns blocker rows on independent JDBC connections and confirms waiting HTTP transactions through `pg_blocking_pids`. A profile change committed while availability was waiting, and the request re-read the now-suspended profile and returned 403. An owner edit waiting on the vehicle already held the profile lock, verified with an independent `FOR UPDATE NOWAIT` attempt. Two transactions submitted the same normalized registration across different owners and received one 201 and one 409, with one stored vehicle. Concurrent disjoint edits advanced revisions 1 and 2 without losing either change. Identical concurrent edits both returned revision 3 after one effective write. The five-second lock timeout returned a sanitized 503 and left state unchanged. A database registration conflict also preserved the entire prior vehicle, including verification, hold, timestamp and revision.

The approval change used an isolated fixture transaction. This does not exercise a future production administrator command. No owner-side action produced an administrator audit event.

## Scripted packaged-JAR smoke

Inspected the executable archive and verified both packaged migration files against source bytes. V1 retained Git blob `80a91ce743994dfe5720e31551db428f5b47c4d9` and SHA-256 `0151a67535225ff4f30292665c9a0e68a4f2bd69a212ad0a3c84b2248be7a96d`. V1.1 retained SHA-256 `c03b55d7e25ab54961f638702138357d0479a8a2cfe5bcb587e1fa87da99f77b`. The archive contained only the two production SQL migrations. The probe, test classes, test fixtures and environment files were absent. Temporary credentials were generated only at runtime, after packaging.

Launched the JAR with Java 21 against a separate disposable PostgreSQL 17.12 container. Both ports were bound to loopback. Generated temporary credentials and used the required equals-sign JWT key delimiter. The scripted client did not print credentials or response tokens.

| HTTP check | Observed status and sanitized result | Local time |
| --- | --- | ---: |
| Health, first startup and restart | 200, status UP | 78 ms, 74 ms |
| Passenger registration | 201, existing DTO | 381 ms |
| Owner and second driver registrations | 201 each, original nested DTOs | 332 ms, 314 ms |
| Driver and passenger login | 200 each | 404 ms, 307 ms |
| Own account GET and PATCH | 200 each, account name updated | 19 ms, 24 ms |
| Own driver profile | 200, pending with revision `"0"` | 15 ms |
| Pending availability enable and permitted disable | 403 DRIVER_NOT_APPROVED, 200 with revision `"0"` | 25 ms, 12 ms |
| List owned vehicles | 200, returned only the owner's vehicle | 15 ms |
| Register additional own vehicle | 201, canonical registration, PENDING, active, no hold, revision `"0"` | 15 ms |
| Approved availability enable and repeat | 200 each with revision `"2"`, after fixture revision 1 | 10 ms, 7 ms |
| Combined vehicle edit and canonical-equivalent repeat | 200 each with revision `"2"`, after fixture revision 1. Verification reset to PENDING and hold persisted. | 19 ms, 9 ms |
| Edit foreign and absent vehicle | 404 RESOURCE_NOT_FOUND with identical details | 9 ms, 8 ms |
| Duplicate canonical vehicle registration | 409 VEHICLE_ALREADY_EXISTS | 14 ms |
| Missing bearer and passenger access to driver profile | 401 AUTH_REQUIRED, 403 ACCESS_DENIED | 5 ms, 4 ms |
| Restricted Actuator, administrator queue and individual vehicle GET | 403 ACCESS_DENIED for each | 2 ms, 1 ms, 1 ms |

After the initial pending-driver checks, fixture SQL in the disposable database marked the owner profile APPROVED and the extra vehicle VERIFIED and held, advancing each fixture revision to 1. No administrator endpoint or audit event was used. SQL inspection confirmed three users, two driver profiles, three vehicles, the correct ownership and canonical registration, a preserved foreign vehicle, and zero audit rows. The edited vehicle was pending, inactive and held with capacity 4. Both successful commands reached revision 2 and repeating them kept revision 2.

Flyway recorded V1 once with checksum `-449873355` and V1.1 once with checksum `-1944534620`. Hibernate validation succeeded with four production domain tables. Restart retained identical migration history and all three users. The script removed its own disposable container and confirmed the persistent `manaroute-postgres` container identity, mounts and exited state were unchanged. The harness used process-local credentials and did not read the confidential environment file.

These are individual local observations. Full P0 concurrent-load and p95 verification remain pending. The scripted checks were separate from the Postman collection, which was validated as JSON and is available for independent developer verification. [Build evidence](../03-build/MR-BUILD-004-C.md) · [Review evidence](../05-review/MR-BUILD-004-C.md)

## Independent developer acceptance

The developer supplied the results below after independently reviewing and technically accepting MR-BUILD-004-C. The preceding build and scripted smoke sections record the agent's execution. [Build acceptance](../03-build/MR-BUILD-004-C.md#independent-technical-acceptance) · [Review acceptance](../05-review/MR-BUILD-004-C.md#independent-developer-acceptance)

### Automated verification and artifact

The developer ran `./mvnw -B -ntp clean verify` twice on ARM64 Homebrew OpenJDK 21.0.9 with Maven Wrapper 3.9.11, Spring Boot 4.2.0, Hibernate 7.4.15.Final, Tomcat 11.0.27 and PostgreSQL 17.12. Both executions finished successfully in **44.594 s** and **44.808 s**. The complete Maven summary reported **82 passing tests**, including all 18 new tests and the 64 previously accepted regressions, with zero failures, errors or skips. Actual PostgreSQL lock contention and timeout behavior were verified. The supplied terminal excerpt omits the individual `PostgresV1UpgradeTest` suite summary. The complete total is the independent evidence, and the earlier [agent build](#clean-build) records the individual suite count.

The developer inspected `target/manaroute-backend-0.1.0-SNAPSHOT.jar`, approximately 59 MB. The source and packaged migrations matched.

| Migration | Source and packaged SHA-256 |
| --- | --- |
| V1 | `0151a67535225ff4f30292665c9a0e68a4f2bd69a212ad0a3c84b2248be7a96d` |
| V1.1 | `c03b55d7e25ab54961f638702138357d0479a8a2cfe5bcb587e1fa87da99f77b` |

Targeted archive checks passed for exclusion of test fixtures, test classes and environment-file entries. Comprehensive secret and dependency vulnerability scanning remain pending.

### Manual HTTP evidence

The developer completed all **24 numbered objectives**. The table records **27 HTTP results**, including the preparatory requests for objectives 17 and 19 and the two separate HTTP checks for objective 24. Direct SQL fixture preparation for objectives 22–24 is recorded below. Identity registration and login in objectives 02–04 also established the primary test accounts and driver session.

| Test | Objective | Request purpose | Expected and observed status | Local time |
| --- | --- | --- | ---: | ---: |
| 01 | Health check | Operational probe | 200 | 201 ms |
| 02 | Passenger registration | Identity API and account setup | 201 | 496 ms |
| 03 | Driver registration | Identity API and account setup | 201 | 399 ms |
| 04 | Driver login | Identity API and session setup | 200 | 500 ms |
| 05 | Retrieve user profile | Identity API | 200 | 159 ms |
| 06 | Update user profile | Identity API | 200 | 99 ms |
| 07 | Retrieve driver profile | Driver API | 200 | 77 ms |
| 08 | Availability no-op | Driver API | 200 | 138 ms |
| 09 | Retrieve owned vehicles | Driver API | 200 | 78 ms |
| 10 | Additional vehicle creation and normalization | Driver API | 201 | 73 ms |
| 11 | Combined vehicle mutation | Driver API | 200 | 98 ms |
| 12 | Pending driver availability rejection | Driver API rejection | 403 | 72 ms |
| 13 | Duplicate canonical registration | Driver API rejection | 409 | 85 ms |
| 14 | Vehicle no-op revision preservation | Driver API | 200 | 127 ms |
| 15 | Missing vehicle rejection | Driver API rejection | 404 | 75 ms |
| 16 | Missing authentication | Authentication rejection | 401 | 106 ms |
| 17-A | Passenger login | Preparatory identity request | 200 | 613 ms |
| 17-B | Passenger role rejection | Authorization rejection | 403 | 153 ms |
| 18 | Invalid PATCH payload rejection | Driver API validation | 400 | 123 ms |
| 19-A | Second driver fixture registration | Preparatory identity request | 201 | 432 ms |
| 19-B | Cross-owner vehicle rejection | Driver API rejection | 404 | 168 ms |
| 20 | Unpublished administrator endpoint rejection | Scope rejection | 403 | 18 ms |
| 21 | Restricted Actuator endpoint rejection | Operational access rejection | 403 | 63 ms |
| 22-C | Approved driver availability | Driver API after SQL fixture preparation | 200 | 107 ms |
| 23-B | Verification reset and hold preservation | Driver API after SQL fixture preparation | 200 | 144 ms |
| 24-B | Suspended driver mixed mutation rejection | Driver API rejection after SQL fixture preparation | 403 | 89 ms |
| 24-C | Suspended driver permitted deactivation | Driver API after SQL fixture preparation | 200 | 61 ms |

The first attempt at Test 18 reused the passenger JWT and returned 403. The corrected request used the driver token and returned the expected 400. The first attempt exercised role enforcement and required no implementation correction. The corrected screenshot showed the authorization setup and response. The complete submitted body was outside the captured evidence. All timings are individual localhost observations. Formal performance benchmarks remain pending.

All five identity APIs and all five driver management APIs passed. The manual checks confirmed owner isolation, unauthenticated and passenger rejection, approval-dependent availability, normalization and canonical uniqueness, one revision increment for a combined edit, and revision preservation for a normalized no-op. Material edits reset VERIFIED to PENDING and preserved the hold. Ordinary activation also preserved the hold. Suspended-driver mixed changes were rejected atomically and the permitted deactivation succeeded. Administrator and restricted Actuator routes remained denied.

### Persisted state and fixture boundary

The fresh `manaroute-driver-smoke` database applied V1 and V1.1 successfully, reaching schema version 1.1. Flyway recorded checksums `-449873355` and `-1944534620`. Final counts were four users, two driver profiles, three vehicles, zero audit rows and five public tables, including Flyway infrastructure.

| Driver ID | User ID | Approval | Available | Approval metadata | Revision |
| ---: | ---: | --- | --- | --- | ---: |
| 1 | 2 | SUSPENDED | false | NULL | 3 |
| 2 | 3 | PENDING | false | NULL | 0 |

| Vehicle ID | Driver ID | Registration | Capacity | Verification | Active | Hold | Revision |
| ---: | ---: | --- | ---: | --- | --- | --- | ---: |
| 1 | 1 | AP-00-DEMO-0002 | 3 | PENDING | true | false | 0 |
| 2 | 1 | AP-00-DEMO-0004 | 4 | PENDING | false | true | 4 |
| 4 | 2 | AP-00-DEMO-0005 | 3 | PENDING | true | false | 0 |

The identity sequence gap is consistent with a failed duplicate insert consuming an identity value. An inactive synthetic administrator account and direct SQL changes prepared approval, verification, hold and suspension states. These fixtures bypassed production administrator services and auditing. The HTTP checks exercised owner-side behavior, for which zero audit events are expected. Historical timestamp preservation remains supported by the automated V1 upgrade coverage. The independent manual inspection did not establish that property.

### Lifecycle and cleanup

The packaged application started in **4.001 s** and applied both migrations. It restarted in **3.948 s**, validated both migrations and retained schema version 1.1 without reapplying either migration. The developer confirmed the disposable container stopped and was automatically removed, the persistent `manaroute-postgres` container was preserved and remained stopped, and no listeners remained on ports 5433 and 8080. Temporary shell environment variables were unset. Postman credential removal was instructed and remains unconfirmed. The developer recorded no tracked whitespace errors, staging, commit or push.
