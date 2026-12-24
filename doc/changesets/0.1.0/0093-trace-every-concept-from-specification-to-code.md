# GH-93 Trace Every Concept from Specification to Code

**Milestone:** OS-2

## Goal

Fail the build when the domain model of a context and the semantic model the build compiled differ, so specification and code never drift.

## Design (gap review T1 to T5, maintainer, 2026-12-24: "confirm all")

* **Where drift is left (T1):** since ADR-20 the base classes are generated from `model.md`, so a concept of a generated
  module cannot be missing; drift is left where a developer's subclass annotates a member `model.md` does not list,
  where a module is annotated by hand, and in the Code Mapping tables, which nothing checked. The check compares the
  compiled semantic model with the domain models both ways (concepts, members, relationships, rules), and every
  `IMPLEMENTED` row of a Code Mapping must name types and paths that exist in its modules; `PLANNED` rows may name
  what does not exist yet.
* **Where it runs (T2):** the `check` goal of `semantic-graph-maven-plugin`, for client projects and the demos, and
  `SemanticTraceTest` for the library's own bounded contexts. ADR-14 is promoted to `draft`.
* **The errors (T3):** build codes without a next step, each naming the file, the line, and the element:
  `E-SGR-GEN-9` (in the domain model, not in the code), `E-SGR-GEN-10` (annotated, not in the domain model),
  `E-SGR-GEN-11` (a Code Mapping row outside the grammar), `E-SGR-GEN-12` (a type or path its modules do not have).
* **The grammar of a Code Mapping (T4):** the header `| Domain element | Java | Module | Status |`; in the column Java
  every name in backticks is a Java type (an annotation's `@`, package segments, nested types, and a member or constant
  allowed, such as `owl.TurtleWriter` or `SqlDatabase.SCHEMA_GENERATION`) or a path with a slash; any other name is
  written without backticks; the column Module names the modules of the row; the status is `IMPLEMENTED`,
  `PLANNED`, or `DEPRECATED`, optionally with its issues in parentheses.
* **Scenarios (T5):** a passing case, the concept missing in the code, an annotated member the domain model lacks, and
  an implemented row whose type is missing. The "Silver" tables of
  `annotate-the-six-jobs-of-the-silver-layer-and-generate-their-migration` join the check when that issue lands.
* **Security:** none beyond the data source's own login.

## Dependencies

* `generate-the-semantic-model-from-the-specification`

## Demo Slice (the driving example)

Every demo concept traces from its criterion to its scenario, its class, and its test. The example is chosen in `specify-the-driving-example-from-the-book`; until then this slice is written in neutral terms.

## Acceptance Criteria

* The scenarios of `semantic-trace-checker` pass.
* A concept missing in the code fails the build with an error that names it and its row.
* An annotated member, relationship, or rule that the domain model lacks fails the build, naming it and its class.
* An implemented Code Mapping row that names a type or path its modules do not have, or a row outside the grammar,
  fails the build, naming the row.
* The library's own six Code Mappings pass the check.

## Tasks

- [x] Write the check and its tests.
- [x] Promote ADR-14.
- [x] Run `./mvnw verify`; record the acceptance evidence.

## Implementation Notes

* **The check found drift at once:** fourteen implemented rows of the library's Code Mappings (analytics,
  persistence, translation) named types of modules their Module column did not list; each row now lists every module
  its types are in. One row of the workspaces context named a Kubernetes resource in backticks; it is written in words
  now.
* **Money Trail agrees:** the demo's build runs the check, and its compiled model and `doc/model.md` list the same
  concepts, members, relationships, and rules.
* **Members by name:** the comparison is by name; a member's datatype is the generator's, so a hand-written subclass
  that changes it is a later refinement, if it is ever needed.

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| The scenarios of `semantic-trace-checker` pass. | `SemanticTraceCheckerCucumberTest`: four scenarios, without `@pending`. | Verified |
| A concept missing in the code fails the build with an error that names it and its row. | Scenario "Fail on a concept of the domain model that the code lacks"; `SemanticTraceTest.reportsEveryMemberRelationshipAndRuleMissingOnEitherSide`. | Verified |
| An annotated member, relationship, or rule that the domain model lacks fails the build, naming it and its class. | Scenario "Fail on an annotated member that the domain model lacks"; the same unit test (members, relationships, rules, and a whole concept, both ways). | Verified |
| An implemented Code Mapping row that names what its modules do not have, or a row outside the grammar, fails the build, naming the row. | Scenario "Fail on an implemented row of the Code Mapping whose type the module lacks"; `checksTheGrammarAndTheImplementedRowsOfACodeMapping`, `refusesAMappingWithAnotherHeader`. | Verified |
| The library's own six Code Mappings pass the check. | `everyImplementedRowOfTheLibrarysContextsNamesWhatExists`. | Verified |

## Trace Targets

* req~trace-every-concept-from-specification-to-code~1
* dsn~one-openfasttrace-trace~1

## Planning Audit

Overall: PASS

Sources read: this changeset, ADR-14, ADR-20, the changeset of GH-11, the scenarios of `semantic-trace-checker`, the
six contexts' `model.md`, the `check` and `generate` goals, the gap review T1 to T5 (maintainer, 2026-12-24).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Each criterion names its scenario or test. | |
| trace-targets-exist | REQUIRED | PASS | The requirement and ADR-14 exist. | |
| dependencies-done | REQUIRED | PASS | `generate-the-semantic-model-from-the-specification` is done (GH-11). | |
| open-questions-resolved | REQUIRED | PASS | T1 to T5 confirmed. | |
| scope-stays-in-bounds | FLAG | PASS | The Silver tables join later, in their own issue. | |
| failure-paths-tested | FLAG | PASS | Every error code has its test. | |
| one-semantic-model-for-every-store | FLAG | PASS | The check compares the specification with the one compiled model. | |
| through-the-gateway | FLAG | PASS | A build check; no statement is sent. | |
