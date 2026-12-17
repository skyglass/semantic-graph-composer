# GH-15 Generate the Migration from the Change of the Semantic Model

**Milestone:** OS-1

## Goal

Turn a change of the specification into the next Flyway migration: compare the compiled semantic model with the deployed one, write only the difference, and allow only changes that older clients and the stored data survive, with expand-and-contract steps for the rest. Moved from OS-4 (`evolve-the-semantic-model-without-breaking-older-clients`, maintainer, 2026-12-16), because it is the second step of the product's pipeline: specification, migration, switch, scalable writes.

## Design

Confirmed in the gap review G1 to G8 (maintainer, 2026-12-17), with option A for G2. ADR-23 holds the decision.

* **Released models (G3):** the `migration` goal keeps every released model in the sources,
  `src/main/resources/META-INF/semantic-graph/releases/model-<major>.<minor>.json` with the application release that
  released it, and its migration in `src/main/resources/db/migration/semanticgraph/V<n>__semantic_graph_<major>_<minor>.sql`,
  only for a version that changes the tables; `V1` is the whole relational schema. It compares the compiled model with
  the model of the last earlier release and writes the difference; the developer commits both files, and the goal
  copies them into the classes of the running build. A released migration that its models no longer give fails the
  build (`E-SGR-MIG-6`, with the first differing line).
* **Which files are released (confirmed, maintainer, 2026-12-17):** a model is released by the application release
  that wrote it, `semanticGraph.release`, the project's version without `-SNAPSHOT` by default. The files of the
  current release are pending: every build writes them again, or removes them when the model is the last release's
  again, so the development of a release ends in one migration, not one per build. The files of an earlier release
  are never written again.
* **Model version (G2, option A):** computed, never written by the developer: `1.0` first, a new major version for a
  change that removes something, otherwise a new minor version.
* **Safe in steps:** an added concept, an added optional attribute or relationship, or an attribute made optional is
  compatible. Java's `@Deprecated(since = ..., forRemoval = true)` on an attribute or relationship deprecates it: its
  column stays, the ontology marks it `owl:deprecated` with `sg:deprecatedSince` and `sg:replacedBy`, and javac warns
  every client that uses it. A later release removes only what the released model deprecated: a breaking change, a new
  major version; the migration drops its column or link table.
* **Rename or replacement (G4):** `@Attribute(replacedBy = "fullName")` or `@Relation(replacedBy = ...)` on the
  deprecated element names its successor; when an attribute replaces an attribute, the migration copies the values
  into the successor's column, cast when the datatype differs.
* **The domain model (G5):** `deprecated since <release>` and `replaced by <member>` in the Attributes and
  Relationships cells of `model.md`; the generator writes the annotations.
* **Refusals (G6), each naming the element and its mitigation:** `E-SGR-MIG-1` removing or renaming a member the
  released model has not deprecated; `-2` removing a concept (its deprecation follows in a later issue); `-3` changing
  a concept's kind, an identity, a datatype, or a relationship's target or cardinality; `-4` adding a required
  attribute or a relationship to exactly one target to a stored concept, or making an attribute required; `-5` a
  successor the concept does not have; `-6` a released migration that changed.
* **The test kit (G7):** `MigrationHistory` in `semantic-graph-test-gateway` replays every migration through the
  gateway from an empty schema and from every earlier version, with a row written into every table there, and fails
  when the schema differs from the newest model's relational schema or a row is gone.
* **Out of scope (G8):** the property graph keeps being created at start (backlog 008); the uses of deprecated
  elements in the client's code are `refuse-removing-a-deprecated-element-the-client-still-uses` (G1).
* **Further decisions (confirmed, maintainer, 2026-12-17):** the released models are in
  `META-INF/semantic-graph/releases/`, beside the compiled model in `META-INF/semantic-graph/`; a version that leaves
  the tables as they are gets a model file but no migration; `SemanticGraphMigrations.apply` takes a target version;
  `semantic-graph-test-gateway` depends on `semantic-graph-spring` and `semantic-graph-sql-postgresql` for
  `MigrationHistory`; the PIT profile `mutation` is in `parent/pom.xml`, and a module takes part with
  `mutation.skip` and `mutation.targets`; the feature `migration-generator` is tagged `@migration`, which the
  translator's suite excludes.
* **Security:** none beyond the data source's own login. The released files hold the model only, no data or secret.

## Dependencies

* `apply-the-relational-schema-through-the-gateway`

## Demo Slice (the driving example)

Money Trail's release 1 is semantic model version 1.0 (`V1`); release 2 adds the beneficial owner to an account and
deprecates `ownerName`, replaced by `beneficialOwner`: version 1.1, whose `V2` adds the column
`beneficial_owner_id` and keeps `owner_name`. A later release removes `ownerName`
(`refuse-removing-a-deprecated-element-the-client-still-uses`).

## Acceptance Criteria

* The scenarios of `migration-generator` pass, and their migrations apply through the gateway.
* A removal of an element that was not deprecated fails the build with an error code that names it.
* A client that uses a deprecated element compiles with a deprecation warning.
* History replay (ADR-32): every migration applied from an empty schema, and from every earlier version, gives the schema generated from the newest model.
* Data written at the previous version is still there, and still readable, after the migration.
* A released migration that its released models no longer give fails the build with a readable difference; the test kit's
  migration assertions (history replay, data kept) are available to client applications in
  `semantic-graph-test-gateway` (G7).
