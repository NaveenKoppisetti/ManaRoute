# Business rules

- BR-001: Approved drivers only publish trips.
- BR-002: Both allocated segment seats and recorded onboard seats must fit verified permitted passenger capacity. Resolve due alighting before new boarding.
- BR-003: Boarding index precedes dropping index. Allocation covers [boardingIndex, droppingIndex).
- BR-004: Every requested segment must have capacity.
- BR-005: Walk-ins and online share one capacity pool.
- BR-006: Capacity changes atomic with booking.
- BR-007: Release unused future capacity exactly once and preserve historical occupancy.
- BR-008: No boarding after stop departure. New online reservations close at the earlier of planned pickup or actual arrival. Existing riders and eligible walk-ins use at-stop rules.
- BR-009: Bookings require driver commitment. SCHEDULED and terminal trips accept no bookings. An active trip must also have an eligible boarding stop.
- BR-010: No overlapping vehicle or driver schedules.
- BR-011: Server quotes use the driver-defined directional OD fare. Preserve accepted snapshots. Agree on walk-in fares before boarding. Segment rows manage capacity only.
- BR-012: No locality-based pricing. Admin reference fares are informational benchmarks. Show comparisons and warnings where available.
- BR-013: Expired requests excluded.
- BR-014: Requests, candidates, quotes and offers create no holds or conditional bookings. Driver commitment precedes offers. Acceptance revalidates fare and capacity atomically; cancellation and interruption remain possible.
- BR-015: Role and ownership enforced.
- BR-016: Tracking consent required.
- BR-017: Stale GPS not live.
- BR-018: Bus schedule source disclosed.
- BR-019: One effective acceptance per travel request and at most one active booking. Preserve matched history and require a fresh request after cancellation.
- BR-020: Preserve historical records.

All write operations enforce applicable rules in the backend; database constraints supplement service validation.

For BR-001, BR-002 and BR-015, MR4-D02 through MR4-D05 require current driver approval and an active, verified, owned vehicle with no administrative hold for operational eligibility. Demand additionally requires driver availability. Availability alone preserves existing commitments. For BR-007 and BR-020, MR4-D07 and MR4-D08 require atomic audit of effective administrator decisions and an explicit safety handoff that preserves passenger obligations and history. [Driver and vehicle states](../architecture/DOMAIN_STATE_MACHINES.md#driver-approval-and-availability) · [Trip and demand release gate](../architecture/DOMAIN_STATE_MACHINES.md#trip-and-demand-release-gate)
