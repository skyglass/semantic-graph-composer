# GH-83, GH-85, GH-87, GH-89 Install a Self-Hosted Workspace Studio with Its Helm Chart

**Milestone:** OS-2

## Goal

The third slice of `provision-a-workspace-for-every-registered-account` (pre-merge check of PR #64, maintainer, 2026-12-22): the Helm chart `workspace-studio`
installs the studio backend, the provisioner, and the admin UI in an organisation's own cluster, with no data or
secret leaving it (ADR-34).

**Split (gap review of GH-83, maintainer, 2026-12-24, G9):** `install-the-workspace-studio-with-its-helm-chart`
(020.0.3.1), `refuse-other-accounts-at-a-workspaces-address` (020.0.3.2), and
`keep-the-studio-and-every-workspace-to-their-allowed-traffic` (020.0.3.3), and `narrow-the-studios-rights-on-secrets`
(020.0.3.4, from the open point of GH-83, maintainer, 2026-12-24); this issue is done when all four are.

## Design (confirmed by the maintainer, 2026-12-24, G0 to G10)

* The chart and its installation follow [Deploy Safely](../user-guide/deploy-safely.md).
* Secrets come from the cluster's own secret store; the chart has no default password.
* **Security:** no telemetry, no outbound call besides the organisation's own Keycloak and gateway.

* **The network policy blocks traffic (GH-73, maintainer, 2026-12-23):** `provision-one-workspace-on-a-local-cluster`
  checks the policy objects only; this issue proves, with pods on a cluster with a node, that a workspace reaches only
  the gateway and DNS and is reached only from the ingress controller. A k3s node needs the cpuset cgroup, which
  rootless Podman did not delegate on the maintainer's machine (2026-12-23): its test needs Docker, a delegated
  cgroup, or a cluster outside the laptop.

## Dependencies

* `register-an-account-and-keep-its-workspace-to-it` (done)

## Acceptance Criteria

* The acceptance criteria of its three slices.

## Tasks

- [ ] Deliver 020.0.3.1, 020.0.3.2, and 020.0.3.3.

## Trace Targets

* req~provision-a-workspace-for-every-registered-account~1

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
