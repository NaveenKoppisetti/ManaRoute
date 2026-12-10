# MR-BUILD-004-C — Build evidence

**9 December 2026 · Baseline `a0cf18e2ece1b18fc25a3fcdc493bd68367fa01d`**

The developer authorized the attached “ManaRoute — MR-BUILD-004-C: Driver and Vehicle Management APIs” brief. The full prompt is retained in the chat attachment. Implementation used Codex. The selected model variant and reasoning effort were unavailable in the task context. This increment covers FR-01 and FR-03, US-002 and US-009, and BR-015. [Traceability](../../docs/requirements/TRACEABILITY_MATRIX.md#mr-build-004-traceability)

## Precheck and decisions

- Local `main`, `HEAD`, and `origin/main` matched the authorized baseline. The index was clean. The 24 modified tracked files and 13 untracked files matched accepted MR-BUILD-004-A, B, and independent acceptance. Both production migration hashes matched the developer's record.
- The approved API contract specified five operations. It resolved the suspended-driver edge case by permitting only `active=false` in an owner vehicle PATCH. A supplied material field is denied even if canonically equivalent. No unresolved architectural dependency blocked the five operations.
- Reused the persisted-account JWT converter, strict JSON and 8192-byte body handling, named registration uniqueness translation, and scoped PostgreSQL repositories. Extracted the existing PostgreSQL normalization expression and input checks into `RegistrationNumberNormalizer` for public driver registration and owner vehicle writes. Existing identity DTOs, JWT policy and dependencies stayed intact.
- The write transaction locks the driver's profile, then the owned vehicle when applicable, with a five-second transaction-local PostgreSQL lock timeout. A combined patch computes the final state before applying an overflow-checked increment. Verification resets on effective material changes. Owner writes preserve all holds and create no administrator audit events.

## Delivered API

| Operation | Result |
| --- | --- |
| GET `/api/v1/drivers/me` | 200 driver profile, including decimal-string revision |
| PATCH `/api/v1/drivers/me/availability` | 200 current profile. Enable requires approval, and any active driver can disable. |
| GET `/api/v1/drivers/me/vehicles` | 200 owned vehicles in ascending ID order, including inactive, pending, rejected and held vehicles |
| POST `/api/v1/drivers/me/vehicles` | 201 canonical owned AUTO with PENDING verification, active true, no hold and revision zero. The contract has no individual GET and creation returns no Location header. |
| PATCH `/api/v1/drivers/me/vehicles/{id}` | 200 updated or unchanged owned vehicle. An absent or foreign target returns the same 404. |

The original five identity business operations plus these five total **10 of 65**. The domain table count remains four of 18. Administrator actions, dashboard and trip or demand flows remain outside this increment. [OpenAPI](../../docs/api/driver-management.openapi.yaml) · [Postman collection](../../tests/postman/MR-BUILD-004-C.postman_collection.json)

## File inventory

| Area | Created or modified |
| --- | --- |
| Driver package | Added `DriverManagementController.java`, `DriverManagementDtos.java`, `DriverManagementService.java` and `OwnDriverProfile.java`. Updated `DriverProfileRepository.java`. |
| Vehicle package | Added `RegistrationNumberNormalizer.java`, `VehicleManagementController.java`, `VehicleManagementDtos.java` and `VehicleManagementService.java`. Updated `Vehicle.java` and `VehicleRepository.java`. |
| Existing security and API infrastructure | Renamed `identity/IdentityBodyLimit.java` to `identity/ApiBodyLimit.java` and extended its controller scope. Updated `identity/IdentityInput.java`, `identity/IdentityWebConfiguration.java`, `identity/SecurityConfiguration.java`, `common/api/ApiFailure.java` and `common/api/ApiProblems.java`. |
| Tests | Added `identity/PostgresDriverManagementTest.java` and `vehicle/VehicleOwnerEditTest.java`. Updated the superseded denied-route assertion in `identity/PostgresAuthTest.java`. Paths are under `backend/src/test/java/com/manaroute`. |
| Contracts and collection | Added `docs/api/driver-management.openapi.yaml` and `tests/postman/MR-BUILD-004-C.postman_collection.json`. |
| Documentation | Updated `backend/README.md`, `docs/api/{API_CONTRACTS,AUTHORIZATION_MATRIX}.md`, `docs/architecture/{DOMAIN_STATE_MACHINES,IMPLEMENTATION_READINESS_CHECKLIST,SECURITY_ARCHITECTURE,TRANSACTION_AND_LOCK_MATRIX}.md`, `docs/requirements/{IMPLEMENTATION_ROADMAP,TRACEABILITY_MATRIX}.md` and `docs/decisions/AUDIT_RESOLUTION_TRACKER.md`. Added this build record and separate test and review records. |

Verification used the explicit Homebrew OpenJDK 21 environment, the Maven Wrapper, and disposable PostgreSQL 17 containers. [Test evidence](../04-test/MR-BUILD-004-C.md) · [Review evidence](../05-review/MR-BUILD-004-C.md)

## Independent technical acceptance

The developer independently accepted MR-BUILD-004-C after source review, two successful 82-test builds, packaged artifact and startup checks, all 24 numbered manual objectives, PostgreSQL inspection, restart and disposable runtime cleanup. All five published identity operations and all five new driver management operations were exercised. MR-BUILD-004-A, B and C are accepted, covering 10 of 65 P0 business APIs and four of 18 P0 domain tables. The implementation and its acceptance evidence remain unstaged at the published baseline above. Overall MR-BUILD-004 publication remains pending. MR-BUILD-004-D awaits explicit implementation authorization. [Independent execution evidence](../04-test/MR-BUILD-004-C.md#independent-developer-acceptance) · [Review disposition](../05-review/MR-BUILD-004-C.md#independent-developer-acceptance)
