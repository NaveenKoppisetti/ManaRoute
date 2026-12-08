# Deployment

## Observed baseline

MR-AUDIT-001 validated the local PostgreSQL-only Compose file with the example environment and observed a healthy postgres:17 container. That audit did not verify migrations, backend connectivity, or hosting. MR-PLAN-003 is documentation-only.

## Approved objective and release path

PD-09 requires a live Angular frontend and Spring Boot backend as project objectives, within INR 0 mandatory infrastructure cost. Proposed targets are Render Static Site, Render Web Service, Neon PostgreSQL, and GitHub Actions for CI/CD. External compatibility, free-tier terms, quotas, availability, build/egress/storage limits, inactivity and sleep behavior, and TLS/connection mode remain unverified. Verify these before selecting a host, provisioning, or deploying. Verify the actual network/proxy boundary and credential custody. Any Git or deployment action requires separate authorization.

A reproducible full-stack Docker Compose release is the local fallback. Provide Angular, API and PostgreSQL with documented host/container datasource mapping, one Flyway owner, pinned compatible Java 21, Angular/Node, PostgreSQL 17 and tooling versions, isolated CI resources, minimal health probes and checked restart behavior. The existing Compose file still covers PostgreSQL only. CI runs backend and real PostgreSQL checks, frontend checks, then P0 Playwright smoke paths. Review staging and secret/evidence handling before publication.

Start with a recommended small JDBC pool of five, after confirming provider capacity and connection mode. Cloud smoke, once authorized, verifies both live URLs, TLS, health, migrations, reconnect after sleep, and synchronous offer expiry. Record cold-start behavior separately and keep it out of the warm performance result. No field operation is implied.

## Repeatable synthetic performance check

The approved target is warm p95 under two seconds with ten parallel clients. Proposed repeatable protocol: use one fictional corridor with A→B→C→D, a bypass and reverse routing, 30 future committed departures, and 100 nonconflicting reservations seeded through normal paths. Start the run with at least 30 minutes before first planned pickup. In one fixed scenario, each of ten clients repeats a seeded mix of journey search (70%), trip availability (20%) and reference lookup (10%). Warm the stack for 60 seconds, sample for five minutes, then report p95, sample counts and non-successes by operation and overall. Record the environment, dataset revision, script and time window. Run write contention, booking invariants and idempotency separately under the [named tests](../requirements/TRACEABILITY_MATRIX.md). Measure and label a fresh-process cold run separately. This protocol and its workload require actual measurement during build/release.
