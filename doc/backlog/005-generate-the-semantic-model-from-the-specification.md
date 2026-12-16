# Generate the Semantic Model from the Specification

**Milestone:** OS-1

## Goal

Generate the annotated base classes of every concept from the concept tables of the context's `model.md`, so the specification is the one source of the model's shape and the developer writes only behaviour.

## Design (proposed, to be confirmed with the maintainer)

* The processor option `semanticgraph.specification` names the `model.md` files; its Concepts table (concept, kind, identity, attributes with datatypes, relationships with cardinality and inverse, broader concepts, definition) becomes `<Concept>Base` with the annotations (ADR-20).
* The developer's `<Concept> extends <Concept>Base` is never written; a generated file is never edited.
* A row without identity for an aggregate or entity fails the build with an error that names the row.
* **Security:** none beyond the data source's own login.

## Dependencies

* `derive-scenarios-from-backlog-acceptance-criteria`

## Demo Slice (the driving example)

The demo's annotated classes compile into its semantic model and ontology. The example is chosen in `specify-the-driving-example-from-the-book`; until then this slice is written in neutral terms.

## Acceptance Criteria

* The scenarios of `semantic-model-generator` pass.
* The demo's model is generated from its `model.md`.
* Generated from Money Trail's backlog and `model.md`, the annotated model equals the hand-written one of
  `semantic-graph-demo`, its reviewed expected output (`specify-the-driving-example-from-the-book`, G2, maintainer,
  2026-12-16).

## Tasks

- [ ] Define the Concepts table format in `derive-the-semantic-model-from-scenarios`.
- [ ] Write the generator and its tests.
- [ ] Promote ADR-20 to `draft`.
- [ ] Run `./mvnw verify`; record the acceptance evidence.

## Trace Targets

* req~generate-the-semantic-model-from-the-specification~1
* dsn~generated-model-with-generation-gap~1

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
