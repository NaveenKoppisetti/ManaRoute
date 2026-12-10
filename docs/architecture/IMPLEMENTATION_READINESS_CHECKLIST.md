# Implementation readiness checklist

## Foundation decision

MR-BUILD-001 completed the authorized Spring Boot foundation and PostgreSQL verification. The approved product policies, schema and lock design, wire formats and security boundaries continue to govern later work. [Foundation verification](../../evidence/04-test/MR-BUILD-001.md)

- [x] ADR-001 through ADR-003 and PD-01 through PD-11 approved and reconciled.
- [x] P0/P1 boundaries, IDs, inventories, state models, ownership and transaction rules checked statically.
- [x] MR-BUILD-001 scope and verifications documented in the [roadmap](../requirements/IMPLEMENTATION_ROADMAP.md#mr-build-001--spring-boot-backend-foundation).
- [x] Authorize and implement MR-BUILD-001, resolve compatible pins and run foundation checks. The foundation is published at `b2bc600`.
- [ ] Implement and verify P0 workflows, including concurrent capacity and offer tests using PostgreSQL 17.
- [ ] Review role and resource disclosure, verify admin bootstrap and signing rotation, and approve actual production security settings and retention.
- [ ] Run named tests, verify migrations, measure warm p95 under two seconds with ten parallel clients, and record cold-start and mobile/accessibility results.
- [ ] Prove clean full-stack Compose startup. Verify cloud terms and both live application services after deployment approval.
- [ ] Obtain separate Git authorization, review publication material, and record the initial revision. The initial documentation revision is `753b65f`. The remaining checks concern review and authorization for upcoming publication.
- [ ] Separately validate field operation and obtain approval before any P1 activation.

The foundation and broader release checklist has **4 of 10** items checked. Its open items cover the remaining P0, production security, performance, local fallback, publication and field gates.

## MR-BUILD-004 and trip release gates

- [x] Approve the physical V1.1 contract and authorize MR-BUILD-004-B. Agent verification covered fresh migration, actual V1 upgrade, unchanged V1 checksum, restart stability and same-transaction audit rollback. [Execution evidence](../../evidence/04-test/MR-BUILD-004-B.md)
- [x] Independently verify and technically accept MR-BUILD-004-B. On 9 December 2026 the developer passed all 64 Java 21 tests, verified the packaged artifact and completed Postman, database and disposable runtime cleanup checks. [Independent developer acceptance](../../evidence/04-test/MR-BUILD-004-B.md#independent-developer-acceptance)
- [x] Authorize and implement the five MR-BUILD-004-C owner operations. [Agent execution evidence](../../evidence/04-test/MR-BUILD-004-C.md)
- [x] Independently verify and technically accept MR-BUILD-004-C. Two Java 21 builds passed 82 tests each, and all 24 numbered manual objectives, packaged checks and runtime cleanup were completed. At the C checkpoint, independent acceptance covered 10 of 65 P0 business APIs and four of 18 P0 domain tables. [Independent developer acceptance](../../evidence/04-test/MR-BUILD-004-C.md#independent-developer-acceptance)
- [x] Authorize and implement the four MR-BUILD-004-D administrator operations. Agent verification covers revisions, holds, audit rollback, PostgreSQL contention, migrations and owner compatibility. The combined working tree implements 14 of 65 P0 business APIs. [Execution evidence](../../evidence/04-test/MR-BUILD-004-D.md)
- [x] Independently verify and technically accept MR-BUILD-004-D. On 10 December 2026 the developer accepted all four administrator operations after 102 passing automated tests, 36 selected smoke checks, nine inspected audit records and four restart persistence checks. A through D acceptance covers 14 of 65 P0 APIs and four of 18 domain tables. [Independent developer acceptance](../../evidence/04-test/MR-BUILD-004-D.md#independent-developer-acceptance)
- [x] Record the developer-confirmed MR-BUILD-004 publication at `19ca288c2c38ef98c2fad6957f2cc2ad0922a709`. [Publication evidence](../../evidence/07-ship/README.md)
- [ ] Before enabling trip or demand workflows, prove locked eligibility and revocation integration against actual trip, booking, proposal and segment records. Exercise incompatible material changes and ordinary deactivation, suspension, verification and capacity revocation, holds, blocked new use and boarding, safe alighting, administrator reconciliation, explicit cancellation and interruption, offer invalidation, exact-once unused release and passenger-visible outcomes.
- [ ] Enable the driver dashboard only after genuine trip and booking queries can supply its approved counts.
- [ ] Review production audit grants and retention. Review the first-admin transactional audit integration separately.

The MR-BUILD-004 and trip release checklist has **7 of 10** items checked. Trip and demand integration, dashboard and audit governance remain open.

See [change sequencing](../requirements/IMPLEMENTATION_ROADMAP.md#mr-build-004--driver-and-vehicle-management), [planned acceptance](../requirements/ACCEPTANCE_CRITERIA.md#mr-build-004-planned-acceptance) and the [approved addendum](../decisions/MR-BUILD-004-ARCHITECTURE-ADDENDUM.md).

## MR-BUILD-005 persistence gates

- [x] Approve MR5-D01 and MR5-D02 and authorize the V2 persistence work. [Decision record](../decisions/MR-BUILD-005-ARCHITECTURE-ADDENDUM.md)
- [x] Implement and verify the authorized MR-BUILD-005-B scope on disposable PostgreSQL 17. [Test evidence](../../evidence/04-test/MR-BUILD-005-B.md)
- [x] Independently verify and technically accept V2 persistence. On 10 December 2026 the developer completed eight of eight verification stages, including 113 passing Java 21 tests, 30 of 30 packaged smoke checks and eight of eight matching table-row fingerprints across restart. [Independent acceptance](../../evidence/04-test/MR-BUILD-005-B.md#independent-developer-acceptance)
- [x] Approve MR5-D03 through MR5-D07 and authorize the nine catalog operations on 10 December 2026. [Decision record](../decisions/MR-BUILD-005-ARCHITECTURE-ADDENDUM.md)
- [x] Implement and run Codex verification for the nine catalog operations, including PostgreSQL concurrency, atomic rollback and packaged runtime tests. [Execution evidence](../../evidence/04-test/MR-BUILD-005-C.md)
- [x] Independently verify and technically accept the catalog scope in MR-BUILD-005-D. On 10 December 2026 the developer passed 12 of 12 technical verification stages, 8 of 8 runtime stages, 129 automated tests and 120 numbered runtime scenarios. [Independent acceptance](../../evidence/05-review/MR-BUILD-005-D.md)
- [ ] Complete developer publication review and manual commit and push for MR-BUILD-005. [Publication status](../../evidence/07-ship/README.md)

## Publication review

The initial planning baseline is recorded at `753b65f`. For upcoming publication, review intended changes and redacted evidence and verify the ignore rules. Exclude confidential .env, secrets, real personal data, local exports and generated artifacts. Inspect the staged diff and run a confidential-content scan after staging has been separately authorized.

## Remaining risks

The remaining trip, booking and demand constraints and lock behavior need independent PostgreSQL tests. The authorized demo uses fictional data and provides no evidence of real fares or operator adoption. Render and Neon feasibility, the trusted proxy path, production key custody, retention, and live frontend/backend availability remain release checks. See the [audit tracker](../decisions/AUDIT_RESOLUTION_TRACKER.md) and [decision register](../decisions/PENDING_DEVELOPER_DECISIONS.md).
