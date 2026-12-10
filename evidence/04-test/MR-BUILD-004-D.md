# MR-BUILD-004-D test evidence

Agent execution on 9 December 2026. Independent results and acceptance are recorded separately below.

## Java and full Maven build

From the backend directory, the environment used `JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home` with its `bin` first in `PATH`. After `hash -r`, `java -version` and `javac -version` reported Homebrew OpenJDK 21.0.9. `./mvnw -version` reported Maven 3.9.11 and Java 21.0.9. Surefire confirmed that same Java runtime. PostgreSQL integration used Testcontainers and PostgreSQL 17.12.

`./mvnw -B -ntp clean verify` in `backend/` exited 0 with **BUILD SUCCESS** in **52.751 s**. All **102 tests** passed, including **82 accepted regressions** and **20 new tests**. There were **0 failures, 0 errors and 0 skips**.

| Suite | Tests | Failures | Errors | Skips | Time (s) |
| --- | ---: | ---: | ---: | ---: | ---: |
| `com.manaroute.PostgresV1UpgradeTest` | 1 | 0 | 0 | 0 | 3.128 |
| `com.manaroute.PostgresFoundationTest` | 3 | 0 | 0 | 0 | 6.904 |
| `com.manaroute.identity.JwtTokensTest` | 10 | 0 | 0 | 0 | 0.058 |
| `com.manaroute.identity.AuthRateLimiterTest` | 3 | 0 | 0 | 0 | 0.014 |
| `com.manaroute.identity.PostgresDriverManagementTest` | 16 | 0 | 0 | 0 | 8.684 |
| `com.manaroute.identity.PostgresAdministrationTest` | 18 | 0 | 0 | 0 | 8.109 |
| `com.manaroute.identity.PostgresAuthTest` | 18 | 0 | 0 | 0 | 15.15 |
| `com.manaroute.vehicle.PostgresAuditFoundationTest` | 9 | 0 | 0 | 0 | 2.851 |
| `com.manaroute.vehicle.VehicleOwnerEditTest` | 2 | 0 | 0 | 0 | 0.006 |
| `com.manaroute.PostgresIdentityVehicleTest` | 11 | 0 | 0 | 0 | 2.649 |
| `com.manaroute.driver.DriverProfileRevisionTest` | 3 | 0 | 0 | 0 | 0.004 |
| `com.manaroute.admin.AdminInputTest` | 2 | 0 | 0 | 0 | 0.005 |
| `com.manaroute.common.api.ApiExceptionHandlerTest` | 5 | 0 | 0 | 0 | 0.049 |
| `com.manaroute.audit.AuditLogRepositoryTest` | 1 | 0 | 0 | 0 | 0.122 |

The exception logs corresponded to test-injected failures or deliberate negative assertions, including SQLSTATE 55P03 for lock timeout, SQLSTATE 23514 for the test-only audit constraint and overflow via `ArithmeticException`. Prior regression suites also exercised constraint and unavailability cases. The build reported the existing Mockito dynamic-agent warning on Java 21. No unresolved test failure or error was observed.

A separate focused Maven run enabled Hibernate SQL logging for the two queue tests. Both passed in a build lasting 8.330 s. The trace showed 13 driver pages and five vehicle pages with database filters and ordering, a count query where needed, and no per-result association queries. The three-item vehicle page used a single page query after current-account authentication. The focused run is outside the 102-test total.

## PostgreSQL concurrency and rollback

