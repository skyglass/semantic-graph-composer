# GH-9 Derive Scenarios from Backlog Acceptance Criteria

**Milestone:** OS-1

## Goal

Turn every acceptance criterion of a backlog issue into Gherkin scenarios in the words of the semantic model, and check at build time that every concept a scenario names exists in the domain model.

## Design (confirmed by the maintainer, 2026-12-16: G1 to G6, option A)

* The `derive-scenarios-from-acceptance-criteria` skill writes the scenarios; the build checks them.
* **Links in comments (G1, G2, G4):** above each scenario, next to `# Covers:`, a scenario names what it serves and
  what it uses:
  * `# Criterion: <issue>/<n>`: the `n`-th acceptance criterion of the backlog issue `<issue>` (its file name
    without the number);
  * `# Question: <issue>/<n>`: the `n`-th entry of the issue's `## Competency Questions` section;
  * `# Uses: Customer, Account.paidTo`: the concepts, attributes, and relationships it names, resolved against the
    `## Concepts` table of `model.md`.
  Quoted words in steps are values, never concept names.
* **A reusable check (G3, option A):** `SpecificationCheck` in `semantic-graph-test` reads a backlog folder, a
  folder of `.feature` files, and `model.md` files, and refuses with `E-SGR-SPEC-n`: a feature file that does not
  parse, a criterion or competency question without a scenario, a scenario naming a criterion or question that does
  not exist, and a used concept or member that the model lacks. Every project runs it in one test; a Maven plugin is
  left to `generate-the-semantic-model-from-the-specification`. The library's own backlog issues are proven by their
  Acceptance Evidence tables, so the library's build checks its layout, not criterion links.
* **Layout and suites (G5):** `SpecificationLayout` checks ADR-12 on the library's `doc/`: every requirement folder
  is indexed in `system_requirements.md` and its `feature.md` with each use case, every indexed link exists, every
  feature file parses; and ADR-13: every scenario that is not `@pending` has `# Needs: at`. A test checks that
  every Cucumber suite excludes `@pending`.
* Tagging test instances with a `Test_Data` class in the ontology moves to
  `validate-instance-data-with-shapes-from-the-ontology` (G4).
* **Security:** the check only reads files of the project.

## Dependencies

* `specify-the-driving-example-from-the-book`

## Demo Slice (the driving example)

Money Trail's scenarios name their criteria, questions, and concepts, and the demo's build runs the check: a scenario
that uses "Wallet", which Money Trail's model lacks, fails it with an error naming "Wallet" and the scenario (G6).

## Also in this pull request (maintainer, 2026-12-16)

* The test kit brings its own dependencies to a client: `semantic-graph-test-gateway`'s installed POM lists the
  dependencies of the profile it was built with (`flatten-maven-plugin`, dependencies resolved, profiles removed),
  so `semantic-graph-demo` no longer declares `sgc-jdbc`, `sgc-test-support`, Testcontainers, PostgreSQL's driver,
  and Awaitility itself. Found in GH-7.

## Acceptance Criteria

* The scenarios of `scenario-deriver` pass.
* An acceptance criterion without a scenario fails the check with an error that names the criterion.
* Every competency question of an issue is a scenario with test data: a question without a scenario fails the check.
* A scenario that uses a concept missing in the domain model fails the check with an error that names the concept and
  the scenario.
* The layout check refuses a requirement folder that `system_requirements.md` or its `feature.md` does not index, an
  indexed link to nothing, a feature file that does not parse, and a scenario that is not `@pending` without
  `# Needs: at` (ADR-12, ADR-13).
* Every Cucumber suite of the library and the demo excludes `@pending` (ADR-13).
* Money Trail's build runs the check on its specification and passes.

## Tasks

- [x] Rewrite the scenarios of `scenario-deriver`; write `SpecificationCheck`, `SpecificationLayout`, and their glue.
- [x] Link Money Trail's scenarios to their criteria, questions, and concepts; run the check in its build.
- [x] Promote ADR-12 and ADR-13 to `draft` with their tests.
- [x] Run `./mvnw verify`; record the acceptance evidence.

## Trace Targets

* req~derive-scenarios-from-backlog-acceptance-criteria~1
* dsn~specifications-filed-by-feature-requirement-use-case~1
* dsn~scenarios-proven-by-cucumber~1

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, this changeset, ADR-12, ADR-13, ADR-15, the `scenario-deriver` scenarios and
requirement, the specification feature and model, `doc/system_requirements.md`, `doc/developer_guide.md`,
`doc/design/open_issues.md`, backlog issues 005, 012.1, and 016, Money Trail's specification, and Gherkin's parser.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Each criterion maps to a `scenario-deriver` scenario, `SpecificationLayoutTest`, or `MoneyTrailSpecificationTest`. | |
| trace-targets-exist | REQUIRED | PASS | The requirement, ADR-12, and ADR-13 exist; the trace passes. | |
| dependencies-done | REQUIRED | PASS | GH-7 is merged. | |
| open-questions-resolved | REQUIRED | PASS | G1 to G6 confirmed with option A (maintainer, 2026-12-16). | |
| scope-stays-in-bounds | FLAG | PASS | `Test_Data` moved to 016; a Maven plugin left to 005. | |
| failure-paths-tested | FLAG | PASS | Every `E-SGR-SPEC` refusal has a scenario or a unit test. | |
| one-semantic-model-for-every-store | FLAG | PASS | Not touched: the check reads the specification only. | |
| through-the-gateway | FLAG | PASS | Not touched: no statement is sent. | |

## Acceptance Evidence

| Criterion | Evidence | Result |
|---|---|---|
| The scenarios of `scenario-deriver` pass. | `ScenarioDeriverCucumberTest`: 4 scenarios green, `[at -> scn~...]` on `ScenarioDeriverSteps.check`. | Verified |
| An acceptance criterion without a scenario fails the check with an error that names the criterion. | Scenario "Refuse an acceptance criterion without a scenario" (`E-SGR-SPEC-2`). | Verified |
| Every competency question of an issue is a scenario with test data: a question without a scenario fails the check. | Scenario "Refuse a competency question without a scenario" (`E-SGR-SPEC-4`); Money Trail's two questions are answered by scenarios with seed data. | Verified |
| A scenario that uses a concept missing in the domain model fails the check with an error that names the concept and the scenario. | Scenario "Refuse a scenario that uses an unknown concept" (`E-SGR-SPEC-6`); in Money Trail, "Wallet" fails the demo build with `E-SGR-SPEC-6` naming the scenario. | Verified |
| The layout check refuses an unindexed requirement folder, a link to nothing, an unparsable feature, and a running scenario without `# Needs: at` (ADR-12, ADR-13). | `SpecificationLayoutTest` (4 tests, `utest` on both ADRs), green on the library's `doc/`. | Verified |
| Every Cucumber suite of the library and the demo excludes `@pending` (ADR-13). | `SpecificationLayoutTest.everyCucumberSuiteExcludesPendingScenarios`. | Verified |
| Money Trail's build runs the check on its specification and passes. | `MoneyTrailSpecificationTest` in `./mvnw -f semantic-graph-demo/pom.xml verify`. | Verified |
