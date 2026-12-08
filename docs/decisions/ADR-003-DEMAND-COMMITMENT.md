# ADR-003 — Demand-first matching with driver commitment

**Approved product policy · MR-PLAN-002 · MR-13 · 8 December 2026**

## Approved workflow

1. Passengers submit advance requests. ManaRoute identifies compatible demand and eligible drivers review estimated groups.
2. A driver chooses the vehicle, route, departure and directional OD fares, then commits to operating the trip.
3. The confirmed trip and proposals become available. A passenger can accept a valid proposal.
4. Acceptance revalidates fare and capacity and creates a confirmed booking atomically. The driver operates the committed trip.

Requests, candidates, quotes and proposals create no seat holds or conditional bookings. A SCHEDULED trip accepts no reservation. Driver commitment precedes booking. A committed trip may still be cancelled or interrupted, with an explicit passenger outcome.

## Approved technical contract (PD-02 and PD-05)

- Preserve deterministic greedy matching. Resolve direction, subtract boarding offset from pickup windows, discard windows without a future departure, then sort by normalized earliest departure, creation time and request ID. Add to the first group with a common departure window and enough projected capacity across every affected segment. Order route candidates by route-version ID when comparing multiple routes.
- Derive groups for the requested route version, vehicle and departure interval within the configurable 24-hour horizon measured from the server clock. Use up to the configured limit of 200 eligible requests in normalized-window, creation-time and ID order per operation. Identify a snapshot with an opaque digest of canonical query context, sorted member IDs and quantities, the fixed departure-window intersection and projected segment quantities. Use the supplied interval and normalized request bounds for the fixed intersection. Check for remaining future departures separately. Omit server time and any display-only trimming of the intersection from the digest, so a later commitment can match an unchanged candidate. GET is read-only. The commitment command supplies the same context, departure and fares. Recompute before writes and revalidate selected members under locks. Requests arriving after that read can join future candidate views without invalidating the chosen members. A stale group returns DEMAND_GROUP_STALE. A digest grants no privileges. Groups and memberships require no tables.
- Write the new CONFIRMED trip, its segment and fare rows, and individual offers atomically. Reject commitment if any selected member becomes ineligible or lacks a priced OD. At least one offer is required. Revalidate overlapping driver and vehicle intervals. Competing ordinary bookings or offers may consume seats before acceptance.
- Use the configurable 15-minute default. Proposal and quote share expiresAt = min(issuedAt + configured proposal quote TTL, plannedPickup, requestLatestPickup). Actual arrival, cancellation and other booking ineligibility invalidate the pair immediately. The longer window supports asynchronous responses. Ordinary quotes retain their separate configurable five-minute default.
- Lock the trip and travel request before acceptance. Recheck passenger ownership, request eligibility, trip and stop, proposal, exact quote and seats. Create a booking, consume the quote, accept the proposal, and mark the request MATCHED in one transaction. Guard one active booking per request with a row lock and partial uniqueness. Losing offers are immediately ineffective and appear SUPERSEDED. Materialize that state later under each offer's own trip lock if useful.
- Driver withdrawal affects unaccepted offers only. Rejection, withdrawal, expiry and unbooked request cancellation affect no seat counters. Withdrawal and expiry leave the committed trip in place. Only the trip exception workflow revokes its commitment. Cancel a matched passenger's reservation through booking cancellation, retaining the matched request with the linked booking outcome. A passenger can submit a new request.
- Expose request, offer, trip and booking outcomes together where relevant. Derive effective eligibility synchronously even when scheduled cleanup is asleep.

Planned checks: T-DEMAND, T-SCHED, T-BOOK and T-E2E in the [traceability matrix](../requirements/TRACEABILITY_MATRIX.md). See the [state machines](../architecture/DOMAIN_STATE_MACHINES.md) and the [approved technical baseline](APPROVED_TECHNICAL_BASELINE.md).
