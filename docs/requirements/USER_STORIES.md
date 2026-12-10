# User stories V1.0

## US-001 — Passenger registration (P0)
As a passenger or applicable user, I want passenger registration so that transportation coordination is reliable.

Acceptance: Valid account; normalized unique email; BCrypt; no self-assigned admin.

## US-002 — Driver registration (P0)
As a driver, I want driver registration so that transportation coordination is reliable.

Acceptance: Pending driver and vehicle; positive capacity; unique registration; unapproved cannot publish.

## US-003 — Authentication (P0)
As a passenger or applicable user, I want authentication so that transportation coordination is reliable.

Acceptance: Valid login; invalid/expired JWT rejected; logout clears client; role isolation.

## US-004 — Manage locations (P0)
As a platform administrator, I want manage locations so that transportation coordination is reliable.

Acceptance: Admin create/update; codes unique; inactive not used for new routes; preserve history.

## US-005 — Configure routes (P0)
As a platform administrator, I want configure routes so that transportation coordination is reliable.

Acceptance: At least two stops; contiguous unique indices; separate direction; immutable used versions.

## US-006 — Compare routes (P0)
As a passenger or applicable user, I want compare routes so that transportation coordination is reliable.

Acceptance: Display stops, route type, distance/duration when available; no silent material route changes.

## US-007 — Search journeys (P0)
As a passenger or applicable user, I want search journeys so that transportation coordination is reliable.

Acceptance: Origin precedes destination; eligible committed/active state, eligible pickup window, priced OD and sufficient segment capacity; empty results allowed.

## US-008 — Journey details (P0)
As a passenger or applicable user, I want journey details so that transportation coordination is reliable.

Acceptance: Show relevant vehicle, route, planned pickup, delay and online closure at the earlier of planned pickup or actual arrival, with capacity and quote when eligible. P0 has no live ETA.

## US-009 — Driver availability (P0)
As a driver, I want driver availability so that transportation coordination is reliable.

Acceptance: An active driver may enable availability only on their own approved profile. Turning availability off closes admission to new demand and preserves existing commitments. See the [availability policy](../architecture/DOMAIN_STATE_MACHINES.md#driver-approval-and-availability).

## US-010 — Create trip (P0)
As a driver, I want create trip so that transportation coordination is reliable.

Acceptance: Approved vehicle/driver, route and timing; snapshot verified capacity; freeze OD fares at confirmation; reject overlap and simultaneous active trips.

## US-011 — Journey lifecycle (P0)
As a driver, I want journey lifecycle so that transportation coordination is reliable.

Acceptance: Assigned driver/admin only as appropriate; valid transitions; terminal states final; no completion with onboard or unresolved confirmed passengers; cancelled/interrupted outcomes visible.

## US-012 — Segment availability (P0)
As a passenger or applicable user, I want segment availability so that transportation coordination is reliable.

Acceptance: Minimum free seats across every segment; reject invalid indices and nonpositive seat counts.

## US-013 — Reserve seats (P0)
As a passenger or applicable user, I want reserve seats so that transportation coordination is reliable.

Acceptance: Committed trip eligibility; atomic capacity and booking; accepted quote snapshot; unique reference; duplicate retry returns original creation receipt.

## US-014 — Concurrent booking (P0)
As a passenger or applicable user, I want concurrent booking so that transportation coordination is reliable.

Acceptance: Two independent transactions for final seat: exactly one succeeds; other conflict; no overbooking.

## US-015 — Cancel booking (P0)
As a passenger or applicable user, I want cancel booking so that transportation coordination is reliable.

Acceptance: Owner may cancel a confirmed party before boarding and pickup-stop departure. Release unused capacity exactly once. Reject conflicting terminal actions.

## US-016 — Walk-ins (P0)
As a driver, I want walk-ins so that transportation coordination is reliable.

Acceptance: Assigned driver adds at current stop after required alighting and fare agreement; no passenger account needed; enforce onboard and segment capacity without displacing reservations.

## US-017 — Board/drop-off (P0)
As the assigned driver, I want a stop manifest and clear alighting and boarding actions so I can manage each party within permitted capacity.

Acceptance: Correct stop and state; resolve required alighting before new boarding; check onboard seats for the full party; no-show is allowed at the pickup stop only after five minutes from actual arrival; no-show and early alighting release unused allocation once; preserve history.

## US-018 — Advance request (P0)
As a passenger or applicable user, I want advance request so that transportation coordination is reliable.

Acceptance: Valid locations, future pickup window and count; pending request is not booking; cancel eligible request.

## US-019 — Aggregate demand (P0)
As a driver, I want aggregate demand so that transportation coordination is reliable.

Acceptance: Read-only groups use directional routes, normalized windows, projected segment capacity and deterministic order within the configurable 24-hour and 200-candidate defaults. Groups hold no seats.

## US-020 — Propose and accept (P0)
As an eligible driver, I want to commit to a priced trip and issue offers. As a passenger, I want to accept a valid offer and get a confirmed booking if capacity is available.

Acceptance: Eligible driver commits a priced trip before offers are visible; individual acceptance revalidates offer, fare, trip and capacity atomically. A proposal and its fare quote expire together. One effective acceptance per request; after cancellation submit a fresh request.

## US-021 — Reference and quoted fares (P0)
As a passenger or applicable user, I want reference and quoted fares so that transportation coordination is reliable.

Acceptance: Show reference source/date/verification as a benchmark where available; show the independently priced OD quote and full cost before confirmation. Warn above the configurable 25% default relative to a positive reference. A missing reference leaves valid driver pricing eligible.

## US-022 — Preserve accepted fare (P0)
As a passenger or applicable user, I want preserve accepted fare so that transportation coordination is reliable.

Acceptance: Immutable accepted fare snapshot; benchmark revisions leave accepted fares intact; no locality discrimination; walk-in fare agreed before boarding.

## US-023 — Report issues (P0)
As a passenger or applicable user, I want report issues so that transportation coordination is reliable.

Acceptance: Own eligible booking; category/description; private report; admin review.

## US-024 — Admin operations (P0)
As a platform administrator, I want admin operations so that transportation coordination is reliable.

Acceptance: Approve/reject/deactivate records; authorized changes; preserve history and audit.

## US-025 — Share GPS (P1)
As a driver, I want share gps so that transportation coordination is reliable.

Acceptance: Assigned driver and consent; active trip only; valid coordinates/timestamp; stop sharing at end.

## US-026 — Track vehicle (P1)
As a passenger or applicable user, I want track vehicle so that transportation coordination is reliable.

Acceptance: Authorized participants only; latest timestamp and stale indication; no fabricated data.

## US-027 — ETA (P1)
As a passenger or applicable user, I want eta so that transportation coordination is reliable.

Acceptance: Approximate route-based estimate; suppress if stale or insufficient data.

## US-028 — Government bus schedules (P1)
As a passenger or applicable user, I want government bus schedules so that transportation coordination is reliable.

Acceptance: Source/date, verification label; no reservations, live seats or tracking without authorization.

## US-029 — Telugu/English (P1)
As a passenger or applicable user, I want telugu/english so that transportation coordination is reliable.

Acceptance: Switch and retain language; equivalent critical workflow.

## US-030 — Analytics (P1)
As a platform administrator, I want analytics so that transportation coordination is reliable.

Acceptance: Demand, peak times, unfulfilled requests, reserved seat-segment utilization; privacy and demo labels.
