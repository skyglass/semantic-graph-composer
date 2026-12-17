# GH-11 Generate the Semantic Model from the Specification

**Milestone:** OS-1

## Goal

Generate the annotated base classes of every concept from the concept tables of the context's `model.md`, so the specification is the one source of the model's shape and the developer writes only behaviour.

## Design (confirmed by the maintainer, 2026-12-16: G1 to G7, option A)

* **A Maven plugin (G2, option A):** `semantic-graph-maven-plugin` with two goals: `generate` writes an annotated,
  abstract `<Concept>Base` per concept, the domain events, and the package's `@Ontology` from the `model.md` files
  it is given into `target/generated-sources/semantic-graph` before compiling; `check` runs the specification check
  of `derive-scenarios-from-backlog-acceptance-criteria`, so a project needs no test of its own for it.
* **The generation gap (ADR-20):** the developer's `<Concept> extends <Concept>Base` holds the behaviour and is never
  written; a generated file carries a header that says so. The base classes name their concept
  (`@Aggregate("Customer")`) and point at each other (`Set<AccountBase>`), so the developer's subclasses need no
  annotation.
* **The format of `model.md` (G3, G4):** an `Ontology:` line with the namespace and prefix; the `## Concepts` table
  with the columns Concept, Kind, Identity, Attributes, Relationships, Broader, and Definition, in the grammar written
  in `doc/design/domain/semantic-model/model.md` ("The format of a domain model"); `## Rules` entries
  `` `dom~...~1` on <Concept>: <statement> ``; and an `## Events` table with the event, its aggregate, its version,
  and its typed fields.
* **The Java it writes (G7):** TEXT `String`, INTEGER `int`, BIGINT `long`, DECIMAL `BigDecimal`, DOUBLE
  `double`, BOOLEAN `boolean`, DATE `LocalDate`, TIMESTAMP `Instant`, UUID `UUID`, JSON `Map<String, Object>`;
  a relationship to many is a `Set`, to one or optional a field; fields are `protected`; the output is stable (file
  order, sorted imports).
* **Refusals (G6):** `E-SGR-GEN-n`, each naming the file, the line, and the row: a malformed cell, an aggregate or
  entity without identity, an identity on a value object or concept, an unknown datatype, an unknown concept named by
  a relationship, a broader concept, or an event, a concept listed twice, and an unknown kind.
* **Money Trail (G1, G5):** its hand-written annotated classes become the golden files of the generated
  `*Base` classes (`src/test/resources/golden`); its sources keep only the empty subclasses; a test compares the
  generated sources with the golden ones.
* **Security:** the plugin reads only the files it is given and writes only into its output folder.

## Dependencies

* `derive-scenarios-from-backlog-acceptance-criteria`

## Demo Slice (the driving example)

Money Trail's annotated model is generated from its `model.md`: changing a row of the concept table changes the
generated `*Base` class at the next build, and the golden files show the difference.

## Acceptance Criteria

* The scenarios of `semantic-model-generator` pass.
* Generated from Money Trail's `model.md`, whose scenarios pass the specification check, the annotated model equals
  the reviewed golden files, and it compiles into the same semantic model and ontology as before.
* Every refusal `E-SGR-GEN-n` names the file, the line, and the row, and has a test.
* The `check` goal fails Money Trail's build when a scenario uses a concept its model lacks.

## Tasks

- [x] Write the format of a domain model and update the `derive-the-semantic-model-from-scenarios` skill.
- [x] Write `semantic-graph-maven-plugin`, its tests, and the glue of `semantic-model-generator`.
- [x] Move Money Trail to the generated model with its golden files.
- [x] Promote ADR-20 to `draft`; run `./mvnw verify`; record the acceptance evidence.

## Trace Targets

* req~generate-the-semantic-model-from-the-specification~1
* dsn~generated-model-with-generation-gap~1

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, this changeset, ADR-15, ADR-20, the `semantic-model-generator` scenarios and
requirement, the semantic-model model, the `derive-the-semantic-model-from-scenarios` skill, `ModelReader` of the
annotation processor, `doc/developer_guide.md`, `doc/design/open_issues.md`, and Money Trail's model, sources, and
build.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Each criterion maps to a scenario, `ModelGeneratorTest`, `GeneratedModelGoldenTest`, or the demo's build. | |
| trace-targets-exist | REQUIRED | PASS | The requirement and ADR-20 exist; the trace passes. | |
| dependencies-done | REQUIRED | PASS | GH-9 is merged. | |
| open-questions-resolved | REQUIRED | PASS | G1 to G7 confirmed with option A (maintainer, 2026-12-16). | |
| scope-stays-in-bounds | FLAG | PASS | Behaviour stays in the developer's subclasses; Model Lens slice B is its own issue. | |
| failure-paths-tested | FLAG | PASS | Every `E-SGR-GEN` code has a test. | |
| one-semantic-model-for-every-store | FLAG | PASS | The generated classes compile into the same semantic model as the hand-written ones did. | |
| through-the-gateway | FLAG | PASS | Money Trail's integration tests pass through the pinned gateway on the generated model. | |

## Acceptance Evidence

| Criterion | Evidence | Result |
|---|---|---|
| The scenarios of `semantic-model-generator` pass. | `SemanticModelGeneratorCucumberTest`: 3 scenarios green, `[at -> scn~...]` on `SemanticModelGeneratorSteps.build`. | Verified |
| Generated from Money Trail's `model.md`, whose scenarios pass the specification check, the annotated model equals the reviewed golden files, and it compiles into the same semantic model and ontology as before. | `GeneratedModelGoldenTest` (6 sources) and `MoneyTrailModelTest` in `./mvnw -f semantic-graph-demo/pom.xml verify`, with the `check` goal green. | Verified |
| Every refusal `E-SGR-GEN-n` names the file, the line, and the row, and has a test. | `ModelGeneratorTest`: 11 parameterized cases, the duplicate concept, and the rule and event refusals, codes 1 to 7. | Verified |
| The `check` goal fails Money Trail's build when a scenario uses a concept its model lacks. | "Wallet" in a `# Uses:` line fails `./mvnw -f semantic-graph-demo/pom.xml validate` with `E-SGR-SPEC-6` naming the scenario. | Verified |
