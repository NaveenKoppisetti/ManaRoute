# Acceptance criteria

- [ ] US-001: Valid account; normalized unique email; BCrypt; no self-assigned admin.
- [ ] US-002: Pending driver and vehicle; positive capacity; unique registration; unapproved cannot publish.
- [ ] US-003: Valid login; invalid/expired JWT rejected; logout clears client; role isolation.
- [ ] US-004: Admin create/update; codes unique; inactive not used for new routes; preserve history.
- [ ] US-005: At least two stops; contiguous unique indices; separate direction; immutable used versions.
- [ ] US-006: Display stops, route type, distance/duration when available; no silent material route changes.
- [ ] US-007: Origin precedes destination; eligible committed/active state, eligible pickup window, priced OD and sufficient segment capacity; empty results allowed.
- [ ] US-008: Show relevant vehicle, route, planned pickup, delay and online closure at the earlier of planned pickup or actual arrival, with capacity and quote when eligible. P0 has no live ETA.
- [ ] US-009: An active driver can enable availability on their own approved profile. Disabling closes admission to new demand and preserves existing commitments.
- [ ] US-010: Use an approved driver and active, verified, owned vehicle with no administrative hold. Validate route and timing, snapshot verified capacity, freeze OD fares at confirmation and reject overlaps and simultaneous active trips.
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

Definition of done: implementation, business/ownership validation, relevant passing tests, documentation, reviewed changes, genuine evidence and a Git reference when authorized. The story checkboxes track complete product flows. Implemented backend increments have separate execution evidence. [Independent MR-BUILD-004-D acceptance](../../evidence/04-test/MR-BUILD-004-D.md#independent-developer-acceptance)

## MR-BUILD-004 planned acceptance

These are the approved management acceptance cases. The developer accepted MR-BUILD-004-A through D on the trip-free baseline. The future trip and demand enablement row remains open. [Management contracts](../api/API_CONTRACTS.md#mr-build-004-endpoint-reconciliation) · [Independent review](../../evidence/05-review/MR-BUILD-004-D.md#independent-developer-acceptance)

| Area | Test scenarios and expected evidence |
| --- | --- |
| V1.1 install and upgrade | On disposable PostgreSQL 17, apply V1 and V1.1 to an empty database. Separately create a genuine V1 database with existing users, profiles and vehicles and upgrade it in place. Verify unchanged V1 blob and checksum, unchanged legacy values, revision zero, hold false, intended FK/checks and indexes, audit metadata shape, stable migration history on restart and Hibernate validation. |
| Approval and availability | Cover every permitted and prohibited transition, reapproval and reinstatement, current approval actor/time, clearing current metadata on suspension, durable previous values, and default availability false. Cover approved enable without a verified vehicle or trip. Exercise owner scope, approved explicit false behavior, and both PostgreSQL race orders for availability vs suspension, including stale suspension followed by reviewed retry. |
| Vehicle ownership and submitted data | Register distinct drivers. Verify private cross-owner 404 indistinguishable from missing vehicle, actor-state permissions, server-set defaults and exact V1 normalization. Race canonical duplicates across driver registration, vehicle creation and vehicle edits on independent connections. Confirm one committed winner and complete rollback for losers. |
| Verification and holds | Independently verify a capacity distinct from the submitted one. Cover every permitted and prohibited transition, verified capacity correction, material edit reset, canonically equivalent no-op, active-only toggle and rejected resubmission. Try bypassing a hold through driver activation, material edits and admin reverification. Verify explicit release leaves other eligibility prerequisites in force. |
| Review consistency and rollback | Race conflicting administrator requests and owner edit against admin vehicle review in both orders. Include A → B → A intervening changes. Validate malformed and stale revisions, exact max and overflow, current-revision illegal transition, true no-op and retry after a committed change. Prove an effective mutation produces one audit row with safe fields. Inject a durable insert failure and observe rollback of state, flags, metadata and revision. A no-op creates no new transition event or timestamp update. |
| API and security | MockMvc and Postman cover all nine management operations with the authorized and wrong actors, missing, invalid and expired JWTs, deactivated accounts, foreign IDs, exact CORS origins and method preflights, default denial of unimplemented surfaces, no-store, sanitized DTOs and problems. Reject invalid ID and revision encodings, missing/null/coerced values, unknown and duplicate JSON keys, and wrong enum types. Check required/optional filters, pagination bounds and defaults, deterministic order, empty pages, and large string ID and revision round-trips. |
| Existing regression and independent acceptance | Preserve the 50 existing regression behaviors. Change only superseded assertions of unavailability for newly enabled routes and preserve V1 checks when extending migration tests. Run the combined suite from a clean authorized checkout, package the JAR, smoke it against a second disposable PostgreSQL 17 database, independently exercise management and legacy identity through Postman, and capture actual counts and persisted audit and schema results. |
| Future trip and demand enablement | Race trip creation, confirmation, start, demand commitment, booking and boarding against suspension, verification/capacity revocation and hold changes. Prove incompatible voluntary edits and deactivation are blocked, new ineligible use cannot proceed, and obligations stay visible. Verify authorized alighting, cancellation/interruption with reason, administrator reconciliation for revoked accounts, offer invalidation, exact-once unused release and passenger-visible outcomes. Prove ordinary trips do not require the demand availability flag. Dashboard tests require real trip and booking data. |
