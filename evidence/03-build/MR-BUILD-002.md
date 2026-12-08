# MR-BUILD-002 — Build evidence

**8 December 2026 · Branch `main` · Baseline `b2bc600c12a0c32a024f1b536a4f8e5a2226bce1`**

The developer authorized the attached prompt “ManaRoute — Identity and Vehicle Database Foundation.” Its objective was to “Implement only the first three approved domain tables” and “Preserve the existing backend foundation and security behavior.” The full prompt remains in the MR-BUILD-002 chat attachment. Execution used Codex. The exact model variant and reasoning effort were unavailable from the task context.

The working tree was clean at the approved revision before editing. This increment implements the persistence portion of FR-01 and US-001/002, with constraints relevant to BR-015/020 and T-DB. PD-06 governs schema and lock behavior. PD-08 governs the existing default-deny security boundary and later authentication work. See the [traceability matrix](../../docs/requirements/TRACEABILITY_MATRIX.md) and [approved decisions](../../docs/decisions/APPROVED_TECHNICAL_BASELINE.md).

## Physical schema

All three tables use generated-always BIGINT primary keys. PostgreSQL generates the IDs. Required fields are explicitly `NOT NULL`. `created_at` and `updated_at` use TIMESTAMPTZ and map to Java Instant. Hibernate sources both timestamps from PostgreSQL during inserts and updates `updated_at` on mapped changes. Direct SQL writers provide their own timestamps.

| Table | Physical fields | Named constraints |
| --- | --- | --- |
| `users` | `id`, `full_name VARCHAR(100)`, `email VARCHAR(254)`, `password_hash VARCHAR(255)`, optional `phone VARCHAR(32)`, `role VARCHAR(16)`, `is_active BOOLEAN`, timestamps | `pk_users`, `uq_users_email`, `ck_users_email_normalized`, `ck_users_role` |
| `driver_profiles` | `id`, `user_id BIGINT`, `approval_status VARCHAR(16)`, `is_available BOOLEAN`, optional `approved_by_user_id BIGINT`, optional `approved_at TIMESTAMPTZ`, timestamps | `pk_driver_profiles`, `uq_driver_profiles_user`, `fk_driver_profiles_user`, `fk_driver_profiles_approver`, `ck_driver_profiles_approval_status` |
| `vehicles` | `id`, `driver_id BIGINT`, `registration_number VARCHAR(32)`, `vehicle_type VARCHAR(16)`, `passenger_capacity INTEGER`, `verification_status VARCHAR(16)`, `is_active BOOLEAN`, timestamps | `pk_vehicles`, `uq_vehicles_registration`, `uq_vehicles_id_driver`, `fk_vehicles_driver`, `ck_vehicles_registration_normalized`, `ck_vehicles_type`, `ck_vehicles_passenger_capacity`, `ck_vehicles_verification_status` |

- Phone and registration match the approved 32-character API limits. VARCHAR(16) fits the approved enum labels and keeps database checks aligned with JPA string enums. INTEGER maps to Java `int` for a whole passenger count with a positive lower bound. `approved_by_user_id` identifies the approving user account.
- The checks reject empty identifiers and require lowercase emails, uppercase registrations and no leading/trailing ASCII whitespace. Case conversion uses the database's locale. Internal characters and registration separators are preserved. The unique keys apply to those canonical values. Services must canonicalize and validate input before saving or querying.
- `uq_vehicles_id_driver` supplies the referenced key for the future trip ownership FK. `idx_vehicles_driver_id (driver_id, id)` serves owner lists in stable ID order. `idx_driver_profiles_approver` indexes non-null approver IDs to support reverse FK checks. The primary and unique constraints supply their own indexes.
- Three FKs restrict deletion while references exist. They do not establish the referenced account's role or the caller's authority. Identity, Driver and Vehicle services own role and ownership checks, approval and permitted-capacity policies, and allowed transitions. Trip and Demand services will enforce operational eligibility and schedule rules. See the [migration](../../backend/src/main/resources/db/migration/V1__identity_and_vehicles.sql), [API contracts](../../docs/api/API_CONTRACTS.md) and [invariant owners](../../docs/database/DATABASE_DESIGN.md#cross-record-constraint-and-owner-map).

## JPA and foundation compatibility

The entities use explicit column mappings, Long identity keys, lazy to-one relationships, and string enums. They expose construction and reads without general-purpose setters or delete methods in the repository interfaces. The repositories support normalized identifier and relationship lookups and creation. The profile and vehicle repositories expose pessimistic row reads by ID. Call those reads within the owning transaction and follow profile-before-vehicle and ascending-ID order. See the [lock matrix](../../docs/architecture/TRANSACTION_AND_LOCK_MATRIX.md).

The test-only entity is outside production entity scanning, and the foundation test explicitly includes it. The foundation suite runs the repeatable probe fixture alongside production V1 from separate locations. The production integration suite uses default migration and entity discovery. Both normal startup paths retain Hibernate validation. See the [backend guide](../../backend/README.md#postgresql-test-isolation).

## File inventory

| Change | Files |
| --- | --- |
| Added production migration | `backend/src/main/resources/db/migration/V1__identity_and_vehicles.sql` |
| Added user persistence | `backend/src/main/java/com/manaroute/user/{UserAccount,UserAccountRepository,UserRole}.java` |
| Added driver persistence | `backend/src/main/java/com/manaroute/driver/{ApprovalStatus,DriverProfile,DriverProfileRepository}.java` |
| Added vehicle persistence | `backend/src/main/java/com/manaroute/vehicle/{Vehicle,VehicleRepository,VehicleType,VerificationStatus}.java` |
| Updated runtime defaults | `backend/src/main/resources/application.yml` to omit PostgreSQL row detail from JDBC exception messages |
| Added and updated tests | Added `backend/src/test/java/com/manaroute/PostgresIdentityVehicleTest.java` and updated `PostgresFoundationTest.java` in the same package |
| Moved test fixtures | `FoundationProbeEntity.java` moved from `com/manaroute` to `fixtures/manaroute` in test sources. `V1__foundation_probe.sql` became `R__foundation_probe.sql` in `backend/src/test/resources/db/foundation-test-migration/`. |
| Updated documentation | `backend/README.md`, `backend/src/main/resources/db/migration/README.md`, `docs/database/DATABASE_DESIGN.md`, `docs/requirements/IMPLEMENTATION_ROADMAP.md`, `docs/requirements/TRACEABILITY_MATRIX.md`, `docs/decisions/AUDIT_RESOLUTION_TRACKER.md` |
| Added evidence | `evidence/03-build/MR-BUILD-002.md`, `evidence/04-test/MR-BUILD-002.md`, `evidence/05-review/MR-BUILD-002.md` |

No dependency changes. See [executed commands and results](../04-test/MR-BUILD-002.md) and [review findings](../05-review/MR-BUILD-002.md).
