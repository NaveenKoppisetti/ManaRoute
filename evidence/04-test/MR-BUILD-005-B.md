# MR-BUILD-005-B execution evidence

## Codex Java 21 regression build

From `backend/`, `./mvnw -B -ntp clean verify` used Homebrew OpenJDK 21.0.9, Maven Wrapper 3.3.4, Apache Maven 3.9.11 and disposable PostgreSQL 17.12 through Testcontainers. Two runs passed. The final executable build finished on **10 December 2026 at 11:54:23 IST** in **56.912 seconds**, after a test assertion was made independent of the host clock. **113 tests passed**, including the 102 baseline scenarios, with zero failures, errors or skips. The Mockito/Byte Buddy dynamic-agent advisory remains. Expected negative tests logged database rejections and a Hibernate schema validation failure.

| Verification | Executed result |
| --- | --- |
| Fresh schema | The latest-schema assertions verified successful Flyway versions `1`, `1.1`, `2`, exactly seven domain tables and Hibernate validation of all seven mappings. Catalog metadata tests inspected named constraints, three generated-always BIGINT identities, the partial active-family unique index and the reverse reference index. |
| Legacy upgrades | The original V1→V1.1 scenario passed against its explicit target. The new test migrated real Flyway target 1.1, inserted two fictional users, an approved profile with nonzero revision and approval metadata, a verified vehicle with nonzero revision and hold, and one audit event. Exactly one migration applied. Full row snapshots and the first two complete history rows stayed identical, including source checksums and timestamps. Catalog tables were empty. Application startup on the upgraded schema preserved all snapshots. |
| Hibernate negative test | A separately migrated test schema omitted `route_stops.distance_from_origin_km` after a deliberate isolated DDL change. Hibernate rejected startup with `SchemaManagementException` naming the missing column. |
| Normalization and constraints | Nine `PostgresRouteCatalogTest` scenarios exercised normalization, Java precision, generated values, constraints, fictional forward/reverse/bypass families, retained stop IDs, active uniqueness and zero active versions, FK restrictions, concurrent duplicate inserts, and row-lock behavior. |
| Concurrent locking | Independent transactions verified blockers with `pg_blocking_pids`. PostgreSQL produced one loser for each competing normalized location and family/version insert. A `FOR KEY SHARE` contender waited on the location lock and the inactive version-1 anchor. The current active version remained separately lockable. Both lock methods rejected calls without an owning transaction. |

## Codex packaged JAR and runtime

The final executable JAR SHA-256 was `4415d9256c7974e4c78d5dd151f29bb0a0f037482165bc51121708d6ad83c1f7`. ZIP inspection found exactly three production migrations, each identical to its source bytes. The application entries contained no test migration, probe, test class, fixture, `.env` entry or common private-key file type.

| Migration | SHA-256 | Observed Flyway checksum |
| --- | --- | ---: |
| `V1__identity_and_vehicles.sql` | `0151a67535225ff4f30292665c9a0e68a4f2bd69a212ad0a3c84b2248be7a96d` | `-449873355` |
| `V1_1__audit_foundation.sql` | `c03b55d7e25ab54961f638702138357d0479a8a2cfe5bcb587e1fa87da99f77b` | `-1944534620` |
| `V2__route_catalog_and_versioning.sql` | `0dab3ad3849e9aa1be4a08acf43b3b6680129f23b7390e958dacfc827d09bd9d` | `-634440570` |

The final packaged run used `docker run --detach --rm`, bound a fresh uniquely named PostgreSQL 17.12 container to `127.0.0.1:5433` and launched `java -jar` with generated temporary process inputs. Startup took 3.596 seconds and restart took 3.581 seconds. Both health responses returned `200` and `UP`. Passenger and driver registration returned `201`. Login, self-profile read and self-profile update returned `200`. A logged-in passenger received `403 ACCESS_DENIED` on all nine reserved catalog method/path combinations. Login and the persisted updated profile passed again after restart. Flyway reported no migration needed. Read-only `psql` queries verified that eight table fingerprints across the seven domain tables and migration history matched before and after restart. Catalog row counts were zero.

The app stopped, temporary logs were removed, and the disposable container was removed. The original container `27ffda11c949` remained exited with identical start, finish and volume metadata. Docker access required escalation because the socket was unavailable within the filesystem sandbox. The verification used no repository secret file. No private runtime values were recorded.

