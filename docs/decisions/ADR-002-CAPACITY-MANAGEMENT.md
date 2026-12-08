# ADR-002 — Segment reservations and onboard capacity

**Approved product policy · MR-PLAN-002 · MR-11 · 8 December 2026**

## Approved policy

Every reservation occupies the half-open segment range [boardingIndex, droppingIndex). Enforce permitted passenger capacity on every affected segment and when physically boarding. Resolve required alighting before new boarding, including walk-ins. Protect future reservations. Serialize critical operations with the PostgreSQL trip row lock. Release each unused future allocation once and preserve historical occupancy. Reject invalid transitions and ensure repeats cannot corrupt capacity.

## Approved technical contract (PD-03 and PD-06)

Snapshot verified passenger capacity at trip creation. Initialize one segment per adjacent stop pair. Treat each multi-seat party as one booking and transition the whole party together for P0. Calculate recorded onboard seats by summing seat_count on BOARDED bookings under the trip lock. Before an online party or walk-in boards, require both a permitted-capacity check and resolution of due alighting. This avoids a second mutable occupancy counter. Use the actual arrival event for the five-minute no-show grace. Let an owner cancel a confirmed unboarded party before pickup-stop departure. Complete at the final stop only once all obligations are resolved.

For a three-seat auto at B, three riders booked A→B are still aboard until their drop-off is recorded. B→C may already have three unreserved seats, but a B→C walk-in must wait until required alighting. Then it can reuse those seats if every requested segment fits. If an A→D party alights early at B, release B→C and C→D once, retaining A→B as historical occupancy.

The app records occupancy from driver actions. Actual passenger count and compliance still depend on operators' in-person checks.

See [state machines](../architecture/DOMAIN_STATE_MACHINES.md), the [lock matrix](../architecture/TRANSACTION_AND_LOCK_MATRIX.md) and planned checks T-CAP, T-BOOK, T-STOP, T-DB and T-E2E in the [traceability matrix](../requirements/TRACEABILITY_MATRIX.md).
