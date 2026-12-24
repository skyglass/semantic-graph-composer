# GH-75, GH-77, GH-79 Register an Account and Keep Its Workspace to It

**Milestone:** OS-2

## Goal

The second slice of `provision-a-workspace-for-every-registered-account` (pre-merge check of PR #64, maintainer, 2026-12-22): a person registers with Keycloak,
reaches the admin UI, and sees their workspace; every other account is refused at its address and at its schema.

**Split (gap review of GH-75, maintainer, 2026-12-23, R1):** `register-an-account-at-the-first-login` (020.0.2.1),
`log-a-workspace-in-with-its-clients-token` (020.0.2.2), and `show-the-workspace-in-the-admin-ui` (020.0.2.3); this
issue is done when all three are. The refusal at the workspace's address moves to
`install-a-self-hosted-workspace-studio-with-its-helm-chart` (R7).

## Design (confirmed by the maintainer, 2026-12-23, R1 to R8)

* The [blueprint](../design/saas_blueprint.md), sections 4 and 7; ADR-25, ADR-27.
* Registration creates the account's Keycloak group and client and starts the provisioner of
  `provision-one-workspace-on-a-local-cluster`; the account's client maps to the workspace's role.
* The ingress of the workspace's address authenticates with Keycloak and admits only the account's members.
* The admin UI shell shows the workspace with its schema, namespace, and address.
* **Registration at the first login (R4):** a person signs up on Keycloak's own registration page; the studio registers
  the account at the person's first login to the admin UI. No Keycloak extension of our own; the steps are idempotent,
  so a second first login changes nothing.
* **The workspace's name (R5):** the local part of the e-mail address, lowercased, every other character a hyphen,
  trimmed, at most 36 characters; a taken name gets `-2`, `-3`, and so on (`ada@example.com` gives `ada`, then
  `ada@other.org` gives `ada-2`).
* **The provisioner's rights in Keycloak (R6):** the confidential client `workspace-provisioner`, with only the rights
  to manage clients and groups (Keycloak's `manage-clients`, `manage-users`, `view-users`, `query-groups`); its
  secret comes from the environment (ADR-25), and tests generate it.
* **Security:** every workspace isolated to its account (constraint); no secret visible to members, GitHub, or agents
  (ADR-25).

* **The workspace's login (GH-73, maintainer, 2026-12-23):** `provision-one-workspace-on-a-local-cluster` gives the
  workspace's role a generated password in the Secret `workspace-login`; this issue replaces it with the gateway's token
  login of the workspace's Keycloak client and removes the password and the Secret (done by GH-77).
* **Closed without a pull request of its own (maintainer, 2026-12-24, G0):** an umbrella of three slices, each with its
  own GitHub issue; its changeset carries the number of its last slice.

## Dependencies

* `provision-one-workspace-on-a-local-cluster` (done)

## Acceptance Criteria

* The acceptance criteria of its three slices.

## Tasks

- [x] Deliver 020.0.2.1, 020.0.2.2, and 020.0.2.3.
- [x] Run the scoped check; record the acceptance evidence.

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| The acceptance criteria of its three slices. | 020.0.2.1 as GH-75 (`0075-register-an-account-at-the-first-login.md`), 020.0.2.2 as GH-77 (`0077-log-a-workspace-in-with-its-clients-token.md`), 020.0.2.3 as GH-79 (`0079-show-the-workspace-in-the-admin-ui.md`), each with its own evidence; the refusal at the workspace's address moved to `install-a-self-hosted-workspace-studio-with-its-helm-chart` (R7). | Verified |

## Trace Targets

* req~keep-every-workspace-to-its-own-account~1

## Planning Audit

Overall: PENDING

Sources read: none yet; the first workflow step of this issue completes the audit.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PENDING | | |
| trace-targets-exist | REQUIRED | PENDING | | |
| dependencies-done | REQUIRED | PENDING | | |
| open-questions-resolved | REQUIRED | PENDING | | |
| scope-stays-in-bounds | FLAG | PENDING | | |
| failure-paths-tested | FLAG | PENDING | | |
| one-semantic-model-for-every-store | FLAG | PENDING | | |
| through-the-gateway | FLAG | PENDING | | |
