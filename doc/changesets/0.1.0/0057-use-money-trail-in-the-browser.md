# GH-57 Use Money Trail in the Browser

**Milestone:** OS-2

## Goal

Let a person use the deployed Money Trail without `curl`: open an account, send a transfer and see whether the gateway
applied it, read the balances and the money flow reports, and see which release answers, which changes while a new
model version rolls out (maintainer, 2026-12-20, "confirm all").

## Design (proposed, to be confirmed with the maintainer)

* **Static pages of Money Trail's service** (`src/main/resources/static`) with a little JavaScript on its endpoints: no
  template engine (the offline build has none of the right version), no separate Node build or web server
  (maintainer, 2026-12-22).
* A banner names the release of the instance that answered (1 or 2); behind the deployment's proxy, both releases
  answer during a rollout.
* At release 1 the reports page says the reports are available from release 2: the service answers `409` with that
  reason instead of a server error (maintainer, 2026-12-22).
* The browser login with Keycloak comes with `log-the-client-in-to-the-gateway-with-its-users-tokens`; until then the
  UI answers only on localhost, and the guide says so (maintainer, 2026-12-22).
* **Security:** the pages send JSON with `fetch`, so a page of another site cannot send a write: the browser asks the
  service first (CORS), and the service allows no other origin; a form-encoded write is refused (`415`). No Spring
  Security until the login; no secret in a page; served only through the deployment's proxy.
* **Tests:** the scenarios of the demo's specification, through HTTP and the test gateway, asserting on the pages'
  HTML and the endpoints' answers, without a browser driver, so the CI stays light.

## Dependencies

* `deploy-the-demo-and-its-gateways-through-a-safe-pipeline`

## Acceptance Criteria

* A person opens an account, sends a transfer, and reads a report in the browser on the `local` deployment.
* A transfer the gateway has not applied yet shows as pending, and as booked once applied; one it refused shows its
  reason.
* During `publish-and-redeploy.sh local 2`, the page names release 1 or 2, by the instance that answered.
* At release 1 the reports page says the reports come with release 2, and no request answers a server error.
* A form-encoded write from another origin is refused, and the service allows no other origin.
* The UI answers only on localhost until the token login exists.

## Tasks

