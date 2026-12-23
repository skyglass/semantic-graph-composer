# GH-79 Show the Workspace in the Admin UI

**Milestone:** OS-2

## Goal

The third slice of `register-an-account-and-keep-its-workspace-to-it` (R1): a registered person logs in to the admin
UI shell and sees their workspace with its schema, namespace, and address; the first login registers the account.

## Design (confirmed by the maintainer, 2026-12-23)

* **The technology (R8, A1):** a new module `semantic-graph-studio`, the start of the studio backend: a Spring Boot
  service that serves a plain HTML, CSS, and JavaScript page and its JSON endpoints, as Money Trail serves its page;
  studio code like `semantic-graph-workspaces`, never published.
* **The login (A2):** the studio's own confidential client `workspace-studio` of the realm `workspaces`, with the
  authorization code flow and PKCE through Spring Security's OAuth2 login; the session lives in the backend, the
  browser holds no token; a logout button.
* **What the page shows (A3):** the schema, the namespace, the gateway's URL, the database role, and the workspace
  client's ID and token endpoint; the application's address `https://<slug>.apps.<studio-domain>` shows as served once
  the studio is installed (`install-a-self-hosted-workspace-studio-with-its-helm-chart`); the client's secret is never
  shown, it stays in the namespace's Secret.
* **One's own workspace only (A4):** `GET /api/workspace` finds the workspace from the logged-in person's Keycloak
  subject (`workspaceOwnedBy`), never from a parameter of the request.
* **The first login (A5):** the first `GET /api/workspace` runs the account registrar of
  `register-an-account-at-the-first-login`; a refusal (`E-SGR-WSP-2` to `-5`) shows with its code, its mitigation,
  and a Try again button; a registration that stopped finishes at the next login.
* **Tests (A6):** the scenarios log in through Keycloak's login form with an HTTP client that keeps its cookies, and read
  the page and the JSON; they run in the token logins' Failsafe execution with the shared world.
* **Security (A7):** Content-Security-Policy `default-src 'self'`, session cookies `SameSite=Lax` and `HttpOnly`,
  CSRF protection of every post, JSON only, no secret in any answer or log.
* **The requirement (A8):** `req~show-a-person-their-workspace~1` with the use case `workspace-viewer`.
* **What comes next (A9):** the page names the next steps, disabled until their issues are done ("Connect a GitHub
  repository", `connect-a-github-repository-to-a-workspace`), and copies the connection details an application needs.
* **What the implementation found (2026-12-23):** the studio's client registration names its endpoints explicitly
  instead of discovering them at start, since the issuer the tokens name (`keycloak:8080` in the tests) need not be
  reachable from the studio; the controller depends on the interface `AccountRegistration`, since `AccountRegistrar`
  is final; the production beans are `@ConditionalOnMissingBean`, so the scenarios start the studio in the test JVM on
  the shared world's registrar. The test realm runs over HTTP and Keycloak marks its login cookies secure, so the
  scenarios' browser (`AdminUiBrowser`) keeps its cookies itself.

## Dependencies

* `register-an-account-at-the-first-login` (done)

## Acceptance Criteria

* A registered person reaches the admin UI and sees their workspace with its schema, namespace, gateway URL, role, and
  client ID, and the application's address as served once the studio is installed; no client secret is shown.
  (maintainer, 2026-12-23, A3)
* A person sees no other account's workspace.
* A request without a login gets no workspace: the page sends the person to Keycloak, and the JSON answers 401.

## Tasks

- [x] Scenarios first; the admin UI shell; its login with Keycloak.
- [x] Run the scoped check; record the acceptance evidence.

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| A registered person reaches the admin UI and sees their workspace with its schema, namespace, gateway URL, role, and client ID, and the application's address as served once the studio is installed; no client secret is shown. | `workspace-viewer`'s "Show a person their workspace at the first login": the login through Keycloak's form (client `workspace-studio`, PKCE S256 required), the first `GET /api/workspace` registers `fay` and shows `ws_fay`, `ws-fay`, `ws-fay-app`, the gateway's URL, and the address not yet served; the answer holds no secret; `WorkspaceControllerTest`. | Verified |
| A person sees no other account's workspace. | "Show each person only their own workspace": `hal` sees `hal` and nothing of `gus`; the workspace comes from the subject of the login, never from the request (`WorkspaceController`). | Verified |
| A request without a login gets no workspace: the page sends the person to Keycloak, and the JSON answers 401. | "Send a request without a login to Keycloak": `/api/workspace` answers 401, `/` redirects to `/oauth2/authorization/keycloak` (`StudioSecurity`). | Verified |

`WorkspacesCucumberIT`: 15 of 15, on the real gateway, PostgreSQL 18 with the token validator, and Keycloak 26.7.5.

## Trace Targets

* req~keep-every-workspace-to-its-own-account~1
* req~show-a-person-their-workspace~1

## Planning Audit

Overall: PASS

Sources read: the blueprint (sections 1 and 10); the gap review R1 to R8.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Each criterion becomes a scenario. | |
| trace-targets-exist | REQUIRED | PASS | The requirement exists. | |
| dependencies-done | REQUIRED | PASS | Its dependencies are done or come before it. | |
| open-questions-resolved | REQUIRED | PASS | R8 leaves the detail of the stack to the start of this issue. | |
| scope-stays-in-bounds | FLAG | PASS | One slice of R1. | |
| failure-paths-tested | FLAG | PASS | A stopped step, a taken name. | |
| one-semantic-model-for-every-store | FLAG | PASS | Not touched. | |
| through-the-gateway | FLAG | PASS | The workspace writes only through the gateway. | |
