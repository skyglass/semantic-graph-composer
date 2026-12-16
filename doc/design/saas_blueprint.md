# Workspace Studio Blueprint

The workspace studio is a software-as-a-service tool, deployed with SQL Gateway Composer, that gives every registered
account a workspace and runs the semantic graph composer's delivery pipeline for it: from a canonical specification
in a GitHub repository, through the standard checks, to a migrated schema and a redeployed application that only the
account can reach. Its requirements are the [Workspaces](domain/workspaces/feature.md) context; its decisions are
ADR-26 to ADR-31; its backlog is milestone OS-2 (`provision-a-workspace-for-every-registered-account` to `migrate-and-redeploy-every-verified-version`, shown by `demonstrate-the-workspace-studio-with-a-repository-per-account`) and, for the specification studio and its agent, OS-5;
its instructions are the [Workspace Studio user guide](../user-guide/workspace-studio.md). The maintainer confirmed
this blueprint on 2026-12-16: the studio's code lives in new modules of this repository, every verified push to the
default branch deploys, and the first cluster is k3s on one EC2 host.

## 1. What a user gets

1. Registers with Keycloak at `https://studio.<studio-domain>`.
2. Receives a workspace `<slug>`: the schema `ws_<slug>` behind the gateway, the namespace `ws-<slug>`, the address
   `https://<slug>.apps.<studio-domain>`, open only to the account's members.
3. Creates a repository from the template (the canonical specification, section 5) and installs the studio's GitHub
   App on it.
4. Every push to the default branch is built and checked (section 6); a verified version migrates the schema and
   rolls out (section 9); a refused one never reaches the workspace.
5. Sees and edits the specification as a semantic graph with its process diagrams in the specification studio
   (section 10); every edit is a pull request.
6. Describes a change in their own words; the AI agent opens the pull request (section 11).

## 2. Flows

```mermaid
sequenceDiagram
  actor U as Member
  participant K as Keycloak
  participant S as Studio backend
  participant G as GitHub
  participant B as Build pod
  participant C as Cluster (ws-<slug>)
  participant W as SQL Gateway Composer
  U->>K: register / log in
  K-->>S: AccountRegistered (event listener)
  S->>W: create schema ws_<slug>, role, schema configuration
  S->>C: namespace, quota, network policy, ingress, Keycloak client
  U->>G: install the GitHub App on the repository
  G-->>S: installation webhook (RepositoryConnected)
  U->>G: push to the default branch
  G-->>S: push webhook (VersionPushed)
  S->>B: build and run the standard checks
  B-->>S: VersionVerified (image, model, migration, reports)
  S->>C: roll out the new image
  C->>W: first container: Flyway migrates ws_<slug>
  C-->>S: DeploymentSucceeded
  S-->>U: live update in the studio
```

## 3. Building blocks

| Namespace | Component | What it does |
|---|---|---|
| `studio-system` | admin UI (single-page application) | registration landing, workspaces, versions, deployments, the specification studio, agent requests |
| `studio-system` | studio backend (Spring Boot, specified and built with the semantic graph composer itself) | the Workspaces domain: accounts, workspaces, versions, deployments, snapshots, requests; webhooks; APIs |
| `studio-system` | workspace provisioner | reconciles every workspace into its schema, gateway login, namespace, policies, ingress, and Keycloak client |
| `studio-system` | specification indexer | reads a version's snapshot and loads it into the studio's semantic graph |
| `studio-system` | model proxy | the only holder of the AI model's API key; meters each workspace |
| `identity` | Keycloak and its PostgreSQL | the realm `studio`; one group and one client per workspace |
| `gateway-system` | SQL Gateway Composer instances (a StatefulSet), its configuration database, Vault | every statement of the studio and of every workspace application |
| `data` | PostgreSQL reference and replicas, object storage | the workspace schemas, the transaction log, the snapshots and reports |
| `build` | ephemeral build and agent pods | untrusted code, sandboxed (ADR-29, ADR-31) |
| `registry` | image registry | `ws-<slug>/app:<commit>`, signed |
| `ws-<slug>` | the workspace's application | its containers, nothing else |
| cluster-wide | ingress controller, cert-manager (wildcard certificate), an admission policy, OpenTelemetry collector | |

## 4. The platform: Kubernetes (ADR-26)

A namespace per workspace gives what tenants need in one place: quotas, a default-deny network policy, an ingress
with Keycloak authentication in front (an OAuth2 proxy admitting the group `/workspaces/<slug>`), and an admission
policy that runs only signed images of the workspace's own registry path. Start with k3s on one EC2 host, deployed
with the safe pipeline of `deploy-the-demo-and-its-gateways-through-a-safe-pipeline` (secrets in SSM, no SSH, no
stored tokens), and move to a managed cluster when one host is not enough; the Helm chart `workspace-studio` stays the
same. Considered and not chosen: Docker Compose per workspace (no tenant isolation), Nomad (smaller ecosystem for
ingress authentication and policies), ECS (no namespace-scoped network and admission policies).

