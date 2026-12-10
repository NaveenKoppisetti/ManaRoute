# Transaction and lock matrix

**Approved P0 technical contract.** Use PostgreSQL READ COMMITTED with explicit row locks and one Spring transaction per command. ADR-002 requires the trip row lock for capacity and stop writes. Controllers authenticate and validate DTOs. Application services own commands, repositories perform persistence, and domain services supply rules within the same transaction. Booking never calls the demand orchestrator. Demand acceptance calls booking logic within the transaction it owns. Trip exceptions use that same booking transition logic without starting a nested transaction. Discovery uses read-only queries.

## Shared order

1. Claim the scoped idempotency record first when the command requires a key.
2. Lock location rows when a command needs active-location revalidation, then the permanent route family anchor when changing/validating an active version or its reference fares.
3. Lock driver profile, vehicle, trip, travel requests, proposals, fare quotes, bookings, then segments. Sort IDs ascending within each type and segment indices ascending. Omit unneeded rows; hold acquired locks until commit.
4. Re-read and validate mutable conditions while locked. Roll back the entire unit on a failed invariant. Use the trip row to serialize the domain. Row-lock the affected segment records before updating and verify all expected rows were updated.

For an existing route family, resolve the exact route_code from the requested version and lock the persisted row matching (route_code, version=1) with SELECT FOR UPDATE. Uniqueness identifies one permanent row. Version 1 remains addressable even if inactive and is never physically deleted. In a new family, competing inserts of version 1 arbitrate through uniqueness. The loser rolls back and returns the existing route conflict. Re-read the active version after acquiring the anchor and update activation and stop records atomically.

For active policy checks, lock the profile/vehicle before the trip when changing eligibility or starting/committing. A revocation locks the corresponding profile/vehicle, then affected trips in order before changes that affect trip use. Book/board operations holding a trip lock do not request an upstream lock. See [security architecture](SECURITY_ARCHITECTURE.md) for current-account checks and operator handoff.

| Operation / transaction owner | Rows locked in order | Atomic outcome |
| --- | --- | --- |
| Create/activate a route version / Route | Referenced locations, family anchor | Validate ordered contiguous stops, first offset zero and increasing offsets. Use the first version row as the family anchor, then deactivate prior active version and activate the new one together. For new families, let uniqueness arbitrate competing creation. |
| Retire a route / Route | Route family anchor | Retire the targeted active version without deleting the anchor or affecting committed trips. |
| Write reference fare / Fare | Route family anchor | Reject overlapping effective intervals for the route version and OD. Preserve historical terms. |
| Change location / Location | Location | Serialize the first route reference with geometry changes. Preserve historical stop geometry, and audit effective updates. |
| Create, confirm or start trip / Trip | Key for create; family anchor for create/confirm; driver, vehicle, existing trip where applicable | Validate eligibility and schedule/busy state, initialize snapshot and segments on create, freeze fares at confirm. Start rejects another active trip even if planned intervals do not overlap. |
| Replace scheduled fare map / Trip | Trip | Replace draft fares after validation. Confirm and replacement serialize. Quotes can be issued only after commitment. |
| Create normal quote / Fare | Trip | Validate trip, OD, quantity bounds and booking cutoff, snapshot selected fare and comparison. Quote creates no seat hold. |
| Reserve online / Booking | Key, trip, quote, segments | Revalidate trip/stop, quote scope, every segment, then create booking, consume quote, update counters and record event. |
| Walk-in / Booking | Key, trip, segments | Validate stop, fare agreement, alighting, onboard and segment capacity. Create boarded booking, increment counters and record event. |
| Board, drop-off, cancel booking or no-show / Booking | Trip, booking, affected segments for release | Validate identities, phase and stored state, apply transition and record event. Board leaves reservation counters unchanged. |
| Arrive, depart or complete / Trip | Trip | Serialize with booking writes, check unresolved parties, record one event, change phase/state. |
| Cancel or interrupt trip / Trip | Trip, affected proposals, quotes where updated, bookings, segments | Invalidate offers, reconcile booking states and counters, record passenger-visible outcomes and trip event. Requests derive eligibility from linked outcomes. No reverse locking of campaigns or other trips. |
| Create/cancel unbooked travel request / Demand | Key on create; request row on cancel | Cancel under request lock. Offers see effective cancellation without synchronous sibling updates that would need a trip lock. |
| Commit demand trip / Demand | Key, family anchor, driver, vehicle, selected request rows; new trip/offer/quote rows | Validate candidate snapshot and interval. Initialize confirmed trip, fares and trip segments. Write valid offers atomically. |
| Accept proposal / Demand | Key, trip, request, proposal, quote, segments | Revalidate all links and conditions. Reserve, create booking, consume quote and update proposal/request together. Rival proposals derive SUPERSEDED without locking other trips. |
| Reject/withdraw or materialize proposal expiry / Demand | Trip, request, proposal, quote if changed | Update offer state without touching capacity. Already accepted offers use booking or trip workflows. |
| Revoke operational eligibility / Identity, Driver or Vehicle | Profile/vehicle as applicable, affected trips ascending | Apply the gate for new use in the same transaction and surface existing obligations for safety handoff. Account deactivation also prevents protected access. |
| Apply GPS consent / latest position (P1, deferred) / Tracking | Trip | Recheck active consent and assignment. Accept newer samples only. |

