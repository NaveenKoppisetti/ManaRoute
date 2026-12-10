# Data dictionary — approved logical schema

All rows use BIGINT identity PK unless specified. Operational timestamps use TIMESTAMPTZ, stored in UTC. Money uses NUMERIC(12,2) INR. A field is required unless marked optional or conditional. See [integrity and migrations](DATABASE_DESIGN.md) and the [state machines](../architecture/DOMAIN_STATE_MACHINES.md). PD-06 approves this logical inventory. Physical DDL and executable verification remain build deliverables.

| Table | Key fields and relationships |
| --- | --- |
| users | full_name varchar100, normalized unique email varchar254, password_hash varchar255, optional phone, role PASSENGER/DRIVER/ADMIN, is_active, timestamps |
| driver_profiles | unique user_id FK, approval_status PENDING/APPROVED/REJECTED/SUSPENDED, is_available, optional approver FK and approved_at, timestamps |
| vehicles | driver_id FK to profile, normalized unique registration_number, vehicle_type AUTO, positive passenger_capacity, verification_status PENDING/VERIFIED/REJECTED, is_active, timestamps |
| locations | unique location_code, name, optional name_telugu, district, location_type VILLAGE/TOWN/JUNCTION/BUS_STOP, optional coordinates, is_active, is_demo, created_at |
| routes | unique route_code+version, permanent version 1 lock anchor, one active version per route_code, route_name, route_type DIRECT/VIA_VILLAGES, optional planned distance/duration, is_active, is_demo, created_at |
| route_stops | route_id and location_id FKs, stop_sequence, optional distance_from_origin_km, travel_offset_minutes; unique route+sequence and route+location |
| trips | driver_id, vehicle_id, route_id FKs, scheduled_departure, estimated_arrival, optional actual_departure/arrival, verified capacity snapshot, optional current_stop_index, stop_phase, status, optional cancellation/interruption reason, is_demo, timestamps; tracking_consent P1 |
| trip_segments | trip_id FK, unique segment_index per trip, capacity, occupied_seats; check 0 <= occupied_seats <= capacity |
| trip_events | trip_id FK, optional actor_user_id FK, event_type, optional stop_index, unique trip+stop+action for arrival/departure, safe event_data JSONB, created_at |
| reference_fares | route_id and boarding/dropping_index identify stops through composite FKs; fare_per_seat, INR, source, source_date, verification_status REPORTED/VERIFIED/DEMO, effective_from, optional effective_to, created_by FK, created_at |
| trip_fares | trip_id FK, boarding/dropping_index, fare_per_seat, INR, created_at; unique trip+ordered OD pair; replaceable on draft only and immutable after confirmation |
| fare_quotes | trip_id, passenger_id, trip_fare_id FKs; optional reference_fare_id FK; OD indices, seat_count, unit fare, total, INR, comparison snapshot including optional reference unit and provenance, warning state, purpose STANDARD/PROPOSAL, expires_at, optional consumed_at, created_at |
| travel_requests | passenger_id, origin_id, destination_id FKs; earliest/latest_pickup, passenger_count, status PENDING/PROPOSED/MATCHED/CANCELLED/EXPIRED, timestamps; effective offer eligibility derived from linked offers |
| trip_proposals | travel_request_id, trip_id and unique fare_quote_id FKs; status PENDING/ACCEPTED/REJECTED/EXPIRED/WITHDRAWN/SUPERSEDED, expires_at, timestamps; unique trip+request for one offer per committed trip and passenger request |
| bookings | unique booking_reference, trip_id and trip_fare_id FKs; optional passenger_id, travel_request_id and unique fare_quote_id FKs by source; source ONLINE/WALK_IN, OD indices, optional actual_dropoff_index, seat_count, immutable unit fare/total/INR, status, created_by FK, optional agreement/board/drop/cancellation timestamps and reason, timestamps |
| reports | reported_by, booking_id FKs, category FARE_OVERCHARGE/ROUTE_DEVIATION/OVERCROWDING/DRIVER_BEHAVIOR/OTHER, description, status OPEN/UNDER_REVIEW/RESOLVED/DISMISSED, optional resolver FK/note/time, created_at |
| audit_logs | optional actor_user_id FK, action, entity_type, entity_id, safe metadata JSONB, created_at. MR4-D01 places this table in V1.1. |
| idempotency_records | user_id FK, operation, idempotency_key, request_fingerprint, resource_type/id and bounded creation receipt, nullable only during an uncommitted claim; created_at; unique user+operation+key. Command owner completes the receipt before commit |
| vehicle_locations (P1) | unique trip_id FK, latitude, longitude, accuracy_meters, recorded_at, received_at |
| bus_schedules (P1) | route_id FK, operator_name, service_number, valid_from/until DATE, operating_days mask 1–127, information_source, verification_status, last_verified_at, is_active |
| bus_schedule_stops (P1) | bus_schedule_id, route_stop_id FKs, unique pair, arrival/departure TIME and nonnegative day_offset |

