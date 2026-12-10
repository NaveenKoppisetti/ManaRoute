# Requirements traceability and planned tests

Story and acceptance IDs remain authoritative in [user stories](USER_STORIES.md) and [acceptance criteria](ACCEPTANCE_CRITERIA.md). P06 and P07 are the two scarcity observations. The earlier P06–007 reference contained a typo. The tables describe planned coverage. MR-BUILD-002 verified the V1 portion of T-DB on PostgreSQL 17. See the [V1 checks](../../evidence/04-test/MR-BUILD-002.md). MR-BUILD-003 verified registration, JWT and current-account checks, self-profile permissions, throttling, CORS and operator bootstrap, including PostgreSQL races. Management command evidence is recorded below. See the [identity checks](../../evidence/04-test/MR-BUILD-003.md).

Independent developer acceptance on 9 December 2026 verified the MR-BUILD-003 identity scope of T-AUTH through the 50-test build and R1 review, the T-API identity scope through five business operations and seven negative Postman checks, and the T-DB identity scope through Flyway V1, Hibernate validation and read-only integrity queries. The developer confirmed publication at `a0cf18e`. Full P0 performance verification and release coverage remain pending. See the [independent developer evidence](../../evidence/04-test/MR-BUILD-003.md#independent-developer-acceptance).

| Problem / need | Functional requirement | User stories | Principal rules | Planned tests |
| --- | --- | --- | --- | --- |
| Identity and approval | FR-01 | US-001, US-002, US-003 | BR-001, BR-015 | T-AUTH, T-DB |
| P01/P02/P09 discovery and route comparison | FR-02 | US-006, US-007, US-008 | BR-003, BR-004, BR-008, BR-009 | T-DISC, T-FARE, T-E2E |
| Driver operations | FR-03 | US-002, US-009, US-010, US-016 | BR-001, BR-002, BR-005, BR-010, BR-015 | T-SCHED, T-STOP, T-API |
| P09 and intermediate stops | FR-04 | US-004, US-005, US-006 | BR-003, BR-020 | T-ROUTE, T-DB |
| P05 capacity and walk-ins | FR-05 | US-012, US-013, US-014, US-015, US-016, US-017 | BR-002, BR-003, BR-004, BR-005, BR-006, BR-007, BR-008, BR-009 | T-CAP, T-BOOK, T-STOP, T-DB |
| P06/P07 advance travel | FR-06 | US-018 | BR-013, BR-014, BR-015 | T-DEMAND, T-API |
| P01/P04/P06/P07 matching | FR-07 | US-019, US-020 | BR-004, BR-006, BR-009, BR-013, BR-014, BR-019 | T-DEMAND, T-SCHED, T-BOOK, T-E2E |
| P08/P10 fares | FR-08 | US-021, US-022, US-023 | BR-011, BR-012, BR-015, BR-020 | T-FARE, T-API |
| Intermediate stops and interruption | FR-09 | US-011, US-017 | BR-002, BR-007, BR-008, BR-009, BR-015, BR-020 | T-STOP, T-BOOK, T-E2E |
| P03 GPS / ETA | FR-10 | US-025, US-026, US-027 | BR-015, BR-016, BR-017 | T-P1 (deferred) |
| P02 bus schedules | FR-11 | US-028 | BR-018 | T-P1 (deferred) |
| Administration | FR-12 | US-004, US-005, US-023, US-024 | BR-001, BR-015, BR-020 | T-AUTH, T-ROUTE, T-FARE, T-API |
| Analytics | FR-13 | US-030 | BR-015, BR-020 | T-P1 (deferred) |
| Localization | FR-14 | US-029 | — | T-P1 (deferred) |

| Planned test ID | Scope and key cases |
| --- | --- |
| T-AUTH | MockMvc JWT/signature/issuer/audience/expiry, wrong role/owner, account and driver status, bootstrap repeats and concurrent first-admin attempts, signing rotation and disclosure. |
| T-ROUTE | Order and reverse direction, atomic version activation, inactive location, historical route preservation, concurrent version creation. |
| T-DISC | Eligible trip/phase, earlier-of cutoff, delayed planned view and explicit closure, price missing, time boundaries, deterministic pagination and capacity filtering. |
| T-SCHED | PostgreSQL driver/vehicle overlap, adjacent interval, publish/confirm/start race and actual active conflict. |
| T-CAP | Unit and PostgreSQL overlap, half-open reuse, all-segment minima and rollback for missing or insufficient rows. |
| T-BOOK | Independent PostgreSQL last-seat race, shared pool, cross-trip idempotency replay/conflict, quote use and exception rollback. |
| T-STOP | Three onboard riders at B, due alighting before boarding, multi-seat party, repeat, grace, early drop-off unused suffix, cancellation/interruption, final completion. |
| T-FARE | Non-additive OD pricing, missing benchmark vs missing driver price, INR bounds, immutable snapshots, warning boundary, stale quote and walk-in agreement. |
| T-DEMAND | Normalize pickup offsets, bound/stabilize grouping, stale group, committed-only offers, competing accepts, accept/cancel or expire race, no holds and no capacity leak. |
| T-DB | Fresh Flyway and restart, FK/unique/active-request constraints, checks and index verification. |
| T-API | OpenAPI and Postman smoke, typed response/error semantics, nested DecimalId round-trip and number/overflow rejection, scoped admin queues/docs and replay outcomes. |
| T-E2E | Playwright passenger/driver/admin reservation, stop and demand workflows, accessible mobile, fixed warm performance workload with ten clients and separate cold-start results. |
| T-RELEASE | Clean local build and Compose handoff, CI evidence, approved cloud feasibility smoke if applicable. |
| T-P1 | Authorized GPS/ETA, bus provenance, privacy-safe analytics and localization if approved later. |

## MR-BUILD-004 traceability

| Approved decisions | Requirements and test evidence to collect |
| --- | --- |
| MR4-D01, D06, D07 | FR-01 and FR-12, US-024, BR-015 and BR-020. T-DB for V1.1 upgrade and atomic audit. T-AUTH and T-API for locked reviews, contention, stale conflicts and disclosure. |
| MR4-D02, D03 | FR-01 and FR-03, US-002 and US-009, BR-001 and BR-015. T-AUTH, T-API and T-DB for ownership, transitions, approval metadata and availability races. |
| MR4-D04, D05 | FR-03 and FR-12, US-002 and US-024, BR-002 and BR-015. T-AUTH, T-API and T-DB for normalization, ownership, verification, material changes and hold behavior. |
| MR4-D08 release gate | FR-03, FR-05, FR-07 and FR-09, US-010/011/016/020, BR-007/009/010/015/020. T-SCHED, T-DEMAND, T-BOOK and T-STOP must prove the gates and passenger outcomes on PostgreSQL before trip and demand enablement. T-RELEASE records the decision and evidence. |

MR-BUILD-004-A reconciled the approved architecture. The developer independently accepted MR-BUILD-004-B on 9 December 2026. The 64-test Java 21 run verified the persistence portion of T-DB for MR4-D01, D05, D06 and D07 and safeguards SG-01 through SG-05. PostgreSQL coverage included fresh and V1 upgrade migrations, restart, revision constraints, independent holds, typed audit persistence and rollback. The packaged-JAR Postman smoke reconfirmed the five published identity operations for T-API and the covered authentication and default-deny behavior for T-AUTH. At the B checkpoint, command authorization, stale-review HTTP handling and trip integration still remained. D now covers the administrator HTTP behavior. [Independent results](../../evidence/04-test/MR-BUILD-004-B.md#independent-developer-acceptance) · [Acceptance specification](ACCEPTANCE_CRITERIA.md#mr-build-004-planned-acceptance) · [Release checklist](../architecture/IMPLEMENTATION_READINESS_CHECKLIST.md#mr-build-004-and-trip-release-gates)

The developer independently accepted MR-BUILD-004-C, adding owner-management evidence for FR-01 and FR-03, US-002 and US-009, and BR-015. Two Java 21 runs passed 82 of 82 tests, including the 64 accepted regressions. T-AUTH and T-API cover the five exact operations, DRIVER role and state permissions, concealed ownership misses, strict validation and identity compatibility, with 24 numbered manual objectives completed. T-DB covers profile-before-vehicle locks, timed lock failure, canonical registration contention, rollback, revision progression and preserved hold state. At the C checkpoint, acceptance covered 10 of 65 P0 business APIs and four of 18 domain tables. [Independent C evidence](../../evidence/04-test/MR-BUILD-004-C.md#independent-developer-acceptance)

The developer independently accepted D on 10 December 2026. T-AUTH and T-API cover the four administrator operations, cross-role access, review transitions and field validation. T-DB covers PostgreSQL lock ordering, stale reviews, hold preservation, audit rollback and restart persistence. This supplies evidence for the MR4-D01 through D07 rows above, including FR-01/03/12, US-002/009/024 and BR-001/002/015/020. The independent Java 21 build passed 102 of 102 tests, and 36 of 36 selected packaged scenarios passed. The published baseline covers 14 independently accepted P0 APIs and four of 18 domain tables at `19ca288c2c38ef98c2fad6957f2cc2ad0922a709`. The MR4-D08 trip and demand integration remains open. [Independent D evidence](../../evidence/04-test/MR-BUILD-004-D.md#independent-developer-acceptance) · [Publication](../../evidence/07-ship/README.md)

## MR-BUILD-005-B traceability

MR5-D01 and MR5-D02 implement the persistence portions of FR-04 and FR-12, US-004 through US-006, and BR-003 and BR-020. T-DB covers fresh migration, genuine V1.1 upgrade, legacy preservation, restart, named constraints and Hibernate schema validation. The persistence portion of T-ROUTE covers fictional forward, reverse and bypass rows, historical stop IDs, canonical key contention and actual database row locks. The developer independently accepted this scope after 113 Java 21 tests passed across 16 suites and packaged checks confirmed migration integrity and restart row preservation. Catalog smoke verified denial of the nine reserved paths. Complete-definition validation, atomic version activation, catalog authorization and catalog HTTP behavior await later increments. [Independent V2 test evidence](../../evidence/04-test/MR-BUILD-005-B.md#independent-developer-acceptance)

## MR-BUILD-005-C traceability

The approved MR5-D03 through MR5-D07 contract and complete-stop rules add backend support for the catalog portions of FR-04 and FR-12, US-004 through US-006 and US-024, and BR-003, BR-015 and BR-020. T-ROUTE covers directional OD matching, fixed terminals, historical definitions, activation and retirement, and the location reference cutoff. T-DB covers observed lock contention and audit/stop failure rollback. T-AUTH and T-API cover the exact operations, persisted roles, public and inactive disclosure, strict validation and packaged responses. [C Codex test evidence](../../evidence/04-test/MR-BUILD-005-C.md)

MR-BUILD-005-D independently verified the catalog scope across 129 automated tests and 120 numbered runtime scenarios. The runtime checks covered route and location lifecycle, protected operations, and post-restart authentication and authorization. The restart fingerprints cover persisted table rows. The broader P0 workflow and release gates remain open. [D independent test evidence](../../evidence/04-test/MR-BUILD-005-D.md)
