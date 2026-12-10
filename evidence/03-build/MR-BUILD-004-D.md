# MR-BUILD-004-D build evidence

Implementation recorded 9 December 2026. Independently technically accepted on 10 December 2026.

The developer supplied the prompt **MR-BUILD-004-D — Administrator Management, Transactional Auditing and Revision-Safe Governance** as an attachment in the Codex chat. The chat did not expose a model name or reasoning setting for this execution record.

The starting branch was `main`. HEAD and local `origin/main` both resolved to `a0cf18e2ece1b18fc25a3fcdc493bd68367fa01d`. The working tree contained 33 tracked changes and 29 individual untracked files, with an empty Git index. A, B and C were independently accepted. The starting regression baseline was 82 tests, 10 P0 business APIs and four domain tables.

## Scope and decisions

| Operation | Implementation |
| --- | --- |
| GET `/api/v1/admin/drivers` | Database filtering by required `approvalStatus`, ascending driver ID and database pagination. |
| PATCH `/api/v1/admin/drivers/{id}/approval` | Locked revision check and approved status transitions, including reinstatement and suspension. |
| GET `/api/v1/admin/vehicles` | Database pagination in ascending vehicle ID with optional conjunctive driver and verification filters. Active, inactive, held and rejected rows can match. |
| PATCH `/api/v1/admin/vehicles/{id}/verification` | Locked verification and independent hold changes. Explicit VERIFIED requires positive verified capacity. An administrator cannot write the owner-controlled `active` flag. |

The D brief supersedes the earlier draft that included `active` in the administrator PATCH. The remainder of the approved D01–D08, E01–E08 and SG-01–SG-05 contract uses the accepted revision, audit, compatibility and safety decisions. No dependency or schema change was needed. Git publication and later workflow enablement remain separately gated. [Architecture addendum](../../docs/decisions/MR-BUILD-004-ARCHITECTURE-ADDENDUM.md)

Lists are read-only Spring transactions using database pages. They default to page 0 and size 20, cap size at 100 and use the approved management DTOs. The boundary rejects unsupported or repeated query parameters and validates the signed 32-bit pagination offset before invoking JPA. Decimal IDs and revisions use the approved Long range. The existing 8,192-byte limit, strict JSON parser and sanitized RFC 9457 responses apply.

Both writes use READ COMMITTED and a five-second PostgreSQL transaction-local lock timeout. Approval locks the driver profile. Vehicle administration resolves the scalar owner ID, locks the profile, and then locks the vehicle within that owner's scope. A stale revision fails before transition and no-op evaluation. Effective commands advance the resource revision once. A current-revision no-op preserves timestamps and has no audit side effects.

Approvals and reinstatements store the current administrator and server UTC timestamp and reset availability to false. Leaving APPROVED clears current metadata, and historical values remain in audit. To keep the response, audit and row consistent, the server represents approval time at PostgreSQL microsecond precision. Verification and hold are independent and the owner keeps ordinary active control.

Only an active account with the current persisted ADMIN role may reach the four exact method and path combinations. The same allowlist applies to protected bearer resolution and CORS. Existing token settings and the approved response DTOs are unchanged. Each effective write flushes the resource and invokes the typed MANDATORY audit writer before commit. The event captures actor, target, reason and before/after resource snapshots with revisions. Failure of either write rolls back the transaction.

## Exact production Java inventory

Paths below are relative to `backend/src/main/java/com/manaroute`.

| Added | Modified |
| --- | --- |
| `admin/AdminInput.java` | `audit/AuditWriter.java` |
| `admin/AdminPage.java` | `common/api/ApiProblems.java` |
| `audit/AuditReason.java` | `driver/DriverProfile.java` |
| `common/persistence/PostgresLockTimeout.java` | `driver/DriverProfileRepository.java` |
| `driver/AdminDriverController.java` | `driver/OwnDriverProfile.java` |
| `driver/AdminDriverService.java` | `identity/ApiBodyLimit.java` |
| `vehicle/AdminVehicleController.java` | `identity/SecurityConfiguration.java` |
| `vehicle/AdminVehicleService.java` | `vehicle/Vehicle.java` |
| | `vehicle/VehicleRepository.java` |

## Exact test Java inventory

Paths below are relative to `backend/src/test/java/com/manaroute`.

- Added `admin/AdminInputTest.java`.
- Added `identity/PostgresAdministrationTest.java`.
- Modified `identity/PostgresDriverManagementTest.java` to keep its default-denial assertion on unpublished `GET /api/v1/admin/audit-logs` after D introduced the driver queue. The D suite checks wrong-role denial against all four new operations.

Both production migrations, the five identity and five owner API contracts, the accepted identity and owner OpenAPI and Postman files, and the preceding acceptance evidence were preserved.

## Independent developer acceptance

The developer accepted all four APIs in the scope table on 10 December 2026. The independent build passed 102 of 102 tests, up from 82 in MR-BUILD-004-C. Two disposable PostgreSQL smoke sessions passed 36 of 36 selected scenarios. The developer inspected nine audit events across those sessions and verified four restart persistence checks. [Independent execution evidence](../04-test/MR-BUILD-004-D.md#independent-developer-acceptance)

MR-BUILD-004-A, B, C and D are technically accepted. The working tree implements 14 of 65 P0 business APIs and four of 18 P0 domain tables. All 14 implemented APIs are independently accepted. Overall MR-BUILD-004 publication awaits separate authorization.

[Administrator OpenAPI](../../docs/api/admin-management.openapi.yaml) · [Postman collection](../../tests/postman/MR-BUILD-004-D.postman_collection.json) · [Test evidence](../04-test/MR-BUILD-004-D.md) · [Review evidence](../05-review/MR-BUILD-004-D.md)
