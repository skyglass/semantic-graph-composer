# Keep a Workspace Application's Connections Alive

`req~keep-a-workspace-applications-connections-alive~1`

A workspace's application, configured with its client's settings, keeps running statements through the gateway for as
long as it runs: it gets a fresh token for every new login, its pool retires each connection before its token expires,
and a refusal of its client or an unreachable token endpoint is an error with its code and next step, not an endless
retry.

Status: proposed

Covers:
- `feat~workspaces~1`

Needs: scn
