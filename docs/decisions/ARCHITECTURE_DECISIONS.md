# Architecture decision index

| Approved product policy | Audit |
| --- | --- |
| [ADR-001 — Directional OD fares](ADR-001-FARE-MANAGEMENT.md) | MR-05 |
| [ADR-002 — Segment and onboard capacity](ADR-002-CAPACITY-MANAGEMENT.md) | MR-11 |
| [ADR-003 — Demand-first driver commitment](ADR-003-DEMAND-COMMITMENT.md) | MR-13 |

The three product policies and all eleven technical decisions PD-01 through PD-11 are approved in MR-PLAN-003. The [approved technical baseline](APPROVED_TECHNICAL_BASELINE.md) records the four clarifications. The decision register preserves the earlier proposals and alternatives.

The [MR-BUILD-004 architecture addendum](MR-BUILD-004-ARCHITECTURE-ADDENDUM.md) records the eight developer-approved driver, vehicle, audit and trip-safety decisions dated 9 December 2026.

## Earlier proposed baseline

The pre-audit draft used ADR-001 through ADR-012 for summary topics. The cross-reference below preserves that history under BASE identifiers and reserves the ADR identifiers above for the three approved decisions.

| Baseline | Earlier numbers | Topics |
| --- | --- | --- |
| BASE-001–003 | 001–003 | Modular monolith, PostgreSQL, Angular |
| BASE-004–006 | 004–006 | Segment capacity, pessimistic locking, REST polling |
| BASE-007–008 | 007–008 | No mandatory AI API, fixed directional routes |
| BASE-009–010 | 009–010 | Render/Neon proposal, bus schedule discovery only |
| BASE-011–012 | 011–012 | Package by feature, early deployment verification |

Java 21, PostgreSQL 17, Angular, Flyway, decimal strings, RFC 9457, versioned routes, stop phases, interrupted states and greedy matching remain the engineering baseline. See the [audit tracker](AUDIT_RESOLUTION_TRACKER.md) and [decision history and remaining confirmations](PENDING_DEVELOPER_DECISIONS.md). Independent technical acceptance covers the delivered backend through MR-BUILD-004. Full product and production release verification remain open. [Acceptance status](../requirements/IMPLEMENTATION_ROADMAP.md#mr-build-004--driver-and-vehicle-management)
