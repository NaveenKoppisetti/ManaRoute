# ManaRoute - Codex Engineering Instructions

## 1. Project Identity

- Project: ManaRoute
- Developer: Koppisetti Naveen
- Competition: GeeksforGeeks x OpenAI Build with Codex
- Domain: Rural Mobility and Demand Aggregation
- Architecture: Modular Monolith
- Development duration: 25 days
- Target infrastructure budget: INR 0

## 2. Product Mission

Improve rural transportation accessibility, predictability
and fare transparency by coordinating existing shared
auto-rickshaws and passenger demand.

ManaRoute is not an Uber or Rapido clone.

The application must address:

- Long passenger waiting times.
- Unknown transportation timings.
- Lack of vehicle visibility.
- Autos waiting for passengers to fill seats.
- Overcrowding.
- Early-morning and late-night transport scarcity.
- Excessive fares and fare discrimination.
- Unexpected route detours.
- Intermediate passenger pickups and drop-offs.

## 3. Authoritative Project Documentation

Before implementing any feature, read the relevant files:

- docs/research/PROBLEM_DISCOVERY.md
- docs/requirements/PRD.md
- docs/requirements/USER_STORIES.md
- docs/requirements/BUSINESS_RULES.md
- docs/requirements/ACCEPTANCE_CRITERIA.md
- docs/requirements/TRACEABILITY_MATRIX.md
- docs/architecture/HLD.md
- docs/architecture/LLD.md
- docs/architecture/SECURITY_ARCHITECTURE.md
- docs/architecture/DEPLOYMENT_ARCHITECTURE.md
- docs/database/DATABASE_DESIGN.md
- docs/database/DATA_DICTIONARY.md
- docs/database/ER_DIAGRAM.md
- docs/api/API_DESIGN.md
- docs/api/API_CONTRACTS.md
- docs/api/ERROR_CODES.md
- docs/decisions/ARCHITECTURE_DECISIONS.md
- docs/architecture/DOMAIN_STATE_MACHINES.md
- docs/architecture/TRANSACTION_AND_LOCK_MATRIX.md
- docs/api/AUTHORIZATION_MATRIX.md

The decision index links the approved ADR-001 through ADR-003 and PD-01 through PD-11. Read docs/decisions/APPROVED_TECHNICAL_BASELINE.md and docs/architecture/IMPLEMENTATION_READINESS_CHECKLIST.md before beginning foundation work.

Do not silently resolve conflicting specifications.

Identify inconsistencies, explain their impact and obtain
developer approval before changing established contracts.

## 4. Technology Stack

Backend:
- Java 21 LTS
- Spring Boot
- Spring Web
- Spring Data JPA
- Hibernate
- Spring Security
- JWT authentication
- Jakarta Bean Validation
- Maven
- Flyway
- PostgreSQL 17

Frontend:
- Angular
- TypeScript
- Angular Signals
- RxJS
- Reactive Forms
- Angular Material
- Leaflet only if the deferred mapping feature is authorized

Testing:
- JUnit
- Mockito
- MockMvc
- Testcontainers
- Postman
- Playwright

Infrastructure:
- Docker
- Docker Compose
- GitHub Actions
- Render and Neon as proposed free-tier providers

Select compatible dependency versions during initialization.
Do not upgrade major versions without developer approval.

## 5. Repository Structure

backend/         Spring Boot application
frontend/        Angular application
docs/            Authoritative project specifications
infrastructure/  Deployment configuration
tests/           API and end-to-end tests
scripts/         Development automation
evidence/        Genuine competition evidence
.github/         CI/CD and issue templates

Keep changes inside their appropriate modules.

## 6. Backend Engineering Standards

- Follow package-by-feature architecture.
- Use constructor-based dependency injection.
- Separate controllers, services and repositories.
- Never expose JPA entities directly through REST APIs.
- Use validated request and response DTOs.
- Use Java records where appropriate.
- Use Java enums for controlled domain states.
- Use BigDecimal for monetary calculations.
- Use Instant for operational timestamps.
- Store timestamps in UTC.
- Display local times in Asia/Kolkata.
- Avoid unnecessary abstractions and dependencies.
- Use centralized exception handling.
- Follow consistent naming and formatting conventions.
- Avoid premature optimization.
- Do not introduce microservices.

