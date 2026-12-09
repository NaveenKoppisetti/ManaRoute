# MR-BUILD-003 — Build evidence

**8 December 2026 · main · Approved baseline `209a37eb7cec9f1081cda32e6bf67d6edd890c11`**

The developer authorized the attached prompt “ManaRoute — Identity and JWT Authentication,” including “Implement, test, review and document MR-BUILD-003 within the authorized scope.” The full prompt is preserved in the MR-BUILD-003 chat attachment. Codex performed the work. The exact model variant and reasoning effort were unavailable from the task context.

The local `main` branch and local `origin/main` reference matched the authorized commit. The working tree was clean before editing. The increment covers the identity portion of PD-08, FR-01, US-001 through US-003 and BR-001/015, with self-profile and operator controls contributing to FR-12 and T-AUTH. API behavior contributes to T-API and the real database transaction tests extend V1 coverage in T-DB. See the [traceability matrix](../../docs/requirements/TRACEABILITY_MATRIX.md) and [audit tracker](../../docs/decisions/AUDIT_RESOLUTION_TRACKER.md).

## Contracts and transaction boundaries

| Operation | Success | Implementation |
| --- | --- | --- |
| POST /api/v1/auth/register/passenger | 201 UserResponse | One active PASSENGER with a BCrypt hash, inserted in a service-owned transaction. |
| POST /api/v1/auth/register/driver | 201 DriverRegistrationResponse | One transaction writes an active DRIVER, a pending unavailable driver profile and an active pending AUTO. V1 failures roll back all three writes. |
| POST /api/v1/auth/login | 200 AuthResponse | Exact BCrypt matching and current account status determine login. Returns a short-lived bearer token with no-store. |
| GET /api/v1/users/me | 200 UserResponse | Uses the current authenticated account ID. |
| PATCH /api/v1/users/me | 200 UserResponse | Locks the current user row and changes only the supplied name and phone fields, allowing explicit null for phone. |
| GET /actuator/health | 200 when healthy | Minimal existing public operational probe. |

Write DTOs reject unknown fields, type coercion, malformed JSON and bodies over 8192 bytes. PostgreSQL normalizes the two identifiers with the same trim and case operations as the V1 checks. DTOs emit string IDs at all nesting levels and expose only approved fields. Both registrations return a self-profile Location. Named V1 uniqueness rules map to 409 problems outside the failed transactions.

The only direct dependency added was the Spring Boot OAuth2 Resource Server starter. The baseline BOM resolved Spring Security 7.2.0 and Nimbus JOSE+JWT 10.9.1. BCrypt uses cost 12 with independently salted hashes and a same-cost dummy hash. HS256 JWTs use exact configured issuer and audience, a selected local key ID, a positive BIGINT ID encoded as a string claim, and expiry with zero skew. The verification map enables controlled rotation. Secured requests reload account state and authorities.

Spring Security exposes the listed method/path pairs and denies other operations. Browser CORS is scoped to configured origins and implemented identity operations, without cross-origin credentials. Login and registration enforce separate connection IP and normalized identifier quotas using bounded fixed windows. The socket address is the source of client IP. V1, its database and the persistent local environment were outside verification writes. All verification used temporary PostgreSQL instances and generated settings.

