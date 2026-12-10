# Production Flyway migrations

Flyway reads versioned SQL from this directory at application startup. `V1__identity_and_vehicles.sql` introduces `users`, `driver_profiles` and `vehicles`. Follow the sequence and integrity rules in the [database design](../../../../../../docs/database/DATABASE_DESIGN.md). Add a new migration to change an applied schema so Flyway can continue verifying existing checksums.

The implemented migrations are V1, `V1_1__audit_foundation.sql` and `V2__route_catalog_and_versioning.sql`. V1.1 adds `audit_logs`, both revisions and the vehicle hold flag. V2 adds the three empty catalog tables. Preserve the applied V1 and V1.1 scripts, whose Flyway checksums are `-449873355` and `-1944534620`. Run fresh, upgrade and restart verification on disposable PostgreSQL 17. [Migration inventory](../../../../../../docs/database/DATABASE_DESIGN.md#flyway-sequence-and-validation) · [V2 physical contract](../../../../../../docs/database/DATA_DICTIONARY.md#v2-physical-contract)

The repeatable foundation probe fixture under `src/test/resources/db/foundation-test-migration` is available only on the test classpath. The foundation tests explicitly include it alongside production migrations on their disposable database.
