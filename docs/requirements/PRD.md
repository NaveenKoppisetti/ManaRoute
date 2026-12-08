# PRD V1.0 — draft
## Goal
Make rural transportation more predictable and transparent while working alongside existing operators. Passenger, independent driver, administrator are the three roles. Mobile-first interface. No union allocation or earnings management.
## Functional requirements
| ID | Scope | Priority |
|---|---|---|
| FR-01 | Passenger/driver registration, login, hashed passwords, JWT, RBAC, driver approval | P0 |
| FR-02 | Search by origin, destination, pickup window, seats; compare route, timing and fare | P0 |
| FR-03 | Driver/vehicle registration, verification, availability, planned trips, assigned manifest and walk-ins | P0 |
| FR-04 | Ordered directional route stops, bypass alternatives, versioned historical routes | P0 |
| FR-05 | Half-open segment capacity, multi-seat booking, physical onboard checks, alighting before boarding, cancellation and concurrency | P0 |
| FR-06 | Advance requests with pickup window, count, cancellation and status | P0 |
| FR-07 | Compatible advisory demand groups, driver commitment before proposals, and atomic individual acceptance on a confirmed departure; no holds | P0 |
| FR-08 | Directional OD driver fares, admin reference benchmarks, server quotes, warnings, immutable accepted snapshots, agreed walk-in fares and reports | P0 |
| FR-09 | Controlled trip and booking lifecycles, interruption handling | P0 |
| FR-10 | Consented foreground GPS, latest location, freshness and approximate ETA | P1 |
| FR-11 | Source-labelled bus schedules; no real-time integration without authorization | P1 |
| FR-12 | Admin locations/routes, approvals, fares, reports and audit | P0 |
| FR-13 | Aggregate demand and seat-segment analytics | P1 |
| FR-14 | Telugu and English interface | P1 |
## Nonfunctional requirements
Security: BCrypt, server RBAC and ownership, validated DTOs, parameterized queries, TLS, secret management, rate limiting. Reliability: atomic bookings, idempotency, explicit state machines, real PostgreSQL concurrency tests. Performance target: warm p95 under two seconds with ten parallel clients on a fixed documented synthetic workload. Report cold-start results separately. Measurements are pending. Accessibility: mobile-first, clear fare and status, low-bandwidth friendly. Maintainability: modular monolith, Flyway, tests, API documentation. Privacy: minimum data, tracking only during active consent, no passwords/tokens in evidence. Deployment: live frontend and backend are objectives within INR 0 mandatory infrastructure cost, with a reproducible full-stack Compose fallback. Render/Neon are proposed pending external verification. [Deployment](../architecture/DEPLOYMENT_ARCHITECTURE.md). GPS, ETA, government bus schedules, Telugu localization and advanced analytics are deferred pending separate authorization.
## Exclusions
Payments, native apps, microservices, paid mandatory APIs, auto unions, automatic locality pricing, unauthorized government integrations, guaranteed availability, production-scale operation. Private hire deferred unless explicitly approved.
## Acceptance
Discover and reserve a compatible trip; driver creates/operates it; overlapping reservations cannot exceed capacity; non-overlapping segments reuse seats; walk-ins protect future reservations; quotes preserved; advance demand matched, driver committed before offers, valid offers accepted without duplicate reservations; security tests pass; reproducible release; genuine evidence across Understand, Plan, Build, Test, Review, Document, Ship, Automate.
