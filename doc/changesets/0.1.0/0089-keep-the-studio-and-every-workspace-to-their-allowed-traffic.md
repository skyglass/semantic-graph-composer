# GH-89 Keep the Studio and Every Workspace to Their Allowed Traffic

**Milestone:** OS-2

## Goal

The third slice of `install-a-self-hosted-workspace-studio-with-its-helm-chart` (G9, G5): the installed studio sends
nothing outside the cluster besides its own Keycloak, gateway, and database, and every workspace reaches only the gateway
and DNS and is reached only from the ingress controller, proven with pods.

## Design (confirmed by the maintainer, 2026-12-24, G5)

* The chart's NetworkPolicy lets the studio's namespace reach only Keycloak, the gateway, the database, DNS, and the
  cluster's API; k3s's network policy controller enforces it.
* **The workspaces' policy with pods (GH-73):** `provision-one-workspace-on-a-local-cluster` checked the policy objects
  only; a pod in a workspace's namespace proves that it reaches the gateway and DNS and nothing else, and that only the
  ingress controller reaches it.
* **Pods (G1):** its installation scenarios need a cluster with a node; they run in the daily CI, whose runners have
  rootful Docker, and locally only where the user's cgroups are delegated (a systemd `Delegate=` drop-in, a step of
  the maintainer); elsewhere they are skipped with a message that names the missing delegation.
* **Peers outside the chart (T1, maintainer, 2026-12-24):** Keycloak, the gateway, and the database are named by the
  chart value `networkPolicy.egress`, a list of peers (a namespace selector or an IP block, each with its ports),
  required when the policy is on.
* **The cluster's API (T2):** a policy sees the API server's endpoint (the node's address, port 6443), not the
  `kubernetes` Service's address; the value `networkPolicy.apiServer` (CIDR and port) names it, and the test takes it
  from the `kubernetes` endpoints.
* **Who reaches the studio (T3):** only the ingress controller's namespace (the gate and the studio's host) and the
  node's CIDR for the kubelet's probes (a value).
* **The workspaces' ingress namespace (T4):** in k3s, Traefik runs in `kube-system`; the user guide says to set
  `cluster.ingressNamespace` to the namespace of the cluster's ingress controller, and the installation test sets it.
* **Outside the cluster in a test (T5):** the outside address is a container on the test's network outside k3s; the
  probes run from a small image pinned by its digest; no test depends on the internet.
* **Workspace to workspace (T6):** a pod of one workspace cannot reach a pod of another; a workspace's pods admit only
  the ingress controller.

## Dependencies

* `install-the-workspace-studio-with-its-helm-chart`

## Acceptance Criteria

* A pod in the studio's namespace reaches Keycloak, the gateway, and the database, and is refused at an address outside
  the cluster.
* A pod in a workspace's namespace reaches the gateway and DNS only, and a pod of another workspace cannot reach it.
* The chart refuses to render the policy without `networkPolicy.egress`, and the studio still reaches the cluster's API
  with the policy on (T1, T2).
* Traefik reaches a workspace's pod and the studio; a pod of another namespace reaches neither (T3, T4, T6).

## Tasks

- [x] The studio's NetworkPolicy in the chart; the scenarios with pods.
- [x] Run the scoped check; record the acceptance evidence.

## Implementation Notes

* **The whole namespace:** the studio's policy selects every pod of the release's namespace (`podSelector: {}`), so a
  pod added beside the studio is kept to the same traffic.
* **Scenarios with pods outside Cucumber:** the three scenarios are tagged `@installed-studio`; `WorkspacesCucumberIT`
  leaves them out, and `WorkspaceStudioInstallationIT` proves them with probe pods (busybox, pinned), traced with
  `[at -> ...]`.
* **Stand-ins:** Keycloak and the database are containers on the test's network outside k3s, named by IP blocks; a
  third container is the address outside the cluster; the gateway is an echo in the namespace
  `sql-gateway-composer`; the workspace's policy is the provisioner's own (`KubernetesCluster.ensureNetworkPolicy`).
* **Refusals with a control:** a namespace without a policy (`ws-hal`) reaches the outside address, so a refused
  connection is the policy's doing; each check is asked again for up to a minute until the policy controller agrees.

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| A pod in the studio's namespace reaches Keycloak, the gateway, and the database, and is refused at an address outside the cluster. | `scn~workspaces.workspace-isolator-keep-the-studio-to-its-allowed-traffic~1`: `WorkspaceStudioInstallationIT.theStudioReachesItsPeersAndTheApiServerAndNothingOutsideTheCluster`. | Pending the daily CI (needs a k3s node) |
| A pod in a workspace's namespace reaches the gateway and DNS only, and a pod of another workspace cannot reach it. | `scn~workspaces.workspace-isolator-keep-a-workspace-to-the-gateway-and-dns~1`, `scn~workspaces.workspace-isolator-let-only-the-ingress-controller-reach-a-workspace-and-the-studio~1`: `aWorkspaceReachesTheGatewayAndDnsOnly`, `onlyTheIngressControllerReachesAWorkspaceAndTheStudio`. | Pending the daily CI |
| The chart refuses to render the policy without `networkPolicy.egress`, and the studio still reaches the cluster's API with the policy on (T1, T2). | `WorkspaceStudioChartIT.refusesToRenderThePolicyWithoutItsPeersOrTheApiServer`, `keepsTheStudiosNamespaceToDnsTheApiServerAndItsNamedPeers` (run, 8/8); the API through the policy in `theStudioReachesItsPeersAndTheApiServerAndNothingOutsideTheCluster`. | Verified (chart), Pending the daily CI (pods) |
| Traefik reaches a workspace's pod and the studio; a pod of another namespace reaches neither (T3, T4, T6). | `onlyTheIngressControllerReachesAWorkspaceAndTheStudio`; Traefik to the studio also in `theWorkspacesAddressSendsABrowserToTheLoginAndRefusesAnyOtherClient` (the gate's 302). | Pending the daily CI |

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
