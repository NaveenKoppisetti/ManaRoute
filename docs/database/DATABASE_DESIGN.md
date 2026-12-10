# PostgreSQL design — approved logical specification

PostgreSQL 17, BIGINT identity, TIMESTAMPTZ/Instant UTC, NUMERIC(12,2)/BigDecimal, enum values with checks, Flyway and Hibernate validation. Use READ COMMITTED plus pessimistic locks. The [dictionary](DATA_DICTIONARY.md) defines 18 P0 tables and three deferred P1 tables. V1 and V1.1 implement `users`, `driver_profiles`, `vehicles` and `audit_logs`. V2 adds `locations`, `routes` and `route_stops`, bringing implementation and independent acceptance to seven domain tables. Flyway's history table is infrastructure metadata.

## Integrity and history

- Enforce normalized unique email and registration, a unique route version and stop order, one active version per route_code, one row per trip segment and per trip/OD fare, unique booking reference and quote consumption, and at most one active booking per travel request (CONFIRMED or BOARDED).
- Keep positive seat counts, valid ordered stops, nonnegative money, total equal to unit price times seats, and 0 <= occupied <= segment capacity. Verify segment count equals route stops minus one, and each segment uses the trip capacity snapshot. Capacity is the approved vehicle's verified permitted count, checked on trip commitment and start.
- Enforce route membership with composite route/stop foreign keys where represented, including reference_fares. Prefer composite FKs for equality already present in both records, such as trip_fares and quote/booking trip, fare identity, and vehicle ownership. Validate remaining linked context explicitly under the relevant trip and request locks: full quote OD, passenger, count, purpose and amount, proposal request/passenger/trip match, exact stop membership, and initial capacity snapshot. ONLINE requires an owner and quote; WALK_IN requires a fare and agreement attestation and carries neither passenger nor quote. Enforce immutable accepted fare fields in the write model and exercise them in migration/integration checks.
- Route version creation and activation lock referenced locations and the permanent first version row (route_code, version=1), assign the next version, and change the active version atomically. Create the first version and its stops together, and enforce unique (route_code, version) plus a partial unique index on active route_code. Lock the anchor before adding a new trip on that version. Retiring an active version prevents new trips and versions still preserve existing trip/booking history. Existing committed trips can continue on a retired version. A scheduled draft must still pass active-route validation before confirmation. A location material change that would rewrite trip history should use a new location record; metadata corrections are distinguished from geometry changes.
- Reference-fare effective intervals for a route version and ordered OD must have no ambiguous overlap. Serialize interval checks under the family lock and keep historical terms. See [ADR-001](../decisions/ADR-001-FARE-MANAGEMENT.md).
- Snapshot pricing on quotes and bookings. Trip fares freeze at confirmation. Segment counts represent reserved seat-segments plus historical usage, while recorded onboard occupancy derives from BOARDED bookings. No fare field belongs on a segment.

## Cross-record constraint and owner map

The following contract supplements individual PK, FK, UNIQUE, and CHECK specifications in the [data dictionary](DATA_DICTIONARY.md). Owners perform transactional checks whenever the invariant spans rows that do not share a declarative key.

| Invariant | Database constraint or transactional owner |
| --- | --- |
| Driver account and profile, approval role, vehicle ownership and permitted capacity | Unique profile user FK and vehicle-to-driver FK, with future composite FK trips(vehicle_id, driver_id) → vehicles(id, driver_id). Identity enforces account role. Driver and Vehicle enforce transitions and compare locked review revisions. Trip and Demand verify current eligibility, including administrative hold, schedule overlap, verified capacity and snapshot agreement under driver/vehicle/trip locks. |
| Route family and stop history | Unique routes(route_code, version), partial unique active family and unique stops(route_id, sequence) and (route_id, location_id). Route enforces retained version 1, active-location revalidation, ordered contiguous indices/offsets, and immutable used versions with atomic family activation. |
| Trip phase and segments | Trip predecessor checks and forward-only stop events, including exactly one arrival/departure for each trip/stop. Unique trip+segment and bounds checks. Trip creates all segments with matching trip snapshot; Booking/Trip serialize reservation, alighting, onboard sum, status, and exact-once release under trip lock. |
| Reference fare dates and OD | Composite route/stop FKs for both ends, ordered index and amount checks. Fare owns half-open, non-overlapping intervals and preservation of source and accepted snapshots under the route family lock. |
| Trip fare and quote | Unique trip+OD, composite FK for (trip_fare_id, trip_id) from quote and booking to the matching trip fare, positive quantity and exact INR arithmetic checks. Trip owns fare freezing and route-version membership; Fare validates exact OD, passenger, price, purpose and benchmark selection. |
| Booking and quote | Unique fare quote per booking and same-trip composite FK where quote is present. Source/required-field checks distinguish ONLINE from WALK_IN. Booking verifies currency, exact quote and fares, owner, count, eligibility, immutable amounts and agreement before the first boarding. |
| Request and proposal links | FKs for request passenger and locations, quote and trip; unique proposal trip+request and unique fare_quote_id, same-trip composite quote FK. Demand validates direction, normalized window, exact scope, quote purpose, equal expiry and eligibility under the applicable locks. |
| Effective acceptance and history | Partial unique active booking by travel_request_id. Demand locks the request, makes MATCHED terminal for historical acceptance, and changes request, proposal and booking together. Booking/Trip keep terminal history linked to the request, and owners submit a fresh request for another journey. |
| Report, admin and audit context | Report owner and booking FKs; Reporting verifies caller owns eligible booking. Identity/Admin enforce role and safe operator attribution; the domain owner audits allowed changes. Historical linked records are preserved. |
| Scope and atomicity of idempotency | Unique actor/operation/key. The command owner claims and completes the receipt in its domain transaction, and prevents committing an incomplete claim; generic resource_type/id metadata is validated against the command result. See the lock matrix. |

