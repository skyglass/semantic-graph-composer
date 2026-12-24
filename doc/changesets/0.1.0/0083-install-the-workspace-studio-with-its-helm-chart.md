# GH-83 Install the Workspace Studio with Its Helm Chart

**Milestone:** OS-2

## Goal

The first slice of `install-a-self-hosted-workspace-studio-with-its-helm-chart` (G9): the Helm chart `workspace-studio`
installs the studio backend, its provisioner, and the admin UI in an organisation's own cluster, with the least rights
the provisioner needs and no default secret.

## Design (confirmed by the maintainer, 2026-12-24, G1 to G3, G6 to G8, G10)

* **Pods (G1):** its installation scenarios need a cluster with a node; they run in the daily CI, whose runners have
  rootful Docker, and locally only where the user's cgroups are delegated (a systemd `Delegate=` drop-in, a step of
  the maintainer); elsewhere they are skipped with a message that names the missing delegation.
* **The image (G2):** a Dockerfile of `semantic-graph-studio` on a JRE base image pinned by its digest, built by the
  test as the database image with the token validator is, and imported into the cluster's node.
* **Helm (G3):** run from its own image, pinned by its digest; nothing is installed on the developer's machine. The
  chart's lint and its rendered manifests are checked in every build, without a cluster.
* **Outside the chart (G6):** Keycloak, the gateway, and the database run outside it, as in an organisation; its values
  name their addresses, and in the test the cluster's container joins the test world's network.
* **Secrets (G7):** the chart takes only the names of existing Secrets (`existingSecret`) and refuses to install
  without them (`required`); it has no default password or secret.
* **Rights in the cluster (G8):** the studio's service account has a ClusterRole with only what the provisioner
  creates: get and create on namespaces, resource quotas, limit ranges, and network policies, and get, create, and
  delete on Secrets (the provisioner creates no roles or role bindings, so the role grants none); the scenarios of
  the workspaces run under that account on the local cluster (the chart's ServiceAccount, ClusterRole, and binding,
  impersonated), not as the cluster's administrator.
* **Health for the probes (found while implementing):** a request without a login answers 401 unless it comes from a
  browser, so the pod's probes ask Spring Boot's health endpoints (`/actuator/health/readiness` and `liveness`),
  the only endpoints exposed and the only ones open without a login, without details.
* **Documentation (G10):** an installation section in the user guide: the values, the Secrets, and the prerequisites.

## Dependencies

* `register-an-account-and-keep-its-workspace-to-it` (done)

## Acceptance Criteria

* `helm lint` passes, and the rendered manifests hold no secret value and refuse to render without the names of the
  Secrets; checked in every build.
* The chart installs the studio on a local cluster with a node, its pod becomes ready, and the admin UI answers a request
  without a login with a redirect to Keycloak.
* The scenarios of `workspace-provisioner` pass under the studio's service account of the installation, and an object
  outside its ClusterRole (such as a Deployment in another namespace) is refused to it.
* The user guide's installation section names every value and Secret the chart reads.

## Tasks

- [x] The image, the chart, its values, and its render tests; the installation scenarios on a cluster with a node.
- [x] Run the scoped check; record the acceptance evidence.

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| `helm lint` passes, and the rendered manifests hold no secret value and refuse to render without the names of the Secrets; checked in every build. | `WorkspaceStudioChartIT` (Helm 3.19.0 in a container, pinned by digest): `lintsWithTheValuesOfAnInstallation`, `rendersNoSecretAndReadsEverySecretFromTheNamedSecrets`, `refusesToRenderWithoutTheNamesOfItsSecrets`; 4 of 4 locally, in the execution `token-logins` of every gateway build. | Verified |
| The chart installs the studio on a local cluster with a node, its pod becomes ready, and the admin UI answers a request without a login with a redirect to Keycloak. | `WorkspaceStudioInstallationIT` in the profile `installed-studio`, which the daily CI enables (`ci-build.yml`); on this laptop it is skipped with the missing cpuset cgroup as its reason. The image itself was run read-only as uid 1000 with the chart's variables: health 200, a browser's `GET /` 302 to the login, the login 302 to the realm's issuer. | Pending the daily CI |
| The scenarios of `workspace-provisioner` pass under the studio's service account of the installation, and an object outside its ClusterRole (such as a Deployment in another namespace) is refused to it. | `WorkspaceWorld` applies the chart's ServiceAccount, ClusterRole, and binding and provisions as that account; the six scenarios of `workspace-provisioner` pass, with the new `scn~workspaces.workspace-provisioner-keep-the-studio-to-the-rights-of-its-chart~1` (403 for a Deployment in `sql-gateway-composer` and for the list of the Secrets of `kube-system`); `WorkspaceStudioChartIT.grantsTheStudioOnlyWhatTheProvisionerCreates`. | Verified |
| The user guide's installation section names every value and Secret the chart reads. | `doc/user-guide/workspace-studio.md`, section A.5; the developer guide on the profile and the cgroup delegation. | Verified |

## Open Points

* The ClusterRole lets the studio get, create, and delete a Secret by its name in any namespace, the gateway's too,
  since a workspace's namespace does not exist before the provisioner creates it. Narrowing it (creating without
  reading first, or a role per workspace bound when its namespace is created) goes to
  `narrow-the-studios-rights-on-secrets` (020.0.3.4), with both measures (maintainer, 2026-12-24).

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
