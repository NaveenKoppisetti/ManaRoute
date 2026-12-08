# Production Flyway migrations

Flyway reads versioned SQL from this directory at application startup. Add the first domain migration in its authorized increment, following the sequence and integrity rules in the [database design](../../../../../../docs/database/DATABASE_DESIGN.md). Use versioned names such as V1__description.sql. Add a new migration to change an applied schema so Flyway can continue verifying existing checksums.

This foundation ships with an empty migration set. The fixture under src/test/resources/db/foundation-test-migration is available only on the test classpath. Run it only against the disposable test database.
