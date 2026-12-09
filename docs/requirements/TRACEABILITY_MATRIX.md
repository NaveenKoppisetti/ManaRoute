# Requirements traceability and planned tests

Story and acceptance IDs remain authoritative in [user stories](USER_STORIES.md) and [acceptance criteria](ACCEPTANCE_CRITERIA.md). P06 and P07 are the two scarcity observations. The earlier P06–007 reference contained a typo. The tables describe planned coverage. MR-BUILD-002 verified the V1 portion of T-DB on PostgreSQL 17. See the [V1 checks](../../evidence/04-test/MR-BUILD-002.md). MR-BUILD-003 verified registration, JWT and current-account checks, self-profile permissions, throttling, CORS and operator bootstrap, including PostgreSQL races. Driver and vehicle approval, resource-specific authorization and durable audit coverage remain open. See the [identity checks](../../evidence/04-test/MR-BUILD-003.md).

Independent developer acceptance on 9 December 2026 verified the MR-BUILD-003 identity scope of T-AUTH through the 50-test build and R1 review, the T-API identity scope through five business operations and seven negative Postman checks, and the T-DB identity scope through Flyway V1, Hibernate validation and read-only integrity queries. Full P0 performance verification and release coverage remain pending. See the [independent developer evidence](../../evidence/04-test/MR-BUILD-003.md#independent-developer-acceptance).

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
