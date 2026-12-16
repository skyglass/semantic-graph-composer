# Derive Scenarios from Backlog Acceptance Criteria

**Milestone:** OS-1

## Goal

Turn every acceptance criterion of a backlog issue into Gherkin scenarios in the words of the semantic model, and check at build time that every concept a scenario names exists in the domain model.

## Design (proposed, to be confirmed with the maintainer)

* The `derive-scenarios-from-acceptance-criteria` skill writes the scenarios; a build check (`SpecificationVocabularyTest`) reads every `.feature` file and the concept tables of `model.md`.
* A scenario names concepts in double quotes after a concept word of the glossary; the check refuses an unknown one with an error code.
* Add `SpecificationLayoutTest` (ADR-12): the index of `system_requirements.md`, the `feature.md` tables, and the folders agree, and every `.feature` file parses as Gherkin.
* Competency questions (book, chapters 6 and 8): each question an issue must answer becomes a scenario run against test-data instances of the demo, with boundary values, tagged by the class `Test_Data` in the ontology so they never mix with real data.
* **Security:** none beyond the data source's own login.

## Dependencies

* `specify-the-driving-example-from-the-book`

## Demo Slice (the driving example)

One acceptance criterion of the demo becomes a scenario that fails red before its glue exists. The example is chosen in `specify-the-driving-example-from-the-book`; until then this slice is written in neutral terms.

## Also in this pull request (maintainer, 2026-12-16)

* The test kit brings its own dependencies to a client: `semantic-graph-test-gateway`'s installed POM lists the
  dependencies of the profile it was built with (`flatten-maven-plugin`, dependencies resolved, profiles removed),
  so `semantic-graph-demo` no longer declares `sgc-jdbc`, `sgc-test-support`, Testcontainers, PostgreSQL's driver,
  and Awaitility itself. Found in GH-7.

## Acceptance Criteria

* The scenarios of `scenario-deriver` pass.
* Every competency question of an issue is a scenario with test data.
* A scenario that names a concept missing in the domain model fails the build with an error that names the concept and the scenario.

## Tasks

- [ ] Write the check and its glue.
- [ ] Promote ADR-12 and ADR-13 to `draft` with their tests.
- [ ] Run `./mvnw verify`; record the acceptance evidence.

## Trace Targets

* req~derive-scenarios-from-backlog-acceptance-criteria~1
* dsn~specifications-filed-by-feature-requirement-use-case~1
* dsn~scenarios-proven-by-cucumber~1

## Planning Audit

Overall: PENDING

Sources read: none yet; the first workflow step of this issue completes the audit.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PENDING | | |
| trace-targets-exist | REQUIRED | PENDING | | |
| dependencies-done | REQUIRED | PENDING | | |
| open-questions-resolved | REQUIRED | PENDING | | |
| scope-stays-in-bounds | FLAG | PENDING | | |
| failure-paths-tested | FLAG | PENDING | | |
| one-semantic-model-for-every-store | FLAG | PENDING | | |
| through-the-gateway | FLAG | PENDING | | |