## 5. The canonical specification (ADR-30)

The standard every workspace repository follows, the same one this project uses for itself:

```text
doc/system_requirements.md                     the index: product feature, features, requirements
doc/design/domain/<context>/feature.md         one bounded context = one feature
doc/design/domain/<context>/model.md           Concepts, Domain events, Processes, Code Mapping tables
doc/design/domain/<context>/requirements/<requirement>/requirement.md
doc/design/domain/<context>/requirements/<requirement>/<use-case>/scenarios.feature
doc/design/domain/glossary.md                  every term once
doc/design/domain/<context>/processes/*.bpmn   process diagrams (BPMN 2.0), or Mermaid in model.md
doc/design/architecture_decisions.md           ADRs as dsn items; doc/design/constraints.md
doc/backlog/NNN-<slug>.md                      the backlog; PLAN.md its order
doc/delivery_profile.md                        the pipeline's paths and commands
src/main/java/.../domain/                      the annotated model (aggregates, entities, value objects, events)
```

* **Concepts table** columns: Concept, Kind (aggregate, entity, value object, concept), Identity, Attributes
  (`name: type`, `deprecated since <version>` where it applies), Relationships (`name cardinality Target`, inverse,
  transitive, symmetric), Broader, Definition. The generator (`generate-the-semantic-model-from-the-specification`)
  turns it into the annotated base classes.
* **Scenarios** in the glossary's words, at least one failure path per criterion, IDs
  `scn~<context>.<use-case>-<behavior>~<n>`, `@pending` until implemented.
* **Model version**: minor for compatible and deprecating changes, major when deprecated elements are removed; an
  element is removed only after a deployed version stopped using it.
* **Code**: ports and adapters; the domain depends on no framework; jMolecules marks the building blocks.

The studio reads exactly these files and the build's artifacts (semantic model JSON, OWL ontology, OpenFastTrace
report, Cucumber report, migrations); a repository that does not follow it is refused by the `specification-format`
check with the file and the rule.

## 6. The standard checks

Every pushed version runs them in its build pod; the template repository's `scripts/local-ci.sh` runs the same ones
on a laptop, and its CI workflow on pull requests.

| Check | What it enforces |
|---|---|
| build and unit tests | compiles; unit tests of every rule and refusal |
| acceptance scenarios | Cucumber runs every scenario that is not `@pending`, from the specification files, against the code |
| integration tests | Testcontainers with a real gateway and PostgreSQL, each test with its own fixture, isolated |
| OpenFastTrace trace | every requirement has scenarios, every scenario and decision its implementation and tests |
| architecture rules | ArchUnit: hexagonal layering (domain free of frameworks, ports owned by the domain, adapters at the edge), jMolecules building blocks, naming, no static mutable state, transaction boundaries, integration test isolation, every ADR rule that code can check |
| domain model sync | the Code Mapping tables and the code name the same elements |
| specification format | section 5: layout, tables, Gherkin syntax, IDs, glossary terms |
| safe model change | the deployed model against the new one: no removal without deprecation, none still used (ADR-23) |
| migration | the generated Flyway scripts apply to an empty schema and to the deployed version's |
| coverage | a minimum line and branch coverage of unit tests, with a ratchet that never lowers it |
| dependency and image vulnerabilities | known vulnerabilities in dependencies and in the image fail the build above a severity |
| secret scan | gitleaks over the commit and the image |
| API compatibility | a published HTTP API keeps compatible until a major version |
| workflow lint | the repository's CI workflows pass a security linter |

The scheduled checks of the template (broken links, a daily build, a build on the next Java version, dependency
updates) run in the user's own GitHub Actions; they inform, they do not block a deployment.

## 7. Provisioning a workspace (ADR-27)

On `AccountRegistered` (a Keycloak event listener, or the first login in the admin UI), the provisioner runs, each
step idempotent and retried until done:

1. Keycloak: the group `/workspaces/<slug>` with the person as owner; the confidential client `ws-<slug>-app` whose
   credential the provisioner writes into a Kubernetes Secret of `ws-<slug>` (members never see it).
2. Through SQL Gateway Composer, as its DBA: `CREATE SCHEMA ws_<slug>`, the role `ws_<slug>_owner` that owns it and
   nothing else, the gateway schema configuration that routes it, and the mapping of the client's tokens to the role.
3. Kubernetes: the namespace `ws-<slug>`, quota and limit range, default-deny network policy with egress to the
   gateway and DNS only, a service account with no API rights, the ingress with the OAuth2 proxy for the group.
4. The registry path `ws-<slug>/`, writable only by that workspace's builds.
5. `WorkspaceProvisioned`: the admin UI shows the workspace.

Closing a workspace runs the steps backwards; the schema is kept for the retention period, then dropped.