| Scenario | Coordination and observed result |
| --- | --- |
| Driver review against driver review | A JDBC transaction locks the profile and the test observes both request transactions waiting through PostgreSQL `pg_blocking_pids`. Releasing the blocker produces one 200, one 409 `STALE_ADMIN_REVIEW`, revision 1 and one audit event. |
| Vehicle review against vehicle review | The test gates both requests on the profile lock. Exactly one 200, one stale 409, revision 1 and one audit event whose actor and after state match the winner. |
| Owner edit before vehicle review | The owner commits an effective material edit, which resets verification to PENDING and advances the revision. The previous administrator revision fails stale with the complete row unchanged and zero audit events. |
| Hold versus owner vehicle edit | A JDBC vehicle lock blocks the administrator after the administrator acquires the profile. The waiting owner's dependency is then confirmed in the PostgreSQL blocker chain. The hold commits at revision 1. The owner edit commits at revision 2, resets verification and preserves the hold. Exactly one administrator audit event commits. |
| Suspension versus availability | PostgreSQL confirms the waiting suspension and enable actions before releasing the profile blocker. Suspension commits at revision 1 and clears availability, approver and approval time. The enabler sees SUSPENDED and returns 403 `DRIVER_NOT_APPROVED`. One administrator event commits. |
| Five-second lock timeout | Independent JDBC transaction holds the required profile. PostgreSQL returns 55P03 and the API returns sanitized 503 `RETRYABLE_TRANSACTION`. The full row is unchanged and audit count stays zero. |
| Repeat versus current no-op | The original revision of an effective request later returns 409, even for matching requested values. A current-revision no-op returns 200 and preserves the complete row, update time, revision and audit count. Both resource types are covered. |

Concurrency is coordinated using PostgreSQL lock observations and independent transactions. The controlled tests cover the listed interleavings without dependence on a fixed release delay. They do not measure throughput or exhaust all possible orderings.

Atomicity tests install a CHECK constraint on the disposable `audit_logs` table to reject one synthetic reason. Both administrator PATCH paths first flush the valid resource write, then hit a real PostgreSQL audit insert failure. Both return sanitized 500 `INTERNAL_ERROR`. The resource rows, including revisions and timestamps, match their before states and no audit rows remain. The test removes the constraint in a `finally` block. Effective changes with exhausted revisions also return sanitized 500 and preserve their complete rows. Successful changes verify the exact typed metadata and authenticated actor.

## Executable JAR and migration validation

Inspected `backend/target/manaroute-backend-0.1.0-SNAPSHOT.jar` with SHA-256 `138bf0ac36b0b9ab49052986bd3de5303c0283418edeb3bfb38f70bcc3fed76a`. Its only production migrations matched the tree byte-for-byte.

| Migration | SHA-256 | PostgreSQL Flyway checksum |
| --- | --- | ---: |
| `V1__identity_and_vehicles.sql` | `0151a67535225ff4f30292665c9a0e68a4f2bd69a212ad0a3c84b2248be7a96d` | -449873355 |
| `V1_1__audit_foundation.sql` | `c03b55d7e25ab54961f638702138357d0479a8a2cfe5bcb587e1fa87da99f77b` | -1944534620 |

V1's Git blob also matched `80a91ce743994dfe5720e31551db428f5b47c4d9`. The JAR uses Hibernate schema validation. Entry checks found no fixture directories, foundation probe, JWT test key class, administrator test class, `*Test.class`, or `.env*` entry. This was a targeted entry and migration check. Comprehensive artifact and dependency scanning remains a release activity.

## Disposable runtime smoke

A temporary harness ran `docker run --rm` with a unique container name, loopback-only port binding, tmpfs data, PostgreSQL 17.12 and generated credentials restricted to the processes. Two Java 21 runs used the same executable JAR and disposable database. The signing key configuration used the established `kid=base64` format. The confidential `.env` was not accessed.

Initial packaged startup reached the listener in **4.084 s** and health returned 200. The existing `provision-first-admin` command created one active administrator and zero audit events. Synthetic driver and vehicle fixtures came from public driver registration. Read-only SQL inspected persisted results. The administrator and owner authenticated through the existing login route.

