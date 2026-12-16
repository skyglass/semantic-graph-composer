# GH-5 Give Client Applications the Test Kit of the Library

**Milestone:** OS-1

## Goal

Ship the test harness of ADR-32 to client applications: a `@SemanticGraphTest` JUnit extension that starts a real
gateway with its database and gives each test class a schema of its own, and deepen the library's own checks with
golden files, property-based tests, and mutation testing (split from
`test-the-library-at-every-level-against-the-gateway`, G3, maintainer, 2026-12-16).

## Design (confirmed with the maintainer, 2026-12-16)

* **The extension (G1):** GH-3 left `semantic-graph-test` with the recording stand-in and the gateway contract, and the
  real environment (`GatewayEnvironment`) in the test sources of `semantic-graph-gateway-it`, where no client can use
  it. This issue moves the environment into a new published module, `semantic-graph-test-gateway`, and adds
  `@SemanticGraphTest` on top: one shared gateway per test JVM, a schema and role per test class, injected as a
  parameter. The module needs the gateway's driver and test support, which exist only after the pinned gateway build,
  so its code compiles only with `-Psql-gateway-composer`; it stays in every build for the trace, and
  `semantic-graph-test` keeps the stand-in and the contract that every build runs (option A, maintainer,
  2026-12-16). `semantic-graph-gateway-it` then tests through the extension itself.
* **The gateway jar (G2):** the extension starts the gateway from the jar named by `sgc.gateway.jar`; without it, it
  refuses with `E-SGR-TEST-1`, whose mitigation names `scripts/build-pinned-gateway.sh`. The developer guide
  explains the setup for a client application.
* **Golden files (G3):** of the generated DDL, Cypher, and OWL, compared with a readable difference. The golden files
  of the Flyway scripts belong to `generate-the-migration-from-the-change-of-the-semantic-model`.
* **Property-based tests (G5, jqwik):** on every build, a thousand random models: no value escapes its parameter, and
  the same model always generates the same statements. Daily, through the real gateway: fifty random schemas each run
  twice.
* **Mutation testing (G6, PIT):** of the translators, in a weekly workflow `mutation.yml` that uploads the report; no
  threshold yet. Mutation testing of the migration generator belongs to
  `generate-the-migration-from-the-change-of-the-semantic-model`.
* **Requirement (G7):** what a client application sees is `req~test-a-client-application-through-the-gateway~1`
  with its scenarios (use case `test-gateway-provider`).
* **Security:** generated passwords only, handed to the gateway as owner-only files; no secret in a client's test
  output; only the database container's superuser keeps Testcontainers' default, as in the reference project.

## Dependencies

* `test-the-library-at-every-level-against-the-gateway`

## Demo Slice

`semantic-graph-gateway-it` tests through `@SemanticGraphTest` exactly as a client application would, so it is the
example a client copies (G4). The driving example adopts the extension in `specify-the-driving-example-from-the-book`.

## Acceptance Criteria

* A client application's test with `@SemanticGraphTest` writes and reads an aggregate through a real gateway, in a
  schema of its own.
* A test with `@SemanticGraphTest` and no gateway jar is refused with `E-SGR-TEST-1` and its mitigation.
* A changed generated statement fails its golden file with a readable difference.
* The jqwik properties hold for a thousand random models on every build; fifty random schemas run twice through the
  real gateway in the daily job.
* PIT reports the mutation score of the translators in a weekly workflow.

## Tasks

- [x] Move `GatewayEnvironment` into the new module `semantic-graph-test-gateway`; add `@SemanticGraphTest` and `E-SGR-TEST-1`.
- [x] Switch `semantic-graph-gateway-it` to the extension.
- [x] Add the requirement `test-a-client-application-through-the-gateway` with its scenarios and glue.
- [x] Add golden files of the DDL, Cypher, and OWL.
- [x] Add the jqwik properties, and the daily property through the gateway.
- [x] Add PIT and `mutation.yml`.
- [x] Document the client setup in the developer guide.
- [x] Run `./mvnw verify` and `./mvnw verify -Psql-gateway-composer`; record the acceptance evidence.

## Acceptance Evidence

| Criterion | Evidence | Result |
|---|---|---|
| A client application's test with `@SemanticGraphTest` writes and reads an aggregate through a real gateway, in a schema of its own | `ClientTestsThroughTheGatewayCucumberIT`: scenarios `writes-and-reads-an-aggregate-through-the-gateway` and `gives-each-test-class-its-own-schema` run real test classes with JUnit's test kit; the integration tests of `semantic-graph-gateway-it` (17) run through the extension | Verified |
| A test with `@SemanticGraphTest` and no gateway jar is refused with `E-SGR-TEST-1` and its mitigation | Scenario `refuses-a-test-without-a-gateway`: the test class fails before it runs, with the code and the mitigation naming `scripts/build-pinned-gateway.sh` | Verified |
| A changed generated statement fails its golden file with a readable difference | `GoldenFileTest.failsAChangedStatementWithAReadableDifference` (golden and generated line with their numbers and context); `GeneratedStatementsGoldenTest` 6 golden files of the DDL, Cypher, and OWL | Verified |
| The jqwik properties hold for a thousand random models; fifty random schemas run twice through the gateway | `GeneratedStatementsPropertyTest`: 2 properties, 1,000 tries each, on every build; `RandomSchemasThroughTheGatewayIT` 50 models through the real gateway, about 30 s | Verified |
| PIT reports the mutation score of the translators weekly | `mutation.yml` (zizmor: no findings); local run: 123 mutations, 113 killed (92 %), test strength 97 %, line coverage 92 % | Verified |

Checks: `./mvnw clean verify` green (unit and Cucumber 14/9/14/21/12/5, no trace defect in 241 items);
`./mvnw clean verify -Psql-gateway-composer` green with the 17 integration tests.

## Trace Targets

* req~test-a-client-application-through-the-gateway~1
* dsn~tests-of-a-library-on-a-deployed-gateway~1

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, this changeset, ADR-15, ADR-32, ADR-33, the changeset of GH-3,
`doc/developer_guide.md` ("Integration tests through a real gateway", "Error codes"), `parent/pom.xml`, the POMs of
`semantic-graph-test` and `semantic-graph-gateway-it`, `GatewayEnvironment`, the persistence feature and model,
`doc/design/open_issues.md`, backlog issues 003 and 007.1, and the reference project's `sgc-test-support`.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Every criterion maps to a scenario of `test-gateway-provider` or to ADR-32's `utest`/`itest` evidence. | |
| trace-targets-exist | REQUIRED | PASS | Both targets exist; the trace passes. | |
| dependencies-done | REQUIRED | PASS | GH-3 is merged. | |
| open-questions-resolved | REQUIRED | PASS | The extension lives in `semantic-graph-test-gateway`, compiled only with the profile (option A, maintainer, 2026-12-16). | |
| scope-stays-in-bounds | FLAG | PASS | Migration parts moved to 007.1, the driving example to 003. | |
| failure-paths-tested | FLAG | PASS | The missing gateway jar is a scenario with `E-SGR-TEST-1`. | |
| one-semantic-model-for-every-store | FLAG | PASS | Golden files cover the DDL, Cypher, and OWL of one model. | |
| through-the-gateway | FLAG | PASS | The extension's tests and the daily property run through the real gateway. | |
