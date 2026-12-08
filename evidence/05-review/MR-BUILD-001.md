# MR-BUILD-001 — Review evidence

**8 December 2026 · Comparison baseline 753b65f17bce6979ad2e2f3953f80500946caab4**

## Findings and disposition

| Check | Result |
| --- | --- |
| Endpoint exposure | The security chain permits only GET /actuator/health. Default user auto-configuration is excluded. Integration and packaged HTTP checks verified denial and safe problem details. |
| Test/production separation | Test SQL lives outside the production migration path, and the packaging check excluded test SQL and the mapped test entity. The production artifact contains no domain migrations. |
| Schema enforcement | Hibernate validation rejected an intentionally unmigrated schema. Flyway used real PostgreSQL 17.12 and kept the same successful version history after restart. |
| Log disclosure | Set the Flyway executor and Hibernate connection metadata loggers to WARN to suppress routine JDBC connection metadata. Unexpected API failures log a generated correlation ID and exception type, with sanitized response detail. Rebuilt and checked the final artifact. |
| Scope and workspace | Reviewed file inventory, ran git diff whitespace checks and verified that .env and build output remain ignored without opening the confidential file. Existing environment/Compose inputs, database data and Git index were outside the changes. |

The dependency selection, actual version inventory and commands are in [build evidence](../03-build/MR-BUILD-001.md) and the [backend guide](../../backend/README.md). The five successful tests and packaged probe results are in [test evidence](../04-test/MR-BUILD-001.md).

## Remaining work

Domain migrations and application endpoints, admin provisioning, JWT, deployment and product concurrency tests belong to later authorized tasks. Verification used macOS ARM64 and PostgreSQL 17.12. Production hosts, Linux/Windows behavior, and the full local release remain unverified. Recommended next increment: the planned identity and vehicle schema with the first domain Flyway migration and PostgreSQL constraint tests, after developer review.
