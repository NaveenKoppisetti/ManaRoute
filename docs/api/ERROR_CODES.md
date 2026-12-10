# Error contract

Return application/problem+json (RFC 9457). Required fields are type (stable problem URI), title, status, detail, instance, code and traceId. Use a redacted generic detail for authorization and unexpected failures. Validation problems may include errors[] with field and message. Capacity conflicts may include availableSeats for the relevant access scope. Throttling and retryable lock failures may include Retry-After when the server has a concrete retry delay. This catalog is the P0 contract.

| Status | Stable codes and semantics |
| --- | --- |
| 400 | VALIDATION_FAILED, INVALID_STOP_SEQUENCE, INVALID_TIME_WINDOW, IDEMPOTENCY_KEY_REQUIRED. Correct the request. VALIDATION_FAILED includes DecimalId syntax/range violations. |
| 401 | AUTH_REQUIRED, INVALID_CREDENTIALS, INVALID_TOKEN, TOKEN_EXPIRED. Use bearer challenge where applicable. Login errors avoid account enumeration. |
| 403 | ACCESS_DENIED, DRIVER_NOT_APPROVED, VEHICLE_NOT_VERIFIED. The operation requires additional privileges or eligibility. |
| 404 | RESOURCE_NOT_FOUND, FARE_NOT_AVAILABLE. Use RESOURCE_NOT_FOUND for concealed private resources; use FARE_NOT_AVAILABLE for an exact unpriced OD on a visible trip. Missing reference comparison returns 200 with referenceFare=null. |
| 409 | EMAIL_ALREADY_EXISTS, VEHICLE_ALREADY_EXISTS, ACTIVE_ROUTE_CONFLICT, REFERENCE_FARE_OVERLAP, INSUFFICIENT_CAPACITY, ONBOARD_CAPACITY_EXCEEDED, TRIP_NOT_BOOKABLE, INVALID_TRIP_TRANSITION, INVALID_BOOKING_TRANSITION, VEHICLE_SCHEDULE_CONFLICT, DRIVER_SCHEDULE_CONFLICT, QUOTE_EXPIRED, QUOTE_ALREADY_CONSUMED, QUOTE_CONTEXT_MISMATCH, BOARDING_STOP_PASSED (boarding stop already reached for a new online reservation), PROPOSAL_EXPIRED, PROPOSAL_NOT_ACTIONABLE, REQUEST_ALREADY_MATCHED, DEMAND_GROUP_STALE, IDEMPOTENCY_KEY_CONFLICT, UNRESOLVED_PASSENGERS_AT_STOP, NO_SHOW_GRACE_ACTIVE. Refresh context or resolve the conflict before retry, as applicable. |
| 429 | RATE_LIMIT_EXCEEDED. Back off. |
| 500 | INTERNAL_ERROR. Generic response. Preserve a safe trace ID. |
| 503 | TEMPORARILY_UNAVAILABLE, RETRYABLE_TRANSACTION. Roll back retryable lock timeouts and deadlocks. Retry the same operation and key for a keyed command. |

Use TRIP_NOT_BOOKABLE when the planned pickup cutoff has passed and the stop is not yet reached, or when trip state makes booking ineligible. Use the specific applicable domain problem for each conflict and test precedence for invalid ownership, invalid state and exact quote mismatches. Never return SQL, tokens, credentials, or stack traces.

## MR-BUILD-005-C catalog problems

| HTTP | Code | Condition |
| --- | --- | --- |
| 400 | `VALIDATION_FAILED` | Malformed input or DecimalId, nonmatching terminal IDs, invalid or insufficient estimates, invalid query, missing operator reason or an oversized body. |
| 400 | `INVALID_STOP_SEQUENCE` | Stop count, array order, repeated locations, offsets or supplied stop distances violate the ordered definition rules. |
| 403 | `ACCESS_DENIED` | Caller lacks the current ADMIN role for a mutation or an explicitly supplied `includeInactive` parameter. |
| 404 | `RESOURCE_NOT_FOUND` | Requested resource is absent or concealed, or a referenced stop location is absent. |
| 409 | `LOCATION_ALREADY_EXISTS` | Duplicate canonical location code, including inactive records. |
| 409 | `ACTIVE_ROUTE_CONFLICT` | Duplicate route family/version, active-family uniqueness violation or retirement of an inactive version. |
| 409 | `LOCATION_INACTIVE` | A referenced location is inactive under lock. |
| 409 | `LOCATION_GEOMETRY_CONFLICT` | An effective coordinate change targets a location referenced by any persisted route stop. |
| 503 | `RETRYABLE_TRANSACTION` / `TEMPORARILY_UNAVAILABLE` | Classified transaction contention or dependency unavailability after rollback. |
| 500 | `INTERNAL_ERROR` | Unexpected failure, including version-number exhaustion or an unrecognized database constraint rejection. |

Catalog endpoints retain the existing authentication and unsupported-media-type responses. PostgreSQL duplicate-key translation recognizes only the location-code, route-family/version and active-family constraints for catalog conflicts.

## MR-BUILD-004 management problems

Management uses the existing error codes for request syntax, authentication, authorization, ownership, duplicate registration and database failures. D implements the two transition conflicts and stale review conflict. The last two entries apply to future trip workflows.

| HTTP | Code | Condition and recovery |
| --- | --- | --- |
| 409 | `INVALID_DRIVER_APPROVAL_TRANSITION` | Valid current review revision with a disallowed approval transition. Choose a permitted action for the current state. |
| 409 | `INVALID_VEHICLE_VERIFICATION_TRANSITION` | Valid current review revision with a disallowed verification transition. For example, a rejected vehicle requires eligible resubmission before verification. |
| 409 | `STALE_ADMIN_REVIEW` | Locked revision differs from the valid supplied revision. Refresh and review the current resource. |
| 403 | `VEHICLE_ADMINISTRATIVELY_RESTRICTED` | Future operational request would use an assigned or authorized vehicle under a hold. Keep `VEHICLE_NOT_VERIFIED` for independent verification failure. A driver's ordinary activation changes the preference alone and never clears the hold. |
| 409 | `INCOMPATIBLE_TRIP_OBLIGATIONS` | Future voluntary vehicle edit or deactivation conflicts with current obligations. Reconcile those obligations first. A safety revocation uses the handoff path. Schedule conflict codes still apply to time overlap. |

Authenticate first and enforce the route role before parsing or resource details. Validate request syntax and decimal identifiers as 400 `VALIDATION_FAILED`. Resolve resource scope before checking target state, using indistinguishable 404 `RESOURCE_NOT_FOUND` for absent and foreign private resources. Then enforce actor eligibility and, for admin writes, compare the well-formed revision under lock before transition evaluation. Use 403 `DRIVER_NOT_APPROVED` for unapproved enable and 403 `ACCESS_DENIED` for other prohibited self actions. Recognized duplicate registration constraint failures return 409 `VEHICLE_ALREADY_EXISTS` after rollback with no owner details. Known deadlocks or lock failures return 503 `RETRYABLE_TRANSACTION`, recognized connectivity or transaction-start failures return 503 `TEMPORARILY_UNAVAILABLE`, and unexpected failures including exhausted revisions return 500 `INTERNAL_ERROR`. Classify audit storage failures after rollback using the same database rules. All problems remain sanitized and private.