| Runtime check | Observed outcome |
| --- | --- |
| D driver and vehicle queues | 200 for the pending driver and conjunctively filtered vehicle. The harness verified both response shapes. The exact final audit inventory excluded all queue reads. |
| D driver approval | Approval, repeat with current revision, suspension and reinstatement returned 200. Replay with the original revision returned 409 `STALE_ADMIN_REVIEW`. |
| D vehicle administration | Verification with independently supplied capacity 4, hold, release and repeated current-revision release all returned 200. |
| Identity and owner regression | Original nested registration contract, self-profile read and update, vehicle activation preference, driver availability, and owner vehicle reads succeeded. Suspended availability enable returned 403 `DRIVER_NOT_APPROVED`. |
| Restricted access | Driver access to the admin queue, administrator access to unpublished audit history and Actuator environment access each returned 403 `ACCESS_DENIED`. |
| Final driver row | APPROVED, revision 4, availability false. Reinstatement administrator and UTC approval timestamp matched the persisted values. |
| Final vehicle row | VERIFIED, revision 4, capacity 4, ordinary active false and hold false. |
| Audit rows | Exactly six rows, three per approved action type. Each actor, entity, reason and before/after snapshot including revisions matched the expected persisted and HTTP state. |

The schema had four domain tables and Flyway history. Packaged restart reached the listener in **3.876 s**. Health returned 200, both Flyway rows including timestamps were identical, and V1.1 remained current. Both users, final revisions and six audit rows persisted. Both Java processes stopped and only the disposable container was removed. The persistent `manaroute-postgres` container identity, volume mounts and exited state were unchanged. Temporary credentials and tokens were held in process memory and exited with the isolated environment.

The OpenAPI YAML parsed with all 53 internal references resolved. Structural checks covered the four method and path pairs, query names, conditional schema and response codes. The Postman v2.1 JSON contained 17 requests with valid JSON bodies, declared variables and 17 syntactically valid scripts. Password and token variables were empty. This agent smoke used direct HTTP and PostgreSQL reads.

[Build evidence](../03-build/MR-BUILD-004-D.md) · [Review evidence](../05-review/MR-BUILD-004-D.md)

## Independent developer acceptance

The following results were supplied by the developer and accepted on 10 December 2026. They describe the independent build and runtime sessions. The agent's earlier 52.751 s build and six-event disposable smoke are recorded above.

### Independent Maven verification

From `backend/`, `./mvnw -B -ntp clean verify` used OpenJDK 21.0.9 and Maven 3.9.11. It finished on **9 December 2026 at 16:28:10 IST**, reported **BUILD SUCCESS** in **56.235 s**, and packaged an executable JAR of approximately 59 MB. **102 of 102** tests passed, with zero failures, errors or skips, an increase of 20 from MR-BUILD-004-C.

The developer verified competing driver and vehicle reviews, owner edits invalidating stale admin reviews, hold preservation on owner edits, suspension blocking waiting availability updates, PostgreSQL lock timeout handling, stale and current-revision no-op behavior, real PostgreSQL audit-insert rollback, and revision overflow protection.

### Packaged functional verification

| Disposable session | Selected checks | Passed |
| --- | --- | ---: |
| 9 December 2026 | Driver listing 4/4, driver approval 4/4, vehicle listing 5/5, vehicle verification 5/5 | 18/18 |
| 10 December 2026 | Cross-role authorization and pending-driver restriction 6/6, driver lifecycle 6/6, vehicle owner-edit and administrative-hold compatibility 6/6 | 18/18 |
| Both sessions | Total selected functional scenarios | 36/36 |

The administrator and driver used the actual login API. The recorded public driver registration response body confirms the synthetic driver and vehicle fixtures, with a pending, unavailable driver and a pending, active vehicle at submitted capacity 3. The registration HTTP status was not captured. Business-state changes went through the APIs. SQL inspection was read-only.

The owner hold-clear request was initially skipped. The developer replaced it with a direct owner hold-set request after the administrator released the hold. The replacement returned **400 `VALIDATION_FAILED`** and is included in the selected checks.

### Driver lifecycle and persisted state

| Step | Recorded result |
| --- | --- |
| Registration and initial state read | PENDING, revision `0`, available false. |
| Administrator approval | APPROVED, revision `1`, available false. |
| Owner enables availability | Revision `2`, available true. |
| Administrator suspension | SUSPENDED, revision `3`, available false. |
| Suspended driver enables availability | HTTP 403 `DRIVER_NOT_APPROVED`. |
| Suspended driver reads own profile | HTTP 200. |
| Administrator reapproves | APPROVED, revision `4`, available false, fresh approval metadata. |

