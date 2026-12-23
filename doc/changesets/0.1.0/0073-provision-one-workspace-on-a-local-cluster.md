# GH-73 Provision One Workspace on a Local Cluster

**Milestone:** OS-2

## Goal

The first slice of `provision-a-workspace-for-every-registered-account` (pre-merge check of PR #64, maintainer, 2026-12-22): the provisioner turns one workspace
request into a schema behind the gateway and a Kubernetes namespace, on a local cluster, and does it again safely.

## Design (confirmed by the maintainer, 2026-12-23, W1 to W9)

* The [blueprint](../design/saas_blueprint.md), sections 3 and 4; ADR-26, ADR-27.
* **No run-time gateway configuration (pre-merge check of PR #64, maintainer, 2026-12-22):** the gateway needs no declaration of a schema; Keycloak only
  admits a client and PostgreSQL's grants decide what it may do. The provisioner, acting as the database administrator,
  creates the workspace's schema, a role mapped to the account's client, and that role's grants on its own schema
  only; it changes no configuration of the gateway. This answers OI-10.
* The namespace has its quota and a network policy that admits only the gateway and the ingress.
* **Idempotent reconciliation (pre-merge check of PR #64, maintainer, 2026-12-22):** each step checks what exists before it creates anything, so a provisioning that
  stopped halfway is finished by the next run, and a second run duplicates nothing.
* **Local cluster (pre-merge check of PR #64, maintainer, 2026-12-22):** the scenarios run on a local cluster (k3d or kind) against one gateway instance; a run on
  AWS stays a manual step of the maintainer.
* **Security:** the role has no right outside its schema; no secret on a command line or in the repository (ADR-25).
* **ADR-27 rewritten (W1):** no gateway schema configuration; the schema `ws_<slug>`, a role that owns it, and grants on
  it only.
* **The login before Keycloak (W2):** a generated password, kept only in the Kubernetes Secret `workspace-login` of the
  workspace's namespace; `register-an-account-and-keep-its-workspace-to-it` replaces it with the gateway's token login.
* **The administrator's statements (W3):** `CREATE ROLE`, `CREATE SCHEMA`, and `GRANT` go to PostgreSQL directly, as
  the database administrator, as the test kit and the reference project's operators set up logins; everything the
  workspace writes, its Flyway migrations included, goes through the gateway. The gateway's apply login gets the use of
  the schema, so asynchronous writes apply.
* **The local cluster (W4):** Testcontainers runs k3s's control plane alone (`--disable-agent`), which starts in about 6 s
  under rootless Podman; a full node needs the cpuset cgroup, which rootless Podman does not delegate here
  (measured 2026-12-23), and no pod runs in this slice. The fabric8 Kubernetes client drives it.
* **Scenarios (W5):** new scenarios of `workspace-provisioner` for this slice; the two earlier ones stay `@pending` for
  `provision-a-workspace-for-every-registered-account` and `register-an-account-and-keep-its-workspace-to-it`.
* **The network policy (W6):** incoming traffic only from the ingress controller's namespace, outgoing only to the
  gateway's namespace and to DNS; this slice checks the policy, and `install-a-self-hosted-workspace-studio-with-its-helm-chart`
  proves it blocks traffic, on a cluster with a node.
* **The module (W7):** `semantic-graph-workspaces`, the studio's first code, not one of the library's jars: the
  workspace's name, the provisioning use case, and its two adapters (PostgreSQL as the administrator, Kubernetes); its
  scenarios run in `semantic-graph-gateway-it` through the real gateway.
* **Names (W8):** a slug of lowercase letters, digits, and hyphens, starting with a letter, not ending with a hyphen, at
  most 40 characters; the schema and role `ws_<slug>` with hyphens as underscores, the namespace `ws-<slug>`; any
  other name is refused with `E-SGR-WSP-1`. Two slugs cannot give one schema name, since a slug has no underscore.
* **Quota (W9):** requests 1 CPU and 1 GiB, limits 2 CPU and 2 GiB, at most 10 pods, configurable.

## Dependencies

* `deploy-the-demo-and-its-gateways-through-a-safe-pipeline` (done)
* `switch-a-client-application-to-a-new-model-version-through-the-gateway` (done)

## Acceptance Criteria

* The scenarios of `workspace-provisioner` pass on a local cluster with one gateway instance.
* A provisioned workspace has its schema, its role with grants on that schema only, and its namespace with quota and
  network policy; the gateway's configuration is unchanged.
* A provisioning that stopped after any step finishes on the next run; a second run of a finished one changes nothing
  (pre-merge check of PR #64, maintainer, 2026-12-22).

## Tasks

- [x] Scenarios first; the provisioner's domain and adapters (PostgreSQL as the database administrator, Kubernetes);
  the local-cluster test setup.
- [x] Promote ADR-26 and ADR-27 to `draft`; run the scoped check; record the acceptance evidence.

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| The scenarios of `workspace-provisioner` pass on a local cluster with one gateway instance. | `WorkspaceProvisionerCucumberIT`: 5 scenarios on the test gateway and k3s's control plane in a container, 5 of 5 pass (about 18 s with the cluster's start); the two earlier scenarios stay `@pending`. | Verified |
| A provisioned workspace has its schema, its role with grants on that schema only, and its namespace with quota and network policy; the gateway's configuration is unchanged. | "Create the schema, the role, and the namespace of a workspace" and "Keep a workspace to its own schema": `ws_ada` owned by `ws_ada`; quota, limit range, and the policy (in from the ingress controller, out to the gateway and DNS); the kept login creates, writes, and reads its schema through the gateway and gets `permission denied` on `ws_bob`; no gateway configuration is written. | Verified |
| A provisioning that stopped after any step finishes on the next run; a second run of a finished one changes nothing. | "Finish a provisioning that stopped": a stop before each of the 8 steps, each finished by the next run with a working login; "Change nothing when a workspace is complete": every object keeps its identity and generation; `WorkspaceProvisionerTest` covers the same in memory. | Verified |

## Trace Targets

* req~provision-a-workspace-for-every-registered-account~1
* dsn~one-kubernetes-namespace-per-workspace~1
* dsn~one-schema-per-workspace-behind-the-gateway~1

## Planning Audit

Overall: PASS

Sources read: the blueprint, ADR-26, ADR-27, the workspaces model and its scenarios, `GatewayEnvironment`'s
administrator statements, the gateway's token login (`TokenLoginAdmitterUseCase`), a probe of k3s under rootless
Podman (the full server fails on the cpuset cgroup; the control plane alone is ready in 6 s); the gap review W1 to W9
(maintainer, 2026-12-23).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Each criterion becomes a scenario of `workspace-provisioner`. | |
| trace-targets-exist | REQUIRED | PASS | ADR-26, ADR-27, and the requirement exist. | |
| dependencies-done | REQUIRED | PASS | Both are done. | |
| open-questions-resolved | REQUIRED | PASS | W1 to W9 confirmed. | |
| scope-stays-in-bounds | FLAG | PASS | No Keycloak, no address, no pod (W2, W6). | |
| failure-paths-tested | FLAG | PASS | A refused name, a stopped provisioning, a refused schema of another workspace. | |
| one-semantic-model-for-every-store | FLAG | PASS | Not touched. | |
| through-the-gateway | FLAG | PASS | The workspace logs in and writes through the gateway; the administrator's statements go to PostgreSQL directly (W3). | |
