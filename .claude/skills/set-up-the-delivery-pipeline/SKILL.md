---
name: set-up-the-delivery-pipeline
description: Write or check the delivery profile (doc/delivery_profile.md) of any project, so the delivery pipeline skills know its backlog, specification layout, model, build, migration, and rollout through SQL Gateway Composer. Use the first time deliver-a-request runs in a project, when a profile entry is missing or a command in it fails, and when the user asks to set up the pipeline in another project.
---

# Set up the delivery pipeline

The pipeline skills hold no paths or commands of their own; the profile does. To use the pipeline in another project,
copy these skills (`deliver-a-request`, `set-up-the-delivery-pipeline`, `turn-a-request-into-backlog-changes`,
`specify-the-backlog-changes`, `implement-the-specified-changes`, `generate-the-schema-migration`,
`roll-out-a-new-version-through-the-gateway`) into its `.claude/skills/` and run this skill there.

## Steps

1. **Read the project:** `AGENTS.md` or `CLAUDE.md`, `README.md`, `PLAN.md`, the build files (`pom.xml`,
   `build.gradle`, `package.json`), `doc/`, existing Flyway scripts (`db/migration`), Spring Boot configuration
   (`spring.flyway.*`, `spring.datasource.url`), and deployment files (`compose*.yml`, Helm charts, Kubernetes
   manifests).
2. **Fill in every section of the template below** from what you found. Mark what you could not find *ask the user*,
   and what the project does not have yet *not yet available* with the backlog issue that will provide it.
3. **Ask the user** for the *ask the user* entries in one question each, and write the answers with
   "(maintainer, <date>)".
4. **Never write a secret:** a password, token, or key is named by its environment variable or secret store entry
   only.
5. **Check every command** that is safe to run (build, trace, a dry-run): run it once and note the result. Never run a
   deployment command to check it.

## Template

```markdown
# Delivery Profile

Read by the delivery pipeline skills (`deliver-a-request`). Checked on <date>.

## Project
* Instructions: <AGENTS.md / CLAUDE.md>
* Language and build tool: <...>

## Backlog
* Issues: <doc/backlog/NNN-slug.md>; format: <skill or example file>; next issue: <PLAN.md line>
* Open questions: <file>; decisions: <ADR file>

## Specification
* Requirements index: <file>; per context: <feature.md, model.md, glossary.md>
* Scenarios: <path pattern>; IDs: <scheme>; not yet implemented: <tag>
* Model version: <where it is kept>; versioning: minor = compatible or deprecating, major = removes deprecated elements

## Build
* Full build: <command>; quick check: <command>; trace: <command>

## Migration
* Generator: <command or "by hand from the model diff">; location: <db/migration/...>; naming: <V<version>__<change>.sql>
* Dialect: <PostgreSQL ...>; deployed model record: <file or tag>
* Runner: the client application's Spring Boot Flyway at startup, through its data source (the gateway)

## Rollout
* Client application: <name>; deploy one instance: <command>; deploy the rest: <command>; instances: <n>
* Gateway instances: <names>; readiness: <URL per instance, e.g. /actuator/health/readiness>
* Databases behind the gateway: <reference and replicas>; schema version query: <SQL through each gateway instance>
* Smoke scenarios after the rollout: <tag or command>
```

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.
