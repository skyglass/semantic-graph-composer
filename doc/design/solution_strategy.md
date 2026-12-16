# Solution Strategy

| Goal | Strategy |
|---|---|
| One blueprint of the subject area | annotations on DDD classes, compiled at build time into one semantic model (ADR-3) and published as an OWL ontology (ADR-4) |
| Efficient, scalable storage and computation | the relational schema for state (ADR-5, ADR-6), the property graph for connected questions (ADR-7, ADR-18), one query for both (ADR-8) |
| Replicable, replayable data | every statement through SQL Gateway Composer (ADR-16), asynchronous writes by its marker (ADR-9), event-sourcing checkpoints on its transaction log (ADR-19) |
| Distributed like an ORM | Maven jars, Hibernate and Spring Boot adapters on an ORM-neutral core (ADR-1, ADR-11, ADR-17) |
| Spec-driven development | requirements, scenarios, Cucumber, and OpenFastTrace (ADR-12 to ADR-14) |
