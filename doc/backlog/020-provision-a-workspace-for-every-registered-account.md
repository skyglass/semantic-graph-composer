# Provision a Workspace for Every Registered Account

**Milestone:** OS-2

## Goal

Start the workspace studio (milestone OS-2 since 2026-12-16, for the OS-2 demo; maintainer, 2026-12-16): an admin UI and a studio backend deployed with SQL Gateway Composer, where a person registers with Keycloak and receives a workspace of their own: a schema behind the gateway, a Kubernetes namespace, and an address only their account can open.

## Design (proposed, to be confirmed with the maintainer)

* The [blueprint](../design/saas_blueprint.md), sections 3, 4, and 7; ADR-26 (namespace per workspace on Kubernetes, k3s first), ADR-27 (schema per workspace behind the gateway, login by the workspace client's token).
* The studio backend is specified in the canonical format (the [Workspaces](../design/domain/workspaces/feature.md) context) and built with the semantic graph composer itself, with the standard checks of the blueprint, section 6.
* The provisioner reconciles each workspace idempotently: Keycloak group and client, schema, role, and gateway schema configuration (as the gateway's DBA), namespace with quota, network policy, and ingress authentication, registry path.
* The Helm chart `workspace-studio` and its installation follow [Deploy Safely](../user-guide/deploy-safely.md).
* Confirmed (maintainer, 2026-12-16): the blueprint and ADR-26 to ADR-31 as proposed; the studio's code in new modules of this repository (RI-2); k3s on one EC2 host first (RI-4).
* **Security:** every workspace isolated to its account (constraint); no secret visible to members, GitHub, or agents (ADR-25).

## Dependencies

* `deploy-the-demo-and-its-gateways-through-a-safe-pipeline`
* `switch-a-client-application-to-a-new-model-version-through-the-gateway`

## Demo Slice (the workspace studio)

The studio is its own driving example: it is specified in the canonical format and deployed as a workspace of the operators' account.

## Acceptance Criteria

* The scenarios of `workspace-provisioner` and `workspace-isolator` pass against a cluster with the gateway.
* A registered person reaches the admin UI and sees their workspace with its schema, namespace, and address.
* Another account is refused at the workspace's address and at its schema.
* The same Helm chart installs a self-hosted studio in an organisation's own cluster, with no data or secret leaving it (ADR-34).

## Tasks

- [ ] Agree OI-10 (schema configurations and logins at run time) with the reference project.
- [ ] Write the studio backend's domain, the provisioner, the admin UI shell, and the Helm chart, with the standard checks.
- [ ] Promote ADR-26 and ADR-27 to `draft`.
- [ ] Run `./mvnw verify`; record the acceptance evidence.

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
| dependencies-done | REQUIRED | PASS | Both dependencies are done. | |
| open-questions-resolved | REQUIRED | FAIL | W1: OI-10 is answered by the reference project but the design still asks for a run-time schema configuration. | W1 |
| scope-stays-in-bounds | FLAG | FLAG | W2: backend, provisioner, Keycloak, Kubernetes, Helm, and admin UI in one issue. | W2 |
| failure-paths-tested | FLAG | FLAG | W3: no criterion for a provisioning that stops halfway or runs twice. | W3 |
| one-semantic-model-for-every-store | FLAG | PASS | The studio backend is specified in the canonical format. | |
| through-the-gateway | FLAG | FLAG | W4: one gateway instance only, and the cluster of the scenarios must run locally. | W4 |
