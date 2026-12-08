# Acceptance criteria

- [ ] US-001: Valid account; normalized unique email; BCrypt; no self-assigned admin.
- [ ] US-002: Pending driver and vehicle; positive capacity; unique registration; unapproved cannot publish.
- [ ] US-003: Valid login; invalid/expired JWT rejected; logout clears client; role isolation.
- [ ] US-004: Admin create/update; codes unique; inactive not used for new routes; preserve history.
- [ ] US-005: At least two stops; contiguous unique indices; separate direction; immutable used versions.
- [ ] US-006: Display stops, route type, distance/duration when available; no silent material route changes.
- [ ] US-007: Origin precedes destination; eligible committed/active state, eligible pickup window, priced OD and sufficient segment capacity; empty results allowed.
- [ ] US-008: Show relevant vehicle, route, planned pickup, delay and online closure at the earlier of planned pickup or actual arrival, with capacity and quote when eligible. P0 has no live ETA.
- [ ] US-009: Approved driver changes own status; no new demand while unavailable; existing trips not silently cancelled.
- [ ] US-010: Approved vehicle/driver, route and timing; snapshot verified capacity; freeze OD fares at confirmation; reject overlap and simultaneous active trips.
- [ ] US-011: Assigned driver/admin only as appropriate; valid transitions; terminal states final; no completion with onboard or unresolved confirmed passengers; cancelled/interrupted outcomes visible.
- [ ] US-012: Minimum free seats across every segment; reject invalid indices and nonpositive seat counts.
- [ ] US-013: Committed trip eligibility; atomic capacity and booking; accepted quote snapshot; unique reference; duplicate retry returns original creation receipt.
- [ ] US-014: Two independent transactions for final seat: exactly one succeeds; other conflict; no overbooking.
- [ ] US-015: Owner may cancel a confirmed party before boarding and pickup-stop departure. Release unused capacity exactly once. Reject conflicting terminal actions.
- [ ] US-016: Assigned driver adds at current stop after required alighting and fare agreement; no passenger account needed; enforce onboard and segment capacity without displacing reservations.
- [ ] US-017: Correct stop and state; resolve required alighting before new boarding; check onboard seats for the full party; no-show is allowed at the pickup stop only after five minutes from actual arrival; no-show and early alighting release unused allocation once; preserve history.
- [ ] US-018: Valid locations, future pickup window and count; pending request is not booking; cancel eligible request.
- [ ] US-019: Read-only groups use directional routes, normalized windows, projected segment capacity and deterministic order within the configurable 24-hour and 200-candidate defaults. Groups hold no seats.
- [ ] US-020: Eligible driver commits a priced trip before offers are visible; individual acceptance revalidates offer, fare, trip and capacity atomically. A proposal and its fare quote expire together. One effective acceptance per request; after cancellation submit a fresh request.
- [ ] US-021: Show reference source/date/verification as a benchmark where available; show the independently priced OD quote and full cost before confirmation. Warn above the configurable 25% default relative to a positive reference. A missing reference leaves valid driver pricing eligible.
- [ ] US-022: Immutable accepted fare snapshot; benchmark revisions leave accepted fares intact; no locality discrimination; walk-in fare agreed before boarding.
- [ ] US-023: Own eligible booking; category/description; private report; admin review.
- [ ] US-024: Approve/reject/deactivate records; authorized changes; preserve history and audit.
- [ ] US-025: Assigned driver and consent; active trip only; valid coordinates/timestamp; stop sharing at end.
- [ ] US-026: Authorized participants only; latest timestamp and stale indication; no fabricated data.
- [ ] US-027: Approximate route-based estimate; suppress if stale or insufficient data.
- [ ] US-028: Source/date, verification label; no reservations, live seats or tracking without authorization.
- [ ] US-029: Switch and retain language; equivalent critical workflow.
- [ ] US-030: Demand, peak times, unfulfilled requests, reserved seat-segment utilization; privacy and demo labels.

Definition of done: implementation, business/ownership validation, relevant passing tests, documentation, reviewed changes, genuine evidence and a Git reference when authorized. Tests remain unexecuted.
