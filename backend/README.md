# ManaRoute backend foundation

MR-BUILD-001 established the Spring Boot foundation and its public health probe. MR-BUILD-002 adds identity, driver profile and vehicle persistence. Passenger, driver and admin workflows and product API routes are future increments. See the [approved baseline](../docs/decisions/APPROVED_TECHNICAL_BASELINE.md).

## Toolchain and configuration

Use Java 21 and the checked-in Maven 3.9.11 wrapper. Spring Boot 4.2.0 manages dependency and plugin versions through its pinned parent. The wrapper is the Apache Maven Wrapper 3.3.4 only-script distribution. Initial setup resolves artifacts from Maven Central. The test suite requires a reachable Docker daemon and can obtain PostgreSQL 17 and the Testcontainers resource-cleanup image.

| Environment variable | Behavior |
| --- | --- |
| APP_NAME | Spring application name, default ManaRoute. |
| SERVER_PORT | HTTP port, default 8080. |
| SPRING_PROFILES_ACTIVE | Standard Spring profile selection; no additional foundation profiles are required. |
| DB_URL | JDBC URL for the intended PostgreSQL database. Keep credentials out of the URL. |
| DB_USERNAME / DB_PASSWORD | Required runtime database credentials. |
| APP_TIMEZONE | Presentation zone, default Asia/Kolkata. JSON formatting and Hibernate JDBC timestamps use UTC. |

Provide the DB settings via the process environment. Spring does not load the repository's confidential environment file. Use a disposable PostgreSQL 17 database for verification. Flyway reads `classpath:db/migration`, Hibernate uses `ddl-auto=validate`, and Flyway clean, open-in-view and SQL logging are disabled.

## Identity and vehicle persistence

| Table | V1 guarantees |
| --- | --- |
| `users` | Unique canonical email, valid role, and required identity, hash, active flag and timestamps. Phone is optional. |
| `driver_profiles` | One profile per user, valid approval state, and referential integrity for the user and optional approver. Approval time is optional. |
| `vehicles` | Profile reference, unique canonical registration, AUTO type, positive capacity, valid verification state and unique `(id, driver_id)` for the future trip ownership foreign key. |

V1 uses generated-always BIGINT keys, TIMESTAMPTZ, INTEGER capacity, VARCHAR(16) enums and the API limits of 32 characters for phone and registration. It requires email in lowercase and registration in uppercase using PostgreSQL's database locale. It rejects empty values and leading/trailing ASCII whitespace in both identifiers and preserves internal registration separators. Repository lookups expect the stored canonical form. The `(driver_id, id)` index supports owner lists in ID order. A partial index on the optional approver supports reverse FK checks. All three foreign keys restrict deletion while dependent rows exist. See the [migration](src/main/resources/db/migration/V1__identity_and_vehicles.sql) and [API input limits](../docs/api/API_CONTRACTS.md).

`UserAccountRepository`, `DriverProfileRepository` and `VehicleRepository` provide creation and scoped lookups. JPA maps references as lazy associations and uses PostgreSQL-generated Hibernate timestamps for inserts and mapped updates. Call the pessimistic lookups inside the transaction that owns the operation. Acquire profile locks before vehicle locks, in ascending ID order within each type. See the [lock matrix](../docs/architecture/TRANSACTION_AND_LOCK_MATRIX.md).

Future application services own input validation and canonicalization, BCrypt, checking that the linked user is a driver and the approver an authorized administrator, and authorizing approval, availability and verification transitions. They also enforce authenticated vehicle ownership, verified permitted capacity and trip eligibility under the appropriate locks. V1 foreign keys verify row existence. See the [database ownership map](../docs/database/DATABASE_DESIGN.md#cross-record-constraint-and-owner-map) and [authorization matrix](../docs/api/AUTHORIZATION_MATRIX.md).

## PostgreSQL test isolation

`PostgresIdentityVehicleTest` starts disposable PostgreSQL 17 with the default production migration path and entity scan. `PostgresFoundationTest` uses a separate Testcontainers database and explicitly adds the test-only migration location and probe entity scan. The repeatable `R__foundation_probe.sql` runs after versioned migrations, so its version cannot collide with production V1 or later versions. The probe entity lives outside the production entity scan. Both suites use Hibernate validation during normal startup and neither test fixture is in the production JAR.

## Security and errors

Only `GET /actuator/health` is public. It returns `{"status":"UP"}` when healthy and omits component details. Every other request is denied. The foundation has no default user, login method, session state, or approved writable route. The stateless foundation disables CSRF and logout. The authentication increment will add bearer validation and explicit resource permissions before opening any product route.

Security denials and application errors use an RFC 9457 problem with a stable code and a generated trace ID. Application problems suppress rejected input, internal messages, and stack traces. For unexpected failures, the log records the correlation ID and exception type for investigation.

The PostgreSQL JDBC connection omits server error details from exception messages because constraint failures can include rejected row values such as credential hashes.

## Resolved versions

| Component | Version observed in the build |
| --- | --- |
| Java | Compiler release 21, verified on OpenJDK 21.0.9 |
| Maven | Wrapper 3.3.4, Maven runtime 3.9.11 |
| Spring | Boot 4.2.0, Framework 7.1.0, Security 7.2.0 |
| Persistence | Hibernate ORM 7.4.15.Final, Hibernate Validator 9.1.6.Final, PostgreSQL JDBC 42.7.14, Flyway and PostgreSQL extension 12.11.0 |
| Test and servlet | Testcontainers 2.0.5, JUnit 6.1.3, Mockito 5.24.0, Tomcat 11.0.27 |
| Test database | PostgreSQL 17.12 from the postgres:17 image |

Spring Boot 4.2.0 is a stable release supporting Java 21 and Maven 3.9.11. The BOM provides one compatible dependency set for the runtime and tests. The postgres:17 tag follows PostgreSQL 17 patch updates. [Spring Boot release](https://spring.io/blog/2026/11/19/spring-boot-4-2-0-available-now/), [system requirements](https://docs.spring.io/spring-boot/system-requirements.html), [managed dependencies](https://docs.spring.io/spring-boot/appendix/dependency-versions/coordinates.html)

## Developer verification

Run these checks from this directory with Docker running.

~~~sh
java -version
./mvnw --version
./mvnw -B -ntp clean verify
jar tf target/manaroute-backend-0.1.0-SNAPSHOT.jar | rg 'db/migration|foundation_probe|FoundationProbeEntity'
~~~

Supply the disposable database settings through the process environment before starting the JAR.

~~~sh
java -jar target/manaroute-backend-0.1.0-SNAPSHOT.jar
curl --fail --silent --show-error http://127.0.0.1:8080/actuator/health
curl --silent --show-error -i http://127.0.0.1:8080/actuator/env
~~~

Run the HTTP commands from a second terminal. Expect HTTP 200 with `{"status":"UP"}` for health and HTTP 403 for the denied path. Inspect `public.flyway_schema_history` and `information_schema.tables` in the disposable database, then restart the JAR against that database and confirm the same successful V1 history row. See the [MR-BUILD-002 test evidence](../evidence/04-test/MR-BUILD-002.md).
