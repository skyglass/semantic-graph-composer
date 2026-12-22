# Build the Business Model Pattern Gallery

**Milestone:** OS-2

## Goal

Show how common business model patterns are built on the semantic graph composer and the semantic knowledge graph:
each pattern is a small client application of its own that runs through a real gateway, and one web UI, the gallery,
shows each pattern with its model, its ontology, its questions in every query language, and its live data (maintainer, 2026-12-20). The
gallery is also the test bench of the library: a pattern it cannot express is a gap with its own backlog issue.

## Design (proposed, to be confirmed with the maintainer)

* **One harness, one application per pattern group (ADR-45):** a module `semantic-graph-patterns` with one client
  application per group (`027.1` to `027.11`), each laid out like Money Trail: its own backlog, scenarios,
  `model.md`, generated `*Base` classes, glossary, trace, and `demo.sh` whose steps each print one sentence of what
  they show and then their scenarios' checks.
* **Through the gateway:** every application writes and reads only through SQL Gateway Composer, the reference
  project, with the library's repository; its schema comes from its generated Flyway migrations.
* **One gallery UI:** a Spring Boot web application with a page per pattern: the model diagram from `model.md`, the
  ontology graph (008.4's rendering), the pattern's questions in SQL and openCypher side by side (SPARQL once 010.0 adds
  it) with their rows, the live data, and the scenario's actions as buttons that save through the gateway. It reads
  each application's semantic model from its jar; a new pattern application adds its pages without changing the UI.
* **Every demo walks the whole delivery pipeline** (maintainer, 2026-12-20), and the gallery page shows each stage:
  1. the Gherkin scenarios of the pattern, written first;
  2. the specification derived from them (the domain model in `model.md`, its glossary and trace) and the Cucumber
     acceptance tests, red first;
  3. the code annotated with the library's annotations (generated `*Base` classes and the developer's subclasses),
     green;
  4. the generated SQL (the Flyway migration, the property graph, and the ontology);
  5. a change of the model in a second version of the pattern (a scenario that adds or deprecates a member), its
     generated migration, and the rollout of the new version through every gateway instance of the configured
     deployment without a pause (`roll-out-a-new-version-through-the-gateway`, on the deployment of
     `deploy-the-demo-and-its-gateways-through-a-safe-pipeline`).
* **The first pattern, Party:** a person and an organization as kinds of party, with addresses and contact details,
  proves the harness, the UI, and the CI run before the groups start.
* **What the library cannot express yet** becomes a feature issue before the group that needs it
  (`027.0.1` to `027.0.4`), never a workaround in a demo.
* **Security:** the gallery runs locally and in CI with made-up data; it has no login of its own in this phase and
  binds to localhost.

* **One deployment for every demo (maintainer, 2026-12-22):** `deployment/` takes the client application as a
  parameter (its image, its release setting, and its schema and login) before the first gallery demo, so each demo's
  pipeline ends with `publish-and-redeploy.sh local <release>` on the same gateways as Money Trail.

## Dependencies

* `persist-aggregates-through-the-gateway` (GH-19, done)
* `create-the-property-graph-through-the-gateway`
* `declare-semantic-graph-queries-on-the-librarys-own-repositories`
* `show-the-semantic-knowledge-graph-of-a-project-folder-live`
* `deploy-the-demo-and-its-gateways-through-a-safe-pipeline` (the configured deployment the second version rolls out to)

## Acceptance Criteria

* The Party demo runs the five stages of its pipeline in order, from the scenarios to the rollout of its second model
  version through the gateways of the configured deployment, and the gallery shows each stage's artifact.
* The Party application runs its demo steps through a real gateway in `scripts/local-ci.sh` and the daily build.
* The gallery shows the Party page: model, ontology graph, its questions in SQL and openCypher with the same rows, live
  data, and an action that saves through the gateway and refreshes the page.
* A second pattern application adds its pages by being on the gallery's class path, without a change of the UI.
* ADR-45 is promoted to `draft` with its evidence.

## Tasks

- [ ] The module, the harness, and the Party application with its scenarios.
- [ ] The gallery UI and its end-to-end test (a browser test of the Party page through the gateway).
- [ ] Run the scoped check; record the acceptance evidence.

## Trace Targets

* dsn~one-semantic-query-two-translations~1
* dsn~tests-of-a-library-on-a-deployed-gateway~1
* dsn~business-model-patterns-as-client-applications-in-one-gallery~1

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
