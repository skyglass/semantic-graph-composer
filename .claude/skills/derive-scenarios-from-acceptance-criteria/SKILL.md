---
name: derive-scenarios-from-acceptance-criteria
description: Turn the acceptance criteria of a backlog issue into Gherkin scenarios of requirements, in the words of the semantic model, with OpenFastTrace IDs. Use when planning or implementing an issue, or when a criterion changes.
---

# Derive Scenarios from Acceptance Criteria

For each acceptance criterion of the issue:

1. Find the requirement it proves (`req~<slug>~1`) in its context; create one with `review-reference-material`'s rules
   when none fits.
2. Write one scenario per behaviour, success and failure, in
   `doc/design/domain/<context>/requirements/<requirement>/<use-case>/scenarios.feature`:

```gherkin
  @id:scn~<context>.<use-case>-<behaviour-in-kebab-case>~1
  # Covers: req~<requirement>~1
  Scenario: <Behaviour in the words of the domain>
    Given <state, naming concepts, attributes, and relationships in double quotes>
    When <the one action of the actor>
    Then <the observable outcome, an error code for a refusal>
```

3. Use only terms of the glossary and the semantic model; a new term is a glossary row first.
4. A scenario that is not implemented yet lives in a feature file tagged `@pending`, without `# Needs: at`.
5. Check that the scenario parses (`./mvnw -q verify -DskipTests -pl .` runs the trace over it).
