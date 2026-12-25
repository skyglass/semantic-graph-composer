# Specification Model

Specification keeps the product spec-driven: every acceptance criterion of a backlog issue becomes Gherkin scenarios in the words of the semantic model, every scenario is proven by Cucumber, and OpenFastTrace traces every requirement, concept, and decision from the specification to the annotated code and the tests.

The terms are defined in the [glossary](../glossary.md); the requirements are listed in the [feature](feature.md).

## Links of a scenario

A scenario names, in comments above its `Scenario:` line, what it serves and what it uses: `# Criterion: <issue>/<n>`
(the `n`-th acceptance criterion of a backlog issue, named by its file name without the number),
`# Question: <issue>/<n>` (the `n`-th entry of the issue's `## Competency Questions`), and
`# Uses: Customer, Account.paidTo` (concepts and their attributes or relationships from the `## Concepts` table of
`model.md`). Quoted words in steps are values. `SpecificationCheck` refuses a criterion or question without a
scenario, a link to a criterion or question that does not exist, and a concept or member the model lacks.

## Code Mapping

| Domain element | Java | Module | Status |
|---|---|---|---|
| Scenario vocabulary check | `SpecificationCheck` | semantic-graph-test | IMPLEMENTED |
| Specification layout check | `SpecificationLayout` | semantic-graph-test | IMPLEMENTED |
| Semantic trace check | `SemanticTrace`, `CheckMojo`; tests `SemanticTraceTest`, `SemanticTraceCheckerSteps` | `semantic-graph-maven-plugin` | IMPLEMENTED (GH-93) |
