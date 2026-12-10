# MR-BUILD-004-C — Review evidence

**9 December 2026 · Agent review**

| Severity | Review area | Disposition |
| --- | --- | --- |
| BLOCKER | Accepted baseline and API scope | Both migration source hashes and packaged bytes matched. The ten implemented business routes are the five accepted identity operations and the five authorized driver operations. No new schema or administrator route was added. |
| HIGH | Authentication and ownership | The five supported method and path pairs share the protected bearer matcher and require the current persisted DRIVER role. Exact CORS method and path registrations preserve origin policy. The owner query locks by both vehicle and profile IDs. PostgreSQL-backed tests prove absent and foreign targets return indistinguishable private 404s. |
| HIGH | Lock ordering, rollback and revisions | The profile lock comes first. The vehicle query retains that lock and bounds waiting in the owning transaction. Tests used controlled independent transactions to prove blocking order, serial revision progression, canonical collision handling and full rollback. The package-private owner mutation does overflow-safe arithmetic before assignment, increments a multi-field command once and leaves a no-op unchanged. |
| HIGH | Permission and hold boundaries | Suspended drivers may deactivate an owned vehicle through a sole `active=false` field and may turn off availability. Equivalent prohibited fields still deny the whole patch. Ordinary activation and material changes preserve holds. A material change resets verification, and no owner command writes administrator audit data. |
| MEDIUM | Request and disclosure boundaries | Strict scalar types, duplicate and unknown-key rejection, request size and path-ID limits were exercised. Registration normalization has one PostgreSQL implementation shared with registration. Existing identity DTOs, JWT verification, rate limiting and bootstrap are unchanged. Management DTOs expose only approved fields. |
| LOW | Regression test routing expectation and coverage | Updated the single superseded assertion that denied the driver profile and kept the denial check on the unpublished dashboard. A second clean run added explicit bounded-lock translation and owner-edit unit verification. Both clean runs passed. Mockito still emits a nonblocking dynamic-agent warning. |

No blocking or high-severity defect remained at the end of the agent review. [Agent execution results](../04-test/MR-BUILD-004-C.md)

## Independent developer acceptance

The developer independently accepted the source review, two clean Java 21 runs with 82 passing tests each, the packaged artifact, all 24 numbered manual objectives, PostgreSQL inspection, restart, and disposable runtime cleanup. The initial Test 18 request returned 403 with the passenger JWT. The corrected driver request returned 400 without an implementation change. The corrected screenshot captured authorization and the response. Its coverage of the submitted payload was incomplete.

The developer accepted the five-second transaction-local lock timeout for this increment and the strict suspended-driver field restrictions. All MR-BUILD-004-A, B and C work is technically accepted. The work and acceptance evidence remain unstaged, with overall publication pending. MR-BUILD-004-D awaits explicit authorization. [Independent test evidence](../04-test/MR-BUILD-004-C.md#independent-developer-acceptance)

## Accepted limitations and deferred gates

- **Locking and input coverage.** The five-second timeout applies to PostgreSQL lock waits within the transaction. A complete request deadline is outside this increment. Additional unknown-length request-body boundary coverage is desirable. The Mockito dynamic-agent warning remains nonblocking.
- **Registration and reproducibility.** Canonical normalization establishes storage consistency. Legal registration and roadworthiness verification are outside its scope. Improving reproducibility of the mutable PostgreSQL image tag remains deferred.
- **Evidence boundaries.** Automated migration tests support historical timestamp preservation. The independent manual checks did not establish it. Postman credential removal was instructed and remains unconfirmed. Targeted artifact exclusions leave comprehensive secret and vulnerability scanning pending.
- **Administrator and trip integration.** Administrator approval, verification, holds, stale-review enforcement and transactional auditing belong to MR-BUILD-004-D. Bootstrap transactional auditing remains deferred. Trip eligibility and passenger obligation enforcement remain release gates.
- **Production release.** Production security, audit grants and privileged-user immutability, retention, full P0 performance, deployment verification and real-world field validation remain pending.

[Release gates](../../docs/architecture/IMPLEMENTATION_READINESS_CHECKLIST.md#mr-build-004-and-trip-release-gates)
