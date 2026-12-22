# GH-55 Deploy the Demo and Its Gateways through a Safe Pipeline

**Milestone:** OS-2

## Goal

Give the delivery pipeline its last step on a deployment the agent and the CI can run: the demo client application and
the SQL Gateway Composer instances behind it, deployed with one command per mode to the `local` target (Docker Compose
on one machine, generated secrets), and a new model version rolled out through every gateway instance while the demo
keeps writing (maintainer, 2026-12-20). The same scripts deploy to AWS in `deploy-the-demo-to-aws`, which only the maintainer runs. The
steps and the reasons are in [Deploy Safely](../user-guide/deploy-safely.md). The business model pattern demos roll
their second model version out to this deployment (stage 5 of their pipeline).

## Design (proposed, to be confirmed with the maintainer)

* **Split of the earlier issue (gap review, (maintainer, 2026-12-20), "confirm all"):** the AWS half is `deploy-the-demo-to-aws`,
  the client's token login `log-the-client-in-to-the-gateway-with-its-users-tokens`, and the repository guard rails
  `guard-the-repository-against-leaked-secrets`. The agent has no AWS identity and runs no AWS command (ADR-25).
* `deployment/` with the workshop's shape, every script taking the target first: `start.sh <target> infra|images|app|all`,
  `publish-and-redeploy.sh <target> <version>`, `destroy.sh <target>` (keeps the data volumes); the `local` target needs
  no `infra`.
* **The deployment view, from the reference project's own Compose files** (`config/gateway`, `config/seaweedfs`):
  Traefik in front of two Money Trail instances, three gateway instances in one instance group (Raft needs a majority,
  so one instance can stop while the others write; maintainer, 2026-12-20, "continue"), `pg-config`, `pg-reference`
  with Apache AGE and TLS only, and the transaction log in SeaweedFS. Keycloak comes with
  `log-the-client-in-to-the-gateway-with-its-users-tokens`; Vault and `pg-replica` are not needed on `local`, where the
  gateways read their secrets from files. Every container has a memory limit (about 3.5 GiB in all).
* **Secrets on `local`:** `deployment/secrets.sh` generates them once into `~/.local/state/semantic-graph/local/secrets`,
  readable by the owner only and kept across restarts so the data volumes keep their logins, mounted read-only into the
  services that need them, never printed; the client's gateway password is one of them until the token login.
* `app` follows `roll-out-a-new-version-through-the-gateway`: gateways ready, one client instance migrates with its
  Spring Boot Flyway through the gateway, every database shows the new version through every gateway instance, the
  other client instance rolls, the smoke scenarios run, the deployed model is recorded.
* **The Money Trail service (maintainer, 2026-12-20, "add the Money Trail service to issue 55"):** Money Trail becomes
  a runnable Spring Boot client application in the demo (`net.skycomposer.moneytrail.service`): open an account, send
  a transfer and read its outcome, read a balance and a report, and a readiness check. `money-trail.release` (1 or 2)
  chooses the released semantic model it writes with and the last migration its Flyway applies, so image `1` and image
  `2` are Money Trail's two released versions, and `publish-and-redeploy.sh local 2` rolls a real migration out. A load
  script keeps sending transfers during the rollout and then checks that every acknowledged transfer is stored exactly
  once.
* Every heavy step runs through `guarded-run` (about a dozen containers).
* **Security:** generated secrets only, never in git, output, or the agent's context; admin consoles bound to localhost.

## Dependencies

* `specify-the-driving-example-from-the-book` (the demo client application to deploy)
* `switch-a-client-application-to-a-new-model-version-through-the-gateway`

## Acceptance Criteria

* `start.sh local all` deploys the demo from an empty Docker; `destroy.sh local` removes everything but the data
  volumes, and a new `start.sh local all` finds the data again.
* `publish-and-redeploy.sh local <release>` rolls a new release of Money Trail out while the previous one keeps
  writing: one instance migrates through the gateway, every gateway instance shows the new schema version, the other
  instance follows, and the smoke checks pass.
* The Money Trail service answers its endpoints at release 1 and at release 2 through the gateway (an integration test
  through the test gateway), and a client of release 1 keeps writing while release 2's migration runs.
* The end-to-end rollout test (ADR-32): the gateway instances under write load through a new version with a migration
  lose no write and survive a killed gateway instance; server errors are reported. (Answering every request without a
  server error while an instance rejoins moved to `answer-every-request-while-a-gateway-instance-rejoins`, which waits
  for the gateway's fix of GF-3, maintainer, 2026-12-22. Replaying the
  state from the transaction log, and with it the order of the log, moved to `replay-from-event-sourcing-checkpoints`,
  maintainer, 2026-12-20.)
* Canary secrets: a deployment with recognizable generated values leaves none of them in the git history (gitleaks and a
  search for the values), in the scripts' output, in the log of the daily CI build's job that runs the rollout test, or in the agent's
  transcript of the run (maintainer, 2026-12-22).
* No port but the demo's and the gateways' answers beyond localhost; the admin consoles answer only on localhost.

## Tasks

