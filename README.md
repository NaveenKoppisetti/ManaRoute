# ManaRoute — మన రూట్ (Our Route)

ManaRoute coordinates rural shared autos, directional fares, seat reservations and advance passenger demand. The competition project uses Java 21, Spring Boot, Angular and PostgreSQL 17, with a 25-day schedule and INR 0 mandatory infrastructure budget.

**Status** — MR-BUILD-005 is independently technically accepted for route catalog persistence and the nine catalog APIs. The developer independently verified 23 of 65 implemented P0 APIs and seven of 18 implemented domain tables across three production migrations. MR-BUILD-005 publication awaits developer review and manual commit and push. The published baseline remains MR-BUILD-004 at `19ca288c2c38ef98c2fad6957f2cc2ad0922a709`. Travel workflows, field verification and live release remain ahead. [Implementation roadmap](docs/requirements/IMPLEMENTATION_ROADMAP.md#mr-build-005--route-catalog-and-versioning) · [Backend guide](backend/README.md)

The demo data will be fictional. GPS/ETA, government bus schedules, Telugu localization and advanced analytics are deferred.

Start with the [approved technical baseline](docs/decisions/APPROVED_TECHNICAL_BASELINE.md), [readiness checklist](docs/architecture/IMPLEMENTATION_READINESS_CHECKLIST.md), [PRD](docs/requirements/PRD.md), [database design](docs/database/DATABASE_DESIGN.md), and [API contracts](docs/api/API_CONTRACTS.md).
