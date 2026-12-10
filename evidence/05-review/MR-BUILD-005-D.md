# MR-BUILD-005-D independent acceptance

On 10 December 2026 the developer independently passed **12 of 12 technical verification stages** and **8 of 8 runtime verification stages**. **MR-BUILD-005 is technically accepted within its scope**. This covers route catalog architecture decisions, V2 persistence and the nine catalog REST operations. Git publication awaits developer review and manual commit and push. [Independent developer evidence](../04-test/MR-BUILD-005-D.md)

| Cumulative P0 inventory | Implemented | Independently accepted | Remaining |
| --- | ---: | ---: | ---: |
| REST operations | 23 of 65 | 23 of 65 | 42 |
| Business tables | 7 of 18 | 7 of 18 | 11 |

The accepted automated baseline is **129 tests across 17 suites**. The **120 numbered runtime scenarios** are separate manual verification evidence across nine catalog operations and supporting authentication and lifecycle checks. Codex's earlier C build and smoke remain separately identified. [C execution evidence](../04-test/MR-BUILD-005-C.md)

## Documentation reconciliation

The attached D brief authorized documentation corrections and evidence reconciliation. Codex inspected the implemented PATCH and DecimalId validation and corrected the catalog OpenAPI to match them. The PATCH schema distinguishes omitted coordinates, an all-numeric pair and an all-null pair, while the service applies reference-based geometry immutability. The DecimalId schema constrains syntax and length and documents server enforcement of the signed BIGINT ceiling. [OpenAPI contract](../../docs/api/route-catalog.openapi.yaml) · [Human-readable contract](../../docs/api/API_CONTRACTS.md#mr-build-005-c-catalog-contract)

The OpenAPI file parsed as 3.1.0 with all nine expected operations and 91 resolvable internal references. Separately, Ajv 8.18.0 validated and compiled all 14 component schemas against JSON Schema Draft 2020-12 and passed 17 PATCH payload cases and 13 DecimalId syntax cases. The schema deliberately accepts an in-format 19-digit overflow string, which the server rejects. The checks cover the component schemas and the tested payloads. Full OpenAPI document conformance was outside this check.

The read-only baseline matched 28 tracked modified files and 31 untracked files, with an empty staging area. Local `HEAD` and local `origin/main` stayed at `19ca288c2c38ef98c2fad6957f2cc2ad0922a709`. Static archive inspection matched the developer's JAR digest and verified all three packaged migrations against source. The documentation pass did not rerun Maven or start the application or database. [Publication status](../07-ship/README.md)

## Remaining verification and release gates

Successful new-route creation after location reactivation was outside the independent runtime scenarios. The restart comparison covered persisted table rows through application shutdowns and restart. PostgreSQL restart durability, sequence counters and comprehensive database configuration remain outside that evidence. The targeted archive inspection and local timings have limited scope. The Mockito dynamic-agent warning remains a maintenance observation.

MR4-D08 trip safety, the remaining P0 workflows, production security and audit governance, formal performance checks, deployment, and field validation remain open. The technical acceptance covers the catalog increment. [Readiness checklist](../../docs/architecture/IMPLEMENTATION_READINESS_CHECKLIST.md) · [Implementation roadmap](../../docs/requirements/IMPLEMENTATION_ROADMAP.md#mr-build-005--route-catalog-and-versioning)
