# MR-BUILD-005-D independent verification evidence

The developer completed **12 of 12 technical verification stages** and **8 of 8 runtime stages** on 10 December 2026. This record captures the developer's independent results. Codex's earlier C build, artifact and smoke results are recorded separately. [C execution evidence](MR-BUILD-005-C.md) · [D acceptance disposition](../05-review/MR-BUILD-005-D.md)

## Automated build and packaged executable

The developer ran Maven clean verify with Java **21.0.9** and Maven **3.9.11** via the wrapper. The build reported **BUILD SUCCESS** at **13:57:11 IST**, after approximately **1 minute 5 seconds**. All **129 tests across 17 suites** passed with **zero failures, errors and skips**. The suite comprised 102 MR-BUILD-004 baseline tests, 11 new B tests and 16 new C tests. The earlier MR-BUILD-005-B Java 24.0.2 run was excluded from Java 21 acceptance. The developer corrected `JAVA_HOME` and `PATH` and independently reran verification on Java 21.0.9. [Earlier environment discrepancy](MR-BUILD-005-B.md#independent-developer-acceptance)

The developer used the same executable `backend/target/manaroute-backend-0.1.0-SNAPSHOT.jar` throughout D runtime verification. Its SHA-256 was `3510fedece782debc4f50bd33423bdbb00aab186d1a7a9d07cd4918ff9c74c42`. The three expected production migrations and selected application classes were present. The targeted archive inspection found no unexpected entries matching its checks. Comprehensive artifact and dependency security reviews remain separate release activities.

| Migration | Source SHA-256 | Observed Flyway checksum |
| --- | --- | ---: |
| V1 | `0151a67535225ff4f30292665c9a0e68a4f2bd69a212ad0a3c84b2248be7a96d` | `-449873355` |
| V1.1 | `c03b55d7e25ab54961f638702138357d0479a8a2cfe5bcb587e1fa87da99f77b` | `-1944534620` |
| V2 | `0dab3ad3849e9aa1be4a08acf43b3b6680129f23b7390e958dacfc827d09bd9d` | `-634440570` |

All three migration files remained unchanged. V2 adds `locations`, `routes` and `route_stops`. Seven of the 18 planned P0 business tables are independently accepted.

## Numbered runtime scenarios

The developer completed **120 numbered runtime scenarios** covering HTTP status assertions, response-content inspections and authentication checks. The application listened on loopback port **8080** and used a disposable tmpfs-backed PostgreSQL **17.12** container on loopback port **5433**. Fixtures were fictional. The original persistent PostgreSQL container stayed stopped.

| Area | Developer verification |
| --- | --- |
| Locations | Registration, metadata correction, canonical codes and duplicate rejection, geometry immutability after a route references a location, deactivation, preservation of existing routes, and reactivation with restored public visibility. Successful new-route creation after reactivation was not separately exercised. |
| Route families | Ordered route creation, directional origin/destination lookup, successor creation, the permanent family anchor, exact retirement, reopening through a new version, historical definition preservation, and independent reverse and direct families. |
| Authorization | ADMIN-only historical access, explicit invalid bearer rejection on public reads, and all 15 unauthorized combinations across the five administrator mutations and three unauthorized roles. |
| Rejected requests | Duplicate route family, invalid stop sequence, repeated location, nonincreasing offset, missing location, overflowing Java Long ID, and inactive locations in both new routes and successors. Unauthorized and rejected route writes left the compared catalog rows unchanged and produced no unexpected audit records. |
| Restart | Scenarios **111–120** verified post-restart behavior, including authentication and authorization. All ten passed. |

## Persisted state and application restart

The initial application process, PID `53213`, started in **5.589 seconds**. Restarted process `23402` started in **4.970 seconds**, completing at **14:38:56 IST** on 10 December 2026. One post-restart health response took **34.679 ms**. These individual smoke measurements provide local observations. Formal performance verification remains open.

Flyway validated three migrations, reported schema version **2**, and reapplied **zero** migrations. The eight table-row fingerprints matched at five checkpoints. The developer compared rows before initial shutdown, after initial graceful shutdown, after restart, after post-restart HTTP verification, and after final graceful shutdown before database removal. The comparison covered row contents across application restarts. PostgreSQL restart durability, sequence counters and comprehensive database configuration were outside this check. The original development database was not restarted.

| Table | Final rows |
| --- | ---: |
| `users` | 3 |
| `driver_profiles` | 1 |
| `vehicles` | 1 |
| `locations` | 4 |
| `routes` | 5 |
| `route_stops` | 15 |
| `audit_logs` | 17 |
| `flyway_schema_history` | 3 |

All four locations were active. The three route families each had one active version, for three active and two inactive versions in total.

| Audit action | Rows |
| --- | ---: |
| `LOCATION_CREATED` | 4 |
| `LOCATION_UPDATED` | 7 |
| `ROUTE_CREATED` | 3 |
| `ROUTE_VERSION_CREATED` | 2 |
| `ROUTE_RETIRED` | 1 |

The two final location updates recorded operator-supplied reasons and the correct active-to-inactive and inactive-to-active transitions.

## Cleanup and verification tooling

- Both application processes shut down gracefully after SIGTERM. Exit code 143 was expected. Tomcat, JPA and HikariCP completed shutdown.
- The disposable PostgreSQL container was automatically removed. The original container remained stopped with unchanged startup and shutdown timestamps, and its volume `manaroute-postgres-data` was preserved. Ports 8080 and 5433 were free.
- The developer removed three targeted temporary files, cleared five temporary shell functions, and confirmed zero remaining targeted exported runtime variables in the current shell. Java 21 remained configured there. Credential cleanup verification was limited to the targeted inputs in that shell.
- The first Zsh HTTP helper used the special variable `path`, interfering with PATH resolution. The failed attempts never reached an HTTP endpoint. The developer renamed the variable to `endpoint` and selected an explicit curl executable before continuing. The fingerprint helper gained `PIPE_FAIL` to detect upstream failures.
- During cleanup the developer found a zero-byte untracked regular file named `....`. Accidental shell redirection was the probable cause. The exact command was undetermined. After guarded checks the developer removed only that exact entry. The working tree returned to 28 tracked modifications and 31 untracked files, with an empty staging area.
- The Mockito dynamic-agent warnings remain a non-blocking maintenance observation. The developer performed no Git staging, commit or push.