* PIT reports the mutation score of the migration generator in the weekly mutation workflow, and of
  `semantic-graph-sql-postgresql` (G8).

The criterion on elements the deployed version still uses moved to `refuse-removing-a-deprecated-element-the-client-still-uses` (G1).

## Tasks

- [x] Deprecation and successors in the annotations, the processor, the model, the ontology, and `model.md`.
- [x] The comparison of two models with its refusals; the next migration of PostgreSQL; the released files of the `migration` goal.
- [x] `MigrationHistory` in the test kit; Money Trail's release 2 deprecates the owner name and adds the beneficial owner.
- [x] PIT in the weekly mutation workflow for the migration generator and `semantic-graph-sql-postgresql`.
- [x] Promote ADR-23 to `draft`.
- [x] Run `./mvnw verify`; record the acceptance evidence.

## Trace Targets

* req~generate-the-migration-from-the-change-of-the-semantic-model~1
* dsn~migrations-from-the-difference-of-two-semantic-models~1
* dsn~semantic-model-compiled-at-build-time~1

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, this changeset, `007.1.1` and `007.2`, ADR-15, ADR-23, ADR-32, ADR-33, the
translation and semantic-model models, the requirement and its scenarios, Money Trail's backlog `006` and its
scenarios, the model, processor, SQL, plugin, Spring, and test-kit sources, and `mutation.yml`.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Each criterion maps to a scenario, a unit test, Money Trail's integration test, or the mutation workflow. | |
| trace-targets-exist | REQUIRED | PASS | The requirement and ADR-23 exist; the trace passes. | |
| dependencies-done | REQUIRED | PASS | `apply-the-relational-schema-through-the-gateway` is GH-13. | |
| open-questions-resolved | REQUIRED | PASS | G1 to G8 confirmed, with option A for G2, and the four decisions of the implementation (maintainer, 2026-12-17). | |
| scope-stays-in-bounds | FLAG | PASS | The uses of deprecated elements moved to `007.1.1`; the graph stays with 008. | |
| failure-paths-tested | FLAG | PASS | Every `E-SGR-MIG` code has a unit test, four of them a scenario. | |
| one-semantic-model-for-every-store | FLAG | PASS | The migrations, the ontology's deprecations, and the generated classes come from the semantic model. | |
| through-the-gateway | FLAG | PASS | The migrations and the history replay run through `sgc-jdbc` on a real gateway. | |

## Acceptance Evidence

| Criterion | Evidence | Result |
|---|---|---|
| The scenarios of `migration-generator` pass, and their migrations apply through the gateway. | `MigrationGeneratorCucumberTest` (6 scenarios) and `ModelEvolutionThroughTheGatewayCucumberIT` (1 scenario through `sgc-jdbc`); the scenario on the uses of deprecated elements is `@pending` for `007.1.1`. | Verified |
| A removal of an element that was not deprecated fails the build with an error code that names it. | Scenario `migration-generator-refuse-removing-an-element-that-was-not-deprecated` and `ModelChangeTest.refusesRemovalsOfWhatWasNotDeprecated`: `E-SGR-MIG-1` naming `Customer.name`. | Verified |
| A client that uses a deprecated element compiles with a deprecation warning. | Scenario `migration-generator-deprecate-an-element-before-removing-it`: javac compiles a client that reads the deprecated field with the warning "marked for removal"; `ModelGeneratorTest` and `SemanticModelProcessorTest` for `model.md` and the annotations. | Verified |
| History replay: every migration applied from an empty schema, and from every earlier version, gives the schema generated from the newest model. | `MigrationHistory.assertReplays` in the gateway scenario and in `MoneyTrailSchemaIT.replaysEveryReleasedMigrationToTheNewestModel` (from version 0 and 1). | Verified |
| Data written at the previous version is still there, and still readable, after the migration. | The gateway scenario (`c-1` keeps `name`, gets `full_name`), `MigrationHistory`'s row per table, and `MoneyTrailSchemaIT.keepsTheOwnerNameOfReleaseOneWhileReleaseTwoAddsTheBeneficialOwner`. | Verified |
| A released migration that changed fails the build with a readable difference; the history replay is in the test kit. | Scenario `migration-generator-refuse-a-released-migration-that-changed` and `ModelReleasesTest`: `E-SGR-MIG-6` with the file and the first differing line; `MigrationHistory` in `semantic-graph-test-gateway`. | Verified |
| PIT reports the mutation score of the migration generator and of `semantic-graph-sql-postgresql` weekly. | `mutation.yml` runs `-Pmutation` on `semantic-graph-model`, `semantic-graph-sql-postgresql`, `semantic-graph-translator`, and `semantic-graph-maven-plugin`; locally the model's `change` package scored 95%, `ModelReleases` about 80%, `semantic-graph-sql-postgresql` 53% (its query translators' tests are still in `semantic-graph-translator`). | Verified |
