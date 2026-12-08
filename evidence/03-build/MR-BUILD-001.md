# MR-BUILD-001 — Build evidence

**8 December 2026 · Branch main · Approved baseline 753b65f17bce6979ad2e2f3953f80500946caab4**

The developer authorized the attached task “ManaRoute — Spring Boot Backend Foundation.” The exact prompt remains in the chat attachment. Execution used Codex. The exact model selection and reasoning settings were unavailable for independent confirmation.

## Scope and implementation

- Verified a clean working tree at the approved baseline before editing. Implemented only the [MR-BUILD-001 scope](../../docs/requirements/IMPLEMENTATION_ROADMAP.md#mr-build-001--spring-boot-backend-foundation).
- Added the backend POM, Apache only-script wrapper and properties, application entry point, presentation timezone binding, security configuration, centralized API problems and advice, application YAML, migration location README, integration and MockMvc tests, and test-only migration and entity. Created the backend README, updated the root README, and added these three evidence records.
- Pinned Spring Boot 4.2.0 and Maven 3.9.11. The starter parent manages the dependencies. Used Java compiler release 21. Actual dependency versions and official compatibility sources are in the [backend guide](../../backend/README.md#resolved-versions).
- Used the approved P0 foundation rules in PD-06 (PostgreSQL, Flyway and Hibernate), PD-07 (RFC 9457), PD-08 (security boundaries), and PD-09 (verification). This increment supports the infrastructure for FR-01 and the T-API/T-DB test families. Domain requirements remain future work.
- Kept test credentials disposable and supplied runtime settings through environment variables for packaged verification. The production artifact includes no migration fixture or mapped test entity.

## Commands and outcomes

- Observed Java 21.0.9, installed Maven 3.9.10, Docker client/server 29.10.1, and Docker Compose 5.8.1.
- Generated the wrapper with `mvn -B -ntp org.apache.maven.plugins:maven-wrapper-plugin:3.3.4:wrapper -Dtype=only-script -Dmaven=3.9.11`. Observed BUILD SUCCESS and confirmed the wrapper with `./mvnw --version`.
- Ran `./mvnw -B -ntp verify` with approved Maven dependency and Testcontainers image access. Reran the final sources with `./mvnw -o -B -ntp verify`. Both builds succeeded and produced `backend/target/manaroute-backend-0.1.0-SNAPSHOT.jar`.
- Ran the packaged JAR with `java -jar target/manaroute-backend-0.1.0-SNAPSHOT.jar` from the backend directory against a separate disposable PostgreSQL 17 container. See [test evidence](../04-test/MR-BUILD-001.md).
- No MR-BUILD-001 commit or push. The commit recorded above is the developer's baseline.
