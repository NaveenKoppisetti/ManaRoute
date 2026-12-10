# API authorization and disclosure matrix

**Approved P0 contract.** See the [endpoint inventory](API_CONTRACTS.md) and [security architecture](../architecture/SECURITY_ARCHITECTURE.md). All authenticated access requires a current active user. Derive actor from the validated principal. PUB means public, AUTH authenticated, P passenger, D driver, A admin and O owner. D is qualified by assignment or eligibility in each row. Use 401 for failed authentication, 403 for role/eligibility failure and 404 for a private object outside the caller's resource scope.

| Endpoint family | Minimum permission | Response and restrictions |
| --- | --- | --- |
| Auth registration/login | PUB, throttled | User responses limited to the registrant. Public registration sets PASSENGER or DRIVER only. Return generic login errors and no bearer token logging. |
| GET/PATCH users/me | AUTH, self | Allow listed profile fields only. Never expose credential hashes or allow role changes. |
| Locations/routes reads | PUB | Active rows by default. Validate explicit bearer credentials. Inactive detail requires a current ADMIN, and a non-ADMIN sees the same 404 for concealed and missing detail. An ADMIN is required when either value of `includeInactive` is supplied. Return demo flags. |
| Driver self profile and vehicles | D, self | All active driver accounts can read their own profile and vehicles. Enabling availability requires APPROVED. Creation and editing follow the actor and state permissions below. |
| Driver dashboard and own trips | D, self | Own status and operational trips. Keep the dashboard deferred until real trip and booking data exists. Pending drivers can use their self-profile and vehicle reads for onboarding status. |
| Trip create/confirm/start | D, approved, eligible and assigned where existing | Active, verified vehicle owned by the driver and clear of administrative hold. Check current eligibility and schedules. |
| Trip fare GET/PUT and manifest | D, assigned | Driver fare list and optional server-priced party preview for owned trip, modifications only before confirmation. Manifest limited to assigned operational trip and minimum fields. No contacts, private reports or secrets. |
| Trip stop actions and walk-in | D, assigned and operationally authorized | Validate trip state and role. Account, driver or unsafe vehicle revocation blocks further boarding and follows the safety handoff. Allow safe alighting for an authenticated assigned driver as provided by the handoff rules. Existing obligations stay visible to owners and authorized administrators. |
| Trip cancel/interrupt | Assigned D or A | Allow explicit safety closure with reason and audit even if driver/vehicle approval has changed, subject to account access. Admin can reconcile when driver access is revoked. |
| Trip summary, discovery, availability, reference fares | PUB | Public-safe route, vehicle type, fare and availability fields. Committed/active trip details and the pair-specific closure state can be viewed even after online booking closes. Exclude passenger or driver personal data and any location tracking. |
| Online booking and list | P, self | Quote owned by caller; only own bookings listed. Owner cancels within allowed phase. |
| Booking detail and boarding/drop/no-show | O, assigned D or A for detail; assigned operational D for actions | Minimized driver/admin booking DTO. Boarding actions require assignment, valid trip/stop and operational eligibility. |
| Requests and passenger proposals | P, self | Only own requests, linked booking and offers. Request cancellation before matching; booking cancellation afterward. Reject or accept owned offer only. |
| Demand groups and commit | D, approved and available, with active, verified owned vehicle and no hold | Aggregates only. Commitment returns trip and driver-safe offer summaries without passenger identities. |
| Proposal withdraw | D, assigned | Own trip offers only. Unaccepted offer transitions only, with no impact on booked seats. |
| Quote create/read | P, self | Only own quote and its fare comparison. Proposal quote is usable only through its proposal. No-store. |
| Admin vehicles, driver approval, catalog and reference fares | A | Audit effective writes. Catalog retirement and effective location active-state changes require operator reasons. Catalog creation, successor activation and metadata-only changes use typed server causes. Verify vehicle capacity independently of driver-submitted values. No public admin provisioning. |
| Reports | P, own eligible booking/report, or A for review | Owner list scoped to caller. Driver receives no private report. Admin sees minimum data needed to resolve and can update status. |
| Tracking and ETA (P1) | Assigned D writes; approved authorized participant reads | Deferred. Verify active trip, active consent, viewer assignment or eligible own booking, freshness and opt-out. Never include in public trip data. |
| Bus schedules and analytics (P1) | Public bus reads; A for bus writes and analytics | Deferred. Show bus provenance. Analytics are aggregated and respect privacy. |

Negative tests cover wrong role, cross-owner reads and mutations, wrong driver, pending or suspended driver, unverified vehicle, deactivated account, private report exposure, and unauthorized approval. Add participant and consent tests if P1 is approved.

## MR-BUILD-004 actor and state permissions

All allowed driver actions below require a current active DRIVER and a resource resolved within the caller's own profile. Use the same 404 for missing and foreign private vehicles. Keep admin attribution tied to the current active ADMIN principal. Driver suspension restricts operational actions while account deactivation denies protected access.

| Current actor | Read own profile and vehicles | Enable availability | Submit or materially edit own vehicle | Ordinary active change | Admin approval, verification or hold |
| --- | --- | --- | --- | --- | --- |
| DRIVER / PENDING | Yes | No | Yes | Yes, subject to the future trip gate | No |
| DRIVER / APPROVED | Yes | Yes | Yes | Yes, subject to the future trip gate | No |
| DRIVER / REJECTED | Yes | No | Yes, for fresh review | Yes, subject to the future trip gate | No |
| DRIVER / SUSPENDED | Yes | No | No until reinstatement | Only explicit `active=false` with no other writable field | No |
| ADMIN | Uses admin queues | No | No | Owner-controlled only | Yes, with applicable transition, locked review revision, reason and durable audit for effective writes |
| PASSENGER or other active role | No | No | No | No | No |
| Missing or inactive account | 401 | 401 | 401 | 401 | 401 |

MR-BUILD-004-C enforces the driver permission rows and permits every active driver to disable availability. For a suspended driver, `active=false` must be the sole writable vehicle field. Providing `active=true` or a material field is denied even when its value would be unchanged, and the command applies no partial change. Explicit deactivation can be a no-op. MR-BUILD-004-D permits the two queue reads and two review writes listed in the administrator OpenAPI. Each uses the current persisted ADMIN role and active status. Unpublished routes and methods remain denied. Once trips exist, an incompatible voluntary disable still requires reconciliation. The future safe-alighting and closure permissions continue to depend on current authentication, trip assignment and the action rules. [Trip and demand release gate](../architecture/DOMAIN_STATE_MACHINES.md#trip-and-demand-release-gate)