- [x] Pages, their tests through the test gateway, the user guide.

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| Open an account, send a transfer, and read a report in the browser on `local`. | The page (`static/index.html`, `money-trail.js`) and the scenario `serves-the-page-on-the-services-endpoints` through the test gateway; on the local deployment through Traefik: the page and its script answer `200`, two accounts opened (`201`), a transfer booked (`200`, stored once), the report `monthly-cash-flow` `200`; headless Chromium renders the page with the banner "Release 2". The forms were not driven in a browser (no browser driver), only their requests. | Verified |
| Pending until applied, booked then, a refusal with its reason. | Scenarios `shows-a-transfer-pending-until-it-is-booked` (stored 0, then 1) and `shows-the-reason-of-a-refused-transfer` (`409` with `E-SGR-SPR-14` in the problem's `detail`, which the page shows). | Verified |
| The page names release 1 or 2 during the rollout. | Scenario `names-the-release-that-answered`; on the local deployment, `/release` polled through Traefik during `publish-and-redeploy.sh local 2`: 20 answers of release 1, then 34 of release 2, none failed. | Verified |
| At release 1 the reports say they come with release 2; no server error. | Scenario `answers-the-reports-come-with-release-two`; locally `409` "The reports come with release 2; this instance runs release 1." | Verified |
| A form-encoded write from another origin is refused; no other origin allowed. | Scenario `refuses-a-write-from-another-site` (`415`, no `Access-Control-Allow-Origin` for the other site, no account opened); locally `415` and no allow header. | Verified |
| The UI answers only on localhost until the token login exists. | `compose.yml` publishes Traefik on `127.0.0.1` only (`MONEY_TRAIL_BIND` removed); the build scenario `publishes-money-trail-on-this-machine-only` checks every published port; the guide says so. | Verified |

## Trace Targets

* dsn~every-model-version-switches-without-a-pause~1

## Also in this pull request: Run the Local Deployment on One Gateway Instance

Folded in from backlog issue `007.3.6-run-the-local-deployment-on-one-gateway-instance` (maintainer, 2026-12-22), which
has no GitHub issue of its own.

### Goal

Run Money Trail's local deployment on one SQL Gateway Composer instance, built from the gateway's latest merged code,
because the gateway supports several instances only later (maintainer, 2026-12-22). GH-55 ran three instances in one
instance group, a setup the gateway does not support yet, and reported refused commits seen only there (GF-3, now
withdrawn).

### Design

* The gateway is pinned to the latest commit of its `main` (`sql-gateway-composer.commit`), built from source by
  `scripts/build-pinned-gateway.sh`; no release of the gateway is needed (maintainer, 2026-12-22).
* One gateway instance `gw-1`: an instance group of its own without peers (the write log needs it), no instance group
  certificates; the transaction log stays in SeaweedFS, S3-compatible as on AWS. About 2.3 GiB of containers.
* The rollout test kills the gateway under the write load and starts it again, rolls Money Trail to release 2, and
  restarts the gateway at release 2. Writes sent while the gateway is down are refused and never acknowledged;
  `load.sh` reports their server errors without failing.
* **Security:** fewer secrets (no instance group key store); the canary check runs as before.

### Dependencies

* `deploy-the-demo-and-its-gateways-through-a-safe-pipeline` (GH-55)

### Acceptance Criteria

* The library and the demo pass the scoped check through the newly pinned gateway.
* `deployment/rollout-test.sh local` passes on one gateway instance: no acknowledged write lost, the gateway shows
  release 2 after its restart, Money Trail answers again once the gateway is ready, and no generated secret leaked.
* GF-3 is withdrawn in the findings handed to SQL Gateway Composer, and the note is removed from
  `doc/design/open_issues.md`.

### Tasks

- [x] Pin the gateway to its latest `main`, rebuild it, and run the scoped check.
- [x] Reduce `deployment/` to one gateway instance; update the guide, the delivery profile, and the CI job's comment.
- [x] Withdraw GF-3; rewrite the deferred several-instances issue; size `deploy-the-demo-to-aws` for one instance.

### Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| The scoped check through the newly pinned gateway. | `scripts/local-ci.sh --affected` on SQL Gateway Composer b301a73: library 348 s, demo 208 s, no warnings. | Verified |
| The rollout test on one gateway instance. | `rollout-test.sh local`: 649 acknowledged accounts, none lost; the gateway killed and started again, then restarted at release 2 and showing version 2; 2 requests answered `500` while the gateway was down (a broken connection, `EOFException`), none acknowledged; no secret found, gitleaks clean. | Verified |
| GF-3 withdrawn. | The findings log marks it withdrawn; the note is gone from `open_issues.md`; the PR #56 handoff entry is replaced. | Verified |

### Trace Targets

* dsn~every-model-version-switches-without-a-pause~1

## Planning Audit

Overall: PASS

Sources read: this changeset, GH-55's changeset and deployment, Money Trail's service and its scenarios
(`serve-money-trail-over-http`), the deploy guide, the offline Maven repository (no Thymeleaf of the pinned Spring
Boot), the gap review of the pre-merge check of PR #56 (maintainer, 2026-12-22, "confirm").

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | The criteria become scenarios of the demo's specification. | |
| trace-targets-exist | REQUIRED | PASS | `dsn~every-model-version-switches-without-a-pause~1` exists. | |
| dependencies-done | REQUIRED | PASS | GH-55 deploys the service the pages belong to. | |
| open-questions-resolved | REQUIRED | PASS | N1 to N5 confirmed; `open_issues.md` has only notes for SQL Gateway Composer. | |
| scope-stays-in-bounds | FLAG | PASS | Static pages; no login, no template engine. | |
| failure-paths-tested | FLAG | PASS | Pending and refused transfers, reports at release 1, a write from another origin. | |
| through-the-gateway | FLAG | PASS | The pages call the service, which writes through the gateways. | |
