# GH-75 Register an Account at the First Login

**Milestone:** OS-2

## Goal

The first slice of `register-an-account-and-keep-its-workspace-to-it` (gap review of GH-75, maintainer, 2026-12-23,
R1): at a person's first login to the studio, the account registrar gives them a workspace of their own: a Keycloak
group they own, a confidential client of the workspace whose tokens name its database role, and the provisioned schema
and namespace.

## Design (confirmed by the maintainer, 2026-12-23)

* R4, R5, R6 of `register-an-account-and-keep-its-workspace-to-it`.
* The group `/workspaces/<slug>` with the attribute `owner` (the person's Keycloak subject) and the person as its only
  member; creating it claims the name, so two registrations never get one name.
* The client `ws-<slug>-app`: confidential, service account only, with a hard-coded claim `database_role` =
  `ws_<slug>` in its access tokens, which `log-a-workspace-in-with-its-clients-token` maps to the role (R2).
* Then the workspace provisioner of GH-73. Every step checks what exists first; a registration that stopped finishes
  at the next login.

## Dependencies

* `provision-one-workspace-on-a-local-cluster` (done)

## Acceptance Criteria

* At the first login, the person owns the group of a new workspace, its client carries its database role, and its
  schema and namespace are provisioned.
* A second person whose address gives a taken name gets the next free name.
* A later login creates nothing; a registration that stopped after any step finishes at the next login.

## Tasks

- [x] Scenarios first; the account registrar, the workspace name from an e-mail address, the Keycloak adapter; Keycloak
  in a container for the scenarios.
- [x] Run the scoped check; record the acceptance evidence.

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| At the first login, the person owns the group of a new workspace, its client carries its database role, and its schema and namespace are provisioned. | "Register an account at the first login": `ada@example.com` owns `/workspaces/ada` as its only member; a client-credentials token of `ws-ada-app` carries `database_role` = `ws_ada`; `ws_ada` and `ws-ada` exist; Keycloak 26.7.5 in a container, the real gateway, and k3s's control plane. | Verified |
| A second person whose address gives a taken name gets the next free name. | "Give a second person of the same name the next free name": `ada@example.org` gets `ada-2`; `WorkspaceNameTest` (9 addresses). | Verified |
| A later login creates nothing; a registration that stopped after any step finishes at the next login. | "Create nothing at a later login" (every group and client of the realm unchanged); "Finish a registration that stopped": stops before the group, after the group before its member, before the client, and before the provisioning, each finished by the next login; `AccountRegistrarTest`. | Verified |

## Trace Targets

* req~provision-a-workspace-for-every-registered-account~1
* dsn~one-schema-per-workspace-behind-the-gateway~1

## Planning Audit

Overall: PASS

Sources read: the blueprint (sections 4 and 7), ADR-26, ADR-27, GH-73's provisioner, the reference project's Keycloak test setup; the gap review R1 to R8 (maintainer, 2026-12-23).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Each criterion becomes a scenario. | |
| trace-targets-exist | REQUIRED | PASS | The requirement exists. | |
| dependencies-done | REQUIRED | PASS | Its dependencies are done or come before it. | |
| open-questions-resolved | REQUIRED | PASS | R1 to R8 confirmed. | |
| scope-stays-in-bounds | FLAG | PASS | One slice of R1. | |
| failure-paths-tested | FLAG | PASS | A stopped step, a taken name. | |
| one-semantic-model-for-every-store | FLAG | PASS | Not touched. | |
| through-the-gateway | FLAG | PASS | The workspace writes only through the gateway. | |
