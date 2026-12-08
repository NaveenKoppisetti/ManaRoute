# MR-BUILD-002 — Test evidence

**8 December 2026 · macOS ARM64 · Java 21.0.9 · Docker Desktop 29.10.1**

Ran `java -version`, `docker --version` and `docker info --format '{{.ServerVersion}}'`. Ran `./mvnw -B -ntp clean verify` from the backend directory. The first build stopped at test compilation on a generic AssertJ assertion. After correcting it, the complete build passed. A final clean build after hardening JDBC error messages also returned **BUILD SUCCESS**, with a Maven runtime of 12.934 seconds. Tests used PostgreSQL 17 Testcontainers with independent disposable instances for the foundation and production-schema suites.

| Surefire suite | Passed | Failures | Errors | Skipped |
| --- | ---: | ---: | ---: | ---: |
| `PostgresFoundationTest` | 3 | 0 | 0 | 0 |
| `PostgresIdentityVehicleTest` | 11 | 0 | 0 | 0 |
| `ApiExceptionHandlerTest` | 2 | 0 | 0 | 0 |
| **Total** | **16** | **0** | **0** | **0** |

The five original checks cover fresh fixture migration and restart, the Hibernate failure on an unmigrated schema, health/default-deny and runtime timezone, safe validation problems, and safe unexpected-error problems. The V1 tests exercise the following cases.

- Only the production domain tables and entities, V1 history and restart, the full named constraint inventory, the composite vehicle ownership key, secondary indexes, identity columns and TIMESTAMPTZ types.
- Creation, retrieval and nullable-field round trips for the three entities, owner-filtered vehicle lists, and password hash exclusion from JSON and `toString()`.
- PostgreSQL CHECK, UNIQUE, NOT NULL and foreign-key rejection, with constraint names or offending columns asserted. The FK tests attempt deletes of three referenced rows and confirm that related records remain. SQL error messages omit the rejected row detail while preserving SQLSTATE and structured constraint metadata.
- A transaction that writes the user and driver profile before a vehicle CHECK fails. The test verifies rollback for all three writes. Profile and vehicle pessimistic reads hold their respective rows until the transaction ends. Independent `FOR UPDATE NOWAIT` attempts fail with SQLSTATE 55P03 for locked rows, succeed on other rows and succeed on the original rows after commit.

## Packaged production smoke test

Inspected `target/manaroute-backend-0.1.0-SNAPSHOT.jar` with `jar tf`. The JAR contains production V1 and excludes the probe SQL, probe entity and executed test classes.

Ran `docker run --rm --detach` on `postgres:17` with a random loopback port and temporary filesystem storage for the database. Used `docker exec … pg_isready` for readiness and `docker exec … psql` to inspect the version, tables, migration history, constraints and indexes. Started and stopped `java -jar target/manaroute-backend-0.1.0-SNAPSHOT.jar --server.address=127.0.0.1` twice against that database, with disposable settings supplied through the process environment and `SERVER_PORT=0`. Used `curl` for the HTTP checks. Stopped only that container and verified Docker removed it with `--rm`.

| Check | Observed result |
| --- | --- |
| Database | PostgreSQL 17.12. The public schema was empty before startup. |
| Fresh startup | Flyway applied exactly one migration. Hibernate initialized its persistence unit in validation mode. |
| Schema | `users`, `driver_profiles`, `vehicles` and Flyway's history table. No `foundation_probe` or user seed rows. PostgreSQL reported 17 named domain constraints and nine constraint-backed or secondary indexes. |
| History on restart | The successful row had rank 1, version 1, script `V1__identity_and_vehicles.sql` and checksum `-449873355`. The full row, including installation time, was identical after restart. Flyway reported no migration necessary and Hibernate initialized again. |
| `GET /actuator/health` | HTTP 200 with exactly `{"status":"UP"}` on both starts. |
| Denied paths | HTTP 403 with `application/problem+json` and `ACCESS_DENIED` for `GET /actuator/env`, `GET /actuator/health/liveness`, `GET /api/v1/bookings`, `POST /actuator/health` and `POST /api/v1/auth/login`. |

The test runs used synthetic credential fixtures and disposable databases. The development database and persistent volume were outside the test setup. Mockito emitted a Java agent self-attachment warning on Java 21. The full T-AUTH, T-DB and release plans extend beyond this increment. See the [traceability matrix](../../docs/requirements/TRACEABILITY_MATRIX.md).
