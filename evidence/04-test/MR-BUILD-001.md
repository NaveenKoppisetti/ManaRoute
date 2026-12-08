# MR-BUILD-001 — Test evidence

**Executed 8 December 2026 · Java 21.0.9 · Maven Wrapper 3.9.11**

`./mvnw -B -ntp verify` and the final rerun `./mvnw -o -B -ntp verify` both returned BUILD SUCCESS. The final Maven report recorded **5 passed, 0 failures, 0 errors, 0 skipped**.

| Suite | Passed | Failures | Errors | Skipped |
| --- | ---: | ---: | ---: | ---: |
| PostgresFoundationTest | 3 | 0 | 0 | 0 |
| ApiExceptionHandlerTest | 2 | 0 | 0 | 0 |

- PostgreSQL Testcontainers started a disposable postgres:17 instance. The server actually reported 17.12. Flyway applied the test-only V1 fixture on first startup; the JDBC assertions read the fixture and successful versioned history row. Restart kept one successful versioned row and Flyway reported no further migration.
- Hibernate ran with ddl-auto=validate and recognized the test entity. The negative test intentionally left a schema unmigrated and passed by observing SchemaManagementException. The missing-table message in the Maven log is the expected test outcome.
- Live HTTP integration verified the public probe, denial of unrelated and nested Actuator paths and product routes, denial of POST to the probe, problem content type and correlation metadata, and absence of a default UserDetailsService. MockMvc verified sanitized validation and unexpected-failure responses using fixtures confined to test sources.

## Packaged JAR smoke

Inspection of the repackaged JAR confirmed no test entity, test migration, or production domain SQL. An independent, disposable PostgreSQL 17.12 instance with temporary storage was used for the `java -jar` check. It contained zero domain tables. The observed HTTP responses were:

| Request | Observed |
| --- | --- |
| GET /actuator/health | HTTP 200 with exactly `{"status":"UP"}` |
| GET /actuator/env | HTTP 403, application/problem+json, ACCESS_DENIED |

The smoke process and its new database container were stopped after the check. The existing development database and Compose configuration were outside all test operations. P0 domain, end-to-end product, and cloud tests remain future work.
