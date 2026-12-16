# Provision a Workspace for Every Registered Account

`req~provision-a-workspace-for-every-registered-account~1`

When a person registers with Keycloak in the workspace studio, they must receive a workspace account: a Keycloak group they own, a database schema of its own behind SQL Gateway Composer with a login role limited to that schema, a namespace of its own in the cluster for the application container, and an address of its own under the studio's domain that only the account's members can open.

Status: proposed

Covers:
- `feat~workspaces~1`

Needs: scn
