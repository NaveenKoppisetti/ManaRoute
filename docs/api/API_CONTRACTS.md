# API contracts — approved surface
All paths are relative to /api/v1. The [authorization matrix](AUTHORIZATION_MATRIX.md) defines endpoint-specific ownership and disclosure. Every row is P0 except the marked P1 block. This is the approved surface under ADR-001 through ADR-003 and PD-07: 65 P0 operations and nine deferred P1 operations. Machine-readable OpenAPI remains a build deliverable.

| Method | Path | Access | Success | Request / query | Response |
|---|---|---|---|---|---|
| POST | /auth/register/passenger | PUB | 201 | fullName,email,password,phone optional | UserResponse |
| POST | /auth/register/driver | PUB | 201 | fullName,email,password,phone optional,vehicle(registrationNumber,passengerCapacity) | DriverRegistrationResponse |
| POST | /auth/login | PUB | 200 | email,password | AuthResponse |
| GET | /users/me | AUTH | 200 | — | UserResponse |
| PATCH | /users/me | AUTH | 200 | fullName,phone | UserResponse |
| GET | /locations | PUB | 200 | search,page,size,includeInactive optional (admin only) | Page<LocationResponse> |
| GET | /locations/{id} | PUB | 200 | — | LocationResponse |
| POST | /admin/locations | A | 201 | locationCode,name,nameTelugu,district,locationType,latitude,longitude,demo | LocationResponse |
| PATCH | /admin/locations/{id} | A | 200 | name,nameTelugu,district,locationType,latitude,longitude,active,reason required for an effective active-state change | LocationResponse |
| GET | /routes | PUB | 200 | originId,destinationId optional as a pair,page,size,includeInactive optional (admin only) | Page<RouteResponse> |
| GET | /routes/{id} | PUB | 200 | — | RouteResponse |
| POST | /admin/routes | A | 201 | routeCode,routeName,routeType,estimatedDistanceKm,estimatedDurationMinutes,stops,demo | RouteResponse |
| POST | /admin/routes/{id}/versions | A | 201 | routeName,routeType,estimatedDistanceKm,estimatedDurationMinutes,stops,demo; atomically activate | RouteResponse |
| POST | /admin/routes/{id}/retire | A | 200 | reason | RouteResponse |
| GET | /drivers/me | D | 200 | — | DriverResponse |
| PATCH | /drivers/me/availability | D | 200 | available | DriverResponse |
| GET | /drivers/me/vehicles | D | 200 | — | VehicleResponse[] |
| POST | /drivers/me/vehicles | D | 201 | registrationNumber,passengerCapacity | VehicleResponse |
| PATCH | /drivers/me/vehicles/{id} | D | 200 | registrationNumber,passengerCapacity,active; material changes reset verification | VehicleResponse |
| GET | /drivers/me/dashboard | D | 200 | — | DriverDashboardResponse |
| POST | /trips | D | 201/200 | vehicleId,routeId,scheduledDeparture,estimatedArrival,fares; key header | TripResponse |
| GET | /trips/{id} | PUB | 200 | — | TripSummaryResponse |
| PUT | /trips/{id}/fares | D | 200 | fares; replace SCHEDULED draft | TripFareList |
| GET | /trips/{id}/fares | D | 200 | boardingStopId,droppingStopId,seatCount optional together for preview | TripFareList |
| GET | /trips/{id}/manifest | D | 200 | routeStopId optional, page,size | Page<ManifestEntry> |
| GET | /drivers/me/trips | D | 200 | status,page,size | Page<TripResponse> |
| POST | /trips/{id}/confirm | D | 200 | — | TripResponse |
| POST | /trips/{id}/start | D | 200 | — | TripResponse |
| POST | /trips/{id}/stops/arrive | D | 200 | routeStopId | TripResponse |
| POST | /trips/{id}/stops/depart | D | 200 | routeStopId | TripResponse |
| POST | /trips/{id}/complete | D | 200 | — | TripResponse |
| POST | /trips/{id}/cancel | D/A | 200 | reason | TripResponse |
| POST | /trips/{id}/interrupt | D/A | 200 | reason,lastKnownStopId optional | TripResponse |
| GET | /journeys/search | PUB | 200 | originId,destinationId,earliestPickup,latestPickup,seats,sort,page,size | Page<JourneySearchResult> |
| GET | /trips/{id}/availability | PUB | 200 | boardingStopId,droppingStopId | AvailabilityResponse |
| POST | /bookings | P | 201/200 | tripId,boardingStopId,droppingStopId,seatCount,fareQuoteId; key header | BookingResponse |
| GET | /bookings/me | P | 200 | status,page,size | Page<BookingResponse> |
| GET | /bookings/{id} | O/D/A | 200 | — | BookingResponse |
| POST | /bookings/{id}/cancel | O | 200 | reason | BookingResponse |
| POST | /bookings/walk-in | D | 201/200 | tripId,boardingStopId,droppingStopId,passengerCount,tripFareId,fareAgreed; key header | BookingResponse |
| POST | /bookings/{id}/board | D | 200 | routeStopId | BookingResponse |
| POST | /bookings/{id}/drop-off | D | 200 | routeStopId | BookingResponse |
| POST | /bookings/{id}/no-show | D | 200 | routeStopId,reason | BookingResponse |
| POST | /travel-requests | P | 201/200 | originId,destinationId,earliestPickup,latestPickup,passengerCount; key header | TravelRequestResponse |
| GET | /travel-requests/me | P | 200 | status,page,size | Page<TravelRequestResponse> |
| POST | /travel-requests/{id}/cancel | O | 200 | — | TravelRequestResponse |
| GET | /demand-groups | D | 200 | routeId,vehicleId,departureFrom,departureTo,page,size | Page<DemandGroupResponse> |
| POST | /demand-groups/{id}/proposals | D | 201/200 | routeId,vehicleId,departureFrom,departureTo,scheduledDeparture,estimatedArrival,fares; key header; explicit driver commitment | ProposalBatchResponse |
| GET | /travel-requests/{id}/proposals | O | 200 | page,size | Page<ProposalResponse> |
| POST | /proposals/{id}/accept | O | 201/200 | fareQuoteId; key header | ProposalAcceptanceResponse |
| POST | /proposals/{id}/reject | O | 200 | — | ProposalResponse |
| POST | /proposals/{id}/withdraw | D | 200 | reason | DriverProposalResponse |
| GET | /fares/reference | PUB | 200 | routeId,boardingStopId,droppingStopId,at optional | ReferenceFareLookupResponse |
| POST | /fare-quotes | P | 201 | tripId,boardingStopId,droppingStopId,seatCount | FareQuoteResponse |
| GET | /fare-quotes/{id} | O | 200 | — | FareQuoteResponse |
| GET | /admin/fares/reference | A | 200 | routeId optional,page,size | Page<ReferenceFareResponse> |
| POST | /admin/fares/reference | A | 201 | routeId,boardingStopId,droppingStopId,farePerSeat,source,sourceDate,verificationStatus,effectiveFrom,effectiveTo optional,supersedesId optional | ReferenceFareResponse |
| POST | /admin/fares/reference/{id}/retire | A | 200 | effectiveTo,reason | ReferenceFareResponse |
| GET | /admin/drivers | A | 200 | approvalStatus,page,size | Page<DriverResponse> |
| PATCH | /admin/drivers/{id}/approval | A | 200 | approvalStatus,reason,expectedRevision | DriverResponse |
| GET | /admin/vehicles | A | 200 | driverId optional,verificationStatus optional,page,size | Page<VehicleResponse> |
| PATCH | /admin/vehicles/{id}/verification | A | 200 | verificationStatus optional,verifiedPassengerCapacity conditional,administrativeHold optional,reason,expectedRevision | VehicleResponse |
| POST | /reports | P | 201 | bookingId,category,description | ReportResponse |
| GET | /reports | P/A | 200 | status,page,size | Page<ReportResponse> |
| PATCH | /admin/reports/{id} | A | 200 | status,resolutionNote | ReportResponse |

