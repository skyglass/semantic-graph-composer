# Specification

`feat~specification~1`

Specification keeps the product spec-driven: every acceptance criterion of a backlog issue becomes Gherkin scenarios in the words of the semantic model, every scenario is proven by Cucumber, and OpenFastTrace traces every requirement, concept, and decision from the specification to the annotated code and the tests.

Status: proposed

Covers:
- `feat~semantic-graph-composer~1`

Needs: req

## Requirements

| Requirement | Scenarios (use case) |
|-------------|----------------------|
| [`req~derive-scenarios-from-backlog-acceptance-criteria~1`](requirements/derive-scenarios-from-backlog-acceptance-criteria/requirement.md) Derive Scenarios from Backlog Acceptance Criteria | [scenario-deriver](requirements/derive-scenarios-from-backlog-acceptance-criteria/scenario-deriver/scenarios.feature) |
| [`req~trace-every-concept-from-specification-to-code~1`](requirements/trace-every-concept-from-specification-to-code/requirement.md) Trace Every Concept from Specification to Code | [semantic-trace-checker](requirements/trace-every-concept-from-specification-to-code/semantic-trace-checker/scenarios.feature) |

Model: [model](model.md).
