# ADR-001 — Directional origin-to-destination fares

**Approved product policy · MR-PLAN-002 · MR-05 · 8 December 2026**

The developer personally observed both additive and separately priced journeys. This supports explicit directional origin-to-destination (OD) pricing. Actual corridor fares, frequency, and legal limits remain unverified.

## Approved policy

- Administrators manage source-labelled reference fares. Drivers define the fare per seat for each offered OD pair. Reference fares are informational benchmarks, including entries labelled verified. They carry no claim of a statutory limit.
- The server generates passenger quotes from trip fares. The passenger accepts an amount, and the booking preserves it in an immutable snapshot. Show the quote and full cost, the available reference and provenance, fare warnings, and an option to report an unfair fare. Passenger locality never enters pricing.
- Walk-ins agree to the fare before boarding. Payments occur outside ManaRoute. Segment rows manage capacity only.

## Approved technical contract (PD-01 and PD-02)

| Case | Approved behavior |
| --- | --- |
| Fare key and missing price | Use the exact boarding and dropping stops in the trip's route version. Require at least one priced pair before confirmation. An unpriced pair is unavailable in discovery, quotes, proposals, and walk-ins. Never synthesize a sum or fall back to the reference fare. |
| Fare revision | A scheduled draft can replace its complete fare list. Freeze trip fares at confirmation, including demand commitment. Correct a published fare through explicit cancellation and replacement with passenger-visible outcomes. Preserve historic quotes and bookings. |
| Reference versions | Store separate price and provenance versions keyed by route version and OD, with a source date and half-open UTC effective intervals. Select the applicable version at the planned pickup time when issuing a quote. Reject ambiguous overlap under the route family lock. Supersede or end-date applicability while preserving historic amount and source. |
| Quote acceptance | Bind the quote to passenger, trip, trip fare, purpose, exact OD, quantity, currency and expiry. A proposal-bound quote is accepted only through its proposal. Validate and consume once under lock. Bookings preserve the trip fare identity, quote identity where applicable, unit price, seat count, currency and total. Quotes preserve their benchmark and warning data as shown. |
| Walk-in agreement | Driver requests the party preview, shows the server-priced unit and full fare, obtains agreement, then submits the same trip fare ID, party size and fareAgreed=true. Revalidate the pair and recompute the total. Store the snapshot and driver/time attestation in the booking. The attestation records the driver's confirmation. |
| INR precision | Use BigDecimal and NUMERIC(12,2). Accept nonnegative decimal strings with at most two fractional digits. Emit amounts with two digits. Multiply by integer seats and reject overflow or amounts requiring rounding. |
| Normal quote validity | The configurable default is five minutes capped by planned pickup, with expiry at now >= expiresAt. Actual stop arrival, cancellation and other eligibility failures invalidate use immediately. It provides a short review window without a seat hold. Proposal quotes follow ADR-003. |
| Warning | The configurable default is 25% above a positive benchmark. Warn when quoted unit fare exceeds reference unit fare × (1 + threshold). This uncalibrated demo threshold leaves the fare eligible. If the reference is missing or zero, show that the percentage comparison is unavailable and keep a valid driver-priced booking eligible. The warning is informational and does not establish misconduct. |

Planned checks: T-FARE, T-BOOK and T-DEMAND in the [traceability matrix](../requirements/TRACEABILITY_MATRIX.md). See the [approved technical baseline](APPROVED_TECHNICAL_BASELINE.md).
