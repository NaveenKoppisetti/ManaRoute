# Low-level design — approved baseline

Use typed DTO records, explicit mappers, enum states, BigDecimal, Instant and an injected Clock. Derive every actor from the principal. Use one Spring transaction per mutating use case. The [transaction and lock matrix](TRANSACTION_AND_LOCK_MATRIX.md) assigns the owner, dependencies and acquisition order. The [state machines](DOMAIN_STATE_MACHINES.md) define the detailed transition and release contract.

## Service ownership

| Feature | Commands and reads |
| --- | --- |
| Identity, driver and vehicle | Register passenger or pending driver/vehicle, login, self profile and availability, independently verify/approve, suspend with a safe trip handoff. |
| Route and location | Manage locations; resolve ordered stops; activate/retire immutable route versions atomically. |
| Trip | Schedule, configure draft fares, confirm/start, arrive/depart, complete/cancel/interrupt; read assigned manifest. |
| Booking | Validate and reserve online, add a boarded walk-in, board/drop/no-show/cancel. Shared transition and allocation logic runs within the owning command's transaction. |
| Demand | Submit/cancel unbooked requests, derive compatible group reads, commit confirmed trip and individual priced offers, accept/reject/withdraw and expire offers. |
| Fare | Lookup dated reference benchmarks, manage their effective periods, issue server quotes and verify purpose and exact OD, trip, passenger and quantity. |
| Discovery | Read approved directional routes and offer priced trips with eligible pickup and segment availability. Read-only. |
| Admin | Call owning domain services for verification, catalog, reference fare and private report operations; audit writes. |

## Capacity and physical occupancy

For indices s < e, free seats are the minimum of capacity minus occupied seats over [s,e). Validate that all e-s segments exist and fit before reserving. For capacity 3 and occupancy [2,3,1], A→D has 0 free, while C→D has 2. Cancellation and early drop-off release the unused suffix once; normal drop-off preserves history. At a stop, resolve required alighting before new boarding and check the entire party against recorded onboard seats under the trip lock. Walk-ins must also pass all segment checks and agree to the fare before boarding. See [ADR-002](../decisions/ADR-002-CAPACITY-MANAGEMENT.md).

## Discovery and pricing

Compute planned pickup and drop-off with directional travel offsets. Require an eligible committed/active trip and priced OD, unpassed eligible boarding stop and advisory segment availability. For delayed trips use the earlier-of-planned-pickup-or-actual-arrival reservation cutoff. Label planned times, delay and closed reservations on trip/availability views. P0 has no live ETA. Sort with a stable ID tie-breaker. The server issues an exact directional OD quote and immutable accepted snapshot. Reference prices are benchmarks and can be unavailable. See [ADR-001](../decisions/ADR-001-FARE-MANAGEMENT.md) and [API contracts](../api/API_CONTRACTS.md).

## Demand

Sort normalized pickup windows by earliest normalized departure, creation time and request ID. Greedily fit compatible requests into the first group whose window and projected capacity allow them. For A at 06:00–06:20 offset 0, B at 06:15–06:30 offset 10, and C at 06:25–06:45 offset 20, the common origin departure range is 06:05–06:20. Worst case O(m²k + m log m) per candidate set for m requests and k segments. Use the configurable 24-hour horizon and 200 eligible candidate limit. Driver commitment produces a confirmed trip and offers atomically. Offers and quotes reserve no capacity. Acceptance rechecks all conditions under lock and books atomically. Expiry remains synchronous even when hosting sleeps. See [ADR-003](../decisions/ADR-003-DEMAND-COMMITMENT.md).

## Deferred GPS and tests

P1 GPS requires foreground consent, authorized participants, a latest-only sample, monotonic recorded time, explicit freshness and ETA suppression when unreliable. Browser background tracking, maps and bus data need separate approval and verification.

Use JUnit for algorithms/states, MockMvc for contracts and access, PostgreSQL Testcontainers for locks and transactions, and Playwright for workflows. See the [test matrix](../requirements/TRACEABILITY_MATRIX.md). No application test implementation or execution is claimed.
