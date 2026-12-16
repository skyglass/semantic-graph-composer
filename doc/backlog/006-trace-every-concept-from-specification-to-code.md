# Trace Every Concept from Specification to Code

**Milestone:** OS-2

## Goal

Fail the build when the domain model of a context and the semantic model the build compiled differ, so specification and code never drift.

## Design (proposed, to be confirmed with the maintainer)

* `SemanticTraceCheck` compares the Concepts tables of every `model.md` with `META-INF/semantic-graph/semantic-model.json`: concepts, kinds, identities, attributes, relationships, and rules.
* The Code Mapping table of `model.md` names the Java type of each concept.
* Promote ADR-14 to `draft`: the trace runs in `verify` and fails on any defect.
* **Security:** none beyond the data source's own login.

## Dependencies

* `generate-the-semantic-model-from-the-specification`

## Demo Slice (the driving example)

Every demo concept traces from its criterion to its scenario, its class, and its test. The example is chosen in `specify-the-driving-example-from-the-book`; until then this slice is written in neutral terms.

## Acceptance Criteria

* The scenarios of `semantic-trace-checker` pass.
* A concept missing in the code fails the build with an error that names it and its row.

## Tasks

- [ ] Write the check and its tests.
- [ ] Promote ADR-14.
- [ ] Run `./mvnw verify`; record the acceptance evidence.

## Trace Targets

* req~trace-every-concept-from-specification-to-code~1
* dsn~one-openfasttrace-trace~1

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
