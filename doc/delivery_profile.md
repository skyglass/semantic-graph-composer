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

* Client application: Money Trail's service (`net.skycomposer.moneytrail.service` in `semantic-graph-demo`), whose
  `money-trail.release` (1 or 2) chooses the released semantic model and the last migration it applies
* Deploy commands, target `local` (Docker Compose on this machine, run by the agent and the maintainer):
  `deployment/start.sh local all`, `deployment/publish-and-redeploy.sh local <release>`, `deployment/destroy.sh local`
  (`--data` removes the data and the secrets too), through `guarded-run`; the end-to-end test
  `deployment/rollout-test.sh local`. Target `aws`: *not yet available* (`deploy-the-demo-to-aws`, run by the
  maintainer only); from GitHub: `deploy-from-github-actions-without-stored-cloud-credentials`
* How secrets are kept from git, GitHub, and the agent: [Deploy Safely](user-guide/deploy-safely.md); on `local`,
  `deployment/secrets.sh` generates them once into `~/.local/state/semantic-graph/local/secrets` (owner only) and
  never prints them; `deployment/check-for-leaked-secrets.sh local` is the canary check
* Gateway instances: `gw-1`, `gw-2`, `gw-3`, one instance group (Raft needs a majority, so one can stop), with their
  configuration database `pg-config` and the transaction log in SeaweedFS; readiness `/actuator/health/readiness` of
  each, on `localhost:8081` to `8083`
* Databases behind the gateway: `pg-reference` (PostgreSQL 18 with Apache AGE, TLS only)
* Schema version query, through each gateway instance: `deployment/schema-version.sh local <gateway>`, which runs
  `SELECT max(version::int) FROM money_trail.semantic_graph_schema_history WHERE success` as Money Trail's login
* Smoke checks after the rollout: `deployment/smoke.sh local <release>`; the write load: `deployment/load.sh local
  start|stop|check`
* Secrets: none in this file; the client's gateway password is a generated file until
  `log-the-client-in-to-the-gateway-with-its-users-tokens`