## Catalog transactions

MR-BUILD-005-C mutations use one READ COMMITTED transaction and the existing five-second transaction-local lock timeout. Route commands lock referenced locations in ascending ID order before the permanent version-1 family anchor. A successor resolves the family through a scalar code lookup and re-reads family state under lock. It validates fixed terminals and the next version number before changing the active flag. Flush the old active row before inserting the successor to satisfy the partial unique index. Retirement locks the anchor and rechecks the exact addressed version. Catalog state, stops and typed audit writes roll back together.

Location PATCH locks the location before checking persisted route references. Route creation and successor creation acquire those same upstream locks, so the first stop reference and effective geometry modification serialize. Catalog list reads and route details use read-only REPEATABLE READ transactions so page counts, visibility and ordered stop data share a committed snapshot. [Catalog decisions](../decisions/MR-BUILD-005-ARCHITECTURE-ADDENDUM.md)

## MR-BUILD-004 commands

MR4-D07 retains the global order and one owning READ COMMITTED transaction. No management command uses a keyed creation receipt. Validate authentication, role and syntax at the boundary. Evaluate mutable ownership, eligibility and revisions within the command. The details of no-op and revision handling follow the [review precondition](../api/API_DESIGN.md#mr-build-004-revision-precondition).

MR-BUILD-004-C implements the first three commands below. Each sets a five-second PostgreSQL transaction-local lock timeout before taking the current driver's profile lock. Vehicle edits then lock a vehicle selected by both vehicle ID and the locked driver profile ID. Effective edits flush within the transaction for named uniqueness failure translation. Management reads use read-only transactions. D implements the two administrator commands with the same profile-first order and shared transaction-local timeout. The five-second timeout bounds lock waits.

| Command / owner | Lock and command order | Atomic outcome |
| --- | --- | --- |
| Availability / Driver | Own profile → recheck approval and explicit flag | Apply the allowed change and advance the profile revision only on an effective write. |
| Vehicle creation / Vehicle | Own profile → check actor state → normalize and insert | Insert with server-derived ownership and defaults. The database canonical unique constraint arbitrates conflicts across owners and public registration. |
| Vehicle modification / Vehicle | Own profile → owner-scoped vehicle → evaluate canonical change, state and current revision | Apply ordinary active or material updates and any verification reset together. Advance the revision once. Hold remains unchanged. |
| Driver approval / Driver | Target profile → check locked revision → approval transition → availability and metadata → audit | Effective status change, approval metadata, availability, revision and audit commit together. |
| Vehicle verification / Vehicle | Resolve scalar owner ID without retaining stale entity state → lock profile → lock vehicle → check locked revision → verification, capacity and hold decisions → audit | Recheck ownership after acquiring the locks. Effective verification, capacity, hold, revision and audit commit together. |

Each administrator command flushes the business mutation before calling the existing MANDATORY audit writer in the same transaction. PostgreSQL tests verified that an audit insert failure rolls back both kinds of flushed resource mutation. The writer validates identifiers and event shape. Current-revision no-ops preserve timestamps and audit history. Read-only queries need no pessimistic write locks. [PostgreSQL evidence](../../evidence/04-test/MR-BUILD-004-D.md)

- **Duplicate registration.** Let `uq_vehicles_registration` decide canonical insert and edit races. The losing transaction rolls back before returning `VEHICLE_ALREADY_EXISTS`. An earlier existence check cannot certify uniqueness.
- **Approval and availability.** Both serialize on the profile. Suspension winning first prevents a subsequent enable. An enable winning first advances the profile revision, so a suspension using the old review fails. A freshly reviewed suspension clears availability atomically.
- **Verification and owner edit.** Both take profile then vehicle. An owner edit winning first advances the revision and defeats the old review, even if changes restore earlier values. A legal material edit after verification resets verification and keeps any hold.
- **Concurrent administrator reviews.** The first effective write advances the revision. A second request with the old revision fails before state evaluation, with no audit for that rejected review.
- **Hold and activation.** Serialize on the vehicle under the same profile lock. Ordinary activation changes the preference only. If it wins first and advances the revision, refresh the administrator review. An effective hold remains in force through subsequent driver edits.
- **Database failures.** Roll back before mapping recognized lock timeout, deadlock and retryable contention failures to 503 `RETRYABLE_TRANSACTION`. Use 503 `TEMPORARILY_UNAVAILABLE` for classified availability failures and sanitized 500 `INTERNAL_ERROR` for unexpected failures. Revision rejection requires fresh review rather than automatic resubmission.

Before trip or demand enablement, acquire affected trip rows in ascending order after the applicable profile and vehicle locks and before changing operational eligibility. Follow the existing dependent-row order for reconciliation. Trip-locked booking and boarding paths must not acquire upstream locks. The [safety release gate](DOMAIN_STATE_MACHINES.md#trip-and-demand-release-gate) applies to future activation of these workflows.

Authentication still resolves the current active account and role at request time. An in-flight write revocation guarantee would require a shared account-lock order between role or account deactivation and the affected commands, before domain locks. That guarantee and exact account-lock position need future approval.

## Idempotency, read paths and failures

1. Validate authentication, current access and request syntax before claiming. Scope the key by authenticated actor, stable operation name and Idempotency-Key. Hash a versioned canonical UTF-8 representation of operation, normalized path IDs and accepted typed command fields with SHA-256. Sort object keys, normalize DecimalIds, UTC instants and INR amounts, and canonicalize order-independent OD fare entries by boarding/dropping ID. Preserve semantically ordered lists and preserve distinctions such as null versus absent when meaningful. Exclude the key, server timestamps, trace data and transport metadata.
2. In the domain transaction, attempt unique insertion in idempotency_records with ON CONFLICT DO NOTHING before taking domain locks. A competing same-key insertion waits for the first outcome within the lock timeout. If the first transaction rolls back, the waiter can claim and execute. If it commits and insertion loses, use a subsequent SELECT under READ COMMITTED to read the committed result. The insertion statement can have an older snapshot.
3. A different fingerprint returns IDEMPOTENCY_KEY_CONFLICT. An equal fingerprint returns 200 with the original bounded creation receipt if current endpoint/resource authorization allows. Replay skips mutable creation preconditions and reapplies no effects. Initial creation returns 201. Clients use GET for current state. Protect receipt contents and exclude secrets.
4. The successful command writes its receipt, resource ID and domain changes before one commit. Constraints, runtime failures, lock timeouts and deadlocks roll back the transaction and claim together. Report retryable lock/deadlock failures as 503 RETRYABLE_TRANSACTION after rollback. Clients retry with the same key and payload.
5. The six keyed creations are online booking, walk-in, trip creation, travel request creation, demand commitment, and proposal acceptance.

An advisory search or quote gives no seat hold. Use a bounded lock timeout, roll back deadlocks and timeouts, and respond with a retryable problem. Retry the same operation and key. Verify deadlock avoidance, replay across different trip IDs, one last-seat winner, accept-versus-cancel and schedule contention with independent PostgreSQL transactions. See [T-DB and T-DEMAND](../requirements/TRACEABILITY_MATRIX.md).
