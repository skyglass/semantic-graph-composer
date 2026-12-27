# Provision a Workspace for Every Registered Account

**Milestone:** OS-2

## Goal

Start the workspace studio (milestone OS-2 since 2026-12-16, for the OS-2 demo; maintainer, 2026-12-16): an admin UI and a studio backend deployed with SQL Gateway Composer, where a person registers with Keycloak and receives a workspace of their own: a schema behind the gateway, a Kubernetes namespace, and an address only their account can open.

## Design (proposed, to be confirmed with the maintainer)

* The [blueprint](../design/saas_blueprint.md), sections 3, 4, and 7; ADR-26 (namespace per workspace on Kubernetes, k3s first), ADR-27 (schema per workspace behind the gateway, login by the workspace client's token).
* The studio backend is specified in the canonical format (the [Workspaces](../design/domain/workspaces/feature.md) context) and built with the semantic graph composer itself, with the standard checks of the blueprint, section 6.
* The provisioner reconciles each workspace idempotently: Keycloak group and client, schema, role, and gateway schema configuration (as the gateway's DBA), namespace with quota, network policy, and ingress authentication, registry path.
* The Helm chart `workspace-studio` and its installation follow [Deploy Safely](../user-guide/deploy-safely.md).
* **No run-time gateway configuration (pre-merge check of PR #64, maintainer, 2026-12-22):** the gateway needs no declaration of a schema; Keycloak only
  admits a client and PostgreSQL's grants decide what it may do. The provisioner, acting as the database administrator,
  creates the workspace's schema, a role mapped to the account's client, and that role's grants on its own schema
  only; it changes no configuration of the gateway. This answers OI-10.
* **Split (pre-merge check of PR #64, maintainer, 2026-12-22):** the work is done in `provision-one-workspace-on-a-local-cluster`,
  `register-an-account-and-keep-its-workspace-to-it`, and
  `install-a-self-hosted-workspace-studio-with-its-helm-chart`; this issue runs the installed studio on the k3s host
  of RI-4, a manual step of the maintainer, since no agent uses the maintainer's cloud account.
* Confirmed (maintainer, 2026-12-16): the blueprint and ADR-26 to ADR-31 as proposed; the studio's code in new modules of this repository (RI-2); k3s on one EC2 host first (RI-4).
* **Security:** every workspace isolated to its account (constraint); no secret visible to members, GitHub, or agents (ADR-25).

## Dependencies

* `deploy-the-demo-and-its-gateways-through-a-safe-pipeline`
* `switch-a-client-application-to-a-new-model-version-through-the-gateway`
* `install-a-self-hosted-workspace-studio-with-its-helm-chart`
* The first green daily run of `WorkspaceStudioInstallationIT`, which no run has passed yet (N1, maintainer,
  2026-12-24)

## Demo Slice (the workspace studio)

The studio is its own driving example: it is specified in the canonical format and deployed as a workspace of the operators' account.

## Acceptance Criteria

* The studio installed with its chart on the k3s host passes the scenarios of `workspace-provisioner` and
  `workspace-isolator`, run by the maintainer.
* A registered person reaches the admin UI on the host and sees their workspace; another account is refused.

## Tasks

- [x] OI-10 answered without a change of the gateway (pre-merge check of PR #64, maintainer, 2026-12-22).
- [ ] Render the chart once with the host's values (`helm template`) before installing: the role names are plain
  lowercase (otherwise `E-SGR-WSP-6`), and the network policy has its egress list and the API server's address
  (otherwise the chart refuses to render) (N3, maintainer, 2026-12-24).
- [ ] The maintainer installs the chart on the k3s host and runs the scenarios; record the acceptance evidence.
- [ ] While the maintainer runs this issue, the agent starts the next issue that does not need it
  (N4, maintainer, 2026-12-24): `research-sparql-and-cypher-as-query-languages-of-the-semantic-graph`, then
  `declare-semantic-graph-queries-on-the-librarys-own-repositories`, since every issue of 020.1 to 020.3.3 depends on
  this one (pre-merge check of PR #102, maintainer, 2026-12-27).

## Trace Targets

* req~provision-a-workspace-for-every-registered-account~1
* req~keep-every-workspace-to-its-own-account~1
* dsn~one-kubernetes-namespace-per-workspace~1
* dsn~one-schema-per-workspace-behind-the-gateway~1

## Planning Audit

Overall: FAIL

Sources read: this changeset, the blueprint's sections 3, 4, and 7, ADR-25 to ADR-31, `open_issues.md` (the note on
multi-tenant administration), the reference project's user guide ("Schema configurations and routes") and its
changeset 060 (Keycloak admits, PostgreSQL grants), the rule of one gateway instance, the pre-merge check of PR #64
(2026-12-22).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Each criterion names its scenarios or a check. | |
| trace-targets-exist | REQUIRED | PASS | The two requirements and two decisions exist. | |
| dependencies-done | REQUIRED | FAIL | The three issues are done (the umbrella closed with PR #90, N2); the first green daily run of the installation tests is still to come (N1): the run of 2026-12-26 failed in `WorkspaceStudioInstallationIT` on a commit before the port fix of PR #100, so the run of 2026-12-27 is the first with it (pre-merge check of PR #102). | the daily run of 2026-12-27 |
| open-questions-resolved | REQUIRED | PASS | W1: OI-10 answered: the provisioner grants as the database administrator; no gateway change. | |
| scope-stays-in-bounds | FLAG | PASS | W2: split into 020.0.1 to 020.0.3; this issue only runs the studio on the host. | |
| failure-paths-tested | FLAG | PASS | W3: an interrupted or repeated provisioning is a criterion of 020.0.1. | |
| one-semantic-model-for-every-store | FLAG | PASS | The studio backend is specified in the canonical format. | |
| through-the-gateway | FLAG | PASS | W4: the slices run on a local cluster with one gateway instance; the host run is manual. | |