- [x] The Money Trail service and its image; its integration test through the test gateway.
- [x] Write `deployment/` (scripts, Compose file with secrets, Traefik configuration) for the `local` target.
- [x] The rollout and the end-to-end rollout test against it; the canary-secret run.
- [x] Fill in the Rollout section of `doc/delivery_profile.md` for `local`; update the guide.
- [x] Run the scoped check; record the acceptance evidence.
- [x] The daily CI build's job `local-deployment` runs `rollout-test.sh local` and the canary check on its own log.

**Correction (maintainer, 2026-12-22):** this issue ran three gateway instances in one instance group, which SQL Gateway
Composer does not support yet; GF-3 was seen only there and is withdrawn. `run-the-local-deployment-on-one-gateway-instance`
runs the deployment on one instance.

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| `start.sh local all` deploys from an empty Docker; `destroy.sh local` keeps the data, and a new start finds it. | `rollout-test.sh local` starts from `destroy.sh local --data`; after `destroy.sh local` and `start.sh local app`, the accounts `H-1` to `H-3` answer with their balances (the gateways' bucket is created only when missing). | Verified |
| `publish-and-redeploy.sh local <release>` rolls a release out while the previous one keeps writing. | 1645 accounts acknowledged during the rollout from 1 to 2, none lost; one instance migrated, `gw-1` to `gw-3` showed schema version 2 (`schema-version.sh`), the other instance followed, `smoke.sh local 2` passed. Traefik's retry of refused connections removed the 24 answers `502` of the first run. | Verified |
| The service answers at release 1 and 2 through the gateway, and release 1 keeps writing during release 2's migration. | The demo's requirement `serve-money-trail-over-http` with four scenarios, run through the test gateway by `FollowTheMoneyCucumberIT` (`MoneyTrailServiceSteps`): an account opens, a transfer resent with the same identity is answered `200` twice and stored once (a resend finds it booked instead of booking it again on new versions, which the gateway refuses with `E-SGC-131`), release 1 refuses a transfer (`E-SGR-SPR-14`), release 2 migrates beside release 1 while it keeps opening accounts and books between release 1's accounts once. | Verified |
| The end-to-end rollout test: no write lost, a killed gateway survived, server errors reported. | `rollout-test.sh local`: `gw-2` killed under load, rollout to release 2, `gw-2` started again and showed version 2; 1459, 2040, and 1407 acknowledged accounts in three runs, none lost; a broken connection is resent once (`Bank.onceMoreAfterABrokenConnection`, `BankTest`). But 2, 1, and 1 requests answered `500`: commits refused with `E-PG-7` through the instance that had just rejoined its group (GF-3, a note for SQL Gateway Composer); `load.sh` reports them, and `answer-every-request-while-a-gateway-instance-rejoins` makes them fail again. | Verified |
| Canary secrets in none of the git history, the scripts' output, the daily CI job's log, or the agent's transcript. | `check-for-leaked-secrets.sh local` with the rollout test's output, the local CI log, and the agent's session transcript: none found; gitleaks found none in the history. The daily CI build's job `local-deployment` runs the same check on its own log (from the first nightly run after the merge). | Verified locally; CI after the merge |
| No port beyond localhost but the demo's; admin consoles only on localhost. | `compose.yml`: Traefik on `127.0.0.1:8088` (`MONEY_TRAIL_BIND` to open it), the gateways' readiness on `127.0.0.1:8081` to `8083`, no other published port. | Verified |

The library's fix found here: a version added to a released aggregate is `NOT NULL DEFAULT 1` (ADR-35,
`migration-generator-count-the-stored-rows-as-saved-once-when-the-version-is-added`), so release 2 books on accounts of
release 1. The demo's 17 gateway scenarios pass with the four of `serve-money-trail-over-http`. The scoped check passed (library 346 s, demo 129 s, no warnings); shellcheck passes on `deployment/`.

## Trace Targets

* dsn~every-model-version-switches-without-a-pause~1
* dsn~secrets-fetched-on-the-host-from-a-secret-store~1

## Planning Audit

Overall: PASS

Sources read: this changeset, [Deploy Safely](../user-guide/deploy-safely.md), ADR-25, ADR-32, the reference project's
deployment view and its Compose files (`config/keycloak`, `config/gateway`, `config/seaweedfs`), GH-23's changeset
(switching a client to a new model version), `roll-out-a-new-version-through-the-gateway`, `doc/design/open_issues.md`
(none open), the user's rule that no agent touches AWS credentials (gap review, maintainer, 2026-12-20, "confirm all").

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | The rollout criteria prove ADR-29's switch; the secret criteria prove ADR-25 on `local`. | |
| trace-targets-exist | REQUIRED | PASS | Both decisions exist. | |
| dependencies-done | REQUIRED | PASS | GH-13 (the driving example) and GH-23 (switching versions) are done. | |
| open-questions-resolved | REQUIRED | PASS | G1 to G7 confirmed; `open_issues.md` has none. | |
| scope-stays-in-bounds | FLAG | PASS | `local` only; AWS, tokens, and guard rails are their own issues. | |
| failure-paths-tested | FLAG | PASS | A killed gateway instance, a destroyed and restarted deployment, canary secrets. | |
| one-semantic-model-for-every-store | FLAG | PASS | The deployed model is the released one, migrated by its Flyway scripts. | |
| through-the-gateway | FLAG | PASS | Every client write and migration goes through the two gateway instances. | |