## 8. GitHub (ADR-28)

The studio is a GitHub App. Installing it on one repository connects that repository; a repository connects to one
workspace only. Webhooks are verified by their signature and deduplicated by their delivery ID. Every call uses an
installation token that lives an hour and reaches that repository only. Every push to the default branch is a
candidate version, and it deploys once it passes the standard checks (maintainer, 2026-12-16).

## 9. Verifying and deploying a version (ADR-29, ADR-24)

1. `VersionPushed`: a build pod clones the commit with a read-only token, runs the standard checks, builds the image
   rootless, signs it, pushes `ws-<slug>/app:<commit>`, and stores the reports and the specification snapshot.
2. `VersionVerified` or `VersionRefused` with the failing check.
3. A verified version updates the image of the workspace's Deployment (rolling update, no unavailable replica,
   readiness probe). The first new container's Spring Boot Flyway migrates `ws_<slug>` through the gateway
   (`spring.flyway.schemas=ws_<slug>`; Flyway's lock serializes containers); the others follow.
4. A failed migration rolls back in its PostgreSQL transaction; the new container never becomes ready, the previous
   version keeps serving, and after the progress deadline the provisioner rolls the Deployment back and records
   `DeploymentFailed` with the log.
5. Every version can be rolled back by one version, because a version removes only what the previous one no longer
   uses.

## 10. The specification studio

For every version and every branch head, the indexer loads the snapshot into the studio's semantic graph (the
studio's own semantic graph composer model, stored through the gateway in PostgreSQL and its property graph). The
studio shows:

* **Graph explorer:** concepts by kind, attributes, relationships with their characteristics, taxonomy, rules, domain
  events, deprecations; click a concept to see its scenarios and code.
* **Context map:** bounded contexts and their relationships; polysemes across contexts.
* **Requirements and scenarios:** each with its status from the last Cucumber report (passed, failed, pending).
* **Trace:** criterion -> scenario -> code -> test, from the OpenFastTrace report, with the gaps.
* **Processes:** BPMN diagrams (rendered with a BPMN viewer) and Mermaid diagrams, with their steps linked to
  commands and events.
* **Ontology:** the published OWL and its shapes.
* **Versions:** the model diff (added, deprecated, removed) between the deployed version and any other, and the
  migration it produced.

**Editing:** forms for concepts, attributes, relationships, deprecations, and events write rows of `model.md`; a
Gherkin editor completes steps from the glossary; the same validators as the `specification-format` check run as
you type. Saving commits to a branch through the GitHub App and opens a pull request; the studio shows its checks
live (server-sent events from the webhooks) and, after the merge, the new deployed version.

## 11. The AI agent (ADR-31)

A member writes a request in the admin UI. An agent pod (isolated like a build) clones the repository with an
installation token, runs `deliver-a-request` with the template's skills up to a pull request (backlog issue,
scenarios, model, code, migration), and stops. The model API is reached only through the model proxy. The pull
request shows in the specification studio with its diff and checks; merging it deploys.

## 12. Security and tenancy

| Threat | Control |
|---|---|
| a workspace reads another's data | one schema and one role per workspace behind the gateway; the gateway refuses another schema |
| a workspace's code reaches another workspace or the platform | namespace with default-deny network policy; no API rights; sandboxed builds |
| a hostile build steals secrets | no secrets in build pods but a push credential for its own registry path; egress allowlist |
| someone opens another account's application | ingress authentication admits only the workspace's Keycloak group |
| a stolen GitHub token | none stored; installation tokens live an hour and reach one repository |
| a tampered image | only signed images of the workspace's own path are admitted |
| secrets in git, GitHub, or the agent | ADR-25 and the [Deploy Safely](../user-guide/deploy-safely.md) guide |
| one workspace exhausts the cluster | quotas, limit ranges, build time limits, metered model use |

## 13. Operating it

* Install with Terraform (the cluster) and the Helm chart `workspace-studio` (values without secrets; secrets from
  SSM through the External Secrets operator).
* The studio deploys itself with its own pipeline: it is a workspace of the operators' account.
* Backups: PostgreSQL point-in-time recovery, versioned object storage for the transaction log and the snapshots.
* Observability: OpenTelemetry traces and metrics per workspace; each workspace sees its own.

## 14. Delivery

Milestones OS-2 (workspaces, repositories, builds, and redeploys) and OS-5 (the specification studio and its agent), after OS-1 has delivered the pipeline and the migration generator:

1. `provision-a-workspace-for-every-registered-account`
2. `connect-a-github-repository-to-a-workspace`
3. `build-and-verify-every-pushed-version`
4. `migrate-and-redeploy-every-verified-version`
5. `view-and-edit-the-canonical-specification`
6. `deliver-a-workspace-request-with-an-ai-agent`

The first usable slice is 1 to 4 with a read-only studio; editing and the agent follow.
