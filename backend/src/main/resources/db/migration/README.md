# Production Flyway migrations

Flyway reads versioned SQL from this directory at application startup. `V1__identity_and_vehicles.sql` introduces `users`, `driver_profiles` and `vehicles`. Follow the sequence and integrity rules in the [database design](../../../../../../docs/database/DATABASE_DESIGN.md). Add a new migration to change an applied schema so Flyway can continue verifying existing checksums.

The implemented migrations are V1 and `V1_1__audit_foundation.sql`. V1.1 adds `audit_logs`, both revisions and the vehicle hold flag. Flyway recognizes the version as `1.1`. The published V1 Git blob remains `80a91ce743994dfe5720e31551db428f5b47c4d9` and the Flyway checksum remains `-449873355`. The [migration inventory](../../../../../../docs/database/DATABASE_DESIGN.md#flyway-sequence-and-validation) assigns reports and shared idempotency records to V7.

The repeatable foundation probe fixture under `src/test/resources/db/foundation-test-migration` is available only on the test classpath. The foundation tests explicitly include it alongside production migrations on their disposable database.
