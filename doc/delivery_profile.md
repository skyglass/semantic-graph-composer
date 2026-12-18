# Delivery Profile

Read by the delivery pipeline skills (`deliver-a-request` and the steps it runs). Checked on 2026-12-16.

## Project

* Instructions: `AGENTS.md` (included by `CLAUDE.md`)
* Language and build tool: Java 21 release on JDK 25, Maven wrapper (`./mvnw`), six library modules
* Reference project: SQL Gateway Composer, `../domain-driven-composer` (`follow-the-reference-project`)

## Backlog

* Issues: `doc/backlog/NNN-slug.md` (decimal numbers place an issue between two others); format: `manage-issues`,
  section "In this project"; next issue: the first of `PLAN.md`'s "Next issues" still in the backlog
* Completed issues: `doc/changesets/<version>/` and `doc/changes/changes_<version>.md`
* Open questions: `doc/design/open_issues.md`; decisions: `doc/design/architecture_decisions.md` (ADR-n, `dsn~` items)

## Specification

* Requirements index: `doc/system_requirements.md`; per context `doc/design/domain/<context>/`: `feature.md`,
  `model.md`; global glossary `doc/design/domain/glossary.md`
* Scenarios: `doc/design/domain/<context>/requirements/<requirement>/<use-case>/scenarios.feature`; IDs
  `scn~<context>.<use-case>-<title>~<n>`; not yet implemented: `@pending` on the feature
* Skills of this project for the steps: `derive-scenarios-from-acceptance-criteria`,
  `derive-the-semantic-model-from-scenarios`, `annotate-the-semantic-model`, `implement-issue`, `naming`
* Model version: computed by the plugin goal `migration` (GH-15, ADR-23), which keeps every released model as
  `src/main/resources/META-INF/semantic-graph/releases/model-<major>.<minor>.json` and its migration as
  `src/main/resources/db/migration/semanticgraph/V<n>__semantic_graph_<major>_<minor>.sql`; the release is
  `semanticGraph.release`, the project's version by default; versioning: minor = compatible or deprecating,
  major = removes deprecated elements (maintainer, 2026-12-16)

## Build

* Full build: `./mvnw verify` (unit and Cucumber tests and the OpenFastTrace trace)
* Quick check of a documentation change: `./mvnw -q verify -DskipTests -pl .` (the trace)
* Check before every merge: `scripts/local-ci.sh` (`--affected` for documents only); GitHub Actions runs daily on
  `main` only (ADR-37)
* Removal warnings: `-Xlint:removal` in the compiler arguments of the client application

## Migration

* Generator: *not yet available* (`generate-the-migration-from-the-change-of-the-semantic-model`); until then by hand
  from the model diff (`generate-the-schema-migration`, steps 2-3)
* Location: `db/migration/semanticgraph/` of the client application; naming `V<version>__<change>.sql`, with a version
  scheme that never collides with the application's own migrations (decided in the planning audit of
  `generate-the-migration-from-the-change-of-the-semantic-model`)
* Dialect: PostgreSQL 18 behind SQL Gateway Composer (`provider=postgresql`)
* Deployed model record: *not yet available* (same issue)
* Runner: the client application's Spring Boot Flyway at startup, through its data source
  `jdbc:sgc://<gateway>/<database>?provider=postgresql` (maintainer, 2026-12-16)

## Rollout

* Client application: *not yet available*, the demo of the driving example (`specify-the-driving-example-from-the-book`)
* Deploy commands: *not yet available* (`deploy-the-demo-and-its-gateways-through-a-safe-pipeline`):
  `AWS_PROFILE=semantic-graph-agent ./deployment/publish-and-redeploy.sh <version>`; from GitHub:
  `gh workflow run release.yml` (`deploy-from-github-actions-without-stored-cloud-credentials`), approved by the maintainer
* How secrets are kept from git, GitHub, and the agent: [Deploy Safely](user-guide/deploy-safely.md)
* Gateway instances: the reference project's `sgc-demo` Docker Compose runs one gateway instance behind Traefik (a
  second one in its OS-2); readiness `/actuator/health/readiness` of each instance
* Databases behind the gateway: `pg-reference` and `pg-replica` (PostgreSQL 18) in `sgc-demo`
* Schema version query, through each gateway instance:
  `SELECT max(version) FROM flyway_schema_history WHERE success` (in the semantic graph's own location once the
  version scheme is decided)
* Smoke scenarios after the rollout: *not yet available* (the demo's scenarios)
* Secrets: none in this file; logins come from the client's own OpenID token or environment variables
