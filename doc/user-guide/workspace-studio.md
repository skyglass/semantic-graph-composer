# Workspace Studio

How to run the workspace studio and how to use it: register, get a workspace, connect a repository, and watch every
change appear in the specification studio and in the deployed application. The studio is planned (milestone OS-2 for workspaces, repositories, and redeploys; OS-5 for the specification studio and its agent;
[blueprint](../design/saas_blueprint.md)); this guide is the target the backlog builds towards, and each section names
the issue that makes it true.

## Part A: Run the studio (operators)

### A.1 Prerequisites

* An AWS account with IAM Identity Center, the profiles of [Deploy Safely](deploy-safely.md) section 3.1, and a
  domain with a hosted zone (`<studio-domain>`).
* Locally: Terraform, the AWS CLI, kubectl, Helm. No secret on your machine: every secret goes to SSM Parameter Store
  with `set-secret.sh`, run in your own terminal.

### A.2 The cluster

```bash
AWS_PROFILE=semantic-graph-admin ./deployment/start.sh infra      # VPC, one host with k3s, S3 state, ECR, KMS
```

Only 80 and 443 are open; you reach the host and the Kubernetes API through SSM port forwarding
(`aws ssm start-session ... AWS-StartPortForwardingSession --parameters portNumber=6443,localPortNumber=6443`).

### A.3 The GitHub App

Create a GitHub App in your organization's developer settings:

* permissions: Contents read and write, Pull requests write, Checks write, Metadata read;
* events: Push, Pull request, Installation;
* webhook URL `https://studio.<studio-domain>/github/webhook`; generate the webhook secret with
  `set-secret.sh --generate github/webhook-secret` and paste it into GitHub from the parameter's console page, not
  through a terminal you share with an agent;
* download the private key and store it with `set-secret.sh github/app-private-key < <downloaded-file>`, then delete
  the file. The App ID and the App name are not secrets and go into the Helm values.

### A.4 Secrets

In your own terminal:

```bash
for name in keycloak/admin-password keycloak/db-password gateway/dba-password pg/reference-password \
            pg/replica-password model-proxy/api-key; do
  AWS_PROFILE=semantic-graph-admin ./deployment/set-secret.sh --generate "$name"   # model-proxy/api-key: without --generate, it asks
done
```

The External Secrets operator copies them into Kubernetes Secrets of the namespaces that need them; nothing else
reads them.

### A.5 Install (`install-the-workspace-studio-with-its-helm-chart`)

The chart `workspace-studio` (`semantic-graph-studio/src/main/helm/workspace-studio`) installs the studio backend,
its provisioner, and the admin UI: a Deployment, a Service, a ServiceAccount, and a ClusterRole with its binding.
Keycloak, the gateway, and its database run outside it; the chart names their addresses and reads every secret from
Secrets you create first. It has no default secret and refuses to install without the names of the Secrets.

1. Build the image from `semantic-graph-studio/src/main/docker/Dockerfile` with the studio's `*-exec.jar` beside it as
   `workspace-studio.jar`, and push it to your registry.
