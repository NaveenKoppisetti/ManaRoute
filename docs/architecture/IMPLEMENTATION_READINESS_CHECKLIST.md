# Implementation readiness checklist

## Foundation decision

**READY FOR FOUNDATION IMPLEMENTATION after developer authorization to start MR-BUILD-001.** The product policies, schema and locking design, wire identifier contract, and security boundaries are approved. Exact dependency pinning and isolated PostgreSQL setup are part of foundation execution. No production database, hosting decision, or initial Git commit is a dependency of the foundation.

- [x] ADR-001 through ADR-003 and PD-01 through PD-11 approved and reconciled.
- [x] P0/P1 boundaries, IDs, inventories, state models, ownership and transaction rules checked statically.
- [x] MR-BUILD-001 scope and verifications documented in the [roadmap](../requirements/IMPLEMENTATION_ROADMAP.md#mr-build-001--spring-boot-backend-foundation).
- [ ] Authorize and implement MR-BUILD-001, resolve compatible pins and run foundation checks.
- [ ] Implement and verify P0 workflows, including concurrent capacity and offer tests using PostgreSQL 17.
- [ ] Review role and resource disclosure, verify admin bootstrap and signing rotation, and approve actual production security settings and retention.
- [ ] Run named tests, verify migrations, measure warm p95 under two seconds with ten parallel clients, and record cold-start and mobile/accessibility results.
- [ ] Prove clean full-stack Compose startup. Verify cloud terms and both live application services after deployment approval.
- [ ] Obtain separate Git authorization, review publication material, and record the initial revision.
- [ ] Separately validate field operation and obtain approval before any P1 activation.

## Proposed initial Git baseline contents

Review and allowlist root AGENTS.md and README.md, the complete docs tree, genuine evidence and stage READMEs, .gitignore, the placeholder-only .env.example, and the existing PostgreSQL-only compose.yaml. Review project files individually and record the actual first commit only when authorized. Exclude confidential .env, secrets, real personal data, local exports and generated artifacts. Inspect the staged diff and run a confidential-content scan after staging has been separately authorized. An ignored-path check is one control, not a staged-content scan.

## Remaining risks

Runtime constraint and lock behavior need independent database tests. The authorized demo uses fictional data and provides no evidence of real fares or operator adoption. Render and Neon feasibility, the trusted proxy path, production key custody, retention, and live frontend/backend availability remain release checks. See the [audit tracker](../decisions/AUDIT_RESOLUTION_TRACKER.md) and [decision register](../decisions/PENDING_DEVELOPER_DECISIONS.md).
