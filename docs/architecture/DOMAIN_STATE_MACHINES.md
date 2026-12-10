# Domain state machines

**Approved P0 contract.** See ADR-001 through ADR-003 and [PD-02 through PD-06](../decisions/APPROVED_TECHNICAL_BASELINE.md).

## Driver approval and availability

MR4-D02 and MR4-D03 govern active driver accounts. Registration creates a PENDING profile with availability false and no approval metadata. All effective approval transitions require an active administrator, a reason and durable audit in the command transaction.

| Current approval status | Permitted next state | Conditions |
| --- | --- | --- |
| PENDING | APPROVED | Administrator approves after review. |
| PENDING | REJECTED | Administrator rejects the pending application. Availability remains false. |
| APPROVED | SUSPENDED | Administrator revokes operational eligibility. Clear current approval metadata and disable availability atomically. |
| REJECTED | APPROVED | Fresh administrator review. |
| SUSPENDED | APPROVED | Administrator reinstatement review. |

Other effective approval transitions are prohibited. On every entry to APPROVED, set the approval actor from the administrator principal and timestamp from the server in UTC. Leave availability false. Clear the current actor and timestamp when leaving APPROVED, and preserve prior values in the audit event. Rejection and suspension disable availability in the same command. See the [actor and state permissions](../api/AUTHORIZATION_MATRIX.md#mr-build-004-actor-and-state-permissions).

Only an active authenticated DRIVER acting on their own APPROVED profile may set availability true. Require an explicit boolean. No vehicle, route or trip is required for the flag. Turning availability off closes admission to new demand and preserves existing commitments. Approval changes and availability use the same profile lock.

MR-BUILD-004-C permits an active driver in any approval state to send `available=false`, including a genuine no-op if already false.

A current-revision administrator request that repeats the current approval state leaves timestamps, revision and audit history intact.

## Vehicle verification and activation

MR4-D04 keeps one current capacity. Create a vehicle owned by the authenticated driver profile with type AUTO, verification PENDING, ordinary active flag true and no administrative hold. Accept a positive integer capacity. Use the same normalization as public driver registration and V1, with PostgreSQL-locale uppercase and trimming only outer ASCII space, horizontal tab, line feed, carriage return, form feed and vertical tab. Preserve internal separators and enforce canonical uniqueness globally.

| Current verification status | Permitted next state | Actor and effect |
| --- | --- | --- |
| PENDING | VERIFIED | Active administrator independently establishes permitted capacity and vehicle eligibility. |
| PENDING | REJECTED | Active administrator records a rejection. |
| VERIFIED | REJECTED | Active administrator revokes verification and applies the operational handoff when trips exist. |
| VERIFIED | PENDING | Eligible owner changes canonical registration or passenger capacity. Reset verification atomically. |
| REJECTED | PENDING | Eligible owner makes a material correction and submits it for review. |

An eligible owner can also correct a PENDING submission, which stays PENDING. Canonically equivalent inputs cause no reset. Direct REJECTED → VERIFIED is prohibited. An ordinary active/inactive change alone leaves verification intact. The current capacity is a submitted or otherwise unverified value outside VERIFIED. Independent verification establishes the current permitted value, which can differ from the submission. An administrator must assess actual permitted seating and vehicle eligibility using the approved operating process. Fictional demo fixtures establish software behavior only.

To correct verified capacity, the administrator supplies a current revision and an explicit independently established capacity on a VERIFIED → VERIFIED write. Audit changed capacity and apply the future safety gate if the correction affects eligibility. An unchanged independently established count with no other effective change is a no-op. Keep assignment to PENDING on the owner correction path. When new evidence calls eligibility into question, an administrator can impose a hold while reviewing or revoke verification to REJECTED. A later eligible material owner correction can resubmit it as PENDING. A same-state request may accompany an independently valid hold change. The administrator PATCH rejects `active`.

### Administrative safety holds

MR4-D05 authorizes only an active administrator to impose or release a hold. Driver activation, owner edits and verification leave any hold in force. Release does not establish verified capacity or approve the driver. Vehicle eligibility requires current VERIFIED status, ordinary active status, correct ownership and no hold. See the [persisted representation](../database/DATA_DICTIONARY.md#v11-physical-contract) and [administrator PATCH](../api/API_CONTRACTS.md#mr-build-004-endpoint-reconciliation).

## Trip and demand release gate

MR4-D08 permits management in the trip-free increment. Before enabling ordinary trip or demand workflows, wire and verify the actual trip, booking, offer and segment integrations.

- Reject incompatible material owner changes and voluntary deactivation while the vehicle has affected obligations. Assess administrator capacity corrections under the same safety rules. A safety decrease or revocation that makes continued use unsafe must take effect and trigger the operator handoff.
- For suspension, verification revocation or a safety hold, lock the relevant profile or vehicle and affected trips in the [approved order](TRANSACTION_AND_LOCK_MATRIX.md#shared-order). Prevent new ineligible use, quote or offer acceptance and further boarding. Preserve confirmed reservations and recorded onboard parties until their explicit outcomes are applied.
- Permit authorized safe alighting or closure by an authenticated assigned driver under the handoff rules. Give an authorized administrator the reconciliation path if the driver loses access. Record reasoned cancellation or interruption, invalidate affected pending offers, release only unused allocations exactly once, and keep passenger outcomes visible.
- Standard trip scheduling, confirmation and start require an eligible approved driver and an active, VERIFIED, owned vehicle with no hold, plus applicable route, schedule, capacity, fare and busy-state checks. Demand group access and commitment additionally require available=true. Commitment still requires compatible eligible requests and atomic confirmed trip and offer creation. Ordinary availability changes do not revoke prior commitments.
- Defer the driver dashboard until active trip, upcoming trip and outstanding stop counts can be derived from genuine trip and booking data.

D keeps ordinary active changes on the owner path. Before trips are enabled, integrate the safety handoff with effective verification revocations and holds. Any future change to the administrator writable fields requires separate approval.

The [readiness checklist](IMPLEMENTATION_READINESS_CHECKLIST.md#mr-build-004-and-trip-release-gates) and [planned safety tests](../requirements/ACCEPTANCE_CRITERIA.md#mr-build-004-planned-acceptance) govern enablement.

## Trip and stops

| Operation | Allowed from | Preconditions and atomic result |
| --- | --- | --- |
| Create standard trip | New | Validate an approved driver, active verified owned vehicle without a hold, active route version, planned interval and draft fares. Reserve the planned interval, snapshot capacity and initialize segments. Set SCHEDULED / NOT_STARTED. |
| Confirm standard trip | SCHEDULED / NOT_STARTED | Revalidate driver and vehicle eligibility, route, interval, capacity and priced pairs. Set CONFIRMED / NOT_STARTED and freeze fares. |
| Commit demand trip | New | Apply the scheduling and confirmation checks plus driver availability, demand-group and request validation. Persist a CONFIRMED / NOT_STARTED trip with fares and offers together. |
| Start | CONFIRMED / NOT_STARTED | Recheck driver and vehicle eligibility, verified capacity against the snapshot and absence of another active trip for its driver or vehicle. Set IN_PROGRESS / AT_STOP at origin. Record arrival. Origin departure time is set by the departure action. |
| Arrive | IN_PROGRESS / BETWEEN_STOPS | Given the next route stop only, advance to its index and set AT_STOP. Record actual arrival. Parties due to alight remain onboard until drop-off. |
| Alight, board, add walk-in or mark no-show | IN_PROGRESS / AT_STOP | Apply the booking rules below. Resolve all required alighting before new boarding. |
| Depart | IN_PROGRESS / AT_STOP | Require a nonfinal stop and resolution of due alighting and all confirmed parties due to board here. Record departure and set BETWEEN_STOPS. Keep the departed stop index. |
| Complete | IN_PROGRESS / AT_STOP | Require final stop, zero recorded onboard seats, and no unresolved confirmed bookings. Set COMPLETED / FINISHED and record actual arrival. |
| Cancel | SCHEDULED or CONFIRMED | Assigned driver or admin supplies a reason. Set CANCELLED / FINISHED, cancel confirmed bookings, release their unused allocations, invalidate outstanding offers and expose the outcome. |
| Interrupt | IN_PROGRESS | Assigned driver or admin supplies a reason and applicable last known stop. Set INTERRUPTED / FINISHED. Interrupt boarded parties, cancel remaining confirmed bookings, invalidate outstanding offers and release unused suffixes. End tracking access and expose outcomes. Record observed stop facts only. |

Terminal states are final. A due alighting is a BOARDED booking whose reserved destination is the current stop. Record declared early alighting before boarding if riders choose to leave here. Driver availability controls admission to new demand; changing availability leaves existing commitments in place. Operator safety revocation follows the exception policy. Record each actual arrival/departure event once per trip, stop and action. A clearly repeated action can return its result without a second mutation. A stale or ambiguous action returns a transition conflict.

## Booking and release

| Action | State transition | Conditions and effect |
| --- | --- | --- |
| Reserve or accept a proposal | New → CONFIRMED | Confirmed pre-start trip or eligible active trip with a future boarding stop. Validate quote, segments and proposal restrictions. Reserve the entire party across [s,e) and consume one quote. |
| Board | CONFIRMED → BOARDED | At the reserved pickup stop after due alighting. Check onboard count including the whole party. Existing allocations remain. |
| Add walk-in | New → BOARDED | At the current nonfinal stop after due alighting. Check fare agreement, recorded onboard capacity and every requested segment. |
| Normal drop-off | BOARDED → DROPPED_OFF | At reserved destination. Record actual drop-off. Historical allocations remain. |
| Early drop-off | BOARDED → DROPPED_OFF | At a reached stop strictly after pickup and before destination. Record actual drop-off and release [currentStop,e) once. |
| Passenger cancellation | CONFIRMED → CANCELLED | Owner cancels before boarding and before departure from pickup. Release unused allocation and retain fare and reason. |
| No-show | CONFIRMED → NO_SHOW | At pickup, only at or after the actual pickup-stop arrival timestamp plus five minutes. Assigned driver confirms absence and releases unused allocation atomically. |
| Trip cancellation / interruption | CONFIRMED → CANCELLED; BOARDED → INTERRUPTED on interruption | Preserve history and fares. Apply trip reason and release unused segments only. Terminal bookings are untouched. |

For a booking [s,e), an unused release is [max(s, firstUnused), e), empty when the lower bound is at or beyond e. firstUnused is 0 before start, currentStop at a stop, and currentStop + 1 between stops because that segment has been entered. A release and its state change commit together. Identical semantic repeats are safe. Conflicting actions on a terminal booking are rejected.

Online reservation closes at the earlier of planned pickup and actual arrival at the requested stop. Under the trip lock, read the server clock after acquiring locks and require now < plannedPickup and an unreached boarding stop. Before actual arrival, a passed planned pickup closes reservations even if the vehicle is delayed; early arrival also closes reservations immediately. Existing reservations remain actionable at their current stop when operational eligibility permits. Eligible walk-ins can still board after alighting and both capacity checks.

Use planned pickup and a delay indicator for the public trip and availability view. Mark DELAYED if observed progress is behind plan or planned pickup elapsed while the stop remained unreached. Search returns eligible timed matches and omits closed online matches. Committed/active trip details and pair-specific availability still show the planned pickup, delay and explicit closure. Planned time is never a verified live ETA. P0 has no GPS-dependent estimate.

## Demand and quote states

| Entity | Lifecycle |
| --- | --- |
| Travel request | PENDING on creation; effective PROPOSED with an actionable offer; MATCHED on successful acceptance; CANCELLED by owner when unbooked; EXPIRED at now >= latestPickup; pickup matching windows use inclusive endpoints. With no actionable offers, an eligible unbooked request appears PENDING again. A historically matched request remains MATCHED and shows the linked booking outcome. A rider needing transport after cancellation submits a new request. |
| Candidate group | Derived advisory view. Commitment recomputes and validates membership. Groups carry no reservation or durable lifecycle under PD-05. |
| Proposal | PENDING → ACCEPTED, REJECTED, WITHDRAWN, EXPIRED or SUPERSEDED. Trip cancellation or interruption withdraws pending offers. For remaining stored PENDING offers, compute effective SUPERSEDED for a matched request, WITHDRAWN for a cancelled request or permanently ineligible trip/stop, then EXPIRED for elapsed offer/request expiry. Keep already accepted or otherwise terminal stored offers unchanged. |
| Fare quote | Issued for STANDARD or PROPOSAL use. Ordinary quotes expire at min(issuedAt + 5 minutes, plannedPickup). An offer and its quote share min(issuedAt + 15 minutes, plannedPickup, requestLatestPickup), using configured quote durations. Expiry is exclusive. A trip cancellation, actual stop arrival or other loss of booking eligibility invalidates use immediately even if the stored expiresAt is in the future. Consume only during successful booking creation. |
| Booking | Created CONFIRMED for valid online reservation on a committed trip or BOARDED for a walk-in. Demand states allocate no capacity independently. |

Read and write eligibility are synchronous. A full trip yields a capacity conflict at acceptance without changing the shared expiry or creating a hold. Use the archived actual stop event for the no-show grace period; duplicate arrivals leave that timestamp unchanged. An optional job can materialize effective expiration or supersession for operational reporting. See [ADR-003](../decisions/ADR-003-DEMAND-COMMITMENT.md) and the [lock matrix](TRANSACTION_AND_LOCK_MATRIX.md).