## Transactions and query shape

Follow the [transaction and lock matrix](../architecture/TRANSACTION_AND_LOCK_MATRIX.md). Under trip lock verify all [s,e) rows exist, compare requested quantity with the minimum free capacity, then update all affected rows or roll back. Release only the unused suffix specified by the [state machines](../architecture/DOMAIN_STATE_MACHINES.md). Schedule checking uses half-open intervals: existing start < new end and existing end > new start for scheduled, confirmed or active use. Also reject simultaneous actual active trips on either resource. Reads apply equivalent eligibility predicates with final checks on writes. Query route stops twice in directional order, join a priced OD, filter eligible trip and unpassed/open pickup stop, check pickup window, and aggregate min free seats. Demand does the inverse offset calculation and excludes ineligible requests. Expiry is enforced synchronously.

Start with unique indexes and access-path indexes for route/stop lookup, active schedule by driver and vehicle, bookings by trip/state and passenger/time, requests by route-compatible locations/time and owner, proposals by request and trip, effective reference fares, and audit/report order. Derive or add indexes from P0 query plans on representative synthetic data. Include stable ID tie-breakers. Optional GPS uses trip-keyed latest-only updates if enabled later.

## Flyway sequence and validation

MR4-D01 revises the migration order as follows. The P0 logical inventory stays at 18 tables.

| Version | Inventory |
| --- | --- |
| V1 | Identity and vehicles. Published SQL remains byte-for-byte intact. |
| V1.1 | Early audit foundation, explicit profile and vehicle revisions, and the independent administrative hold. [Physical contract](DATA_DICTIONARY.md#v11-physical-contract) |
| V2 | Locations, route versions and stops. [Physical contract](DATA_DICTIONARY.md#v2-physical-contract) |
| V3 | Trips, segments and events |
| V4 | Trip and reference fares and quotes |
| V5 | Travel requests and proposals |
| V6 | Bookings |
| V7 | Reports and shared idempotency records |

Later GPS and bus migrations remain optional. Create dependent FKs, constraints and minimum indexes with the migration that introduces each table. Each write needs its dependent migrations before enablement. Driver and vehicle administration requires V1.1 and transactional auditing. Trip and demand workflows require their full migration dependencies and the [MR4-D08 integration gate](../architecture/DOMAIN_STATE_MACHINES.md#trip-and-demand-release-gate). Validate fresh migration, upgrade from V1, restart, checksums and integrity constraints. Preserve applied versions.

The repository uses `classpath:db/migration` with Flyway's standard naming. Flyway 12.11.0 applied `V1_1__audit_foundation.sql` as version `1.1` after V1 on a fresh install and on an actual V1 upgrade. V1 retained checksum `-449873355` and repeated startup kept migration history intact. [V1.1 migration](../../backend/src/main/resources/db/migration/V1_1__audit_foundation.sql) · [MR-BUILD-004-B execution evidence](../../evidence/04-test/MR-BUILD-004-B.md)

V2 creates the three catalog tables without seed data or changes to V1 and V1.1. The database enforces row integrity and the catalog repositories supply the ordered location and permanent anchor locks. MR-BUILD-005-C adds complete-definition and active-location validation, immutable fixed-terminal versioning, and atomic activation, retirement and auditing. Catalog commands use the existing schema. [V2 approval](../decisions/MR-BUILD-005-ARCHITECTURE-ADDENDUM.md) · [Catalog transaction design](../architecture/TRANSACTION_AND_LOCK_MATRIX.md#catalog-transactions)

Keep synthetic fixtures in a demo profile, e.g. A→B→C→D offsets 0, 10, 20, 35 minutes, with a bypass A→D and reverse route as separate directions. Example fares A→B ₹15, B→C ₹15, A→C ₹25 are fictional. Exercise normal services for demo writes. Never seed production credentials or print private contact data. See [test coverage](../requirements/TRACEABILITY_MATRIX.md).
