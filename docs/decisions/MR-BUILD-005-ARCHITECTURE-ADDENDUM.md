# MR-BUILD-005 route catalog architecture

The developer's MR-BUILD-005-B brief approves MR5-D01, MR5-D02, and the additive V2 persistence implementation. The full brief is retained in the chat attachment. The starting revision was `19ca288c2c38ef98c2fad6957f2cc2ad0922a709`. PD-06 and PD-07 continue to govern the table and API inventories. [Approved baseline](APPROVED_TECHNICAL_BASELINE.md) · [V2 physical contract](../database/DATA_DICTIONARY.md#v2-physical-contract)

| Decision | Status | Contract |
| --- | --- | --- |
| MR5-D01 | APPROVED | Use the V2 field lengths, types, nullability and defaults in the physical contract. Trim surrounding ASCII whitespace, reject non-ASCII input, uppercase with locale-independent rules, and enforce `[A-Z0-9][A-Z0-9_-]{0,31}`. Store only canonical codes. Validate decimal scale before writes. Preserve display text. |
| MR5-D02 | APPROVED | A complete definition has two or more unique locations with zero-based contiguous sequences in supplied order, zero origin offset and strictly increasing subsequent offsets. Supplied origin distance is zero, supplied stop distances do not decrease, and supplied estimates cover the planning totals. Route type is explicit. V2 enforces row checks and declared keys. The future complete-definition command will own the cross-row checks. |
| MR5-D03 | APPROVED | Fixed directional family terminals and immutable definitions. Any retained version ID can address the family. Allocate the next version under the version-1 lock and atomically activate it. Retire only the addressed active version. An inactive target conflicts. A fully retired family can reopen with a successor. |
| MR5-D04 | APPROVED | Location metadata remains correctable. An effective coordinate change requires a location with no persisted stop reference, including historical references. Deactivation leaves existing route versions intact and excludes the location from new definitions. |
| MR5-D05 | APPROVED | Public reads default to active rows and expose demo flags. ADMIN can read inactive details and supply `includeInactive`. Location search is literal and case-insensitive. OD matching requires strictly ordered membership in one route version and supports intermediate locations. |
| MR5-D06 | APPROVED | Append typed catalog audit events in the owning command transaction for effective writes. Require operator reasons for retirement and effective location active-state changes. Attribute creation, version creation and metadata-only updates to typed server causes. |
| MR5-D07 | APPROVED | Bound raw codes to 1024, canonical codes to 32, display and search text to 120 code points, reasons to 300 code points, and route stops to 2–50. Coordinate and distance scales are 6 and 3. Limit catalog writes to 32768 bytes and preserve the 8192-byte identity limit. Use a five-second transaction-local lock timeout and the approved catalog problem codes. |

On 10 December 2026 the developer explicitly approved MR5-D03 through MR5-D07, including catalog validation limits and demo disclosure, and authorized MR-BUILD-005-C for the nine approved catalog operations.

V2 supplies explicit PostgreSQL row locks under an owning transaction. Lock the supplied existing locations by ascending ID before the family row `(route_code, version = 1)`. The anchor lookup also finds inactive version 1. The owning command retains the anchor, resolves missing rows, revalidates active locations, allocates the next version and writes the header, stops, activation and audit atomically. V2 uses no trigger to enforce these cross-row rules. [Lock matrix](../architecture/TRANSACTION_AND_LOCK_MATRIX.md#catalog-transactions) · [Build evidence](../../evidence/03-build/MR-BUILD-005-B.md)

## Persistence acceptance

The developer independently technically accepted MR-BUILD-005-B on 10 December 2026 after completing all eight verification stages. Acceptance covers the V2 persistence and lock primitives under MR5-D01 and MR5-D02. The increment remains unpublished. [Independent verification](../../evidence/04-test/MR-BUILD-005-B.md#independent-developer-acceptance)

## Catalog API implementation

MR-BUILD-005-C uses the same three migrations. The route service validates supplied estimates against the final offset and last supplied stop distance. This preserves the lower bound when the final stop distance is null or omitted. It uses one repeatable read snapshot for page metadata and complete versioned stops. HTTP inputs and conflict conditions are documented in the catalog contract. [Catalog API contract](../api/API_CONTRACTS.md#mr-build-005-c-catalog-contract) · [C execution evidence](../../evidence/04-test/MR-BUILD-005-C.md)

MR-BUILD-005-D independently accepted all nine catalog operations on 10 December 2026. The documentation reconciliation mirrors the implemented PATCH coordinate-pair rules and identifies the DecimalId upper bound as server-enforced. The approved business rules and runtime contract remain in force. Publication is pending. [Independent acceptance](../../evidence/05-review/MR-BUILD-005-D.md) · [Catalog OpenAPI](../api/route-catalog.openapi.yaml)
