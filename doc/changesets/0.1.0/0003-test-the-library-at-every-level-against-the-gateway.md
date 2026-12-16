# GH-3 Test the Library at Every Level against the Gateway

**Milestone:** OS-1

## Goal

Give the library the core of the test framework of ADR-32 (maintainer, 2026-12-16): a gateway contract kit that keeps
the recording stand-in honest against the real gateway, the pinned gateway build, the shared reusable test
environment, Cucumber at two levels, the architecture rules, and the CI pipeline that runs them. The module for client
applications and the deeper checks follow in `give-client-applications-the-test-kit-of-the-library`.

## Design (confirmed by the maintainer, 2026-12-16: D1 to D5)

* The gateway contract kit: one JUnit suite of what the library relies on (the `sgc:` markers, `INSERT 0 0` and
  `W-SGC-96`, `E-SGC-94`, `E-SGC-93`, routing, the checks of buffered writes, and OI-13's contract tests of graph
  statements), run against `GatewayStandIn` on every build and against the real gateway in the profile
  `sql-gateway-composer`.
* **D1:** `semantic-graph-test` holds `GatewayStandIn` (answering, or forwarding to a real gateway) and
  `GatewayContract`; `semantic-graph-gateway-it` holds the integration tests, compiled and run only in the profile, and
  always in the build so the trace sees their tags.
* **D2:** `sql-gateway-composer.commit` pins the reference project; `scripts/build-pinned-gateway.sh` builds it from a
  fresh clone, and CI caches the build by that commit, instead of an image (ADR-32 changed).
* **D3:** `ci.yml` on every pull request and push to `main`; `gateway-it.yml` daily, on demand, and on a change of the
  pin, the script, or the integration tests.
* **D4:** one database container, reused where Testcontainers reuse is enabled and purged at each start; a schema and a
  role per test class.
