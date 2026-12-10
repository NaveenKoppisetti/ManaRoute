# Approved technical baseline — MR-PLAN-003

**Status: developer-approved · 8 December 2026**

The developer stated: “Approve all 11 technical decisions PD-01 through PD-11, including the four recommended clarifications. Proceed with final specification reconciliation.”

[ADR-001](ADR-001-FARE-MANAGEMENT.md), [ADR-002](ADR-002-CAPACITY-MANAGEMENT.md), and [ADR-003](ADR-003-DEMAND-COMMITMENT.md) remain authoritative. Approval sets the implementation baseline. This task authorizes documentation reconciliation only. [Task evidence](../../evidence/02-plan/MR-PLAN-003.md)

| Decision | Approved baseline | Contract |
| --- | --- | --- |
| PD-01 | Freeze directional OD prices at driver commitment. Missing driver price makes that OD unavailable. Use versioned reference periods, INR with two decimal places, server-generated amounts, immutable accepted snapshots, and agreed walk-in fares. | [Fare ADR](ADR-001-FARE-MANAGEMENT.md) |
| PD-02 | Defaults: five-minute ordinary quotes, 15-minute proposal quotes, and a warning strictly above 25% over a positive benchmark. A proposal and its quote share expiry; trip, stop and booking eligibility apply immediately. Missing benchmark leaves a valid priced booking possible. | [Fare ADR](ADR-001-FARE-MANAGEMENT.md), [states](../architecture/DOMAIN_STATE_MACHINES.md) |
| PD-03 | Whole parties, derived onboard count, alight first, five-minute no-show grace from actual arrival, owner cancellation before boarding and pickup departure, and exact-once unused release with history preserved. | [Capacity ADR](ADR-002-CAPACITY-MANAGEMENT.md), [states](../architecture/DOMAIN_STATE_MACHINES.md) |
| PD-04 | Close online reservation at the earlier of planned pickup or actual pickup-stop arrival. Show planned information, delay and closure; allow eligible actual-stop walk-ins. Record passenger outcomes on cancellation, interruption and eligibility handoff. P0 uses no live ETA. | [States](../architecture/DOMAIN_STATE_MACHINES.md) |
| PD-05 | Read-only, deterministic normalized-window and segment-capacity matching, default 24-hour horizon and 200 eligible candidates. Digest and revalidate synchronously. One effective acceptance per request, with history and a new request after cancellation. | [Demand ADR](ADR-003-DEMAND-COMMITMENT.md) |
| PD-06 | PostgreSQL 17, 18 P0 tables and three deferred tables. Composite integrity, a persisted route-family anchor, immutable history, one owner per transaction, ordered locks, shared idempotency, READ COMMITTED, Flyway and Hibernate validation. | [Database](../database/DATABASE_DESIGN.md), [lock matrix](../architecture/TRANSACTION_AND_LOCK_MATRIX.md) |
| PD-07 | 65 P0 and nine deferred operations, six keyed creations, typed DTOs, deterministic pagination, explicit authorization and RFC 9457 problems. PostgreSQL BIGINT and Java Long internally, positive decimal strings in JSON and TypeScript. | [API contracts](../api/API_CONTRACTS.md), [API conventions](../api/API_DESIGN.md) |
| PD-08 | Passenger/driver public registration, operator-admin provisioning, BCrypt, scoped validated JWT, 30-minute memory-held tokens without refresh, current-account checks, exact CORS, rate controls and minimum data disclosure. | [Security](../architecture/SECURITY_ARCHITECTURE.md) |
| PD-09 | Fictional corridor, named tests, warm p95 under two seconds with ten clients and separate cold-start results. Live frontend and backend remain objectives at INR 0 mandatory cost. Full local Compose is the fallback. | [Deployment](../architecture/DEPLOYMENT_ARCHITECTURE.md), [traceability](../requirements/TRACEABILITY_MATRIX.md) |
| PD-10 | Defer GPS, ETA, bus schedules, Telugu localization and advanced analytics. Exclude their dependencies from initial P0. Field deployment requires separate validation. | [PRD](../requirements/PRD.md), [roadmap](../requirements/IMPLEMENTATION_ROADMAP.md) |
| PD-11 | Review intended files and redacted evidence, verify ignore rules, scan staged content when staging is authorized, and establish a reproducible initial revision. Current approval grants no Git write or deployment authorization. | [Readiness checklist](../architecture/IMPLEMENTATION_READINESS_CHECKLIST.md) |

## Four reconciled clarifications

1. **PD-04** — Earlier of planned pickup or actual arrival is the online cutoff. An active delayed trip can still show planned details and an explicit closure state while eligible in-person walk-ins continue.
2. **PD-06** — The first persisted route version is the permanent row locked for that route family, even after retirement. This implements serialization with the approved table inventory.
3. **PD-07** — Wire IDs are decimal strings over the full positive signed 64-bit range. The previously suggested JSON safe-integer number limit is superseded.
4. **PD-09** — Live Angular and Spring Boot deployments remain objectives. Render and Neon are unverified candidates. Runnable full-stack Compose is the local fallback.

Exact dependency versions and runtime settings will be confirmed at their respective implementation gates. See [remaining confirmations](PENDING_DEVELOPER_DECISIONS.md) and the [readiness checklist](../architecture/IMPLEMENTATION_READINESS_CHECKLIST.md).

The [MR-BUILD-004 architecture addendum](MR-BUILD-004-ARCHITECTURE-ADDENDUM.md) records the 9 December 2026 approval of MR4-D01 through MR4-D08. It brings the planned audit table forward from V7 and adds driver and vehicle transition, review and safety rules. The original PD and ADR decisions remain the reference for unaffected scope.
