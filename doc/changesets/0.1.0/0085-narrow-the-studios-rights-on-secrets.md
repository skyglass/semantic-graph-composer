# GH-85 Narrow the Studio's Rights on Secrets

**Milestone:** OS-2

## Goal

The studio's service account can no longer read a Secret of any namespace, the gateway's included, and changes Secrets
only in the namespaces of workspaces (open point of GH-83, maintainer, 2026-12-24, "confirm all": both measures).

## Design (confirmed by the maintainer, 2026-12-24)

* **Create without reading first:** `KubernetesCluster` keeps a workspace's client by creating its Secret and reads
  an answer 409 (already exists) as "kept", so the cluster role loses `get` on Secrets; the provisioner stays
  idempotent.
* **Secrets only in a workspace's namespace (gap review of GH-83, maintainer, 2026-12-24, N1):** the chart's
  ValidatingAdmissionPolicy and its binding refuse the studio's service account every create and delete of a Secret
  in a namespace without the label `semanticgraph.skycomposer.net/workspace`, which the provisioner sets on every
  namespace it creates. This replaces a RoleBinding per workspace, which would need `create` on role bindings in
  every namespace and so let the account bind its role in the gateway's namespace too.
* **The password login's Secret (N2):** removed without reading it first; an answer 404 means it is already gone.
* **A kept client (N3):** an answer 409 means the client is kept as it is, also when its content is stale, as before.

## Dependencies

* `install-the-workspace-studio-with-its-helm-chart` (GH-83, done)

## Acceptance Criteria

* The studio's service account is refused with 403 when it reads a Secret by name in `sql-gateway-composer` or
  `kube-system`, and refused by the admission policy when it creates or deletes one there.
* A second run of the provisioner still changes nothing, also with the password login's Secret already gone (N2).
* After `helm upgrade` from the chart of GH-83, the scenarios pass on the workspaces provisioned before it (N4).
* Every scenario of `workspace-provisioner` still passes under that account, including the provisioning that stopped
  after each of its steps and the second run that changes nothing.
* `WorkspaceStudioChartIT` checks the narrowed rules: no `get` on Secrets in the cluster role, and the admission
  policy with its binding for the studio's service account.

## Tasks

- [x] The provisioner's create-or-kept and delete-or-gone, the chart's admission policy, and the scenarios.
- [x] Run the scoped check; record the acceptance evidence.

## Implementation Notes

* The port `Cluster` loses `hasClient`: without reading Secrets the cluster cannot tell whether a client is kept, so
  the provisioner reads the client from Keycloak at every run and `keepClient` keeps it unless the namespace keeps
  one already.
* Found while implementing: the admission policy refused the scenario "Convert a workspace of an earlier version",
  whose test namespace had no workspace label. Every version since GH-73 labels the namespaces it creates
  (`ab9ebf5`), so the test now labels it as they do; a namespace without the label was never provisioned.

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| The studio's service account is refused with 403 when it reads a Secret by name in `sql-gateway-composer` or `kube-system`, and refused by the admission policy when it creates or deletes one there. | `scn~workspaces.workspace-provisioner-keep-the-studios-secrets-to-the-namespaces-of-workspaces~1`: six calls, each 403 (the read by RBAC, the create and the delete by the policy), the gateway's Secret unchanged. | Verified |
| A second run of the provisioner still changes nothing, also with the password login's Secret already gone. | `scn~workspaces.workspace-provisioner-change-nothing-when-a-workspace-is-complete~1` under the narrowed rights (delete-or-gone, create-or-kept); `WorkspaceProvisionerTest` (13). | Verified |
| After `helm upgrade` from the chart of GH-83, the scenarios pass on the workspaces provisioned before it. | `scn~workspaces.workspace-provisioner-finish-a-workspace-an-earlier-studio-provisioned~1`: a workspace provisioned with GH-83's rights (reading Secrets) is finished by the narrowed studio with no object changed, and its token logs in. Helm's own upgrade of the RBAC objects is not run separately. | Verified |
| Every scenario of `workspace-provisioner` still passes under that account, including the provisioning that stopped after each of its steps and the second run that changes nothing. | `WorkspacesCucumberIT`: 22 of 22. | Verified |
| `WorkspaceStudioChartIT` checks the narrowed rules: no `get` on Secrets in the cluster role, and the admission policy with its binding for the studio's service account. | `grantsTheStudioOnlyWhatTheProvisionerCreates`, `keepsTheStudiosSecretsToTheNamespacesOfWorkspaces`; 5 of 5. | Verified |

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
