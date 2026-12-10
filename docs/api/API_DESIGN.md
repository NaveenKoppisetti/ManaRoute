# API conventions

The [endpoint and DTO contracts](API_CONTRACTS.md) and [authorization matrix](AUTHORIZATION_MATRIX.md) define the approved P0 operation inventory. Use /api/v1, REST HTTPS JSON, bearer JWT, RFC 9457 application/problem+json, and typed Java and Angular DTOs. Emit INR decimal strings and ISO 8601 UTC timestamps. Display local time in Asia/Kolkata. Use the operation's specified method for domain transitions.

Pagination is zero-based with size 20 by default and a maximum of 100. A page includes items, page, size, totalElements and totalPages, with deterministic server ordering. Allow sort values only where specified. POST creation returns 201 with Location when a matching GET resource exists. Keyed successful replay returns 200 with a copy of the creation receipt. Use 400 for invalid input, 401 for authentication, 403 for forbidden operations, 404 for missing or concealed resources, 409 for state/conflict, 429 for throttling, 500 for unexpected and 503 for retryable dependency or lock failures.

Approved key scope covers the six commands identified in [API contracts](API_CONTRACTS.md). Use Idempotency-Key up to 100 printable characters and compare a canonical SHA-256 fingerprint scoped by actor and operation. Replay equal payloads under current authorization. Changed payloads conflict. See the [transaction matrix](../architecture/TRANSACTION_AND_LOCK_MATRIX.md) for atomic persistence and rollback.

## Identifier wire contract

Use DecimalId for persisted-resource identifiers anywhere in JSON, including nested DTOs. The canonical form is a string of ASCII digits matching ^[1-9][0-9]{0,18}$ with numerical value at most 9223372036854775807. Reject number tokens, leading zeroes, signs, whitespace, fractions and overflow before constructing a Java Long. Compare length and, for 19 digits, lexicographic value against the maximum before conversion. Validate resource IDs in paths and queries with the same syntax and range. demandGroupId is an opaque digest string, not a DecimalId. Booking references, codes and trace IDs retain their own formats.

OpenAPI 3.1 must use type string, that pattern, maxLength 19, a documented server-enforced range, and quoted examples everywhere DecimalId is used. Angular uses TypeScript string and preserves the exact value through route params, services, comparisons and JSON. PostgreSQL uses BIGINT and Java uses Long internally. Counts, indices, versions and page metadata remain numeric. For example, an ID of "9007199254740993" must round-trip unchanged and "9223372036854775808" must fail validation.

Produce OpenAPI 3.1 and an importable Postman collection during build. Restrict production Swagger. Keep tokens and credentials out of examples and exports. Postman exercises API flows and status contracts. Real PostgreSQL tests independently verify concurrency and rollback.

## MR-BUILD-004 revision precondition

MR4-D06 requires a persisted review revision checked against the current locked row on both administrator PATCH operations. The precondition detects intervening changes even when values return to the reviewed state.

The approved revision representation uses a JSON string with ASCII digits matching `^(0|[1-9][0-9]{0,18})$`, length at most 19 and numerical range `0..9223372036854775807`. Java uses a signed 64-bit value and PostgreSQL uses BIGINT. Angular keeps the exact string, including above JavaScript's safe-integer range. Compare length and lexicographic value against the maximum before parsing. This representation permits zero and is distinct from DecimalId. The initial token is `"0"`. The management contract uses `expectedRevision` as the administrator write precondition and `revision` in management responses.

Body `expectedRevision` uses the same typed forms and DTOs as the existing Angular and REST design. It needs no new CORS header or ETag mapping. HTTP `If-Match` is a viable standard conditional request, but would require ETag lifecycle rules, client header handling and targeted CORS changes. Prefer the body precondition for these two existing commands.

| Case | Result |
| --- | --- |
| Missing, null, malformed, numeric token, signed, negative, noncanonical or overflowing input | 400 `VALIDATION_FAILED`. Apply strict parsing before looking up a syntactically valid target. |
| Valid revision differs from current locked revision | 409 `STALE_ADMIN_REVIEW`. No mutation, revision increment or transition audit. Refresh the admin list and review current data before resubmitting. |
| Current revision and illegal state transition | 409 with the [applicable transition code](ERROR_CODES.md#mr-build-004-management-problems). |
| Current revision and a genuine no-op | 200 with the current DTO. Leave revision, update and approval timestamps, and transition audit intact. A different reason alone does not amend a prior event. |
| Current revision and an effective write | Change the resource and increment its revision once. The effective admin command appends its audit event in the same transaction. |
| Retry after an earlier successful effective mutation | The old revision is stale and returns 409, including when the intended values are already current. Use a fresh read to establish the result. No general idempotent replay is provided. |
| Current revision at `9223372036854775807` and an effective change | Fail closed before modifying the row, return sanitized 500 `INTERNAL_ERROR`, and alert the operator. Never wrap or reset a revision. A valid current-revision no-op can still return 200. |

All effective profile availability or approval changes and all effective vehicle material, verification, capacity, ordinary active or administrative hold changes advance that resource's own revision. This includes owner edits. New and upgraded rows begin at zero. Evaluate equality after normalization. The [administrator OpenAPI](admin-management.openapi.yaml) publishes the revision rules. The [identity contract](identity.openapi.yaml) preserves the existing registration DTOs.
