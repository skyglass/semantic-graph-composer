---
name: specify-the-backlog-changes
description: Turn changed backlog acceptance criteria into the structured specification - Gherkin scenarios with stable trace IDs, the domain model (concepts, identities, attributes with types, relationships, rules, events, deprecations), the glossary, the requirements index - and the next model version with its classification (compatible, deprecating, or breaking). Step 2 of deliver-a-request; also use alone when criteria changed and the specification must follow.
---

# Specify the backlog changes

Every path, command, and convention comes from the project's **delivery profile** (`doc/delivery_profile.md`, written
by `set-up-the-delivery-pipeline`). A profile entry marked *not yet available* stops this step with that message and
the backlog issue that provides it; never guess a command or a path.

## Steps

1. **Scenarios first.** For every new or changed acceptance criterion: at least one scenario of the happy path and one
   of its failure path, in the words of the glossary, filed where the profile says, tagged as not yet implemented,
   each with its trace ID and the requirement it covers. A scenario whose meaning changes gets a new ID version; a
   reworded one keeps its ID. (In the semantic graph composer: `derive-scenarios-from-acceptance-criteria`.)
2. **Model second, from the scenarios.** Every noun a scenario needs is a concept, attribute, or relationship of the
   context's model with its type and cardinality; every verb a command, event, or rule. Add what is missing, change
   what changed, and mark what goes as **deprecated since <next version>, for removal**, naming its successor. Never
   delete an element the deployed model has. (In the semantic graph composer:
   `derive-the-semantic-model-from-scenarios`.)
3. **Removal only of what may go:** an element leaves the model only when an earlier deployed version deprecated it and
   the deployed client no longer uses it (the profile's deployed model record says so). Otherwise keep it deprecated
   and tell the user what still uses it.
4. **Classify the next model version:** compatible (only additions), deprecating (adds deprecations), or breaking
   (removes deprecated elements); a breaking version is a new major version, the others a new minor version. Write
   the version where the profile keeps it.
5. **Glossary and index:** every new term defined once; the requirements index and the context's feature table list
   every new requirement.
6. **Check:** the quick check and the trace of the profile pass; show the user the model diff (added, deprecated,
   removed) and the version.

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.