See the [MR-BUILD-004 reconciliation](#mr-build-004-endpoint-reconciliation) for the nine management operations, approved state requirements and management wire contracts. The table above remains the published P0 operation inventory.

### Deferred P1 operations

| Method | Path | Access | Success | Request / query | Response |
| --- | --- | --- | --- | --- | --- |
| PATCH | /trips/{id}/tracking-consent | D | 200 | enabled | TrackingConsentResponse |
| PUT | /trips/{id}/location | D | 200 | latitude,longitude,accuracyMeters,recordedAt | LocationUpdateResponse |
| GET | /trips/{id}/location | Participant | 200 | — | TrackingResponse |
| GET | /trips/{id}/eta | Participant | 200 | boardingStopId | EtaResponse |
| GET | /bus-schedules/search | PUB | 200 | originId,destinationId,travelDate,page,size | Page<BusScheduleResponse> |
| POST | /admin/bus-schedules | A | 201 | routeId,operatorName,serviceNumber,validity,operatingDays,source,verificationStatus,stops | BusScheduleResponse |
| GET | /admin/analytics/overview | A | 200 | from,to | AnalyticsResponse |
| GET | /admin/analytics/demand | A | 200 | from,to | DemandAnalyticsResponse |
| GET | /admin/analytics/utilization | A | 200 | from,to | UtilizationResponse |

## P0 response DTOs

All persisted resource identifiers, including nested IDs and list items, use the DecimalId string contract in [API conventions](API_DESIGN.md#identifier-wire-contract). These map to Java Long and PostgreSQL BIGINT. demandGroupId is an opaque digest. Counts, seat indices, route version numbers, sizes and page numbers remain numeric. Use ISO 8601 UTC timestamps, ISO dates for sourceDate, booleans for flags, and INR decimal strings with two fractional digits. Optional response fields are nullable where marked. Requested fields are required unless marked optional or PATCH. PATCH requires at least one writable field; absent fields are unchanged. Unknown write fields fail validation.

| DTO | Fields |
| --- | --- |
| UserResponse | userId, fullName, email, phone nullable, role, active. Self only, including registration responses. |
| AuthResponse | accessToken, tokenType Bearer, expiresInSeconds, userId, fullName, role. No-store. |
| DriverResponse / DriverRegistrationResponse | Driver: driverId, userId, approvalStatus, available, approvedAt nullable. Registration: user, driver, vehicle. |
| VehicleResponse | vehicleId, driverId, registrationNumber, passengerCapacity, verificationStatus, active. Assigned/admin DTO. |
| DriverDashboardResponse | driver, activeTrip nullable, upcomingTripCount, currentStopOutstandingCount. |
| LocationResponse / RouteResponse | Location has locationId, locationCode, name, nullable nameTelugu, district, locationType, nullable coordinates (latitude and longitude), active and demo. Route has routeId, routeCode, version, routeName, routeType, nullable estimatedDistanceKm and estimatedDurationMinutes, active, demo and ordered stops. Stop has routeStopId, locationId, name, sequence, nullable distanceFromOriginKm and travelOffsetMinutes. |
| TripSummaryResponse / TripResponse | Public summary: tripId, routeId, routeName, routeType, vehicleType, status, scheduledDeparture, estimatedArrival, pickupTiming PLANNED/DELAYED, demo. Assigned response additionally includes vehicleId, capacity, currentStopIndex nullable, stopPhase, actualDeparture/Arrival nullable and nullable reason. Public GET serves committed and in-progress trip information even when online booking has closed for a stop. Pair-specific pickup timing and closure are provided by availability. estimatedArrival is a planning value. |
| TripFareList | tripId and fares[] of tripFareId, boardingStopId, droppingStopId, farePerSeat, currency. Draft or committed status determines mutability. Optional preview contains tripFareId, seatCount, unit fare, total and currency for the requested OD. The preview creates no quote or hold and returns FARE_NOT_AVAILABLE for an unpriced pair. |
| JourneySearchResult | Public trip summary plus boardingStopId, droppingStopId, plannedPickup, plannedDropoff, onlineBookingOpen, availableSeats, estimatedFarePerSeat, estimatedTotalFare, nullable reference summary, and currency. Advisory only. |
| AvailabilityResponse | tripId, boardingStopId, droppingStopId, plannedPickup, pickupTiming PLANNED/DELAYED, onlineBookingOpen, nullable closureReason PLANNED_PICKUP_REACHED/STOP_REACHED/TRIP_INELIGIBLE, availableSeats, segmentCounts[] (index,freeSeats), eligible. onlineBookingOpen describes trip/time/stop eligibility independently of free capacity. A trip may be open but full. If a driver fare is missing, use FARE_NOT_AVAILABLE; missing reference price has no effect. No hold. Only expose public trip and capacity data. |
| BookingResponse | bookingId, bookingReference, tripId, bookingSource, boardingStopId, droppingStopId, actualDropoffStopId nullable, seatCount, farePerSeat, totalFare, currency, status, nullable outcomeReason. |
| ManifestEntry | bookingId, bookingReference, boardingStopId, droppingStopId, seatCount, bookingSource, status, nullable passenger display name for today's assigned operational trip. Excludes contact and reports. |
| ReferenceFareResponse / ReferenceFareLookupResponse | Reference: referenceFareId, routeId, boardingStopId, droppingStopId, farePerSeat, currency, source, sourceDate, verificationStatus, effectiveFrom, effectiveTo nullable. Lookup: referenceFare nullable. Default at is server now. |
| FareQuoteResponse | fareQuoteId, tripId, tripFareId, boardingStopId, droppingStopId, seatCount, quotedFarePerSeat, totalFare, currency, nullable reference snapshot, warning ABOVE_REFERENCE/NONE/UNAVAILABLE, purpose STANDARD/PROPOSAL, expiresAt, consumed. |
| TravelRequestResponse | requestId, origin and destination (locationId, name), earliestPickup, latestPickup, passengerCount, effective status, nullable linkedBooking with outcome. |
| DemandGroupResponse | demandGroupId (opaque digest), routeId, vehicleId, departureWindowStart/End, requestCount, totalPassengers, peakSegmentOccupancy, segmentDemand[] (segmentIndex, projectedSeats). Driver sees aggregates only. |
| ProposalResponse / DriverProposalResponse | Passenger: proposalId, requestId, trip summary, effective status, expiresAt, quote. Driver: proposalId, tripId, status, expiresAt, with no passenger or quote details. |
| ProposalBatchResponse / ProposalAcceptanceResponse | Batch: confirmed assigned trip, driver proposal summaries. Acceptance: proposalId, proposalStatus, requestId, requestStatus, booking and tripStatus. |
| ReportResponse | reportId, bookingId, category, description, status, createdAt, nullable resolutionNote and resolvedAt. Owner or admin only. |

## Validation and operation semantics

- Bound IDs, page and size as in [API conventions](API_DESIGN.md). Default deterministic order is createdAt DESC then ID DESC for temporal lists, and ID ASC for other lists. Demand groups order by departureWindowStart and group digest. Manifest orders by pickup sequence then booking ID. Journey search permits EARLIEST_PICKUP, LOWEST_FARE, FASTEST_JOURNEY and DIRECT_ROUTE with trip ID as tie-breaker. Empty lists return 200.
- Input limits: fullName 1–100, email <=254 normalized, phone optional <=32, password 8 characters minimum with a BCrypt maximum of 72 UTF-8 bytes, reason <=300, report description <=1,000 and registration <=32. Validate enums, ISO date/times, distinct ordered stops, positive party size, approved capacity and exact directional route membership. Trip fare input is a list of unique (boardingStopId, droppingStopId, farePerSeat) rows with at least one priced pair at confirmation. Reject totals outside NUMERIC(12,2). Require estimatedArrival at or after origin departure plus final stop offset to avoid underestimating the occupied scheduling interval.
- Route create includes routeCode. Version creation uses that family and allocates its next version. Route retirement preserves history. Reference writes may close a superseded version and add its replacement atomically, subject to effective-date and same-OD constraints.
- Search requires origin, destination, earliest/latest pickup and seats. Demand-group reads require a bounded departure range within the configurable 24-hour horizon and process at most the configured 200 eligible candidates in deterministic order. Commit uses that same range, route, vehicle and group digest plus scheduled departure/arrival and fare rows. Reject a commitment if any selected member is no longer eligible or has no priced pair. A stale digest requires a refresh. Return a confirmed trip on success.
- Require the named Idempotency-Key header wherever the table says key header. Proposal acceptance must present its bound fareQuoteId. A proposal and its associated quote expose the same exclusive expiresAt, computed as the earliest of issuance + 15 minutes, planned pickup and applicable request deadline. Ordinary quote default is issuance + five minutes capped by planned pickup. Both are invalid immediately at cancellation, stop arrival or other loss of booking eligibility. Recheck clock and eligibility under lock. Validate quote use and occupancy under that lock. Booking cancellation is a distinct action from unbooked travel request cancellation.
- On due-alighting or grace conflicts use the [state transitions](../architecture/DOMAIN_STATE_MACHINES.md) and [error catalog](ERROR_CODES.md). A walk-in submitting fareAgreed=false fails validation and consumes no capacity. An owner receiving a cancelled or interrupted booking can still view the outcome.

## MR-BUILD-004 endpoint reconciliation

MR-BUILD-004-C implements the five driver operations. MR-BUILD-004-D implements the four administrator operations. Paths are relative to `/api/v1`. All require a current active account with the stated role. State prerequisites follow the [actor and state permissions](AUTHORIZATION_MATRIX.md#mr-build-004-actor-and-state-permissions). Responses and problems carry the `no-store` cache directive. Common problems are 401 `AUTH_REQUIRED`, `INVALID_TOKEN` or `TOKEN_EXPIRED`, 403 `ACCESS_DENIED` for wrong role, 500 `INTERNAL_ERROR` and 503 `TEMPORARILY_UNAVAILABLE`. Mutations can return 503 `RETRYABLE_TRANSACTION`. Request syntax failures return 400 `VALIDATION_FAILED`. A scope or ID miss returns the same 404 `RESOURCE_NOT_FOUND` as a missing row. No operation in this matrix requires an idempotency key. [Driver management OpenAPI](driver-management.openapi.yaml)

The [decimal-string revision representation](API_DESIGN.md#mr-build-004-revision-precondition) is required for administrator writes. MR-BUILD-004-B leaves the published identity DTOs unchanged.

Supplied PATCH values are non-null. Omission leaves a writable field unchanged, subject to linked effects such as material reset. Driver and administrator management reject unsupported or unknown members, duplicate keys, trailing JSON and coerced scalar values. Boolean fields take JSON `true` or `false`. Enums use exact documented strings. Resource IDs are positive DecimalId strings. Capacities are positive JSON integers in the signed 32-bit range. Canonical registration is nonblank and at most 32 characters after V1 normalization. The 8192-byte JSON body limit applies to driver and administrator management writes.

Administrator PATCH reasons are required even for a no-op. Use nonblank text of at most 300 Unicode code points. Unpaired surrogates and U+0000 are invalid. An empty or duplicate filter and a parameter outside the documented query contract return 400.

| Method and path | Role, ownership and state | Request and presence | Success and specific problems | Transaction and audit |
| --- | --- | --- | --- | --- |
| GET `/drivers/me` | DRIVER, own profile, all approval states | No body or filters | 200 DriverResponse. 404 if no self profile resolves. | Driver read, no write lock or mutation audit. |
| PATCH `/drivers/me/availability` | DRIVER, own profile, APPROVED to enable. Every approval state may explicitly disable. | Required `available` boolean | 200 DriverResponse. 403 `DRIVER_NOT_APPROVED` for unapproved enable, 404 for missing self profile. | Driver owns profile lock, no admin audit. |
| GET `/drivers/me/vehicles` | DRIVER, owned vehicles, all approval states | No body, paging or sort | 200 VehicleResponse[] in ascending vehicle ID, including empty array. 404 if self profile is missing. | Vehicle read, owner scope, no write lock or mutation audit. |
| POST `/drivers/me/vehicles` | DRIVER, own profile, PENDING, APPROVED or REJECTED | Required `registrationNumber` string and `passengerCapacity` integer. Server sets owner, AUTO, PENDING, active and no hold. | 201 VehicleResponse. 403 `ACCESS_DENIED` for suspended onboarding, 404 missing self profile, 409 `VEHICLE_ALREADY_EXISTS` for canonical collision. No single-vehicle GET resource for a Location header. | Vehicle owns profile lock and insert, no admin audit. |
| PATCH `/drivers/me/vehicles/{id}` | DRIVER, owned vehicle. Suspended drivers may supply only `active=false`. | DecimalId path, at least one of `registrationNumber`, `passengerCapacity`, `active`. Genuine material changes reset verification. | 200 VehicleResponse. 403 `ACCESS_DENIED` for prohibited self action, 404 missing or foreign vehicle, 409 `VEHICLE_ALREADY_EXISTS`. Future 409 `INCOMPATIBLE_TRIP_OBLIGATIONS` for an incompatible voluntary change. | Vehicle owns profile then owner-scoped vehicle lock. Add trip locks before future enablement. No admin audit. |
| GET `/admin/drivers` | ADMIN, authorized queue | Required `approvalStatus`. Optional `page` and `size`. | 200 Page of DriverResponse including empty matches. | Driver read, no write lock or mutation audit. |
| PATCH `/admin/drivers/{id}/approval` | ADMIN, target driver profile, permitted approval transition or current-revision no-op | DecimalId path. Required `approvalStatus`, `reason`, `expectedRevision`. | 200 DriverResponse. 404 if absent. 409 `STALE_ADMIN_REVIEW` or `INVALID_DRIVER_APPROVAL_TRANSITION`. | Driver owns profile lock. Effective state, approval metadata, availability, revision and audit commit together. |
| GET `/admin/vehicles` | ADMIN, authorized queue | Optional `driverId` (driver profile DecimalId), `verificationStatus`, `page` and `size`. | 200 Page of VehicleResponse including empty matches. | Vehicle read, no write lock or mutation audit. |
| PATCH `/admin/vehicles/{id}/verification` | ADMIN, target vehicle, legal verification or independent hold updates | DecimalId path. Required `reason` and `expectedRevision`. At least one of `verificationStatus` or `administrativeHold`. Supply `verifiedPassengerCapacity` exactly when sending `verificationStatus=VERIFIED`. | 200 VehicleResponse. 404 if absent. 409 `STALE_ADMIN_REVIEW` or `INVALID_VEHICLE_VERIFICATION_TRANSITION`. | Vehicle owns profile then vehicle lock. Effective verification, capacity, hold, revision and audit commit together. Add affected trip locks when the future gate applies. |

For the admin vehicle PATCH, omission of `verificationStatus` leaves it unchanged and prohibits `verifiedPassengerCapacity`. An explicit VERIFIED request always needs an independently determined positive permitted capacity, even for a same-state review. PENDING → VERIFIED establishes verified capacity. VERIFIED → VERIFIED can correct the capacity. Owner material changes follow the [state machine](../architecture/DOMAIN_STATE_MACHINES.md#vehicle-verification-and-activation). `active` is owner-controlled and read-only on the administrator routes. Use the separate `administrativeHold` boolean to impose or release the safety restriction. A hold-only operation is valid. No normal flag change, material edit or verification implicitly clears it. Approval enums are PENDING, APPROVED, REJECTED and SUSPENDED. Vehicle verification enums are PENDING, VERIFIED and REJECTED.

Management response fields and types are as follows. All listed fields are present.

| Response | Fields and types |
| --- | --- |
| DriverResponse | `driverId`, `userId` as DecimalId strings, `approvalStatus` as an enum string, `available` as boolean, `approvedAt` as nullable ISO 8601 UTC date-time, `revision` as a decimal-string revision. |
| VehicleResponse | `vehicleId`, `driverId` as DecimalId strings, `registrationNumber` as string, `passengerCapacity` as integer, `verificationStatus` as enum string, `active` and `administrativeHold` as booleans, `revision` as a decimal-string revision. |
| Page | `items` as an array of the applicable response, `page`, `size`, `totalElements` and `totalPages` as numeric integers. Page and totals are nonnegative, and size is 1 through 100. |

Driver and vehicle admin queues use zero-based page indexing, page 0 when omitted, size 20 when omitted and maximum size 100. Validate representable page offsets before querying. Use ascending resource ID, with no client sort. Valid filters with no matches return 200 with empty items. The driver queue requires `approvalStatus`. The optional vehicle filters apply conjunctively and include held and inactive matches. The omitted page and explicit queue ordering resolve details left open by the general pagination and temporal-list conventions.

Public driver registration keeps its deployed [nested DTOs](identity.openapi.yaml) and payloads, including active PENDING vehicles and unavailable PENDING drivers. C uses management-specific DTOs for the extended shapes above. Rows created after V1.1 begin at revision zero, and new vehicles start without a hold. All five identity business operations retain their existing request and response contracts. [Driver management OpenAPI](driver-management.openapi.yaml) · [Administrator management OpenAPI](admin-management.openapi.yaml)

## MR-BUILD-005-C catalog contract

The four catalog GETs allow anonymous requests and validate any explicit bearer credentials. Lists default to active rows and ascending ID with page 0, size 20 and maximum size 100. Supplying `includeInactive` requires ADMIN for either boolean value. An administrator can read inactive details by ID. Other callers receive the same 404 for concealed and absent records. The location search is a literal case-insensitive substring of the code or name. Route origin and destination are an optional pair of distinct DecimalIds and must occur in strictly increasing order on the same version. Results include the entire version and its ordered stops, including referenced inactive locations. A syntactically valid unmatched pair yields an empty page. The catalog describes route definitions. Trip discovery has separate eligibility requirements.

Create and version requests use explicit route type and demo flags, optional nullable estimates, and 2–50 stops. A stop takes `locationId`, zero-based `sequence`, `travelOffsetMinutes` and optional nullable `distanceFromOriginKm`. Sequence values follow array order. Supplied distances cannot decrease across omitted or null values. If the last stop omits distance, any supplied estimate must still cover the last supplied stop distance. A duration estimate must cover the final offset. Use JSON numbers for coordinates and distances and decimal strings for all resource IDs.

Creation returns 201 with a relative `Location` detail URL. An existing family can be addressed by any retained version. The initial terminals stay fixed. A successor immediately replaces the previous active version and preserves both versions' identities. Retirement requires an operator reason and targets the exact active version. The API has no historical-version activation or deletion command.

Location creation starts active. PATCH omission preserves a field, and only `nameTelugu` and the coordinate pair may be cleared. Omit both coordinate members to retain coordinates, supply both as numbers to set them, or supply both as null to clear them. A partial pair or mixed numeric and null values returns `400 VALIDATION_FAILED`. Any route stop reference freezes effective coordinate changes, and metadata corrections and activity changes remain available. A location active-state change requires an operator reason. Deactivation leaves all existing definitions in place. A true no-op returns the current record without an audit event.

Catalog mutation bodies accept up to 32768 UTF-8 bytes. Raw codes are bounded at 1024 characters and canonical codes at 32. Display/search text is limited to 120 code points, operator reasons to 300, coordinate scale to six, and distance scale to three. Unknown fields, unsupported nulls, duplicate inputs, malformed JSON, excessive precision, unsupported query parameters and duplicate query parameters fail validation. [Catalog OpenAPI](route-catalog.openapi.yaml) · [Postman collection](../../tests/postman/MR-BUILD-005-C.postman_collection.json) · [Approved decisions](../decisions/MR-BUILD-005-ARCHITECTURE-ADDENDUM.md)

## Wire examples

Booking creation body (synthetic): {"tripId":"301","boardingStopId":"201","droppingStopId":"203","seatCount":2,"fareQuoteId":"701"}.

Booking response excerpt: {"bookingId":"9007199254740993","tripId":"301","seatCount":2,"totalFare":"50.00","currency":"INR","status":"CONFIRMED"}.

Nested offer response excerpt: {"proposalId":"801","requestId":"901","quote":{"fareQuoteId":"701","tripId":"301","seatCount":2,"quotedFarePerSeat":"25.00","expiresAt":"2026-12-20T00:45:00Z"},"expiresAt":"2026-12-20T00:45:00Z"}.

## P1 boundaries

P1 response schemas are deferred with their features. If enabled later, tracking returns latest authorized coordinates, recordedAt, freshness and consent state. ETA is approximate or unavailable. Bus responses carry source, verification and dates, with booking and live tracking disabled. See [authorization](AUTHORIZATION_MATRIX.md).

## Planned contract flow

Register → approve driver and vehicle → create directional route → schedule and confirm priced trip → search → quote → reserve → replay same key → start → board → depart → arrive → drop-off → walk-in → complete. Demand: submit → derive group → commit confirmed priced trip and offers → accept → operate. Test negative access, stale and expired inputs, conflicting keys, physical boarding, and real PostgreSQL contention. See [traceability](../requirements/TRACEABILITY_MATRIX.md).
