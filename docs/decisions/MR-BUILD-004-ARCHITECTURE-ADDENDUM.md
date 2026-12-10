# MR-BUILD-004 architecture decision addendum

**Approved architecture · 9 December 2026 · MR-BUILD-004-A**

The developer approved MR4-D01 through MR4-D08 after MR-BUILD-004-PRECHECK. The 9 December approval in the MR-BUILD-004-A brief covered documentation. The verified starting revision was `a0cf18e2ece1b18fc25a3fcdc493bd68367fa01d`. The later MR-BUILD-004-B authorization below covers the persistence foundation. Sections marked **PROPOSED — DEVELOPER REVIEW REQUIRED** still describe future design details.

## Decision register

| Decision | Approved policy | Dependency and affected contract |
| --- | --- | --- |
| MR4-D01 | Move `audit_logs` before driver and vehicle administrator writes. Keep the 18 P0 tables and preserve published V1. Use the early migration for the driver and vehicle schema extensions. | V1 represents current state and cannot record durable administrator action history. This supersedes the V7 assignment of `audit_logs` in PD-06's migration plan. [Database design](../database/DATABASE_DESIGN.md#flyway-sequence-and-validation) · [Dictionary](../database/DATA_DICTIONARY.md#v11-physical-contract) |
| MR4-D02 | Apply the approved driver approval, rejection, suspension and reinstatement transitions. Clear current approval metadata on leaving APPROVED, preserve history in audit, and retain own reads for every active driver account. | The original sources listed states without a complete transition graph. Driver suspension affects operational eligibility separately from current-account authentication. [Driver states](../architecture/DOMAIN_STATE_MACHINES.md#driver-approval-and-availability) · [Permissions](../api/AUTHORIZATION_MATRIX.md#mr-build-004-actor-and-state-permissions) |
| MR4-D03 | Allow an active DRIVER to enable availability on their own APPROVED profile. Approval never opts the driver in. Turning off availability governs new demand and preserves existing commitments. | Availability is a driver choice, while trip and demand eligibility require other resources and validations. [Driver states](../architecture/DOMAIN_STATE_MACHINES.md#driver-approval-and-availability) |
| MR4-D04 | Start owned vehicles active and PENDING. Require independent administrator verification, and reset verification on genuinely changed canonical registration or capacity. Preserve one current passenger capacity. | V1 stores one count and one verification state. Approved onboarding distinguishes a submission from permitted capacity. [Vehicle states](../architecture/DOMAIN_STATE_MACHINES.md#vehicle-verification-and-activation) |
| MR4-D05 | Give administrators an independent operational safety hold. Driver changes and verification cannot remove it. Vehicle eligibility requires the hold to be clear. | The ordinary active flag alone lets preference changes and administrative restrictions overwrite each other. [Hold semantics](../architecture/DOMAIN_STATE_MACHINES.md#administrative-safety-holds) · [API contract](../api/API_CONTRACTS.md#mr-build-004-endpoint-reconciliation) |
| MR4-D06 | Protect both administrator reviews with a persisted resource revision and check it against locked current state before changing anything. | A row lock orders writes but does not identify the data an administrator previously reviewed, including changes that restore earlier values. [Revision proposal](../api/API_DESIGN.md#mr-build-004-revision-precondition) |
| MR4-D07 | Retain READ COMMITTED, the global lock order and one owning transaction per command. Effective administrator mutations and their durable audit insert commit or roll back together. | Separate transactions can commit a privileged change without evidence. Locks coordinate approval, availability, editing, verification and holds. [Command matrix](../architecture/TRANSACTION_AND_LOCK_MATRIX.md#mr-build-004-commands) |
| MR4-D08 | Permit development against the trip-free baseline. Gate trip and demand enablement on real eligibility and revocation integration, including preservation and explicit reconciliation of passenger obligations. Keep the dashboard deferred until real trip and booking queries exist. | Driver and vehicle data can be managed early. Safe revocation of existing trips requires trip, booking, proposal and segment data. [Trip release gate](../architecture/DOMAIN_STATE_MACHINES.md#trip-and-demand-release-gate) · [Release checklist](../architecture/IMPLEMENTATION_READINESS_CHECKLIST.md#mr-build-004-and-trip-release-gates) |

ADR-001 through ADR-003 and PD-01 through PD-11 remain in force. The addendum supersedes the former placement of audit in V7, clarifies that dependent writes wait for their required migrations, and adds the safety hold to operational vehicle eligibility. It clarifies the earlier availability acceptance language for enabling the flag. Status decisions and any published identity contract changes beyond this approval require explicit review. The nine management operations are already in the P0 inventory. The [endpoint reconciliation](../api/API_CONTRACTS.md#mr-build-004-endpoint-reconciliation) adds no routes or keyed creation commands.

## Durable audit and bootstrap

An effective administrator approval or vehicle mutation records the authenticated administrator's user ID, action, target type and ID, safe previous and resulting values, a bounded reason and a server-generated UTC timestamp. The owning service inserts the event in the same transaction. An audit failure rolls back every command effect. Audit records exclude credentials, JWTs, signing keys, password hashes and unnecessary personal information. Application access is append-only. Database privilege enforcement, operational access and retention need verification before release.

The [physical audit and extension design](../database/DATA_DICTIONARY.md#v11-physical-contract) is approved. The published bootstrap command still logs successful creation after commit. For the separately authorized future integration, the developer accepted `actor_user_id = NULL`, `initiatorType = OPERATOR_COMMAND`, the newly created administrator as the target, and the actual database-generated event time. Append the event within the account creation transaction. The protected operator invocation supplies attribution. A no-op repeat creates no bootstrap event. Naming an individual operator would need a trusted attribution source and separate policy approval. Any approved attestation for earlier provisioning uses its actual recording date and keeps that date distinct from the original action.

## MR-BUILD-004-B engineering approval

The developer's MR-BUILD-004-B brief confirms MR4-E01 through MR4-E08, SG-01 through SG-05, and the approved V1.1 schema and compatibility design. This authorizes the single V1.1 migration, explicit overflow-safe domain revisions, independent hold persistence, and an insert-only typed audit writer. Published V1, identity responses and bootstrap behavior remain the compatibility baseline. Implementing management commands, their HTTP revision precondition, and trip and demand safety integration still requires the relevant increment's authorization.

| Safeguard | MR-BUILD-004-B implementation |
| --- | --- |
| SG-01 | `AuditWriter` uses Spring MANDATORY propagation to join the command transaction. |
| SG-02 | Typed server-side snapshots and fixed event identifiers generate the JSON. Reasons are bounded. Future administrator interfaces must instruct operators to enter brief operational reasons without credentials or unnecessary personal data. |
| SG-03 | New rows start at zero. A genuine change advances the explicit revision with overflow checking before changing state. A no-op leaves the revision intact. |
| SG-04 | Preserve published V1 and upgrade existing business values and timestamps in place. Existing revisions start at zero and vehicles start without an administrative hold. |
| SG-05 | Runtime persistence failures propagate. PostgreSQL tests prove that a rejected audit insert rolls back a domain change that has already been flushed. |

[Build evidence](../../evidence/03-build/MR-BUILD-004-B.md) · [Test evidence](../../evidence/04-test/MR-BUILD-004-B.md) · [Review evidence](../../evidence/05-review/MR-BUILD-004-B.md)

## MR-BUILD-004-D engineering approval

The D brief authorizes the two administrator queues and two administrator review commands. D applies MR4-D01 through D07 with the accepted V1.1 and audit foundation. A positive verified capacity is required exactly when `verificationStatus=VERIFIED` is explicit. Hold-only and combined verification-and-hold updates are permitted. The ordinary `active` field remains owner-controlled. MR4-D08 remains a release gate for trips and demand.

[Administrator contract](../api/admin-management.openapi.yaml) · [Verification evidence](../../evidence/04-test/MR-BUILD-004-D.md)

## Design decisions still open

**PROPOSED — DEVELOPER REVIEW REQUIRED.**

| Area | Recommendation and review point |
| --- | --- |
| Production audit operation | Confirm production database grants, authorized audit access and retention before release. |
| Permissions before MR-BUILD-004-C | Permit explicit `available=false` for every active driver, and limit a suspended driver's vehicle PATCH to `active=false` subject to the future trip gate. Confirm default query paging and ascending ID order. |
| Review semantics authorized for MR-BUILD-004-D | The developer brief confirms the body `expectedRevision`, management DTOs, hold-only updates, explicit permitted capacity on every `VERIFIED` submission, and the documented reason and problem rules. The authorization reserves `active` for the owner and supersedes the earlier draft that listed it as an administrator field. |
| Combined safety commands before trip enablement | Integrate administrator hold and verification revocations with the safety handoff and verify against actual trip obligations. Any later change to administrator writable fields requires separate developer authorization. |
| Account writes and field operation | Continue checking the current account at request time. Set an account-lock ordering rule before requiring in-flight write revocation. Approve real-world verification procedures and production security and operator attribution at their respective gates. |

[Implementation sequence](../requirements/IMPLEMENTATION_ROADMAP.md#mr-build-004--driver-and-vehicle-management) · [Planned acceptance](../requirements/ACCEPTANCE_CRITERIA.md#mr-build-004-planned-acceptance) · [Audit tracker](AUDIT_RESOLUTION_TRACKER.md)
