# MR-BUILD-002 — Review evidence

**8 December 2026 · Baseline `b2bc600c12a0c32a024f1b536a4f8e5a2226bce1`**

| Check | Review outcome |
| --- | --- |
| Schema and history | V1 follows the approved dictionary for the three domain tables. PostgreSQL confirmed the constraints, the vehicle key for the future composite FK, the owner/approver indexes and restrictive delete behavior. The initial production schema contained no seeded credentials. |
| Service boundaries | A user FK verifies row existence and the unique key limits profiles to one per user. The profile owner and approver roles, active-account and administrative authority, caller ownership, valid transitions, verified capacity and operational handoff still require their application services. |
| Lock scope | The read methods are keyed by primary ID. The PostgreSQL contention test verified the lock lasts to transaction end and does not block unrelated rows. Future owning commands need to follow ascending IDs and profile-before-vehicle order and revalidate under lock. |
| Error disclosure | The first successful run exposed a fictional rejected vehicle row in PostgreSQL's exception detail. The production JDBC configuration now suppresses server detail in exception messages. The rerun retained readable constraint diagnostics without row detail. The identity test also confirmed the hash is absent in JSON and `toString()`. |
| Packaging and access | The application JAR contains only the production migration. Both packaged starts passed Hibernate validation. Public health and safe default-deny responses matched the original foundation behavior. |
| Workspace | Compared the change set with the approved clean baseline and ran `git diff --check`. Verified `.env` and `backend/target` ignore rules without opening the confidential file. No Git staging, commit, push or deployment was performed. |

The automated run and packaged checks are recorded in [test evidence](../04-test/MR-BUILD-002.md). The [audit tracker](../../docs/decisions/AUDIT_RESOLUTION_TRACKER.md) records only evidence attributable to this increment. Developer review is pending.

Authentication, operator provisioning and approval workflows are later work. The next proposed increment is identity application services and authentication under PD-08, with T-AUTH checks and separate authorization. See the [roadmap](../../docs/requirements/IMPLEMENTATION_ROADMAP.md#mr-build-002--identity-and-vehicle-database-foundation).
