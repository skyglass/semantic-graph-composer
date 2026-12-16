# Specify the Driving Example from the Book

**Milestone:** SG-1

## Goal

Choose, with the maintainer, the driving example of the product from the first chapters of the book, and specify it as a demo whose slices every later issue makes work, the way Rewind Bank drives SQL Gateway Composer.

## Design (proposed, to be confirmed with the maintainer)

* A demo context `doc/demo/<example>/` with its domain model (concepts, relationships, rules, events), its ontology goals, and the questions it must answer in SQL and in the graph.
* A module `semantic-graph-demo` with the annotated model of the example; every scenario `@pending` until its issue implements it.
* Every later backlog issue gets a `## Demo Slice` section.
* **Security:** none beyond the data source's own login.

## Dependencies

* `prove-the-generated-statements-through-a-real-gateway`

## Acceptance Criteria

* The maintainer confirmed the example and its source chapter.
* The demo's scenarios parse as Gherkin and are linked in the trace.
* The demo's annotated model compiles into a semantic model and an ontology.

## Tasks

- [ ] Propose two or three examples from the chapters read so far.
- [ ] Write the demo's domain model and scenarios.
- [ ] Add `semantic-graph-demo` and the `## Demo Slice` of every backlog issue.
- [ ] Run `./mvnw verify`; record the acceptance evidence.

## Trace Targets

* req~describe-the-domain-with-semantic-annotations~1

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