The operator-only bootstrap uses the existing users table with a PostgreSQL exclusive lock. It confirms the existing administrator state before insert and emits a credential-free log after creating the account. Durable recording requires V7 and a separate integration decision. See the [backend guide](../../backend/README.md#first-administrator).

## File inventory

| Change | Files |
| --- | --- |
| Added identity operations | `backend/src/main/java/com/manaroute/identity/{AccountService,IdentityController,IdentityDtos,IdentityInput,RegistrationService}.java` |
| Added authentication and request controls | `backend/src/main/java/com/manaroute/identity/{AuthRateLimiter,CurrentAccountAuthentication,IdentityBodyLimit,IdentitySecurityBeans,IdentityWebConfiguration,JwtTokens}.java` |
| Replaced security configuration | Moved the implementation from `backend/src/main/java/com/manaroute/config/SecurityConfiguration.java` into `backend/src/main/java/com/manaroute/identity/SecurityConfiguration.java`. |
| Added operator command | `backend/src/main/java/com/manaroute/identity/{AdminProvisioning,AdminProvisioningService}.java`. Updated `backend/src/main/java/com/manaroute/ManaRouteApplication.java` for explicit command dispatch. |
| Updated shared API and user persistence | Added `backend/src/main/java/com/manaroute/common/api/ApiFailure.java`. Updated `backend/src/main/java/com/manaroute/common/api/{ApiExceptionHandler,ApiProblems}.java` and `backend/src/main/java/com/manaroute/user/{UserAccount,UserAccountRepository}.java`. |
| Dependency and runtime configuration | `backend/pom.xml`, `backend/src/main/resources/application.yml` and `.env.example`. |
| Added automated tests | `backend/src/test/java/com/manaroute/identity/{AuthRateLimiterTest,JwtTokensTest,PostgresAuthTest}.java` and `backend/src/test/java/fixtures/manaroute/JwtTestKeys.java`. |
| Updated baseline test setup | `backend/src/test/java/com/manaroute/{PostgresFoundationTest,PostgresIdentityVehicleTest}.java`. |
| Added contract and collection | `docs/api/identity.openapi.yaml` and `tests/postman/MR-BUILD-003.postman_collection.json`. |
| Updated documentation | `README.md`, `backend/README.md`, `docs/architecture/SECURITY_ARCHITECTURE.md`, `docs/decisions/AUDIT_RESOLUTION_TRACKER.md`, `docs/requirements/IMPLEMENTATION_ROADMAP.md` and `docs/requirements/TRACEABILITY_MATRIX.md`. |
| Added evidence | `evidence/03-build/MR-BUILD-003.md`, `evidence/04-test/MR-BUILD-003.md` and `evidence/05-review/MR-BUILD-003.md`. |

See the [executed tests and smoke results](../04-test/MR-BUILD-003.md) and [review findings](../05-review/MR-BUILD-003.md).

## Independent review corrections

The developer provisionally accepted MR-BUILD-003 and authorized targeted corrections within this increment. JWT verification now rejects lifetimes over 1800 seconds and malformed or overflowing NumericDate values. MVC problem responses consistently send no-store, and the security response writers retain their cache and authentication headers. A shared classifier maps recognized database availability and transaction-start errors to TEMPORARILY_UNAVAILABLE, preserves RETRYABLE_TRANSACTION for known conflicts and returns a generic internal error for unclassified failures. The limiter's existing clock clamp gained deterministic regression coverage.

R1 added `backend/src/main/java/com/manaroute/common/api/DatabaseFailure.java` and updated `ApiExceptionHandler.java` in that package. It updated `backend/src/main/java/com/manaroute/identity/{CurrentAccountAuthentication,JwtTokens,SecurityConfiguration}.java`, `backend/src/test/java/com/manaroute/common/api/ApiExceptionHandlerTest.java` and `backend/src/test/java/com/manaroute/identity/{AuthRateLimiterTest,JwtTokensTest,PostgresAuthTest}.java`. Documentation changes are in `backend/README.md`, `docs/architecture/SECURITY_ARCHITECTURE.md` and the three existing MR-BUILD-003 evidence files. See the [review dispositions](../05-review/MR-BUILD-003.md#independent-review-corrections) and [verification](../04-test/MR-BUILD-003.md#independent-review-verification).

## Independent developer acceptance

**9 December 2026 · Independently verified · Ready for developer commit review · Publication pending**

The developer completed source review and independently verified all R1 corrections. Their clean build passed all 50 tests and produced an executable Spring Boot JAR. The developer started the JAR against isolated PostgreSQL, verified the five business operations and seven planned negative cases through Postman, checked the persisted data, and cleaned up the smoke environment. The implementation and acceptance evidence are retained in the local working tree. See the [independent test results](../04-test/MR-BUILD-003.md#independent-developer-acceptance) and [remaining release gates](../05-review/MR-BUILD-003.md#independent-developer-acceptance).
