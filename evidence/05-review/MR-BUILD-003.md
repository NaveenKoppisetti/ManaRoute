# MR-BUILD-003 — Review evidence

**Original review 8 December 2026 · Independent developer acceptance recorded 9 December 2026**

| Finding | Disposition |
| --- | --- |
| Numeric JWT subject coercion | The first full test run caught a case where Nimbus coerced a JSON number claim to text. The JWT processor now checks original claim types before allowing Nimbus to convert dates and Spring Security to validate verified claims. Tests reject numeric, signed, whitespace-padded, zero and overflowing IDs. |
| Unsupported preflight routing | The first run caught a 200 without CORS headers for a preflight outside the identity route set. Unsupported OPTIONS preflights now return a sanitized 403. Tests cover allowed headers and methods, an unapproved origin and an unimplemented route. |
| Account lookup failure | The authentication filter's default service-exception handler can rethrow an infrastructure error. An OAuth2 authentication error now carries an internal lookup-failed classification and the entry point returns 503 TEMPORARILY_UNAVAILABLE. The HTTP regression test injects a repository failure, then checks for a sanitized problem without rejected or internal values. |
| Rollback and uniqueness | Duplicate email and vehicle constraints are translated by name after rollback. PostgreSQL integration tests verified one winner under concurrency and complete rollback after a vehicle conflict. JDBC server detail suppression remains enabled. |
| Auth disclosure and scope | Request and login response DTO string forms omit secret-bearing fields. Problem responses and bearer challenges omit rejected inputs. A protected request uses the current account and authorities. Tests cover deactivation, role changes, absent account, self-only access, no-store and absence of session cookies. |
| First-admin audit storage | Bootstrap logs credential-free creation after commit. V7 owns `audit_logs`, so durable recording remains open. Request developer approval to add a bootstrap audit insert in the provisioning transaction once V7 is present. For any earlier production bootstrap, separately approve an operator attestation carrying its actual recording date. |
| Throttling and production controls | Rate state is local to one process and clears on restart. Shared connection addresses share an IP bucket. No forwarding headers are trusted. Live origin, issuer, secrets custody and proxy settings still require deployment review. |

Review included the working-tree diff, approved API DTOs, PostgreSQL lock order and conflict boundaries, runtime key validation, credential disclosure paths and the packaged JAR contents. The reviewed scope covers the starting portion of MR-09, MR-16, MR-17, MR-18 and MR-19. Driver/vehicle approval, resource-specific authorization and audit/release evidence remain open. The identity Postman collection parsed and its routes were cross-checked against OpenAPI. Execution used the packaged JAR smoke harness and automated tests. See the [audit tracker](../../docs/decisions/AUDIT_RESOLUTION_TRACKER.md) and [test evidence](../04-test/MR-BUILD-003.md).

## Independent review corrections

| Finding | Disposition |
| --- | --- |
| RV-018 | The verifier enforces a positive JWT lifetime of at most 1800 seconds and checks timestamp shape and conversion bounds. Regression coverage includes the exact limit, overflowing timestamps, invalid expiration order and not-before handling. |
| RV-029 | MVC problems explicitly set no-store. Security response writers retain no-store, and authenticated profile responses retain Spring Security cache protection. HTTP assertions cover successful profile reads and writes, invalid bodies and credentials, invalid bearer, throttling and availability problems. |
| RV-032 | Recognized connectivity and transaction-start failures return a sanitized 503 TEMPORARILY_UNAVAILABLE. Recognized lock, deadlock and serialization failures retain 503 RETRYABLE_TRANSACTION. Unclassified persistence failures use a generic 500, and existing named conflicts retain 409. |
| RV-035 | A deterministic test advances, regresses and advances the clock across two quotas, proving neither expires prematurely. The existing limiter remains in use. |

### Documented operating requirements and limitations

| Finding | Requirement or limitation |
| --- | --- |
| RV-014 | BCrypt hashing extends the registration transaction. |
| RV-015 | Optional phone input currently permits blank strings. |
| RV-019 | Every new protected operation requires a corresponding bearer matcher and authorization rule. |
| RV-020 | Key length and byte diversity cannot prove randomness. Generate keys with a cryptographically secure random source. |
| RV-021 | Production hosts require reliable clock synchronization for zero-skew JWT validation. |
| RV-022 | Production CORS requires the prod profile and an explicit, approved HTTPS origin allowlist. |
| RV-023 | A saturated limiter bucket can temporarily deny new legitimate identifiers. |
| RV-024 | SHA-256 email digests are pseudonymous identifiers. |
| RV-025 | Throttling is instance-local and resets on process restart. |
| RV-026 | First-admin bootstrap holds the exclusive users table lock during hashing. |
| RV-027 | Durable first-administrator auditing awaits V7 and developer approval. |
| RV-028 | Repeating bootstrap preserves an inactive administrator's state. |
| RV-030 | Problem trace IDs are available. Full request-lifecycle correlation remains open. |

See the [operating guide](../../backend/README.md), [security architecture](../../docs/architecture/SECURITY_ARCHITECTURE.md) and [regression evidence](../04-test/MR-BUILD-003.md#independent-review-verification).

## Independent developer acceptance

**Independently verified · Ready for developer commit review · Publication pending**

The developer completed independent source review and verified all R1 corrections. The independent clean build passed 50 tests with no failures, errors or skips. The developer also confirmed successful packaged startup, all five business operations, seven planned manual negative security checks, PostgreSQL integrity and disposable environment cleanup. The implementation remains local for developer commit review. See the [independent developer results](../04-test/MR-BUILD-003.md#independent-developer-acceptance).

### Remaining release gates and maintenance

- Durable administrator auditing remains deferred to V7 and requires developer approval of the audit integration.
- Comprehensive dependency vulnerability scanning remains pending.
- Full P0 performance verification remains pending. The developer's Postman timings are individual local observations.
- Production operational security remains a release gate, including clock synchronization, approved HTTPS origins, key custody and proxy trust.
- Mockito dynamic agent compatibility remains a maintenance item.
- Driver and vehicle authorization and approval checks belong to subsequent increments. The broader T-AUTH and resource-specific authorization coverage remain open.
