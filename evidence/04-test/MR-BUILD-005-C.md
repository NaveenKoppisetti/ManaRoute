# MR-BUILD-005-C execution evidence

## Java 21 regression build

Codex selected Homebrew OpenJDK **21.0.9** explicitly with `brew --prefix openjdk@21` and confirmed Apache Maven **3.9.11** through the Maven Wrapper. A first targeted catalog and identity run exposed PostgreSQL `lower(bytea)` for the absent location filter. The corrected code selects a dedicated unfiltered query when search is omitted.

`./mvnw -B -ntp clean verify` from `backend/` reported **BUILD SUCCESS** at **13:16:58 IST on 10 December 2026**. Maven reported **01:05 min**. Surefire reported **129 tests across 17 suites** with **0 failures, 0 errors and 0 skips**, including all 113 accepted baseline scenarios and 16 new catalog scenarios. Testcontainers ran PostgreSQL 17. Expected negative tests produced sanitized problem responses and the deliberate Hibernate schema-validation rejection. The existing Mockito/Byte Buddy dynamic-agent advisory remains.

| Area | Executed verification |
| --- | --- |
| Locations | Canonical creation, duplicate code, Unicode and demo fields, PATCH omission and clearing, invalid coordinates, operator reasons, effective and no-op audit, geometry protection for historical references, and preserved location names in stop responses. |
| Routes | Two-to-fifty stops, array order and gap checks, repeated locations, origin and increasing offsets, distance checks across nulls, estimate consistency, missing and inactive locations, type validation, fixed terminals, retained stop IDs, historical family handles, exact retirement, reopening and safe overflow. |
| Reads and security | Active lists, admin inactive access and concealment, exact paths and methods, persisted role and account checks, explicit invalid bearer rejection, exact-origin preflight, intermediate and reverse OD matching, rejection of cross-version pairs, literal search, pagination, strict JSON, decimal-string IDs above the JavaScript safe integer range, and both request-body limits. A blocked successor left only the prior committed route visible to the public query. |
| Audit and concurrency | Five typed actions, target and authenticated actor, typed snapshots and reason source, no rejected/no-op audit, rollback after audit or stop insertion failure, and unchanged old-version state on failure. Independent transactions observed PostgreSQL blocking for duplicate creation, the location geometry/reference race in both orders, competing successors, and retirement versus successor. Lock timeout returned a sanitized retryable response. |

## Packaged artifact and runtime

The executable JAR SHA-256 was `1095cec31e1c5181cdc765a553309c4c63b605be4b5ba42853da79fde9752336`. ZIP inspection found exactly three production SQL migrations and verified each matched its source bytes. The inspected application entry names contained no test fixtures, test classes, environment file or common private-key file type.

| Migration | Source and packaged SHA-256 | Observed Flyway checksum |
| --- | --- | ---: |
| V1 | `0151a67535225ff4f30292665c9a0e68a4f2bd69a212ad0a3c84b2248be7a96d` | `-449873355` |
| V1.1 | `c03b55d7e25ab54961f638702138357d0479a8a2cfe5bcb587e1fa87da99f77b` | `-1944534620` |
| V2 | `0dab3ad3849e9aa1be4a08acf43b3b6680129f23b7390e958dacfc827d09bd9d` | `-634440570` |

Codex started a uniquely named disposable PostgreSQL **17.12** container using `docker run --rm`, tmpfs storage and loopback port **5433**. The executable ran on loopback port **54532** with generated temporary process inputs. Both health checks returned **200 UP**. Startup took **4.023 s** and restart took **3.922 s** in the local smoke environment.

The script passed **42 HTTP status checks plus two health checks**, with content assertions. It exercised all nine catalog operations and existing registration, login and self-profile operations. Checks included wrong-role and invalid bearer denial, administrator inactive read, directional and intermediate OD queries, geometry freeze, successor creation, stale retirement conflict, exact retirement and reopening through a retained version ID. All five audit actions and the operator-reason count matched expectations. After restart, Flyway reported no migration needed. Administrator login and active and historical route reads passed, and all eight table-row fingerprints matched. Final counts were three users, one driver profile, one vehicle, 11 audit rows, four locations, four route versions, 13 route stops and three Flyway history rows.

The JAR stopped, its temporary logs and credentials were discarded, and the disposable database was removed. Both loopback ports were released. Original PostgreSQL container `27ffda11c949` remained exited with identical start, finish and volume metadata. The packaged smoke used a Python HTTP driver. The supplied Postman collection is an independent verification aid.

These results record Codex verification at the C checkpoint. The developer's later independent run used a separately built executable and has its own results and runtime counts. [C build evidence](../03-build/MR-BUILD-005-C.md) · [C review evidence](../05-review/MR-BUILD-005-C.md) · [D independent verification](MR-BUILD-005-D.md)
