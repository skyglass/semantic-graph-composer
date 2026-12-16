---
name: deliver-a-request
description: Carry a request the user writes in their own words all the way through the delivery pipeline - backlog issues added, changed, or deleted; the structured specification (domain model and Gherkin scenarios); the code; the Flyway migration of the schema change; and the new version rolled out through every SQL Gateway Composer instance. Works in any project that has a delivery profile. Use when the user describes a feature, a change, a removal, or a decision in prose and wants it delivered, or says "deliver this", "make it so", or "take this through the pipeline".
---

# Deliver a request

The whole pipeline, from the user's text to the new version running behind every gateway instance. Each step is a
skill of its own and can run alone; this skill runs them in order, keeps the state, and stops at the checkpoints.

Every path, command, and convention comes from the project's **delivery profile** (`doc/delivery_profile.md`, written
by `set-up-the-delivery-pipeline`). A profile entry marked *not yet available* stops this step with that message and
the backlog issue that provides it; never guess a command or a path.

## The pipeline

| Step | Skill | Output | Checkpoint |
|---|---|---|---|
| 0 | `set-up-the-delivery-pipeline` | the delivery profile (only when it is missing or stale) | the user fills in what the project cannot tell |
| 1 | `turn-a-request-into-backlog-changes` | issues added, changed, deferred, or deleted; decisions and questions recorded | **every interpretation and every deletion is confirmed** |
| 2 | `specify-the-backlog-changes` | Gherkin scenarios, domain model, glossary, the next model version | the model diff is shown |
| 3 | `implement-the-specified-changes` | red, then green; deprecations in the code; full build | the build is green |
| 4 | `generate-the-schema-migration` | the next Flyway script, verified on an empty database and on the deployed version | a refused change stops here |
| 5 | `roll-out-a-new-version-through-the-gateway` | the new version behind every gateway instance | **always confirmed before the first deployment command** |

## Rules

1. **Start with the state.** Read the profile, `PLAN.md`, and `git status`. If an earlier run stopped, continue at the
   first step without its output; never redo a finished step.
2. **One request, one pass.** A request that touches several issues takes all of them through steps 2-4 together, so
   the model gets one new version and one migration.
3. **Explicit words are applied exactly; interpretations are asked** (AGENTS.md). A sentence that could mean two
   backlog changes is a question, not a guess.
4. **Safe model changes only** (ADR-23 of the semantic graph composer, adopted for every project): additions are
   compatible; anything removed, renamed, or retyped is first deprecated (`@Deprecated(since = ..., forRemoval = true)`),
   the client fixes every use before the next version, and only a later version removes it. The build fails
   otherwise. Every version then rolls out without a pause (ADR-24).
5. **Stop on red.** A failing build, trace, migration check, or readiness check ends the run with the evidence and the
   step to resume from.
6. **Nothing outward-facing without a yes:** no deployment, commit, push, or pull request unless the user asked for it
   in this request or confirms it now.
7. **Report** at the end: the backlog changes, the new model version and its classification, the migration file, the
   test and trace results, and where the rollout stands.

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.