Final persisted driver ID `1` was APPROVED and unavailable at revision `4`, approved by administrator ID `1` at `2026-12-10T05:29:27.181404Z`.

### Vehicle verification and owner compatibility

| Step | Verification | Capacity | Ordinary active | Administrative hold | Revision |
| --- | --- | ---: | --- | --- | --- |
| Initial state | PENDING | 3 | true | false | `0` |
| Administrator verification and hold | VERIFIED | 4 | true | true | `1` |
| Owner material edit and deactivation | PENDING | 5 | false | true | `2` |
| Administrator review using stale revision | HTTP 409 `STALE_ADMIN_REVIEW` | 5 | false | true | `2` |
| Owner reactivation | PENDING | 5 | true | true | `3` |
| Fresh administrator verification and hold release | VERIFIED | 4 | true | false | `4` |
| Owner attempts to set `administrativeHold` directly | HTTP 400 `VALIDATION_FAILED` | 4 | true | false | `4` |

Final persisted vehicle ID `1` belongs to driver ID `1`, registration `TEST-AUTO-001`. The independent checks verified that ordinary active and the administrator safety hold are independent. The test vehicle was synthetic. Trip eligibility and roadworthiness remain unverified.

### Durable administrator audit

| Disposable database | Event | Before → after revision |
| --- | --- | --- |
| 9 December | Driver approval | `0` → `1` |
| 9 December | Vehicle verification | `0` → `1` |
| 9 December | Administrative hold imposed | `1` → `2` |
| 9 December | Administrative hold released | `2` → `3` |
| 10 December | Driver approval | `0` → `1` |
| 10 December | Driver suspension | `2` → `3` |
| 10 December | Driver reapproval | `3` → `4` |
| 10 December | Vehicle verification and hold | `0` → `1` |
| 10 December | Vehicle reverification and hold release | `3` → `4` |

The developer inspected **4/4** events in the first disposable database and **5/5** in the second. All nine matched the expected actor, target, action, reason, timestamp and typed before-and-after snapshots. Rejected requests, stale reviews and no-ops added no administrator audit records. Effective owner edits advanced resource revisions without adding administrator events.

### Restart, migrations and environment cleanup

On 10 December the packaged application reached startup in **4.156 s** with PID `11571`. It stopped gracefully on SIGTERM and restarted in **3.785 s** with PID `25224`. Health returned **HTTP 200 UP**. Both migrations validated, and Flyway reapplied neither migration. All **4/4** persistence fingerprints matched across the application restart.

| Table | Identical before-and-after fingerprint |
| --- | --- |
| `audit_logs` | `0e300d0b0784f9717b2cfa0f9a2d5730` |
| `driver_profiles` | `ca3d640203227db2123a1c86396dddcc` |
| `flyway_schema_history` | `c856b8202054e50f0f1fea15039a4635` |
| `vehicles` | `8f7ba40fb922b92b9cd72e045c8d9121` |

This verifies the inspected rows and metadata across application restart. Full database backup and recovery remain untested. After cleanup the developer confirmed that exactly two production migrations remained and that both SHA-256 values and Flyway checksums matched the values listed above.

On 9 December an initial command omitted the required `provision-first-admin` argument. Terminal environments differed, a duplicate backend startup caused port conflicts, and an incorrect temporary password selection caused authentication failures. The developer resolved these issues without source changes and verified provisioning, admin login and authenticated profile access. On 10 December Jenkins LTS occupied port 8080 after the Mac restarted. The developer stopped Jenkins through Homebrew services and then provisioned and authenticated successfully. MySQL and the VS Code Java Language Server were unaffected.

The developer reported the backend stopped, the disposable PostgreSQL container removed, and original persistent container `27ffda11c949` stopped and preserved. Ports 8080 and 5433 were released. The 10 December temporary application logs were removed and temporary credentials were unset from the active testing shell. Production migration files and database source remained unchanged.

[Independent review and acceptance](../05-review/MR-BUILD-004-D.md#independent-developer-acceptance)
