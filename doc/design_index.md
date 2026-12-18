# Design

This architecture follows a lightweight arc42 structure. The requirements are authoritative in
[System Requirements](system_requirements.md); this index explains how the modules realize them.

## Structure

* [Constraints](design/constraints.md)
* [Context and Scope](design/context_and_scope.md)
* [Solution Strategy](design/solution_strategy.md)
* [Building Block View](design/building_block_view.md)
* [Testing Strategy](design/testing_strategy.md)
* [Architecture Decisions](design/architecture_decisions.md)
* [Reasoning](design/reasoning.md): what infers, what checks consistency, and what explains, in the specification and in the running system
* [Quality Requirements](design/quality_requirements.md)
* [Domain Model and Specifications](design/domain/README.md), with the [glossary](design/domain/glossary.md)
* [Workspace Studio Blueprint](design/saas_blueprint.md): the software-as-a-service tool of milestones OS-2 and OS-5
* [Open Issues](design/open_issues.md) and [Resolved Issues](design/resolved_issues.md)
* [Reference Material](reference-material/README.md): the book, chapter by chapter

## Specifications

Executable Gherkin, one `scenarios.feature` per requirement and use case, in
`<context>/requirements/<requirement>/<use-case>/` (ADR-12).