2. Create the namespace and the two Secrets, with values your secret store generates:

   | Secret | Keys |
   |---|---|
   | `keycloak.existingSecret` | `client-secret` (the client `workspace-studio`), `provisioner-secret` (the client `workspace-provisioner`) |
   | `database.existingSecret` | `password` (the provisioner's database administrator) |

3. Install:

   ```bash
   helm install workspace-studio semantic-graph-studio/src/main/helm/workspace-studio --namespace workspace-studio -f my-values.yaml
   ```

| Value | What it is |
|---|---|
| `image.repository`, `image.tag` | The studio's image; the tag is required |
| `gatewayUrl` | The gateway's JDBC URL a workspace's application connects to (required) |
| `applicationDomain` | The domain of the workspaces' addresses, such as `apps.studio.example` (required) |
| `keycloak.issuer` | The realm's issuer, as the browser reaches it (required) |
| `keycloak.realmUrl` | The realm's address as the studio reaches it; the issuer when empty |
| `keycloak.server` | Keycloak's address as the studio reaches it, for the provisioner (required) |
| `keycloak.realm`, `keycloak.clientId`, `keycloak.provisionerClientId` | `workspaces`, `workspace-studio`, `workspace-provisioner` |
| `keycloak.existingSecret` | The Secret of the two clients' secrets (required) |
| `database.url`, `database.user`, `database.applyLogin` | The database behind the gateway, its administrator, and the gateway's apply login (required; a plain lowercase role name, or the studio refuses to start with `E-SGR-WSP-6`) |
| `database.tokenGroup` | The group role whose members log in only with a token: `workspace_logins` (a plain lowercase role name, as the database's access configuration names it; otherwise `E-SGR-WSP-6`) |
| `database.existingSecret` | The Secret of the administrator's password (required) |
| `gate.studioUrl` | The studio's own address as the browser reaches it, where a person logs in for a workspace's address (required) |
| `gate.scheme` | The scheme of the workspaces' addresses: `https` (with a wildcard certificate for `*.<applicationDomain>`), `http` only in tests |
| `gate.middleware` | Renders Traefik's ForwardAuth middleware `<release>-gate` (default `true`) |
| `cluster.gatewayNamespace`, `cluster.ingressNamespace` | The namespaces a workspace may reach and be reached from; `cluster.ingressNamespace` is the namespace of the cluster's ingress controller (`kube-system` in k3s), the only one that reaches the studio and a workspace |
| `networkPolicy.enabled` | Renders the studio's NetworkPolicy (default `true`) |
| `networkPolicy.egress` | The peers the studio reaches outside the chart, as NetworkPolicy egress rules: Keycloak, the gateway, and the database, each by a namespace selector or an IP block, with its ports (required when the policy is on) |
| `networkPolicy.apiServer.cidr`, `networkPolicy.apiServer.port` | The cluster's API server as a policy sees it: the address and port of the `kubernetes` endpoint (`kubectl get endpoints kubernetes`), not the Service's address (required when the policy is on) |
| `networkPolicy.nodeCidr` | The nodes' addresses, for the kubelet's probes, where the cluster's network policy controller does not admit them itself |
| `hostAliases` | Entries of the pod's `/etc/hosts`, for addresses your cluster's DNS does not know |
| `resources` | The studio's requests and limits |

The studio's ServiceAccount may only get and create namespaces, resource quotas, limit ranges, and network policies,
and create and delete Secrets: what the provisioner creates in a workspace's namespace. It never reads a Secret, and
the chart's admission policy refuses it every Secret outside a namespace labelled
`semanticgraph.skycomposer.net/workspace`, which the provisioner sets on every workspace's namespace; it cannot
create Deployments or Pods. Its pod runs as a user without rights, on a read-only file system. The admission policy
needs Kubernetes 1.30 or later.

**A workspace's address for its members only** (`refuse-other-accounts-at-a-workspaces-address`): a workspace's
Ingress names the chart's middleware with the annotation
`traefik.ingress.kubernetes.io/router.middlewares: <studio-namespace>-<release>-gate@kubernetescrd`. Traefik then asks
the studio before every request:

* a member of the workspace's account passes; the application receives the request without the gate's cookie;
* another account is refused with 403;
* a browser without a login goes to the studio's login (`<gate.studioUrl>/address-login`) and comes back to the page
  it asked for, with a cookie for that address only (`__Host-studio-gate` over HTTPS); any other client gets 401.

The gate keeps its sessions in the studio's memory: a restart of the studio asks everybody to log in again at the
address.

**The allowed traffic** (`keep-the-studio-and-every-workspace-to-their-allowed-traffic`): with `networkPolicy.enabled`,
every pod of the studio's namespace reaches only DNS, the cluster's API server, and the peers of
`networkPolicy.egress`, and is reached only from the ingress controller's namespace (and `networkPolicy.nodeCidr`). Every
workspace's namespace reaches only the gateway's namespace and DNS, and is reached only from the ingress controller's
namespace. The cluster needs a network policy controller (k3s has one); without it, the policies are kept but nothing
enforces them. For example:

```yaml
cluster:
  ingressNamespace: kube-system
networkPolicy:
  apiServer:
    cidr: 10.0.0.5/32
    port: 6443
  egress:
    - to:
        - namespaceSelector:
            matchLabels:
              kubernetes.io/metadata.name: sql-gateway-composer
      ports:
        - port: 5433
    - to:
        - ipBlock:
            cidr: 10.0.0.20/32
      ports:
        - port: 8443
        - port: 5432
```

### A.6 Check

* `https://studio.<studio-domain>` shows the registration page.
* The studio's own status page lists the gateway instances ready, Keycloak ready, and the build pool idle.
* Register a test account and follow Part B once; then close its workspace.

## Part B: Use the studio (workspace members)

### B.1 Register and get a workspace (`provision-a-workspace-for-every-registered-account`)

1. Open `https://studio.<studio-domain>` and register; confirm your e-mail.
2. The studio creates your workspace `<slug>` within a minute. Its page shows your schema `ws_<slug>`, your
   application's address `https://<slug>.apps.<studio-domain>` (empty until the first deployment), and your members.
   Invite members by e-mail; only members can open the address.

### B.2 Connect a repository (`connect-a-github-repository-to-a-workspace`)

1. Create a repository from the template (button "New repository from template"): it is a Spring Boot application
   with the canonical specification (blueprint, section 5), the standard checks, the delivery skills, and an example
   bounded context.
2. Click "Connect GitHub" and install the studio's GitHub App **on that repository only**.
3. The workspace page shows the repository and starts the first build.

### B.3 Watch a version go live (`build-and-verify-every-pushed-version`, `migrate-and-redeploy-every-verified-version`)

Every push to the default branch appears under **Versions**:

1. **Checks:** each standard check with its report (tests, scenarios, trace, architecture, coverage, scans, the
   safe model change rule, the migration).
2. **Verified** or **Refused**: a refused version never reaches your application; fix it and push again.
3. **Deploying:** the first container migrates `ws_<slug>` (the migration is shown), the others follow; your
   application keeps serving the previous version until the new one is ready.
4. **Live:** `https://<slug>.apps.<studio-domain>` serves the new version; the studio shows its model version.

### B.4 See and edit the specification (`view-and-edit-the-canonical-specification`)

Open **Specification**:

* **Graph:** your concepts by kind, their attributes and relationships, the taxonomy, rules, events, and deprecations.
  Click a concept for its scenarios, the code that implements it, and its history.
* **Context map, Requirements, Scenarios** with their last result, **Trace** with its gaps, **Processes** as BPMN or
  Mermaid diagrams, **Ontology**.
* **Versions:** compare the deployed version with a branch: what is added, deprecated, removed, and the migration.

To change it, click **Edit** on a concept, a scenario, or a process, and save: the studio commits to a branch and
opens a pull request, validated as you type. The pull request's checks run live in the same view. Merge it on GitHub
or in the studio; the merge is a push, so section B.3 follows, and the specification view switches to the new
deployed version as soon as it is live.

### B.5 Ask the agent (`deliver-a-workspace-request-with-an-ai-agent`)

Open **Requests** and write what you want, in your own words, for example: "Customers can give an e-mail address,
and we stop using the old contact field." The agent:

1. updates the backlog and the specification (it deprecates the old field instead of removing it);
2. writes the code and the migration, with the standard checks green;
3. opens a pull request and links it to your request.

Review it in the specification studio (the graph shows the new and the deprecated elements), merge it, and watch B.3.
A later request ("remove the old contact field") removes it once the deployed version no longer uses it; earlier, the
safe model change check refuses it and tells you why.

### B.6 Troubleshooting

* **Refused version:** open the failing check's report; run `scripts/local-ci.sh` in your repository to reproduce it.
* **Failed migration:** the previous version kept serving; the deployment shows the migration's log. Fix the
  specification or the script, push again.
* **"Not a member" at your application's address:** ask an owner to invite you; log in with the invited e-mail.
* **The agent's pull request fails a check:** comment on the request; the agent pushes a fix to the same branch.

## What stays private

Your schema, application, builds, reports, specification, and agent runs are visible only to your workspace's
members. The studio never stores a GitHub token of yours; it uses short-lived tokens of its GitHub App for your
repository only. Nobody, including the agent, sees a secret; see [Deploy Safely](deploy-safely.md).
