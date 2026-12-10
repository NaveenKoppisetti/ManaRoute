# MR-BUILD-004-B — Review evidence

**9 December 2026 · Agent source review and execution**

## Findings and disposition

| Severity | Finding | Disposition |
| --- | --- | --- |
| BLOCKER | V1 drift, migration order or data loss could invalidate the upgrade. | No blocker observed. The source and packaged V1 blob matched. Fresh startup, a Flyway-targeted V1 upgrade with existing records, and repeat application startup verified ordering, timestamps, business data and history. |
| HIGH | Audit persistence must share the business mutation transaction. A save/merge path could also overwrite history. | Verified MANDATORY propagation, a package-private persist-only path, an immutable JPA mapping, and rejection of a record with an existing identity. Real SQL rejection of an audit insert rolled back a flushed vehicle write. |
| HIGH | Invalid revision increments or a vehicle active change could undermine later review and hold enforcement. | Verified explicit nonnegative revisions, overflow before state assignment, repeat/no-op behavior, A → B → A revision advancement, and independent hold storage. The narrow mutators apply to locked fixture/domain changes. Full transition and authorization commands remain future scope. |
| MEDIUM | Application insertion guards do not enforce audit immutability against privileged database access. Free-text reasons can contain sensitive material. | Release gates remain for database privileges, retention and safe operational reason entry. Event names and snapshot keys are generated internally. Typed fields exclude credentials, raw HTTP, full registrations and free-form actor or target metadata. |
| MEDIUM | Actor existence, target resolution and actor authority are distinct checks. | PostgreSQL enforces actor existence when supplied. The writer enforces positive identifiers, supported event shape and reason bounds. Future owning commands must authorize the active administrator, resolve and lock an existing target, and derive snapshots from that resource. Neither DB nullability nor the writer grants RBAC. |
| LOW | The first verification inherited Java 24 for Maven and the first smoke assertion compared lexical order incorrectly. | Reran the complete build on Java 21 and corrected the verification script. The resulting Java 21 run passed all 64 tests and the full smoke passed. No implementation changes were needed for either environment/checking issue. |

Production history now has four domain tables and the same 18-table logical P0 inventory. No identity endpoint, DTO, JWT handling, CORS matcher, throttle, bootstrap or Maven dependency changed. The packaged smoke also exercised the denied unimplemented driver route. [Execution results](../04-test/MR-BUILD-004-B.md)

## Independent developer acceptance

The developer independently inspected and accepted `V1_1__audit_foundation.sql`, `DriverProfile.java`, `Vehicle.java`, `AuditLog.java`, `AuditLogRepository.java`, `AuditSnapshots.java` and `AuditWriter.java`. The review included `PostgresV1UpgradeTest`, `PostgresAuditFoundationTest`, `DriverProfileRevisionTest`, `AuditLogRepositoryTest` and the changes to `PostgresFoundationTest` and `PostgresIdentityVehicleTest`. The developer identified no blocking source defects.

MR-BUILD-004-B is independently technically accepted as of 9 December 2026. The developer's formal Java 21 run passed all 64 tests. Artifact inspection, packaged runtime checks, Postman smoke, PostgreSQL inspection and disposable runtime cleanup are recorded separately from the agent's verification. The initial temporary JWT configuration and driver registration request were corrected without source changes. Technical acceptance and evidence reconciliation are complete. The work is unstaged and Git publication remains a separate action. [Independent developer results](../04-test/MR-BUILD-004-B.md#independent-developer-acceptance)

## Remaining verification and release work

- **Production audit controls.** Database-level immutability against privileged SQL users, production grants and retention policies remain release gates. Transactional auditing for bootstrap remains deferred.
- **Future management work.** MR-BUILD-004-C requires separate authorization for driver and vehicle operations. MR-BUILD-004-D owns administrator authorization and stale-review handling. The owning services must apply command-level revision increments and approved pessimistic locks.
- **Future release evidence.** Trip and demand safety integration remains mandatory. Full P0 performance, comprehensive dependency vulnerability scanning and comprehensive secret scanning remain pending. Acceptance covers the isolated technical increment. Production deployment and real-world pilot approval are separate.
- **Nonblocking follow-ups.** The Mockito dynamic Java agent warning remains a maintenance item. Test coverage could be strengthened with additional exact reason-validation boundary cases and more precise fixture password-hash comparison in the V1 upgrade test.

[Readiness checklist](../../docs/architecture/IMPLEMENTATION_READINESS_CHECKLIST.md#mr-build-004-and-trip-release-gates)