## 7. Critical Business Rules

### Seat Allocation

- Use segment-based seat capacity.
- Allocate the half-open range from pickup to destination and validate every segment.
- Online and walk-in passengers share the same capacity.
- Enforce permitted capacity both on segments and when boarding.
- Resolve required alighting first. Validate recorded onboard occupancy for online riders and walk-ins.
- Reuse capacity across non-overlapping journey segments.
- Protect existing reservations from conflicting walk-ins.
- Close online reservations at the earlier of planned pickup or actual arrival at the boarding stop. Eligible walk-ins may board at the actual stop under both capacity checks.
- Do not release capacity twice.
- Normal drop-off must not release historical capacity again.

### Transactions and Concurrency

- Critical capacity changes must be atomic.
- Use PostgreSQL row-level pessimistic locking, including the trip row for capacity and stop mutations.
- Acquire locks using the agreed consistent order.
- Revalidate capacity after acquiring locks.
- Roll back all changes when an operation fails.
- Implement idempotency for critical creation operations.
- Verify concurrency using real PostgreSQL transactions.
- Do not rely on Java synchronized blocks alone.

### Fare Management

- Display reference fares and driver quotations separately.
- Preserve passenger-accepted fares.
- Never trust client-provided fare totals.
- Never silently modify confirmed fares.
- Do not discriminate based on passenger locality.
- Label synthetic fare information clearly.
- Use driver-defined directional origin-to-destination fares and administrator-managed informational reference fares.
- Generate quotes on the server, show available benchmarks and warnings, and agree walk-in fares before boarding.
- Keep pricing out of segment capacity rows. Apply the approved configurable quote, expiry and warning defaults.

### Demand Aggregation

- Match compatible routes and pickup windows.
- Account for intermediate-stop travel offsets.
- Use deterministic greedy matching initially.
- Validate projected segment capacity.
- Exclude expired and cancelled requests.
- Require driver commitment and a confirmed trip before publishing proposals.
- Treat requests, groups, quotes and offers as advisory until atomic acceptance creates a confirmed booking.
- Revalidate fare, request and capacity at acceptance. Reject reservations on unconfirmed scheduled trips and duplicate active bookings.
- Never guarantee transportation before confirmation.

### Journey Management

- Enforce valid trip and booking state transitions.
- Distinguish scheduled, confirmed and active journeys.
- Preserve historical records.
- Support interrupted journeys.
- Never silently cancel confirmed reservations.
- Prevent overlapping driver and vehicle schedules. Preserve existing passenger obligations and record explicit outcomes on cancellation, interruption or operational revocation.

## 8. Security Standards

- Use Spring Security for authentication and authorization.
- Hash passwords using BCrypt.
- Validate JWT signature, issuer, audience and expiration.
- Enforce role-based access control.
- Validate resource ownership.
- Derive authenticated identities from the security context.
- Reject unauthorized administrative operations.
- Never expose passwords or password hashes.
- Never commit credentials, access tokens or private keys.
- Store secrets in environment variables.
- Restrict CORS to authorized origins.
- Use parameterized database queries.
- Avoid sensitive information in application logs.
- Implement appropriate rate limiting.

## 9. API Standards

- Use /api/v1 as the application API base path.
- Follow the approved REST API contracts. Use decimal string resource IDs in JSON, TypeScript string in Angular, Java Long internally and PostgreSQL BIGINT in storage.
- Use correct HTTP methods and status codes.
- Return strongly typed response DTOs.
- Use RFC 9457-compatible problem responses.
- Provide stable application error codes.
- Validate pagination and sorting parameters.
- Require idempotency keys where specified.
- Document APIs through OpenAPI.
- Preserve compatibility between backend and frontend.

## 10. Database Standards

- Use PostgreSQL 17 initially.
- Use Flyway for schema migrations.
- Use Hibernate schema validation.
- Do not use ddl-auto=update in production.
- Preserve foreign keys and integrity constraints.
- Add indexes based on actual query requirements.
- Never modify an already-applied versioned migration.
- Introduce new migrations for subsequent schema changes.
- Do not seed production databases with demo credentials.
- Keep synthetic data clearly identified.
- Never execute destructive database operations without approval.

