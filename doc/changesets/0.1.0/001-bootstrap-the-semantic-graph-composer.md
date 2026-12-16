# Bootstrap the Semantic Graph Composer

**Milestone:** SG-1

## Goal

Give the product its working method and a first working slice before any book chapter: the spec-driven skeleton
adapted from SQL Gateway Composer, and annotations that reach SQL and the graph.

## Design

* Six Maven modules (ADR-1) with Java 21 as the target and the reference project's platform (Spring Boot 4.1.2,
  Hibernate 7, Cucumber 8, OpenFastTrace 4).
* The annotations (ADR-2), the processor with the JSON model and the OWL ontology (ADR-3, ADR-4), the relational and
  graph translators (ADR-5 to ADR-7), semantic queries (ADR-8), Hibernate's dialect and asynchronous writes for
  `sgc-jdbc` (ADR-9, ADR-10), and the Spring Boot auto-configuration (ADR-11).
* Five bounded contexts with 17 requirements; the implemented scenarios run with Cucumber, the rest are `@pending`.

## Dependencies

* none

## Acceptance Criteria

* `./mvnw verify` passes with every unit and Cucumber test and the trace.
* Each enforced ADR is `draft` with `Needs: impl, utest` and tagged evidence.
* The main feature of the product is `feat~semantic-graph-composer~1`.

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| `./mvnw verify` passes with every unit and Cucumber test and the trace | `./mvnw verify` on 2026-12-15: unit and Cucumber tests of five modules, and the OpenFastTrace trace with 0 defects | Verified |
| Each enforced ADR is `draft` with evidence | ADR-3 to ADR-11 are `draft` with `Needs: impl, utest` and `[impl -> ...]` and `[utest -> ...]` tags | Verified |
| The main feature is `feat~semantic-graph-composer~1` | `doc/system_requirements.md` | Verified |
