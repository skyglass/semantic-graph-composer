# GH-87 Refuse Other Accounts at a Workspace's Address

**Milestone:** OS-2

## Goal

The second slice of `install-a-self-hosted-workspace-studio-with-its-helm-chart` (G9, G4): a workspace's address
`https://<slug>.apps.<domain>` admits only the members of its account; another account and a request without a login
are refused before the workspace's application sees them (moved from
`register-an-account-and-keep-its-workspace-to-it`, R7).

## Design (confirmed by the maintainer, 2026-12-24, G4)

* The cluster's ingress controller (k3s's Traefik) asks the studio before it passes a request on (a ForwardAuth
  middleware); the studio's endpoint answers 200 for a member of the workspace's account, 401 without a login, and 403
  for any other account, from the logged-in subject and the slug of the requested host.
* **A login per workspace address (gap review of GH-85, maintainer, 2026-12-24, R1):** the studio's session cookie
  is host-only and never reaches `<slug>.apps.<domain>`; so a path of every workspace host (`/_studio/`) is routed to
  the studio, which runs the Keycloak login for that host and sets a cookie for that host only; the gate checks that
  cookie.
* **No credential reaches the application (R2):** no session cookie for the parent domain, which would reach every
  workspace's own code; the gate removes the host's cookie before the request reaches the application.
* **A request without a browser (R3):** without `Accept: text/html` the gate answers 401 instead of a redirect to the
  login, as the studio's `/api` does.
* **Most of it without pods (R4):** the gate's answers (200, 401, 403), the host cookie, its removal, and the per-host
  login run locally with the studio in the test world and the real Keycloak; only Traefik's middleware and the
  stand-in application run in the installation test on a node.
* **The stand-in application (R5):** until `migrate-and-redeploy-every-verified-version` deploys a workspace's
  application, a small echo image, pinned by its digest, plays it and shows which headers reached it.
* **HTTPS (R6):** a `__Host-` cookie needs HTTPS; the tests run without TLS, so there the cookie is named without the
  prefix and is still host-only; production keeps `__Host-` with the wildcard certificate, as the user guide says.
* The admin UI's application address is shown as served once this issue is done.
* **Pods (G1):** its installation scenarios need a cluster with a node; they run in the daily CI, whose runners have
  rootful Docker, and locally only where the user's cgroups are delegated (a systemd `Delegate=` drop-in, a step of
  the maintainer); elsewhere they are skipped with a message that names the missing delegation.

## Dependencies

* `install-the-workspace-studio-with-its-helm-chart`

## Acceptance Criteria

* A member of the workspace's account reaches the stand-in application at the workspace's address.
* Another account is refused with 403, and a request without a login is sent to Keycloak's login, at the workspace's
  address; the stand-in application sees neither request.
* A request without a login and without `Accept: text/html` is answered 401 (R3).
* The application never receives the host's login cookie, nor the studio's session cookie (R2).
* The gate's answers, the host cookie, and the per-host login pass locally; Traefik's middleware passes in the
  installation test (R4).

## Tasks

- [x] The studio's endpoint, the middleware in the chart, and the scenarios.
- [x] Run the scoped check; record the acceptance evidence.

## Implementation Notes

* **No route of its own for the login's end:** every request to a workspace's address passes the gate first, so the
  gate itself answers `/_studio/claim` (the ticket from the studio's host) with a redirect to the page asked for and
  the host's cookie; the chart needs only the ForwardAuth middleware, and Keycloak needs no redirect address per
  workspace.
* **Only the gate's cookie is removed:** the studio's session cookie is host-only on the studio's host, so a browser
  never sends it to a workspace's address; an application's own cookies, `JSESSIONID` too, pass unchanged.
* **The admin UI still shows the address as not served:** the gate serves it, but no application is deployed there
  until `migrate-and-redeploy-every-verified-version`; the flag `applicationServed` stays false until then.
* **Members are the owner for now:** the gate admits the workspace's owner (`workspaceOwnedBy`); invited members come
  with the issue that invites them.
* The gate's tickets (60 seconds, used once) and sessions (8 hours) live in the studio's memory.

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| A member of the workspace's account reaches the stand-in application at the workspace's address. | `scn~workspaces.workspace-isolator-let-a-member-in-at-the-workspace-s-address~1` against the real Keycloak and the studio (the gate answers 200 after the login at the address); through Traefik only in the daily CI's `WorkspaceStudioInstallationIT`, which proves the middleware's refusals; a member through Traefik needs a login there and is not run. | Verified (gate), Pending the daily CI (Traefik) |
| Another account is refused with 403, and a request without a login is sent to Keycloak's login, at the workspace's address; the stand-in application sees neither request. | `scn~workspaces.workspace-isolator-refuse-another-account-at-the-application-s-address~1` (403 at the studio's login and at the gate), `scn~workspaces.workspace-isolator-send-a-request-without-a-login-at-the-workspace-s-address-to-the-login~1`; `WorkspaceStudioInstallationIT.theWorkspacesAddressSendsABrowserToTheLoginAndRefusesAnyOtherClient` (the echo never answers). | Verified (gate), Pending the daily CI (Traefik) |
| A request without a login and without `Accept: text/html` is answered 401 (R3). | The scenario above; `AddressGateControllerTest.sendsABrowserToTheLoginAndAnswersAnyOtherClient401`. | Verified |
| The application never receives the host's login cookie, nor the studio's session cookie (R2). | `letsAMemberThroughWithoutTheGatesCookie`; the member scenario checks the gate's replacing `Cookie` header and that the studio's session cookie has no `Domain`. | Verified |
| The gate's answers, the host cookie, and the per-host login pass locally; Traefik's middleware passes in the installation test (R4). | 3 scenarios, 10 unit tests of the gate; `WorkspaceStudioChartIT` (6) renders the middleware; the installation test is skipped here (no cpuset cgroup). | Verified (local), Pending the daily CI |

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