* **D5:** `CoreArchitectureTest`.
* **Error codes (maintainer, 2026-12-16):** `ErrorMessage` accepts only `E-SGR-` and `W-SGR-` codes;
  `GatewayCodesArchitectureTest` keeps the gateway's codes out of the strings of the production code; ADR-15 says that
  SGC is the gateway's prefix; the translator's quoting tag became `$sgr# GH-3 Test the Library at Every Level against the Gateway

**Milestone:** OS-1

## Goal

Give the library the core of the test framework of ADR-32 (maintainer, 2026-12-16): a gateway contract kit that keeps
the recording stand-in honest against the real gateway, the pinned gateway build, the shared reusable test
environment, Cucumber at two levels, the architecture rules, and the CI pipeline that runs them. The module for client
applications and the deeper checks follow in `give-client-applications-the-test-kit-of-the-library`.

## Design (confirmed by the maintainer, 2026-12-16: D1 to D5)

* The gateway contract kit: one JUnit suite of what the library relies on (the `sgc:` markers, `INSERT 0 0` and
  `W-SGC-96`, `E-SGC-94`, `E-SGC-93`, routing, the checks of buffered writes, and OI-13's contract tests of graph
.
* The pinned gateway: one file names the reference project's commit; a script builds the gateway, its driver, and its
  test support from a fresh clone of that commit, and the gateway runs from an image tagged by the build's hash.
* One shared, reusable database container per machine, each test in a schema and role of its own (as the reference
  project does).
* Cucumber glue that runs against the stand-in, and against the real gateway when tagged `@gateway`.
* ArchUnit rules: the core modules import no ORM and no framework.
* **The CI pipeline (G2, maintainer, 2026-12-16):** a GitHub Actions workflow runs `./mvnw verify` on every pull request
  and push to the default branch, and a daily job (and every change of the pinned commit) builds the gateway from the
  pinned commit and runs `./mvnw verify -Psql-gateway-composer`. It needs no secret: the tests generate their own
  passwords.
* **Split (G3, maintainer, 2026-12-16):** the module `semantic-graph-test` for client applications, golden files,
  jqwik, and PIT moved to `give-client-applications-the-test-kit-of-the-library`.
* **Security:** generated passwords only, handed over as owner-only files; no secret in a test report, a log, or the
  workflow.

## Dependencies

* `prove-the-generated-statements-through-a-real-gateway`

## Demo Slice (the driving example)

The driving example's scenarios run at both levels in CI, against the stand-in and against the real gateway.

## Acceptance Criteria

* The contract kit passes against the stand-in and against the real gateway; a changed answer of the gateway fails it.
* A test writes and reads an aggregate through a real gateway with `SemanticGraphTemplate` and with the optional
  Hibernate adapter (G1, maintainer, 2026-12-16: through the library's own repository in
  `write-aggregates-asynchronously-with-idempotency-keys`).
* The scenarios of `gateway-persistence-configurer` run at both levels.
* The ArchUnit rules fail a core module that depends on Hibernate or Spring.
* A pull request whose build or trace fails is red in GitHub; the daily job runs the integration tests against the
  gateway of the pinned commit, and a changed pin runs them at once.

## Tasks

- [x] Write the contract kit, the pinned gateway build, and the shared environment.
- [x] Run the acceptance glue at two levels; add the ArchUnit rules.
- [x] Add the GitHub Actions workflow and its daily job.
- [x] Promote ADR-32 to `draft`.
- [x] Run `./mvnw verify`; record the acceptance evidence.

## Trace Targets

* dsn~tests-of-a-library-on-a-deployed-gateway~1

## Planning Audit

Overall: PASS

Sources read: this issue, ADR-32, ADR-16, ADR-33, the GH-1 changeset and its `GeneratedStatementsThroughTheGatewayIT`,
backlog 007, 012, and 019, open issue OI-13, `PLAN.md` (gap review of 2026-12-16, before the merge of GH-1).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | each criterion has its test kind named in the design | |
| trace-targets-exist | REQUIRED | PASS | `dsn~tests-of-a-library-on-a-deployed-gateway~1` (ADR-32) exists | |
| dependencies-done | REQUIRED | PASS | G1 confirmed: the aggregate is written with `SemanticGraphTemplate` and the Hibernate adapter here; through the library's own repository in `write-aggregates-asynchronously-with-idempotency-keys` | |
| open-questions-resolved | REQUIRED | PASS | G2 confirmed: this issue adds the CI workflow and its daily job | |
| scope-stays-in-bounds | FLAG | PASS | G3 confirmed: the client module and the deeper checks moved to `give-client-applications-the-test-kit-of-the-library` | |
| failure-paths-tested | FLAG | PASS | "a changed answer of the gateway fails it"; OI-13's contract tests are the first entries | |
| one-semantic-model-for-every-store | FLAG | PASS | contracts cover SQL and the graph | |
| through-the-gateway | FLAG | PASS | the real level runs every statement through the gateway | |

## Contract

* Precondition: a data source that is the answering stand-in or the real gateway's PostgreSQL protocol.
* Postcondition: every rule of `GatewayContract` gives the same answer on both.
* Invariant: the stand-in never answers what the gateway does not; a rule learned from the gateway goes into the contract.
* Interruption: without the gateway's jar the integration tests fail with a message that names
  `scripts/build-pinned-gateway.sh`; a reused container is purged at the start of the next run.

## Acceptance Evidence

| Criterion | Evidence | Result |
|---|---|---|
| The contract kit passes against the stand-in and the real gateway; a changed answer fails it | `GatewayStandInContractTest` 5/5, `RealGatewayContractIT` 5/5; the first real run failed the stand-in's rule for `E-SGC-93` (the gateway lets a marked read through and refuses a write that is no plain write), and both sides were corrected | Verified |
| A test writes and reads an aggregate through a real gateway with `SemanticGraphTemplate` and Hibernate | `GeneratedStatementsThroughTheGatewayIT` (Hibernate's asynchronous write awaited and read back; the template's SQL and graph queries), in a schema of its own | Verified |
| The scenarios of `gateway-persistence-configurer` run at both levels | `PersistenceCucumberTest` 9 scenarios on the stand-in; `PersistenceThroughTheGatewayCucumberIT` the 2 tagged `@gateway`, the scenarios that send statements; the others only configure Hibernate | Verified |
| The ArchUnit rules fail a core module that depends on Hibernate or Spring | `CoreArchitectureTest.failsACoreClassThatDependsOnHibernateOrSpring`, and the core passes | Verified |
| A failing pull request is red in GitHub; the daily job runs the integration tests against the pinned gateway, and a changed pin runs them at once | `.github/workflows/ci.yml`, `gateway-it.yml` (zizmor: no findings); `scripts/build-pinned-gateway.sh` built 0.1.2 at `303e989` locally; `./mvnw clean verify -Psql-gateway-composer`: 75 tests, 13 integration tests, no trace defect in 227 items | Unknown until the workflows' first run on GitHub |
