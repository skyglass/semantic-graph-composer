# Workspaces Model

The workspace studio's own domain, written in the canonical specification format it asks of its users
([blueprint](../../saas_blueprint.md), section 5). The terms are defined in the [glossary](../glossary.md); the
requirements are listed in the [feature](feature.md).

## Concepts

| Concept | Kind | Identity | Attributes | Relationships | Broader | Definition |
|---|---|---|---|---|---|---|
| Account | aggregate | accountId | name: string, status: AccountStatus, createdAt: timestamp | owns 1 Workspace; hasMember 1..* Member | | a person or team registered with Keycloak |
| Member | entity | keycloakSubject | email: string, role: MemberRole | | | a person of an account, identified by their Keycloak subject |
| Workspace | aggregate | workspaceId | slug: string, schemaName: string, namespace: string, address: url, status: WorkspaceStatus | connectedTo 0..1 RepositoryConnection; runs 0..1 Deployment | | the account's own schema, namespace, and address |
| RepositoryConnection | entity | installationId | repository: string, defaultBranch: string | | | the GitHub App installation on one repository |
| Version | aggregate | commitSha | workspaceId: string, modelVersion: string, classification: ChangeClassification, status: VersionStatus | verifiedBy 1 Build; migratesWith 0..1 Migration | | one pushed commit of the connected repository |
| Build | entity | buildId | startedAt: timestamp, result: CheckResult, image: string | hasCheck 1..* CheckRun | | the isolated build of a version |
| CheckRun | value object | | check: StandardCheck, result: CheckResult, report: url | | | one standard check of a build |
| Migration | value object | | script: string, fromModelVersion: string, toModelVersion: string | | | the Flyway script of a version |
| Deployment | aggregate | deploymentId | workspaceId: string, commitSha: string, status: DeploymentStatus, startedAt: timestamp | | | the rollout of a version into the workspace's namespace |
| SpecificationSnapshot | aggregate | commitSha | features: int, concepts: int, scenarios: int | | | the canonical specification of one version, as the studio shows it |
| AgentRequest | aggregate | requestId | text: string, status: RequestStatus, pullRequest: url | | | a change a member describes in their own words |

## Domain events

| Event | Version | Aggregate | When |
|---|---|---|---|
| AccountRegistered | 1 | Account | a person registers with Keycloak |
| WorkspaceProvisioned | 1 | Workspace | its schema, namespace, gateway login, and address exist |
| RepositoryConnected | 1 | Workspace | the GitHub App is installed on its repository |
| VersionPushed | 1 | Version | GitHub reports a push of the default branch |
| VersionVerified | 1 | Version | every standard check passed |
| VersionRefused | 1 | Version | a standard check failed |
| DeploymentStarted, DeploymentSucceeded, DeploymentFailed | 1 | Deployment | the rollout of a version |
| AgentRequestOpened, AgentPullRequestOpened | 1 | AgentRequest | a member's request and the agent's pull request |

## Processes

```mermaid
flowchart LR
  P[VersionPushed] --> B[Build in isolated pod]
  B -->|all checks pass| V[VersionVerified]
  B -->|a check fails| R[VersionRefused]
  V --> D[DeploymentStarted]
  D --> F[First container: Flyway through the gateway]
  F -->|migrated| O[Other containers roll]
  O --> S[DeploymentSucceeded]
  F -->|failed| X[DeploymentFailed: previous version keeps serving]
```

## Code Mapping

| Domain element | Java | Module | Status |
|---|---|---|---|
| Workspace (its slug, schema, and namespace) | `WorkspaceName` | `semantic-graph-workspaces` | IMPLEMENTED (GH-73) |
| Workspace provisioner | `WorkspaceProvisioner`, `DatabaseAdministrator` (`PostgresqlDatabaseAdministrator`), `Cluster` (`KubernetesCluster`), `WorkspaceQuota`, `WorkspaceClient` | `semantic-graph-workspaces` | IMPLEMENTED (GH-73, token login GH-77) |
| Account, Member (registration at the first login) | `AccountRegistrar`, `Person`, `IdentityProvider` (`KeycloakIdentityProvider`) | `semantic-graph-workspaces` | IMPLEMENTED (GH-75) |
| The studio's installation (its chart, image, and rights) | `semantic-graph-studio/src/main/helm/workspace-studio` (its ClusterRole and its admission policy on Secrets, GH-85), `semantic-graph-studio/src/main/docker/Dockerfile`; tests `StudioChart`, `WorkspaceStudioChartIT`, `WorkspaceStudioInstallationIT` | `semantic-graph-studio`, `semantic-graph-gateway-it` | IMPLEMENTED (GH-83) |
| Address gate (a workspace's address for its members only) | `AddressGate`, `AddressGateController`, `StudioSettings.Gate`; the chart's gate Middleware (the release's name with -gate); tests `AddressGateTest`, `AddressGateControllerTest`, `AddressGateSteps` | `semantic-graph-studio`, `semantic-graph-gateway-it` | IMPLEMENTED (GH-87) |
| Admin UI (a person's own workspace) | `StudioApplication`, `StudioSecurity`, `StudioConfiguration`, `StudioSettings`, `WorkspaceController`, `AccountRegistration` | `semantic-graph-studio` | IMPLEMENTED (GH-79) |
| Workspace application (token logins across renewals) | `GatewayClientProperties`, `WorkspaceTokenSupplier`, `GatewayTokenDataSource`, `SemanticGraphGatewayAutoConfiguration` | `semantic-graph-spring` | IMPLEMENTED (GH-81) |
| Every other concept above | none yet | planned (`provision-a-workspace-for-every-registered-account`) | PLANNED |

## Error Codes

| Code | What happened | Mitigation | Next step |
|---|---|---|---|
| `E-SGR-WSP-1` | The workspace name breaks the rules of a workspace name. | Use lowercase letters, digits, and hyphens, start with a letter, end with a letter or a digit, and use at most 40 characters. | `FIX_INPUT` |
| `E-SGR-WSP-2` | The database administrator could not provision the schema and role. | Check that the administrator's login may create roles and schemas, then run the provisioner again; it finishes what it started. | `FIX_DEPLOYMENT` |
| `E-SGR-WSP-3` | The cluster refused an object of the workspace's namespace. | Check that the provisioner's service account may manage namespaces, quotas, network policies, and secrets, then run the provisioner again. | `FIX_DEPLOYMENT` |
| `E-SGR-WSP-4` | Every workspace name from the person's address is taken. | Register with another e-mail address. | `FIX_INPUT` |
| `E-SGR-WSP-6` | A configured role name (the token group or the gateway's apply login) is not a plain lowercase role name. | Name the role with lowercase letters, digits, and underscores, starting with a letter or an underscore, at most 63 characters, as the database's access configuration names it, then start the studio again. | `FIX_DEPLOYMENT` |
| `E-SGR-WSP-5` | Keycloak refused a step of the registration. | Check that the client workspace-provisioner may manage clients, users, and groups and view the realm (to give a client the role sgc-gateway-client), and that its secret is current, then let the person log in again. | `FIX_DEPLOYMENT` |