**Inventory:** 18 P0 tables and three deferred P1 tables. Add trip_fares and derive candidate groups without demand_groups or demand_group_members under PD-05. Store idempotency only in idempotency_records. Segment rows carry capacity alone.

**Enums:** Trip status SCHEDULED/CONFIRMED/IN_PROGRESS/COMPLETED/CANCELLED/INTERRUPTED, phase NOT_STARTED/AT_STOP/BETWEEN_STOPS/FINISHED. Booking status CONFIRMED/BOARDED/DROPPED_OFF/CANCELLED/NO_SHOW/INTERRUPTED. Use status and source checks in physical DDL.

## V1.1 physical contract

MR-BUILD-004-B implements this approved contract for early audit, revisions and administrative hold persistence. The [architecture addendum](../decisions/MR-BUILD-004-ARCHITECTURE-ADDENDUM.md#mr-build-004-b-engineering-approval) records the engineering approval.

| Table and columns | Type, nullability and integrity |
| --- | --- |
| `driver_profiles.revision`, `vehicles.revision` | `BIGINT NOT NULL DEFAULT 0` with a nonnegative CHECK on each table. Existing V1 rows start at zero. The owning service increments once per effective change under lock and refuses overflow. An ordinary CHECK constrains the value range, while the service enforces monotonic changes. |
| `vehicles.has_administrative_hold` | `BOOLEAN NOT NULL DEFAULT false`. Existing V1 vehicles start without a hold. Preserve `is_active` separately. Current hold actor and time can be recovered from audited changes, so this design needs no additional actor/time columns. |
| `audit_logs.id` | `BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY`. |
| `audit_logs.actor_user_id` | Nullable `BIGINT` FK to `users(id)` with `ON DELETE RESTRICT`. Administrator HTTP mutations require a current active administrator principal. Nullability permits separately approved system or operator commands. |
| `audit_logs.action`, `audit_logs.entity_type` | `VARCHAR(64) NOT NULL` each, with nonblank CHECKs. Use stable server-selected identifiers. The service owns the action and target-type allowlists. |
| `audit_logs.entity_id` | `BIGINT NOT NULL` with a positive CHECK. The pair `(entity_type, entity_id)` addresses different target tables. The mutating owner verifies that pair in its transaction. |
| `audit_logs.metadata` | `JSONB NOT NULL` with a CHECK requiring a JSON object. Each typed event builds its approved metadata. Driver and vehicle administration uses relevant state, revision, capacity, approval and hold fields with a nonblank operator reason of at most 300 characters. Exclude raw requests and unnecessary personal data, including full registration numbers from standard audit snapshots. |
| `audit_logs.created_at` | `TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp()`. Server-generated at insertion and rendered in UTC. |

The `idx_audit_logs_target_history` index covers `(entity_type, entity_id, created_at DESC, id DESC)`. The `idx_audit_logs_actor_history` index covers `(actor_user_id, created_at DESC, id DESC) WHERE actor_user_id IS NOT NULL` for actor history and reverse FK checks. Insertion timestamps and identity values support a stable read order without implying transaction commit order. The target resource and audit insert share one transaction. The application persistence path inserts only. Review production grants for append-only access and retention separately. Database-level immutability against privileged access requires separate enforcement and verification.

For `DRIVER_APPROVAL_CHANGED` events targeting `DRIVER_PROFILE`, snapshots record approval status, availability, approval actor/time and revision. For `VEHICLE_ADMINISTRATION_CHANGED` events targeting `VEHICLE`, snapshots record verification status, capacity, ordinary active status, hold and revision. IDs and revisions in the snapshots are decimal strings. One event can describe multiple changed fields from the same command. The future owning service resolves and authorizes the actor and target.

Catalog actions are `LOCATION_CREATED`, `LOCATION_UPDATED`, `ROUTE_CREATED`, `ROUTE_VERSION_CREATED` and `ROUTE_RETIRED`, with `LOCATION` or `ROUTE` targets. Typed snapshots use `before` and `after` and decimal-string IDs. Version creation captures the prior active definition when present and the new active definition with its ordered stops. `reasonSource` identifies `OPERATOR` with a bounded `reason` for retirement or an active-state change, or `SERVER` with a typed `cause` for other effective catalog writes. Creation or reopening can have a null `before` snapshot.

## V2 physical contract

Each table has an `id BIGINT GENERATED ALWAYS AS IDENTITY` primary key. Other fields are required unless marked nullable. Columns have no default unless specified. Map timestamps to Java `Instant` in UTC and use `BigDecimal` for distance and coordinates. [Approved decisions](../decisions/MR-BUILD-005-ARCHITECTURE-ADDENDUM.md) · [Migration](../../backend/src/main/resources/db/migration/V2__route_catalog_and_versioning.sql)

| Table | Physical columns besides `id` | Database integrity |
| --- | --- | --- |
| `locations` | `location_code VARCHAR(32)`, `name VARCHAR(120)`, nullable `name_telugu VARCHAR(120)`, `district VARCHAR(120)`, `location_type VARCHAR(16)`, nullable `latitude NUMERIC(8,6)` and `longitude NUMERIC(9,6)`, `is_active BOOLEAN DEFAULT true`, `is_demo BOOLEAN DEFAULT false`, `created_at TIMESTAMPTZ DEFAULT clock_timestamp()` | Globally unique canonical code. Nonblank names and district when supplied. Type is VILLAGE, TOWN, JUNCTION or BUS_STOP. Coordinates must be both present or both absent and within inclusive ±90 and ±180 respectively. |
| `routes` | `route_code VARCHAR(32)`, `version INTEGER`, `route_name VARCHAR(120)`, `route_type VARCHAR(16)`, nullable `estimated_distance_km NUMERIC(9,3)` and `estimated_duration_minutes INTEGER`, `is_active BOOLEAN`, `is_demo BOOLEAN DEFAULT false`, `created_at TIMESTAMPTZ DEFAULT clock_timestamp()` | Unique canonical family code and version pair. The partial unique `idx_routes_active_family` index allows zero or one active version. Version ≥ 1, name nonblank, type DIRECT or VIA_VILLAGES. Supplied distance is positive and finite. Supplied duration is positive. |
| `route_stops` | `route_id BIGINT`, `location_id BIGINT`, `stop_sequence INTEGER`, nullable `distance_from_origin_km NUMERIC(9,3)`, `travel_offset_minutes INTEGER` | FKs to the exact route version and location restrict deletion and use default noncascading updates. Unique `(route_id, stop_sequence)` and `(route_id, location_id)`. Sequence and offset are nonnegative. Sequence zero requires zero offset and zero distance if supplied. Supplied distance is finite and nonnegative. The `idx_route_stops_location_route` index supports reverse lookup. |

Java construction trims only surrounding ASCII whitespace and uppercases ASCII codes with `Locale.ROOT`. PostgreSQL checks the stored canonical syntax with the C collation. Java rejects coordinate scales above six and distance scales above three before binding. Raw PostgreSQL input may be rounded by the numeric typmod before a check evaluates it. The row checks enforce the bounds and finiteness of stored values.

The route command verifies the full stop array, including 2–50 stops, sequence order and contiguity, strictly increasing offsets, nondecreasing supplied distances and sufficient supplied estimates. It retains the version-1 anchor and owns location-activity revalidation and atomic version changes. The location command excludes coordinate edits after any stop has referenced the location and allows metadata corrections. [Owning transactions](../architecture/TRANSACTION_AND_LOCK_MATRIX.md#catalog-transactions)
