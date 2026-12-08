# Domain state machines

**Approved P0 contract.** See ADR-001 through ADR-003 and [PD-02 through PD-06](../decisions/APPROVED_TECHNICAL_BASELINE.md).

## Trip and stops

| Operation | Allowed from | Preconditions and atomic result |
| --- | --- | --- |
| Create standard trip | New | Validate approved driver, verified owned vehicle, active route version, planned interval and draft fares. Reserve the planned interval, snapshot capacity and initialize segments. Set SCHEDULED / NOT_STARTED. |
| Confirm standard trip | SCHEDULED / NOT_STARTED | Revalidate driver, vehicle, route, interval, capacity and priced pairs. Set CONFIRMED / NOT_STARTED and freeze fares. |
| Commit demand trip | New | Apply the scheduling and confirmation checks plus demand-group and request validation. Persist a CONFIRMED / NOT_STARTED trip with fares and offers together. |
| Start | CONFIRMED / NOT_STARTED | Recheck approval and verified capacity against the snapshot and absence of another active trip for its driver or vehicle. Set IN_PROGRESS / AT_STOP at origin. Record arrival. Origin departure time is set by the departure action. |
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
