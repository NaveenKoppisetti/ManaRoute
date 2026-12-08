# ManaRoute backend foundation

This module is MR-BUILD-001. It provides a runnable Spring Boot foundation and a single public operational health probe. Passenger, driver and admin features and product API routes are future increments. See the [approved baseline](../docs/decisions/APPROVED_TECHNICAL_BASELINE.md).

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

Provide the DB settings via the process environment. Spring does not load the repository's confidential environment file. Use a disposable PostgreSQL 17 database for verification. Flyway is enabled with its production migration location, Hibernate uses schema validation, open-in-view and SQL logging are disabled, and Flyway clean is disabled. The production migration directory has no domain SQL. Test migrations are isolated to the test classpath and use a fresh Testcontainers database.

## Security and errors

Only `GET /actuator/health` is public. It returns `{"status":"UP"}` when healthy and omits component details. Every other request is denied. The foundation has no default user, login method, session state, or approved writable route. The stateless foundation disables CSRF and logout. The authentication increment will add bearer validation and explicit resource permissions before opening any product route.

Security denials and application errors use an RFC 9457 problem with a stable code and a generated trace ID. Application problems suppress rejected input, internal messages, and stack traces. For unexpected failures, the log records the correlation ID and exception type for investigation.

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

From this directory:

~~~sh
java -version
./mvnw --version
./mvnw -B -ntp verify
~~~

With disposable database settings supplied privately to the process:

~~~sh
java -jar target/manaroute-backend-0.1.0-SNAPSHOT.jar
curl --fail --silent --show-error http://127.0.0.1:8080/actuator/health
~~~

Run the health command from a second terminal while the backend is running. See the [test evidence](../evidence/04-test/MR-BUILD-001.md) for the verification performed for this task.
