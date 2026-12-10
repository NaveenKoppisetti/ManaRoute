# ManaRoute backend

MR-BUILD-001 established the Spring Boot foundation. MR-BUILD-002 added V1 identity and vehicle persistence. MR-BUILD-003 adds passenger and driver registration, JWT login, self profiles and an operator command to provision the first administrator. MR-BUILD-004-B implements the V1.1 persistence and transactional audit foundation. See the [approved baseline](../docs/decisions/APPROVED_TECHNICAL_BASELINE.md), [OpenAPI contract](../docs/api/identity.openapi.yaml) and [Postman collection](../tests/postman/MR-BUILD-003.postman_collection.json).

## Toolchain and configuration

Use Java 21 and the checked-in Maven 3.9.11 wrapper. Spring Boot 4.2.0 manages dependency and plugin versions through its pinned parent. The wrapper is the Apache Maven Wrapper 3.3.4 only-script distribution. Initial setup resolves artifacts from Maven Central. The test suite requires a reachable Docker daemon and can obtain PostgreSQL 17 and the Testcontainers resource-cleanup image.

| Environment variable | Behavior |
| --- | --- |
| APP_NAME | Spring application name, default ManaRoute. |
| SERVER_PORT | HTTP port, default 8080. |
| SPRING_PROFILES_ACTIVE | Use `dev` for the local Angular origin default. Use `prod` in live environments to require explicit HTTPS origins. |
| DB_URL | JDBC URL for the intended PostgreSQL database. Keep credentials out of the URL. |
| DB_USERNAME / DB_PASSWORD | Required runtime database credentials. |
| APP_TIMEZONE | Presentation zone, default Asia/Kolkata. JSON formatting and Hibernate JDBC timestamps use UTC. |
| JWT_ISSUER / JWT_AUDIENCE | Required exact values. Use a distinct issuer in each environment. |
| JWT_ALGORITHM | Explicit HS256 default. Startup rejects other values in this increment. |
| JWT_ACTIVE_KEY_ID | Required case-sensitive signing key ID from the verification map. Allowed characters are ASCII letters, digits, dot, hyphen and underscore, with a maximum of 64 characters. |
| JWT_VERIFICATION_KEYS | Required comma-separated `kid=base64` entries with no spaces and at most eight distinct IDs. Generate at least 32 cryptographically random bytes for each key and use standard Base64. Startup rejects obvious placeholder or undersized material and an unlisted active key. Length and byte diversity are screening checks. Operators must generate keys with a cryptographically secure random source. |
| JWT_LIFETIME | Defaults to 30 minutes. Accepts whole seconds up to that limit, for example `15m`. The verifier caps the accepted lifetime at 1800 seconds to support overlap with previously issued tokens. |
| FRONTEND_URL | Exact Angular origin or comma-separated origins. Defaults to `http://localhost:4200` only under `dev`. Set `SPRING_PROFILES_ACTIVE=prod` in production with an explicit allowlist of approved HTTPS origins. |
| AUTH_LOGIN_IP_LIMIT / AUTH_LOGIN_ACCOUNT_LIMIT / AUTH_LOGIN_WINDOW | Defaults to 30 per connection IP and 10 per normalized email per five minutes. |
| AUTH_REGISTRATION_IP_LIMIT / AUTH_REGISTRATION_ACCOUNT_LIMIT / AUTH_REGISTRATION_WINDOW | Defaults to 10 per connection IP and three per normalized email per 15 minutes across both registration endpoints. |
| AUTH_MAX_KEYS_PER_BUCKET | Defaults to 10,000 entries per bucket, with four independent buckets. |

Provide the DB settings via the process environment. Spring does not load the repository's confidential environment file. Use a disposable PostgreSQL 17 database for verification. Flyway reads `classpath:db/migration`, Hibernate uses `ddl-auto=validate`, and Flyway clean, open-in-view and SQL logging are disabled.

## Identity and vehicle persistence

| Table | V1 guarantees |
| --- | --- |
| `users` | Unique canonical email, valid role, and required identity, hash, active flag and timestamps. Phone is optional. |
| `driver_profiles` | One profile per user, valid approval state, and referential integrity for the user and optional approver. Approval time is optional. |
| `vehicles` | Profile reference, unique canonical registration, AUTO type, positive capacity, valid verification state and unique `(id, driver_id)` for the future trip ownership foreign key. |

