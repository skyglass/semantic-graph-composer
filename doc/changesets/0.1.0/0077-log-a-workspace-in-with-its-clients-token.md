# GH-77 Log a Workspace in with Its Client's Token

**Milestone:** OS-2

## Goal

The second slice of `register-an-account-and-keep-its-workspace-to-it` (R1): a workspace's application logs in to the
gateway with its client's token instead of a password, and the password and the Secret `workspace-login` are removed.

## Design (confirmed by the maintainer, 2026-12-23; gap review of GH-77, T1 to T8)

* **The mapping of a token to its role (R2):** PostgreSQL 18's token validator maps a token to a role through
  `pg_ident.conf`, a file the provisioner cannot reach with SQL. One fixed line, written once at the database's setup,
  maps every role named `ws_...` from the claim `database_role` that `register-an-account-at-the-first-login` gives
  each workspace's client; a member cannot change it, since the client is confidential.
* **First task, a probe:** whether the validator reads its identity from a claim other than the subject. If it cannot,
  the per-workspace mapping becomes a proposal for SQL Gateway Composer in `doc/design/open_issues.md`, and this issue
  waits for it.
* **The test kit (R3):** an option of the test gateway that starts the reference project's Keycloak and PostgreSQL 18
  image with the validator once per test JVM; tests without tokens keep today's setup.
* **The probe (T1):** first whether the validator reads its identity from the claim `database_role`; else the
  workspace's client sets its tokens' subject to the role with a hard-coded claim; else the proposal to SQL Gateway
  Composer.
* **The database image (T2):** the Apache AGE image (PostgreSQL 18) with the validator, built from the commit the
  reference project pins, once per hash of its Dockerfile; Keycloak serves HTTPS with the reference project's test
  certificate authority.
* **One setup for every workspace (T3):** every workspace role is a member of the group role `workspace_logins`; one
  `pg_hba.conf` line, written once, lets only that group log in with a token, and one `pg_ident.conf` line maps every
  `ws_...` role; every other role keeps its password.
* **The gateway's mode (T4):** its default, `postgresql`: the application gets its token and sends it as its password;
  the client-secret mode is one per installation and would end the other clients' password logins. Each workspace
  client gets the scope `sgc-database`.
* **What the namespace keeps (T5):** the Secret `workspace-client` (client ID and secret, token endpoint, gateway URL,
  role) instead of `workspace-login`; a run over an earlier workspace removes its password and `workspace-login`.
* **Token lifetime (T6):** a workspace client's tokens last 1 hour; renewing them in the application is
  `keep-a-workspace-applications-connections-alive-across-token-renewals`.
* **Scenarios (T7):** `workspace-isolator`'s "Refuse another schema through the gateway", a token that logs in and
  writes its own schema, a token of another workspace's client refused for this role, and an earlier workspace
  converted.
* **The admission role (maintainer, 2026-12-23):** the gateway admits a token only when it carries the realm role
  `sgc-gateway-client`, so the provisioner gives each workspace client's service account that role, which needs
  `view-realm` of `realm-management`; a new client keeps the realm's default scopes, whose `roles` scope carries the role
  into its tokens.
* **The probe's result (T1):** the validator reads its identity from any claim, server-wide
  (`pg_oidc_validator.authn_field`, set to `database_role`); no proposal to SQL Gateway Composer was needed.
* **Keycloak in the tests:** over HTTP on the test network, with `keycloak:8080` as the issuer both the database and the
  gateway reach; the validator does not require HTTPS. A deployment keeps Keycloak behind HTTPS (T2's test certificate
  authority was not needed).
* **GF-4 (2026-12-23):** the gateway's jar 0.1.2 ships its Keycloak plugin without `nimbus-jose-jwt`, so the test
  gateway adds that library to its class path (`GatewayEnvironment.launch`); the contract test
  `GatewayPackagingIT` is `pending` until the gateway packages it (note in `doc/design/open_issues.md`).
* **Isolation of the tests (T8):** a Failsafe execution of its own, with the token database and its own gateway, one
  gateway at a time; the shared test gateway stays as it is.

## Dependencies

* `register-an-account-at-the-first-login` (done)

## Acceptance Criteria

* The probe's result is recorded; the mapping works without a change of the database's files per workspace, or the
  proposal to SQL Gateway Composer is written.
* A workspace's application logs in through the gateway with its client's token, writes its own schema, and is refused
  on another workspace's schema.
* No password of a workspace's role and no Secret `workspace-login` remain, also for a workspace provisioned before.

## Tasks

- [x] The probe (T1); the database image (T2); the token setup and its Failsafe execution (T3, T8); the registrar's
  and the provisioner's changes (T4, T5, T6); the scenarios (T7).
- [x] Run the scoped check; record the acceptance evidence.

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| The probe's result is recorded; the mapping works without a change of the database's files per workspace, or the proposal to SQL Gateway Composer is written. | The validator's `authn_field` reads `database_role`; one `pg_hba.conf` line for the group `workspace_logins` and one `pg_ident.conf` line for `ws_...` (`TokenLogins`), written once; every scenario provisions new workspaces without touching them. | Verified |
| A workspace's application logs in through the gateway with its client's token, writes its own schema, and is refused on another workspace's schema. | "Keep a workspace to its own schema" and `workspace-isolator`'s "Refuse another schema through the gateway" (`permission denied`), "Refuse a token of another workspace's client"; token logins through `sgc-jdbc`'s `accessToken`, the real gateway, PostgreSQL 18 with the validator, Keycloak 26.7.5; `WorkspacesCucumberIT` 12 of 12. | Verified |
| No password of a workspace's role and no Secret `workspace-login` remain, also for a workspace provisioned before. | "Convert a workspace of an earlier version": `ws_eve` has no password (`pg_authid`), `ws-eve` keeps no `workspace-login`, and its token logs in; `WorkspaceProvisionerTest`. | Verified |

## Trace Targets

* req~keep-every-workspace-to-its-own-account~1

## Planning Audit

Overall: PASS

Sources read: ADR-27, the reference project's ADR-58, ADR-61, its token login and validator image; the gap review R1 to R8.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Each criterion becomes a scenario. | |
| trace-targets-exist | REQUIRED | PASS | The requirement exists. | |
| dependencies-done | REQUIRED | PASS | Its dependencies are done or come before it. | |
| open-questions-resolved | REQUIRED | PASS | R2 starts with the probe; its fallback is decided. | |
| scope-stays-in-bounds | FLAG | PASS | One slice of R1. | |
| failure-paths-tested | FLAG | PASS | A stopped step, a taken name. | |
| one-semantic-model-for-every-store | FLAG | PASS | Not touched. | |
| through-the-gateway | FLAG | PASS | The workspace writes only through the gateway. | |
