# Workspaces

`feat~workspaces~1`

The workspace studio is a software-as-a-service tool, deployed with SQL Gateway Composer, that runs the semantic graph
composer's delivery pipeline for its users. A person registers with Keycloak and receives a workspace: a schema of its
own behind the gateway, a container namespace of its own, and an address of its own. They connect a GitHub
repository that follows the canonical specification; every verified push migrates the schema and redeploys the
application, and the specification studio shows and edits the specification as a semantic graph with its process
diagrams. The [blueprint](../../saas_blueprint.md) describes the architecture.

Status: proposed

Covers:
- `feat~semantic-graph-composer~1`

Needs: req

## Requirements

| Requirement | Scenarios (use case) |
|-------------|----------------------|
| [`req~provision-a-workspace-for-every-registered-account~1`](requirements/provision-a-workspace-for-every-registered-account/requirement.md) Provision a Workspace for Every Registered Account | [workspace-provisioner](requirements/provision-a-workspace-for-every-registered-account/workspace-provisioner/scenarios.feature), [account-registrar](requirements/provision-a-workspace-for-every-registered-account/account-registrar/scenarios.feature) |
| [`req~connect-a-github-repository-to-a-workspace~1`](requirements/connect-a-github-repository-to-a-workspace/requirement.md) Connect a GitHub Repository to a Workspace | [repository-connector](requirements/connect-a-github-repository-to-a-workspace/repository-connector/scenarios.feature) |
| [`req~build-and-verify-every-pushed-version~1`](requirements/build-and-verify-every-pushed-version/requirement.md) Build and Verify Every Pushed Version | [version-verifier](requirements/build-and-verify-every-pushed-version/version-verifier/scenarios.feature) |
| [`req~migrate-and-redeploy-every-verified-version~1`](requirements/migrate-and-redeploy-every-verified-version/requirement.md) Migrate and Redeploy Every Verified Version | [workspace-deployer](requirements/migrate-and-redeploy-every-verified-version/workspace-deployer/scenarios.feature) |
| [`req~view-and-edit-the-canonical-specification~1`](requirements/view-and-edit-the-canonical-specification/requirement.md) View and Edit the Canonical Specification | [specification-studio](requirements/view-and-edit-the-canonical-specification/specification-studio/scenarios.feature) |
| [`req~deliver-a-workspace-request-with-an-ai-agent~1`](requirements/deliver-a-workspace-request-with-an-ai-agent/requirement.md) Deliver a Workspace Request with an AI Agent | [request-agent](requirements/deliver-a-workspace-request-with-an-ai-agent/request-agent/scenarios.feature) |
| [`req~keep-every-workspace-to-its-own-account~1`](requirements/keep-every-workspace-to-its-own-account/requirement.md) Keep Every Workspace to Its Own Account | [workspace-isolator](requirements/keep-every-workspace-to-its-own-account/workspace-isolator/scenarios.feature) |
| [`req~show-a-person-their-workspace~1`](requirements/show-a-person-their-workspace/requirement.md) Show a Person Their Workspace | [workspace-viewer](requirements/show-a-person-their-workspace/workspace-viewer/scenarios.feature) |
| [`req~keep-a-workspace-applications-connections-alive~1`](requirements/keep-a-workspace-applications-connections-alive/requirement.md) Keep a Workspace Application's Connections Alive | [workspace-application](requirements/keep-a-workspace-applications-connections-alive/workspace-application/scenarios.feature) |

Model: [model](model.md).
