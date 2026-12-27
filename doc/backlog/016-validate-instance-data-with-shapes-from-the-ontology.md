# Validate Instance Data with Shapes from the Ontology

**Milestone:** OS-4

## Goal

Publish SHACL shapes derived from the ontology and refuse instance data that violates them before a statement reaches the gateway; the ontology keeps its open-world meaning, the shapes carry the closed-world checks (book, chapter 8: from the conceptual to the design model).

## Design (proposed, to be confirmed with the maintainer)

* The build writes `shapes.ttl` next to the ontology: an attribute's datatype becomes `sh:datatype`, a functional attribute or relationship `sh:maxCount 1`, a required one `sh:minCount 1`, a `@Rule` with a check an `sh:sparql` constraint.
* The persistence adapters validate an aggregate against its shapes before its statements are sent; a violation is refused with an error code that names the instance, the concept, and the shape.
* The analytical database is validated in bulk, and its instances move between the quality levels raw, validated, and published (ADR-21).
* Axioms outside OWL 2 RL become shapes, not OWL (ADR-22).
* **Security:** none beyond the data source's own login.

* **Test data apart from real data** (from `derive-scenarios-from-backlog-acceptance-criteria`, G4, maintainer,
  2026-12-16): the instances that competency questions run on are tagged with the class `Test_Data` in the ontology
  (book, chapters 6 and 8), so shapes and queries never mix them with real data.

## Dependencies

* `query-current-state-and-history-in-the-analytical-database`

## Demo Slice (the driving example)

Invalid demo instance data is refused by a shape derived from its ontology. The example is chosen in `specify-the-driving-example-from-the-book`; until then this slice is written in neutral terms.

## Acceptance Criteria

* The scenarios of `shape-validator` pass against the gateway.
* A violation names the instance, the concept, and the shape, and no statement reaches the gateway.
* Shapes that cannot all hold, such as a minimum count above the maximum, fail the build with an error code that
  names the concept and both rules (maintainer, 2026-12-18).
* A shape has a severity: a violation refuses the instance, a warning is reported with the instance and the shape and
  the instance is kept (maintainer, 2026-12-18).
* A shape can require one of several attributes, such as an email or a phone number, and can require a value to match
  a pattern; the message names every alternative (maintainer, 2026-12-18).
* A policy shape (such as exactly one employee number or a pass mark of 70) belongs to the module that consumes the concept and names its owner, its date, and the condition to revisit it; the published ontology states no policy as an axiom (ADR-50). (maintainer, 2026-12-23)
* The shape report and every answer mark a fact as stated, unknown (not recorded), or contradicting a rule; a missing fact is never reported as false or as a violation unless a shape requires it. (maintainer, 2026-12-23)

* A placeholder (`N/A`, `None`, an empty field) in a typed attribute of raw data is kept as raw text with the shape's
  message; it never becomes a typed default such as 0, and the validated graph has no value for it, answered as
  unknown (GC2, maintainer, 2026-12-24).

* A shape can require that the target of a relationship exists; a reference without a target is reported with the
  instance and the shape, and no edge is written for it (GC4, maintainer, 2026-12-27).

## Tasks

- [ ] Promote ADR-50 to draft with its evidence (policy shapes with their owners).
- [ ] Write the shapes writer and the validation.
- [ ] Run `./mvnw verify`; record the acceptance evidence.

## Trace Targets

* req~validate-instance-data-with-shapes-from-the-ontology~1
* dsn~ontology-published-as-owl-turtle~1
* dsn~generated-ontology-within-owl-2-rl~1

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