## 11. Frontend Standards

- Use a mobile-first responsive design.
- Keep passenger, driver and admin features separate.
- Use reusable Angular components.
- Use typed API services and models.
- Provide loading, empty and error states.
- Display fares before booking confirmation.
- Clearly communicate unavailable transportation.
- Never enforce critical business rules only in the frontend.
- Do not expose sensitive credentials in frontend code.
- Use English in P0. Telugu localization is deferred with the other P1 features.
- Prioritize accessibility and low-bandwidth usability.

## 12. Testing Requirements

Every critical feature must include relevant tests.

Required coverage:
- Valid and invalid inputs.
- Authentication and authorization.
- Resource ownership.
- Route ordering.
- Segment capacity calculation.
- Concurrent booking.
- Transaction rollback.
- Duplicate requests.
- Cancellation and no-show handling.
- Walk-in passenger conflicts.
- Fare preservation.
- Demand compatibility.
- Invalid state transitions.
- Database migration validation.

Use real PostgreSQL integration tests for locking and
transaction behavior.

Never fabricate test results or claim unexecuted tests passed.

## 13. Codex Development Workflow

For every assigned task:

1. Understand the task and relevant requirements.
2. Inspect existing repository files.
3. Identify dependencies and affected modules.
4. Propose a concise implementation plan.
5. Implement only the authorized scope.
6. Add or update relevant automated tests.
7. Execute available tests and build checks.
8. Review the resulting changes.
9. Update affected documentation.
10. Report actual results and remaining limitations.

Do not implement unrelated features without approval.

Do not overwrite existing developer work.

Do not commit, push, deploy or delete existing data unless
explicitly instructed by the developer.

## 14. Competition Evidence

Preserve genuine evidence across all eight stages:

1. Understand
2. Plan
3. Build
4. Test
5. Review
6. Document
7. Ship
8. Automate

Record where applicable:

- Task identifier.
- Requirement identifiers.
- Actual prompt used.
- Actual model and reasoning effort selected.
- Architecture decisions.
- Files modified.
- Commands executed.
- Test results.
- Review findings.
- Limitations and unresolved issues.
- Commit reference after an approved commit.

Never fabricate conversations, interviews, screenshots,
model usage, test results or deployment evidence.

Redact credentials and sensitive information from evidence.

## 15. Scope Boundaries

Mandatory:
- Authentication and authorization.
- Driver, vehicle and route management.
- Transportation discovery.
- Segment-based reservations.
- Walk-in passenger management.
- Fare transparency.
- Advance travel requests.
- Demand aggregation.
- Journey lifecycle management.
- Testing and deployment.

P1 deferred pending authorization after mandatory features are stable:
- Participating auto GPS tracking.
- Estimated arrival times.
- Government bus schedule discovery.
- Telugu localization.
- Transportation analytics.

Excluded:
- Auto union management.
- Driver earnings distribution.
- Unauthorized government integrations.
- Mandatory paid APIs.
- Online payment gateways.
- Microservices, Kafka and Kubernetes.
- Unnecessary AI integrations.
- Guaranteed transportation availability.

## 16. GPS and Government Bus Restrictions

- GPS tracking requires explicit consent.
- Only authorized drivers may submit vehicle locations.
- Clearly distinguish fresh and stale location data.
- Do not fabricate coordinates or arrival estimates.
- Do not promise uninterrupted browser background tracking.
- Government bus data must disclose its source.
- Do not claim official APSRTC integration without authorization.
- Do not offer government bus booking without integration.

## 17. Definition of Done

A task is complete only when:

- Acceptance criteria are satisfied.
- Business rules are enforced.
- Relevant tests have been executed.
- Known critical defects are addressed.
- Documentation reflects the implementation.
- Actual execution results are reported.
- Remaining limitations are explicitly disclosed.
- The developer has reviewed the changes.

## 18. Human Developer Authority

The developer retains final authority over:

- Product scope.
- Architecture changes.
- Dependency selection.
- Business policies.
- Database schema changes.
- Security decisions.
- Git commits and pushes.
- Production deployment.

Codex is an engineering collaborator, not an autonomous
product owner.

When specifications are incomplete, report the uncertainty
rather than inventing requirements.
