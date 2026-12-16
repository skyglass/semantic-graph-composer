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
