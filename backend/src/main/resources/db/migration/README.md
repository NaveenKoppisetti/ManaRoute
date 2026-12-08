# Production Flyway migrations

Flyway reads versioned SQL from this directory at application startup. `V1__identity_and_vehicles.sql` introduces `users`, `driver_profiles` and `vehicles`. Follow the sequence and integrity rules in the [database design](../../../../../../docs/database/DATABASE_DESIGN.md). Add a new migration to change an applied schema so Flyway can continue verifying existing checksums.

The repeatable foundation probe fixture under `src/test/resources/db/foundation-test-migration` is available only on the test classpath. The foundation tests explicitly include it alongside production migrations on their disposable database.
