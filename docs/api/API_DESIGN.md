# API conventions

The [endpoint and DTO contracts](API_CONTRACTS.md) and [authorization matrix](AUTHORIZATION_MATRIX.md) are approved for P0 implementation. Use /api/v1, REST HTTPS JSON, bearer JWT, RFC 9457 application/problem+json, and typed Java and Angular DTOs. Emit INR decimal strings and ISO 8601 UTC timestamps. Display local time in Asia/Kolkata. Explicit POST operations govern domain transitions.

Pagination is zero-based with size 20 by default and a maximum of 100. A page includes items, page, size, totalElements and totalPages, with deterministic server ordering. Allow sort values only where specified. POST creation returns 201 with Location when a matching GET resource exists. Keyed successful replay returns 200 with a copy of the creation receipt. Use 400 for invalid input, 401 for authentication, 403 for forbidden operations, 404 for missing or concealed resources, 409 for state/conflict, 429 for throttling, 500 for unexpected and 503 for retryable dependency or lock failures.

Approved key scope covers the six commands identified in [API contracts](API_CONTRACTS.md). Use Idempotency-Key up to 100 printable characters and compare a canonical SHA-256 fingerprint scoped by actor and operation. Replay equal payloads under current authorization. Changed payloads conflict. See the [transaction matrix](../architecture/TRANSACTION_AND_LOCK_MATRIX.md) for atomic persistence and rollback.

## Identifier wire contract

Use DecimalId for persisted-resource identifiers anywhere in JSON, including nested DTOs. The canonical form is a string of ASCII digits matching ^[1-9][0-9]{0,18}$ with numerical value at most 9223372036854775807. Reject number tokens, leading zeroes, signs, whitespace, fractions and overflow before constructing a Java Long. Compare length and, for 19 digits, lexicographic value against the maximum before conversion. Validate resource IDs in paths and queries with the same syntax and range. demandGroupId is an opaque digest string, not a DecimalId. Booking references, codes and trace IDs retain their own formats.

OpenAPI 3.1 must use type string, that pattern, maxLength 19, a documented server-enforced range, and quoted examples everywhere DecimalId is used. Angular uses TypeScript string and preserves the exact value through route params, services, comparisons and JSON. PostgreSQL uses BIGINT and Java uses Long internally. Counts, indices, versions and page metadata remain numeric. For example, an ID of "9007199254740993" must round-trip unchanged and "9223372036854775808" must fail validation.

Produce OpenAPI 3.1 and an importable Postman collection during build. Restrict production Swagger. Keep tokens and credentials out of examples and exports. Postman exercises API flows and status contracts. Real PostgreSQL tests independently verify concurrency and rollback.
