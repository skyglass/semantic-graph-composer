# GH-7 Specify the Driving Example from the Book

**Milestone:** OS-1

## Goal

Choose, with the maintainer, the driving example of the product from the first chapters of the book, and specify it as a demo whose slices every later issue makes work, the way Rewind Bank drives SQL Gateway Composer.

## Design (confirmed by the maintainer, 2026-12-16: G1 to G6)

* **Chosen (maintainer, 2026-12-16): Money Trail**, a small bank like the reference project's Rewind Bank, so the two demos compare step by step: accounts (with `BusinessAccount` as a narrower concept), customers with synonyms ("client"), symmetric co-ownership, transfers whose chain is transitive ("where did the money go"), a rule that flags transfer rings, and provenance of every transfer. It draws on the book's chapters 3, 7, 8, 10, and 13; its story is in `demonstrate-a-client-application-generated-from-its-backlog`.

* **A client project (G3, maintainer, 2026-12-16):** everything of the demo lives in `semantic-graph-demo/`, laid out
  like a client application: its own backlog (`doc/backlog/`, the issues of `demo.sh`'s story with acceptance
  criteria), its requirements and scenarios (`doc/specification/`), its domain model (`doc/model.md`), and its
  annotated model in `src/`. It is a Maven build of its own (`./mvnw -f semantic-graph-demo/pom.xml verify`, after
  the library is installed), not a module of the library's reactor, as a client application would be.
* **Its own trace (G4):** the demo's build runs OpenFastTrace over its own `doc/` and sources and fails on a defect;
  its IDs never mix with the library's.
* **The annotated model is the expected output (G2):** written by hand now, reviewed, and kept as the golden output
  that `generate-the-semantic-model-from-the-specification` must reproduce from the demo's backlog and `model.md`.
* **One slice runs now (G5):** demo step 2 with one hop: the schema created through the gateway, seed transfers
  inserted with plain SQL, and "which accounts received money from Anna?" answered from SQL and from Cypher with the
  same rows, in a test with `@SemanticGraphTest` that compiles only with `-Psql-gateway-composer`.
* **Every other scenario `@pending` (G6),** with a comment naming the issue that implements it; seed data uses
  made-up names only.
* The one backlog issue without a `## Demo Slice` section, `preview-a-local-specification-folder-live-in-the-studio`,
  gets one (G1).
* **Security:** none beyond the data source's own login.

## Dependencies

* `prove-the-generated-statements-through-a-real-gateway`

## Acceptance Criteria

* The maintainer confirmed the example (Money Trail, 2026-12-16) and the chapters it draws on.
* The demo's scenarios parse as Gherkin, and the demo's own trace passes with no defect.
* The demo's annotated model compiles into a semantic model and an ontology.
* "Which accounts received money from Anna?" answers the same rows from SQL and from Cypher through a real gateway.

## Tasks

- [x] Write the demo's backlog, requirements, scenarios, and domain model in `semantic-graph-demo/doc/`.
- [x] Write the annotated model; check that it compiles into a semantic model and an ontology.
- [x] Add the demo's own trace, and its build to `ci.yml` and `gateway-it.yml`.
- [x] Test demo step 2 (one hop) through `@SemanticGraphTest` (from
  `give-client-applications-the-test-kit-of-the-library`, G4, maintainer, 2026-12-16).
- [x] Add the `## Demo Slice` of `preview-a-local-specification-folder-live-in-the-studio`.
- [x] Run `./mvnw verify`; record the acceptance evidence.

## Trace Targets

* req~describe-the-domain-with-semantic-annotations~1

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, this changeset, backlog issues 005, 012.1, and 020.4.1, the changeset of GH-5,
`doc/developer_guide.md`, `doc/design/open_issues.md`, the annotations of `semantic-graph-annotations`,
`SemanticModels`, `SemanticQuery`, the translator's `Names`, `GatewayEnvironment`, `SemanticGraphExtension`, the
gateway integration tests, and both workflows.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Each criterion maps to the demo's trace, `MoneyTrailModelTest`, or the scenario `follow-the-money.answers-one-hop-in-sql-and-in-cypher`. | |
| trace-targets-exist | REQUIRED | PASS | `req~describe-the-domain-with-semantic-annotations~1` exists; the library's trace passes. | |
| dependencies-done | REQUIRED | PASS | GH-1 and GH-5 are merged. | |
| open-questions-resolved | REQUIRED | PASS | G1 to G6 confirmed (maintainer, 2026-12-16); `open_issues.md` has none. | |
| scope-stays-in-bounds | FLAG | PASS | Every other demo scenario is `@pending` and names the issue that implements it. | |
| failure-paths-tested | FLAG | PASS | Nothing new can fail for a client: the demo adds no library code. | |
| one-semantic-model-for-every-store | FLAG | PASS | One compiled model gives the tables, the graph, and both answers. | |
| through-the-gateway | FLAG | PASS | Rows through `sgc-jdbc`, the graph through the gateway's PostgreSQL protocol (OI-13). | |

## Acceptance Evidence

| Criterion | Evidence | Result |
|---|---|---|
| The maintainer confirmed the example (Money Trail, 2026-12-16) and the chapters it draws on. | This changeset's Design; `semantic-graph-demo/doc/README.md`. | Verified |
| The demo's scenarios parse as Gherkin, and the demo's own trace passes with no defect. | `./mvnw -f semantic-graph-demo/pom.xml verify`: "Tracing found no defects in 21 items"; Cucumber parses every feature of `doc/specification` in `FollowTheMoneyCucumberIT`. | Verified |
| The demo's annotated model compiles into a semantic model and an ontology. | `MoneyTrailModelTest` (2 tests): a valid model with the taxonomy, symmetric co-ownership, asynchronous transfers, the ring rule and event, and the Turtle ontology. | Verified |
| "Which accounts received money from Anna?" answers the same rows from SQL and from Cypher through a real gateway. | `FollowTheMoneyCucumberIT` (`[at -> scn~follow-the-money.answers-one-hop-in-sql-and-in-cypher~1]`) and `MoneyTrailSchemaIT` with `@SemanticGraphTest`, `-Psql-gateway-composer`: 2 ITs green. | Verified |
