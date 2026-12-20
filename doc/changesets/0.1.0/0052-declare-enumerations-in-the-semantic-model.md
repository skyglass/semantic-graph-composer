# GH-52 Declare Enumerations in the Semantic Model

**Milestone:** OS-1

## Goal

Let an attribute name the only values it may take, such as a customer's `tier` of `basic` or `premium`, once in the
semantic model, so that the relational schema, the ontology, the generated classes, and the repository all hold the
same list, and a value outside it is refused before it reaches the database (maintainer, 2026-12-20: "confirm 1",
before `derive-the-semantic-model-from-an-existing-database-schema`, whose `CHECK ... IN` constraints become these
enumerations).

## Design

* **An enumeration is an attribute with allowed values, not a concept (ADR-44).** The values are literals of the
  attribute's datatype; a value is no individual and no narrower concept.
* **Model:** `Attribute` gets an optional list of allowed values, in the order written; the model's JSON writes it
  only when present, and older JSON without it reads as no list. The build refuses an empty list, a duplicate value,
  and a value that does not fit the datatype (`E-SGR-PROC-<n>`, naming the attribute and the value).
* **`model.md` grammar:** ``` `tier`: TEXT, required, one of `basic`, `premium` ```, each value in backticks (a `|`
  would split the table's cell), a deprecated one marked `` `gold` (deprecated) ``. The generated base class gets `@Attribute(values = {"basic", "premium"})`; a hand-written
  class may write the same.
* **SQL:** the attribute's column gets `CHECK (tier IN ('basic', 'premium'))` with a stable constraint name
  `<table>_<column>_values`; a `NULL` passes for an optional attribute.
* **Repository:** a save with a value outside the list is refused before it is sent (`E-SGR-SPR-<n>`, naming the
  aggregate, the attribute, the value, and the allowed values); the database's check is the second line, also for
  writes past the library.
* **Ontology:** the attribute's range is a data range `owl:oneOf` of the typed literals, ready for SHACL `sh:in` in
  `validate-instance-data-with-shapes-from-the-ontology`.
* **Graph:** no change; the value stays a property of the vertex.
* **Migration (`generate-the-schema-migration`):**
  * adding a value is a compatible change: the check constraint is replaced in place;
  * removing a value is a breaking change: deprecated in one release (`, deprecated since <release>` on the value),
    removed in a later one, and the migration fails (SQLSTATE `23514`, changing nothing) while a row still holds
    the value, since the database validates the stored rows against the new check; removing a value that was not
    deprecated fails the build with `E-SGR-MIG-9`;
  * adding a list to an attribute that had none is breaking when existing rows may hold other values, and is
    deprecated first in the same way; removing a list is compatible;
  * changing the datatype stays refused as today.
* **Security:** none; the check only narrows what is stored.

## Dependencies

* `generate-the-semantic-model-from-the-specification` (GH-11, done)
* `persist-aggregates-through-the-gateway` (GH-19, done)

## Acceptance Criteria

* A `model.md` attribute with `one of` generates `@Attribute(values = ...)`, and the build refuses an empty list, a
  duplicate, or a value that does not fit the datatype, each with its `E-SGR-PROC` error and mitigation.
* The generated schema checks the values through the gateway: a write past the library with another value is refused by
  the database.
* The repository refuses a save with a value outside the list before sending it, with its `E-SGR-SPR` error.
* The ontology gives the attribute an `owl:oneOf` range.
* Adding a value migrates as a compatible change; removing one is refused until it was deprecated and no row holds it.
* The model's JSON of an earlier release, without values, still reads.
* ADR-44 is promoted to `draft` with its evidence.

## Tasks

- [x] Scenarios in the semantic-model, relational-schema, migration, and aggregate-repository contexts, `@pending` first.
- [x] Model, JSON, processor, `model.md` grammar and generator, SQL translator, repository check, ontology, migration
      rules, with their tests.
- [x] Document the grammar, the errors, and the migration rules in the user guide; run the scoped check; record the
      acceptance evidence.

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| A `model.md` attribute with `one of` generates `@Attribute(values = ...)`, and the build refuses an empty list, a duplicate, or a value that does not fit the datatype. | `semantic-model-generator-generates-an-enumeration`; `semantic-model-compiler-refuses-an-enumeration-with-a-value-twice` and `...-value-that-does-not-fit-its-datatype` (`E-SGR-PROC-15`); `EnumerationsTest` (every datatype, JSON refused); an empty `one of` is no cell of the grammar (`E-SGR-GEN-1`), and `@Attribute` without values is no enumeration. | Verified |
| The generated schema checks the values through the gateway: a write past the library with another value is refused by the database. | `relational-schema-translator-checks-the-values-of-an-enumeration` (the constraint `customer_tier_values`); `aggregate-repository-refuses-a-value-outside-an-enumeration-past-the-library` through a real gateway (SQLSTATE `23514`). | Verified |
| The repository refuses a save with a value outside the list before sending it. | `aggregate-repository-refuses-a-value-outside-an-enumeration` through a real gateway: `E-SGR-SPR-22` and no statement reached the gateway; `EnumerationsTest.comparesNumbersByTheirValue`. | Verified |
| The ontology gives the attribute an `owl:oneOf` range. | `ontology-exporter-publishes-the-values-of-an-enumeration`. | Verified |
| Adding a value migrates as a compatible change; removing one is refused until it was deprecated and no row holds it. | `migration-generator-adds-a-value-to-an-enumeration` (1.1), `...-refuses-removing-a-value-that-was-not-deprecated` (`E-SGR-MIG-9`), `...-removes-a-deprecated-value` (2.0); `EnumerationMigrationThroughTheGatewayIT`: refused with `23514` while a row holds the value, applied once none does; `EnumerationChangeTest`. | Verified |
| The model's JSON of an earlier release, without values, still reads. | The released models of `ModelReleasesTest` and the migration scenarios, written without values, read as attributes without an enumeration (`@JsonSetter(nulls = AS_EMPTY)`). | Verified |
| ADR-44 is promoted to `draft` with its evidence. | ADR-44 `Status: draft`, `Needs: impl, utest, itest`; the trace passes. | Verified |

The `model.md` grammar writes each value in backticks (`` one of `basic`, `premium` ``), because a `|` splits the cell of
the table. The scoped check passed (library 304 s, demo 117 s, no warnings).

## Trace Targets

* req~generate-the-semantic-model-from-the-specification~1
* dsn~enumerations-are-attributes-with-allowed-values~1

## Planning Audit

Overall: PASS

Sources read: `Attribute`, `model.md`'s format of a domain model, `derive-the-semantic-model-from-an-existing-database-schema`
(its `CHECK ... IN` criteria), `generate-the-schema-migration`'s compatible and breaking changes, ADR-4 (the ontology),
ADR-20 (the generator), the backlog and ADRs (no enumeration planned anywhere, maintainer, 2026-12-20).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Each criterion is proven by a scenario or a unit test of its module. | |
| trace-targets-exist | REQUIRED | PASS | The requirement exists; ADR-44 is added as `proposed` with this issue. | |
| dependencies-done | REQUIRED | PASS | GH-11 and GH-19 are done. | |
| open-questions-resolved | REQUIRED | PASS | Placement before 012.1.2 confirmed (maintainer, 2026-12-20). | |
| scope-stays-in-bounds | FLAG | PASS | Attributes only; enumerated concepts with individuals stay out. | |
| failure-paths-tested | FLAG | PASS | Refusals at build, save, database, and migration each have a criterion. | |
| one-semantic-model-for-every-store | FLAG | PASS | One list in the model drives SQL, the ontology, the classes, and the repository. | |
| through-the-gateway | FLAG | PASS | The database's check is proven through the gateway. | |
