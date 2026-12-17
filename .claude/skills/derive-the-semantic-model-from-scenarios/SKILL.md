---
name: derive-the-semantic-model-from-scenarios
description: Derive the concepts, kinds, identities, attributes, relationships, taxonomy, rules, and domain events an issue needs from its scenarios, and write them into the context model and glossary. Use when planning an issue or reviewing whether the model covers its scenarios.
---

# Derive the Semantic Model from Scenarios

Read the issue's scenarios in time order and derive:

1. **Concepts:** each thing a scenario names in double quotes is a concept. Decide its kind: an aggregate if its rules
   decide a change in one transaction; an entity if it has identity inside an aggregate; a value object if it is
   defined only by its values; a concept of the taxonomy only if it classifies without storage.
2. **Identity and attributes:** one identity per aggregate or entity; every value a rule or a query needs is an
   attribute with a datatype (TEXT, INTEGER, BIGINT, DECIMAL, DOUBLE, BOOLEAN, DATE, TIMESTAMP, UUID, JSON).
3. **Relationships:** a verb phrase from source to target (`placed`), with cardinality, an inverse name, and whether it
   is transitive or symmetric; between aggregates, by identity only (ADR-6).
4. **Taxonomy:** broader concepts (`PremiumCustomer` is a `Customer`).
5. **Rules:** each decision is a business rule with a `dom~` trace ID.
6. **Events:** each fact a scenario makes true is a past-tense domain event of an aggregate, with its version.

Write the Concepts table, the rules, and the events in the format of a domain model
(`doc/design/domain/semantic-model/model.md`, "The format of a domain model"): `semantic-graph-maven-plugin` generates
the annotated `<Concept>Base` classes from it (ADR-20), so a cell outside the grammar fails the build.

Reuse an existing element before adding one; name with `naming`. Write the elements into the context's `model.md`
(Concepts table and Code Mapping, `PLANNED`) and the glossary. Report the elements per scenario and the open
questions, then stop for the maintainer.