V1 uses generated-always BIGINT keys, TIMESTAMPTZ, INTEGER capacity, VARCHAR(16) enums and the API limits of 32 characters for phone and registration. It requires email in lowercase and registration in uppercase using PostgreSQL's database locale. It rejects empty values and leading/trailing ASCII whitespace in both identifiers and preserves internal registration separators. Repository lookups expect the stored canonical form. The `(driver_id, id)` index supports owner lists in ID order. A partial index on the optional approver supports reverse FK checks. All three foreign keys restrict deletion while dependent rows exist. See the [migration](src/main/resources/db/migration/V1__identity_and_vehicles.sql) and [API input limits](../docs/api/API_CONTRACTS.md).

`UserAccountRepository`, `DriverProfileRepository` and `VehicleRepository` provide creation and scoped lookups. JPA maps references as lazy associations and uses PostgreSQL-generated Hibernate timestamps for inserts and mapped updates. Call the pessimistic lookups inside the transaction that owns the operation. Acquire profile locks before vehicle locks, in ascending ID order within each type. See the [lock matrix](../docs/architecture/TRANSACTION_AND_LOCK_MATRIX.md).

Registration inserts the user, then the profile and vehicle for a driver. One transaction owns each registration. BCrypt hashing happens within that transaction and adds to its duration. PostgreSQL arbitrates concurrent duplicates through `uq_users_email` and `uq_vehicles_registration`. After rollback the API maps those constraints to specific 409 problems. A new driver and vehicle have active flags and pending approval and verification, with driver availability disabled. The submitted capacity is pending independent verification. Self-profile PATCH uses the current account's row lock while applying field-level updates. Approval, verified capacity and trip eligibility belong to their respective future services. See the [database ownership map](../docs/database/DATABASE_DESIGN.md#cross-record-constraint-and-owner-map) and [authorization matrix](../docs/api/AUTHORIZATION_MATRIX.md).

## V1.1 audit and revision foundation

