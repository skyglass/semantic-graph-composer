---
name: compile-the-domain-schema
description: Compile the annotated Java model into the JSON domain schema (META-INF/sgc/domain-schema.json) with the sgc-composer annotation processor, read its refusals, and compare it with the deployed schema to classify every change as compatible, needing an upcast, or needing an upgrade of the deployed model. Step 3 of regenerate-the-domain-model; also run alone to check what a model change means for a deployed application.
---

> **Adopted from SQL Gateway Composer** (`../domain-driven-composer/.claude/skills/compile-the-domain-schema/SKILL.md`, the official reference
> project). Where this skill cites an ADR by number, a script under `scripts/`, an architecture test, a module, or a
> document this project does not have yet, it means the reference project's; this project's own decisions are its
> `dsn~` items in `doc/design/architecture_decisions.md`. The mapping is in `doc/developer_guide.md` ("Skills
> adopted from the reference project"). Ask the maintainer before acting on a rule that has no counterpart here.

# Compile the domain schema

The third step of `regenerate-the-domain-model`.

## Compile

Add `sgc-composer` to the module's `annotationProcessorPaths` (the user guide, "Describing aggregates with annotations")
and build. The processor writes `META-INF/sgc/domain-schema.json` into the jar, or refuses the build with every refusal at
once, each on the element it names (`E-COMP-1` to `E-COMP-6`, with mitigations). Fix a refusal in the model
(`derive-the-domain-model-from-acceptance-criteria`), then annotate again.

## Compare with the deployed schema

When the context is deployed, compare the new schema with the one of the deployed release
(`evolve-the-domain-model-without-breaking-older-clients` makes the composer do this at build time):

| Change | Class | Next |
|---|---|---|
| new aggregate, event, channel, or optional field with a default | compatible | step 4 only |
| new event version, retyped or removed field | needs an upcast (ADR-73) | step 4, then `upgrade-a-deployed-domain-model` |
| changed process: a step, branch, route, or condition | needs a new process version, drained and replayed in one release (ADR-174) | `upgrade-a-deployed-domain-model` |
| removed aggregate, event, or channel still in stored events | refused | expand first, contract in a later release |

## Report

The schema's aggregates, events, and channels, and the classified changes; the schema file is the evidence of the step.

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.
