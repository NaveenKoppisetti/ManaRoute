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