Flyway applies `V1_1__audit_foundation.sql` after V1. It adds `audit_logs`, nonnegative profile and vehicle revisions that start at zero, and an independent vehicle hold flag that starts false. An actual V1 installation upgrades in place and retains existing business data and timestamps. New registrations retain the published identity payloads and start with the same persistence defaults. [Physical contract](../docs/database/DATA_DICTIONARY.md#v11-physical-contract)

Under the owning row lock, the narrow availability and ordinary vehicle active mutations increment once with `Math.incrementExact` on a change. An exhausted revision fails before a state change and a genuine no-op keeps its revision. Ordinary activation preserves the hold. The future management command services own authorization, policy transitions and the review precondition. `AuditWriter` joins their transaction with MANDATORY propagation and uses typed snapshots and insert-only persistence. Actor and target resolution stay with the owning command. Failed inserts propagate and abort that transaction.

Use operational reasons without secrets or unnecessary personal data. A bounded free-text reason still needs safe entry practices. The application append path provides insert-only behavior. Production database privileges and retention require separate review. Identity operations, including bootstrap, leave `audit_logs` untouched in this increment.

## PostgreSQL test isolation

`PostgresAuthTest` exercises the HTTP security chain, constraint races, onboarding rollback and operator provisioning on disposable PostgreSQL 17. `PostgresIdentityVehicleTest` uses the production migration path and entity scan. `PostgresFoundationTest` adds the repeatable `R__foundation_probe.sql` test fixture after all three production migrations. `PostgresV1UpgradeTest` pins its historical fixture upgrade to V1.1. `PostgresV2UpgradeTest` starts at V1.1 with legacy data, applies V2 and verifies restart and Hibernate validation. `PostgresAuditFoundationTest` verifies typed events and rollback. `PostgresRouteCatalogTest` verifies catalog constraints, mappings and real PostgreSQL contention. The packaged JAR contains only production migrations and application classes. [V2 execution evidence](../evidence/04-test/MR-BUILD-005-B.md)

## Identity API

| Request | Access and successful response |
| --- | --- |
| POST /api/v1/auth/register/passenger | Public and throttled. 201 UserResponse with a self-profile Location. |
| POST /api/v1/auth/register/driver | Public and throttled. 201 DriverRegistrationResponse with nested user, driver and vehicle DTOs and a self-profile Location. |
| POST /api/v1/auth/login | Public and throttled. 200 AuthResponse with the access token, Bearer token type, lifetime and user summary. |
| GET /api/v1/users/me | 200 UserResponse for the authenticated account. |
| PATCH /api/v1/users/me | 200 UserResponse after updating at least one of `fullName` and `phone`. An absent field keeps its value and explicit `phone: null` clears the phone. |
| GET /actuator/health | Public operational status. The healthy response is `{"status":"UP"}`. |

The identity endpoints use bounded JSON bodies up to 8192 bytes. The mapper rejects unknown fields, duplicate properties, trailing JSON values and incompatible token types. Validation covers full name (1–100 characters), normalized email (valid format and up to 254 characters), optional phone (up to 32 characters, including blank strings), registration (up to 32 characters after normalization) and positive integer capacity. Java checks well-formed Unicode and counts code points. Parameterized PostgreSQL queries normalize email with `lower` and registration with `upper` using the database's locale and V1's exact trim set (ASCII space, tab, LF, CR, FF and vertical tab). Internal separators are preserved. The IDs in responses, including nested IDs, are decimal strings.

Spring Security BCrypt cost 12 generates a fresh salt for each password. Validation counts at least eight Unicode code points and allows at most 72 UTF-8 bytes. Password input is matched exactly, including whitespace. Unknown accounts use a dummy BCrypt hash of the same cost. Wrong passwords, unknown accounts and inactive accounts share the generic `INVALID_CREDENTIALS` response.

The Spring Security resource server uses its managed Nimbus encoder and decoder with pinned HS256. Tokens contain `kid`, exact issuer and audience, a positive decimal-string BIGINT subject, issued-at and expiration. Validation rejects numeric subject claims, requires an expiry strictly after issuance and caps that interval at 1800 seconds. The decoder checks the whole-second timestamp format used by ManaRoute before conversion and rejects future not-before timestamps. Expiry has zero skew, so production requires reliable host clock synchronization. The authenticated principal and authorities come from a fresh active-account lookup. Deactivation takes effect on subsequent protected requests. Tokens travel only in the Authorization bearer header. The service uses stateless security, disables form login, HTTP Basic, request caching and cookie-based authentication, and denies other operation/method pairs. Extend both the bearer matcher and endpoint authorization when introducing a new protected operation. Keep tokens in application memory on the client. See [Spring Security JWT support](https://docs.spring.io/spring-security/reference/servlet/oauth2/resource-server/jwt.html).

Authentication results, private profiles and API problems use no-store. RFC 9457 problems distinguish missing or invalid authentication (401), access denials (403), conflicts (409) and throttling (429). Recognized connectivity and transaction-start failures use 503 TEMPORARILY_UNAVAILABLE. Lock and retryable transaction conflicts use 503 RETRYABLE_TRANSACTION. Problems include a safe trace ID. Full request-lifecycle correlation remains a future improvement. PostgreSQL JDBC suppresses rejected-row detail, and unexpected API errors log the safe trace ID and exception type. Keep credential, request-body and token logging disabled.

Configured origins can preflight only the supported identity paths and methods. They may use Content-Type, Authorization and Idempotency-Key, and read Location and Retry-After. Cross-origin requests do not use credentials. Use HTTPS for live traffic and keep trusted-proxy forwarding disabled until the actual proxy chain is approved and verified.

The limiter checks the socket address before parsing JSON and checks the normalized email before BCrypt work. A fixed window starts on the first attempt for a key. The limiter expires entries on subsequent access and returns 429 with Retry-After. A saturated bucket can temporarily deny new legitimate identifiers until an entry expires. A backward clock adjustment cannot shorten an active window. Account buckets store pseudonymous SHA-256 email digests in memory. Counters reset on restart, are shared by users behind one source IP and are local to a single instance. A reverse proxy can make clients share its connection address. Do not enable forwarded headers to bypass that behavior without verifying deployment trust.

## Driver and vehicle management

MR-BUILD-004-C implements `GET /api/v1/drivers/me`, `PATCH /api/v1/drivers/me/availability`, `GET` and `POST /api/v1/drivers/me/vehicles`, and `PATCH /api/v1/drivers/me/vehicles/{id}`. Each requires an active DRIVER and derives ownership from the persisted account. The management DTOs carry decimal-string IDs and revisions. Ordinary owner edits preserve administrative holds. Material vehicle edits reset verification to PENDING. A suspended driver's only vehicle PATCH is `active=false` without additional fields.

Writes lock the owning driver profile before any vehicle and use a five-second transaction-local PostgreSQL lock timeout. Effective edits advance the revision once. A no-op keeps the revision and update timestamp. Additional vehicles use the same canonical registration normalization as public driver registration. All five identity business operations keep their published contracts. The accepted identity and owner baseline covers 10 of 65 P0 business operations and four of 18 production domain tables. [OpenAPI](../docs/api/driver-management.openapi.yaml) · [Local Postman collection](../tests/postman/MR-BUILD-004-C.postman_collection.json) · [Execution evidence](../evidence/04-test/MR-BUILD-004-C.md)

## Local runtime secrets and JWT rotation

Use a disposable PostgreSQL 17 database for verification. In a local zsh session, export its DB_URL and DB_USERNAME, then read DB_PASSWORD from a hidden prompt or use a secrets manager. Disable shell tracing before handling secret values. The following settings create a local key without displaying it or placing its value in shell history. Spring reads the process environment. The repository example contains placeholders.

~~~zsh
set +x
read -rs 'DB_PASSWORD?Disposable database password: '
printf '\n'
export DB_PASSWORD
export SPRING_PROFILES_ACTIVE=dev
export JWT_ISSUER=urn:manaroute:local JWT_AUDIENCE=manaroute-api JWT_ALGORITHM=HS256
export JWT_ACTIVE_KEY_ID=local-v1
export JWT_VERIFICATION_KEYS="$JWT_ACTIVE_KEY_ID=$(openssl rand -base64 32)"
~~~

For live configuration, inject the key map and database inputs from the authorized runtime secret store. Use a stable environment-specific issuer and audience. Rotate using a new independently generated key and ID.

1. Load the new verification key while the previous key ID is active, then restart the application with both keys configured.
2. Switch the active signing ID and restart with both verification keys still present. Record the last previous-key issuance time.
3. Retain the previous key for at least 30 minutes from its last issuance at zero skew. Remove it from the map and restart. For a suspected compromise, remove it immediately, replace the active ID if needed and require reauthentication.

## Administrator management

MR-BUILD-004-D adds two administrator queues and two review commands. Each requires a currently active ADMIN. Driver queues require an approval filter. Vehicle queues accept optional driver and verification filters and include held and inactive matches. Queues use ascending IDs, default page 0 and size 20, with a maximum size of 100.

The two PATCH requests require a valid reason and the current decimal-string `expectedRevision`. Effective changes advance the revision once and commit with one administrator audit event. Stale commands return 409. A current-revision no-op preserves state and audit history. Vehicle verification and hold are separate controls. The driver remains responsible for ordinary `active` status. Review in this implementation uses synthetic demonstration data.

The developer independently technically accepted all four administrator APIs on 10 December 2026, with 102 passing tests and 36 of 36 selected packaged scenarios. MR-BUILD-004 is published at `19ca288c2c38ef98c2fad6957f2cc2ad0922a709` and covers 14 independently accepted P0 APIs and four domain tables. [Administrator OpenAPI](../docs/api/admin-management.openapi.yaml) · [Postman collection](../tests/postman/MR-BUILD-004-D.postman_collection.json) · [Independent verification](../evidence/04-test/MR-BUILD-004-D.md#independent-developer-acceptance)

## V2 route catalog foundation

MR-BUILD-005-B adds `locations`, `routes` and `route_stops` with no seed data. Writes through the Java constructors validate canonical codes and decimal scale before SQL. PostgreSQL enforces keys, FK restrictions and row checks. The developer independently accepted V2 persistence after 113 passing Java 21 tests and packaged runtime verification. Seven of 18 domain tables are independently accepted. [Physical contract](../docs/database/DATA_DICTIONARY.md#v2-physical-contract) · [Independent acceptance](../evidence/04-test/MR-BUILD-005-B.md#independent-developer-acceptance)

## Location and route catalog

MR-BUILD-005-C adds four public catalog reads and five ADMIN mutations on the V2 schema. Public lists show active records and demo flags, and directional filtering can match intermediate stops in the same version. Use a current ADMIN bearer for inactive access or any mutation. Creating a successor preserves historical definitions and immediately activates the new version. Explicit retirement affects only the requested active version. Referenced locations keep their coordinates, while metadata and active state can be corrected under the approved rules.

Catalog writes use a 32768-byte UTF-8 JSON limit and append typed audit events only for effective mutations. Commands validate complete route definitions and use location and family locks in the approved order. The developer independently accepted all nine catalog APIs in MR-BUILD-005-D after 129 automated tests and 120 numbered runtime scenarios passed. The working tree implements 23 of 65 P0 business APIs, all independently accepted. Publication is pending. [Catalog OpenAPI](../docs/api/route-catalog.openapi.yaml) · [Catalog Postman collection](../tests/postman/MR-BUILD-005-C.postman_collection.json) · [Independent acceptance](../evidence/05-review/MR-BUILD-005-D.md)

## First administrator

Use a protected operator shell or one-shot job with the intended database and JWT settings already supplied. The command runs with no HTTP listener. Its database role must be able to lock the users table and write the account. Inject `BOOTSTRAP_ADMIN_EMAIL` and `BOOTSTRAP_ADMIN_PASSWORD` for the command only. Email is normalized as in registration and the supplied password must pass the same validation.

For example, from the backend directory in zsh, use a subshell to remove the one-shot inputs when it exits. For verification, use fictional inputs on a disposable database.

~~~zsh
(
  set +x
  read -r 'BOOTSTRAP_ADMIN_EMAIL?Administrator email: '
  read -rs 'BOOTSTRAP_ADMIN_PASSWORD?Initial password: '
  printf '\n'
  export BOOTSTRAP_ADMIN_EMAIL BOOTSTRAP_ADMIN_PASSWORD
  java -jar target/manaroute-backend-0.1.0-SNAPSHOT.jar provision-first-admin
)
~~~

The READ COMMITTED transaction takes `LOCK TABLE users IN EXCLUSIVE MODE` before checking for an existing administrator or email. A new account's BCrypt hash is computed while the lock is held. The initial active account uses the display name Administrator, which the account can change through its self profile. A repeat succeeds for the same normalized account and preserves its original credentials and active state. An inactive administrator remains inactive. A different administrator or existing passenger/driver email causes the command to fail. Normal service startup does not register the command service. Remove any external secret-store bindings and one-shot job configuration after successful provisioning. See [PostgreSQL 17 table locking](https://www.postgresql.org/docs/17/sql-lock.html).

Successful creation emits a credential-free application log after commit. Durable audit recording remains open for bootstrap. MR4-D01 moves the planned audit table to V1.1. A future, separately authorized transactional bootstrap integration can append an operator-attributed event with no authenticated user actor. Any approved attestation for earlier provisioning must use its actual recording time. See the [bootstrap recommendation](../docs/decisions/MR-BUILD-004-ARCHITECTURE-ADDENDUM.md#durable-audit-and-bootstrap).

## Resolved versions

| Component | Version observed in the build |
| --- | --- |
| Java | Compiler release 21, verified on OpenJDK 21.0.9 |
| Maven | Wrapper 3.3.4, Maven runtime 3.9.11 |
| Spring | Boot 4.2.0, Framework 7.1.0, Security 7.2.0 with OAuth2 Resource Server, Nimbus JOSE+JWT 10.9.1 |
| Persistence | Hibernate ORM 7.4.15.Final, Hibernate Validator 9.1.6.Final, PostgreSQL JDBC 42.7.14, Flyway and PostgreSQL extension 12.11.0 |
| Test and servlet | Testcontainers 2.0.5, JUnit 6.1.3, Mockito 5.24.0, Tomcat 11.0.27 |
| Test database | PostgreSQL 17.12 from the postgres:17 image |

Spring Boot 4.2.0 is a stable release supporting Java 21 and Maven 3.9.11. The BOM provides one compatible dependency set for the runtime and tests. The postgres:17 tag follows PostgreSQL 17 patch updates. [Spring Boot release](https://spring.io/blog/2026/11/19/spring-boot-4-2-0-available-now/), [system requirements](https://docs.spring.io/spring-boot/system-requirements.html), [managed dependencies](https://docs.spring.io/spring-boot/appendix/dependency-versions/coordinates.html)

## Developer verification

Run these checks from this directory with Docker running.

~~~sh
java -version
./mvnw --version
./mvnw -B -ntp clean verify
jar tf target/manaroute-backend-0.1.0-SNAPSHOT.jar | rg 'db/migration|foundation_probe|FoundationProbeEntity'
~~~

Supply disposable database and JWT settings before starting the JAR. Use the local secret procedure above.

~~~sh
java -jar target/manaroute-backend-0.1.0-SNAPSHOT.jar
curl --fail --silent --show-error http://127.0.0.1:8080/actuator/health
curl --silent --show-error -i http://127.0.0.1:8080/actuator/env
~~~

Run the HTTP commands from a second terminal. Expect HTTP 200 with `{"status":"UP"}` for health and HTTP 403 for the denied path. Inspect `public.flyway_schema_history` and `information_schema.tables` in the disposable database. Expect successful versions `1`, `1.1` and `2`, seven production domain tables, and empty catalog and audit tables during identity-only verification. Restart the JAR and confirm all three history rows are identical. Run the identity collection with fictional variables, a fresh disposable database and a generated test signing key. [Identity Postman collection](../tests/postman/MR-BUILD-003.postman_collection.json) · [V2 execution evidence](../evidence/04-test/MR-BUILD-005-B.md)
