# Keep Every Workspace to Its Own Account

`req~keep-every-workspace-to-its-own-account~1`

A workspace's application, schema, builds, agent runs, specification, and logs must be reachable only by the members of its account: the gateway login reaches only the workspace's schema, the namespace reaches no other namespace, and the address lets in only the account's members after they log in with Keycloak.

Status: proposed

Covers:
- `feat~workspaces~1`

Needs: scn