The concurrency tests cover persistence arbitration and row locks. They do not certify complete route definitions, active-location decisions, atomic activation or retirement, or catalog HTTP workflows. Independent developer verification was pending at the end of the Codex run. [Build evidence](../03-build/MR-BUILD-005-B.md) · [Review evidence](../05-review/MR-BUILD-005-B.md)

## Independent developer acceptance

On 10 December 2026 the developer completed all eight independent technical verification stages and accepted the MR-BUILD-005-B persistence scope. The results below come from the developer's verification. The earlier Codex results above record a different build and runtime.

### Build and environment

The developer ran `./mvnw -B -ntp clean verify` from `backend/` using Homebrew OpenJDK **21.0.9**, Maven **3.9.11**, Spring Boot **4.2.0**, and PostgreSQL **17.12 ARM64**. The approved run reported **BUILD SUCCESS** at **12:09:00 IST** after **55.787 seconds**. All **113 tests across 16 suites** passed, with **0 failures, 0 errors and 0 skips**. The total covers 102 baseline regression scenarios and 11 V2 persistence scenarios.

An earlier independent run used Java **24.0.2** and passed 113 tests in **57.210 seconds**. The developer excluded that run from the approved Java 21 verification and set `JAVA_HOME` explicitly to the Homebrew OpenJDK 21 path before rerunning the build.

### Independent artifact

The accepted executable `manaroute-backend-0.1.0-SNAPSHOT.jar` was approximately **59 MB**, with SHA-256 `297c1ef05ede741925d9920e5660bcfe7298fe74c8e106e5d17d07f4d29f6bf1`. The developer verified that exactly three production SQL migrations were packaged and that each matched its source bytes and the SHA-256 in the migration table above. Independent Flyway history showed checksums `-449873355`, `-1944534620` and `-634440570` for versions `1`, `1.1` and `2`, respectively. The targeted entry inspection found zero unexpected matches under the inspected test fixture, secret filename and private-key suffix patterns. Comprehensive dependency and credential scanning remains a release activity.

### Independent runtime and restart

The disposable `manaroute-v2-smoke` PostgreSQL container, ID prefix `8606b3b7708f`, used temporary filesystem storage and loopback port `5433`. Its public schema initially had zero tables. All three migrations applied successfully. Application PID `73193` started in **4.278 seconds** and health returned **HTTP 200 UP** in **5.238 ms**.

The developer passed **30 of 30 smoke checks** across **15 HTTP requests and 15 response assertions**. Passenger and driver registration returned **201**. Login and self-profile GET and PATCH returned **200**. A passenger token received **403 `ACCESS_DENIED`** on all nine reserved catalog method/path combinations. Final profile retrieval and the assertions for the updated profile passed. These timings describe the local smoke run.

After graceful shutdown, PID `85795` started in **4.142 seconds** and health returned **HTTP 200 UP** in **8.945 ms**. Flyway validated all three migrations and applied zero additional migrations. The eight complete table-row fingerprints matched before and after restart. The fingerprints covered table rows. Sequences and database configuration were outside that comparison. Independent post-restart authentication was not performed because the temporary smoke account credentials had been discarded.

| Table | Final rows |
| --- | ---: |
| `users` | 2 |
| `driver_profiles` | 1 |
| `vehicles` | 1 |
| `audit_logs` | 0 |
| `locations` | 0 |
| `routes` | 0 |
| `route_stops` | 0 |
| `flyway_schema_history` | 3 |

### Independent cleanup and Git baseline

At approximately **12:24 IST** on 10 December 2026, the developer confirmed graceful application shutdown, removal of the disposable PostgreSQL container and four temporary verification files, unset temporary DB and JWT credentials in the current shell, and free ports `8080` and `5433`. Java 21 remained configured in that terminal. The original `manaroute-postgres` container, ID prefix `27ffda11c949`, remained exited. The developer reported no intentional modification or removal of its database or volume.

`HEAD` and the local `origin/main` tracking ref remained at `19ca288c2c38ef98c2fad6957f2cc2ad0922a709`. The staging area was empty and tracked `git diff --check` reported no whitespace errors. The live remote was outside this verification. MR-BUILD-005-B remains unpublished. [Independent review disposition](../05-review/MR-BUILD-005-B.md#independent-developer-acceptance)
