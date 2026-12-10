# MR-BUILD-004-B — Build evidence

**9 December 2026 · Baseline `a0cf18e2ece1b18fc25a3fcdc493bd68367fa01d`**

The developer authorized the attached prompt “ManaRoute — MR-BUILD-004-B: Persistence and Transactional Audit Foundation” and approved MR4-D01 through MR4-D08, MR4-E01 through MR4-E08 and SG-01 through SG-05. The full prompt is preserved with the chat attachment. Execution used Codex. The exact selected model and reasoning effort were unavailable in the task context. [Architecture approval](../../docs/decisions/MR-BUILD-004-ARCHITECTURE-ADDENDUM.md#mr-build-004-b-engineering-approval)

## Starting state and scope

Local `main` and `origin/main` pointed to the authorized commit. The unstaged changes matched MR-BUILD-004-A's 20 tracked Markdown files at +289/-26 and its 40-line untracked decision addendum. The index was clean. V1's working-tree Git blob was `80a91ce743994dfe5720e31551db428f5b47c4d9`. The implementation preserves the reconciliation while updating the approval and implementation status in the affected documents.

This increment covers persistence and atomic audit evidence for FR-01, FR-03 and FR-12, US-002 and US-024, BR-015 and BR-020, and the persistence portion of T-DB. The audit package keeps the actor's user ID as a scalar FK and the target type and ID as a polymorphic reference. The future owning command validates and locks the target and enforces current-account authorization. [Traceability](../../docs/requirements/TRACEABILITY_MATRIX.md#mr-build-004-traceability)

## Files implemented

| Change | Paths under `backend/` |
| --- | --- |
| Versioned migration | `src/main/resources/db/migration/V1_1__audit_foundation.sql` |
| Entity mappings and narrow revision functions | `src/main/java/com/manaroute/driver/DriverProfile.java`, `src/main/java/com/manaroute/vehicle/Vehicle.java` |
| Audit entity, append-only repository, snapshots and writer | `src/main/java/com/manaroute/audit/{AuditLog,AuditLogRepository,AuditSnapshots,AuditWriter}.java` |
| Updated latest-schema regression checks | `src/test/java/com/manaroute/{PostgresFoundationTest,PostgresIdentityVehicleTest}.java` |
| Added tests | `src/test/java/com/manaroute/PostgresV1UpgradeTest.java`, `src/test/java/com/manaroute/vehicle/PostgresAuditFoundationTest.java`, `src/test/java/com/manaroute/driver/DriverProfileRevisionTest.java`, `src/test/java/com/manaroute/audit/AuditLogRepositoryTest.java` |

The build updates the decision addendum, audit tracker, database design and dictionary, revision conventions, domain and lock references, roadmap, traceability and readiness checklist, plus the backend and migration operating guides. The test and review records are separate. The published identity API and its DTOs, bootstrap, configuration, dependencies and V1 SQL remain byte-for-byte unchanged. No subsequent increment, commit or push was performed. [Test evidence](../04-test/MR-BUILD-004-B.md) · [Review evidence](../05-review/MR-BUILD-004-B.md)

## Independent technical acceptance

The developer independently accepted MR-BUILD-004-B on 9 December 2026 after reviewing the migration, persistence and audit code, and all new and adjusted test classes. The developer ran the Java 21 clean build, inspected the packaged JAR, exercised the existing identity routes in Postman, checked persisted data and Flyway history, and verified cleanup of the disposable runtime. The accepted implementation remains unstaged on `main` at the published baseline above. Git publication and authorization to implement MR-BUILD-004-C remain separate decisions. [Independent execution evidence](../04-test/MR-BUILD-004-B.md#independent-developer-acceptance) · [Review disposition](../05-review/MR-BUILD-004-B.md#independent-developer-acceptance)
