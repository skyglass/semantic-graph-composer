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
| Every concept above | none yet | planned (`provision-a-workspace-for-every-registered-account`) | PLANNED |
