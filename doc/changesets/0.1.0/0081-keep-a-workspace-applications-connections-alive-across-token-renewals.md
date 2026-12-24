# GH-81 Keep a Workspace Application's Connections Alive across Token Renewals

**Milestone:** OS-2

## Goal

A workspace's application logs in to the gateway with its client's token, and the gateway ends a session at its token's
expiry (gap review of GH-77, maintainer, 2026-12-23, T6): the library's Spring Boot support gets a fresh token for
every new connection, and the pool retires a connection before its token expires, so the application never sees a
session end under a running transaction.

## Design (confirmed by the maintainer, 2026-12-23; gap review of GH-81, K1 to K9)

* **What the gateway does (K1):** SQL Gateway Composer ends a session of a forwarded token at the token's expiry, and
  `sgc-jdbc` logs in again between statements with a fresh token from its connection property `sgc.tokenSupplier`;
  a session that ends inside a transaction rolls it back (`E-JDBC-30`). So the pool retires each connection before its
  token expires, and tokens are fetched only for new logins.
* **Where (K2):** `semantic-graph-spring` gets a data source of its own when `semantic-graph.gateway.client-id` is set:
  a pool whose connections log in through `sgc-jdbc` with a `WorkspaceTokenSupplier`, which gets a client-credentials
  token from the token endpoint and keeps it until 60 seconds before its expiry. Its settings are
  `semantic-graph.gateway.url`, `user` (the workspace's role), `client-id`, `client-secret`, and `token-endpoint`,
  from the Secret `workspace-client`; T4 of GH-77 stays (no client-secret login of the gateway).
* **The pool's lifetime (K3):** the token's lifetime minus 5 minutes, or minus a quarter of it for tokens shorter than
  20 minutes, never below the pool's minimum of 30 seconds; a configured lifetime at or above the token's refuses the start
  (`E-SGR-SPR-25`).
* **Tests (K4):** the test client's tokens last 60 seconds, and the scenario runs statements for more than two
  lifetimes, in the token logins' Failsafe execution.
* **The token endpoint down (K5):** a new connection fails with `E-SGR-SPR-26`, SQLSTATE `08001`, naming the client;
  open connections go on. When `sgc-jdbc` does not pass the supplier's failure on as `08001`, that is a gateway finding
  (GF-5) with its contract test, and the data source translates it until the driver does.
* **A disabled client (K6):** Keycloak's refusal is `E-SGR-SPR-27`, SQLSTATE `28000`, with the next step FIX_DEPLOYMENT
  (GH-67; the library has no next step STOP); the supplier keeps the refusal for 30 seconds, so the pool does not ask Keycloak at every attempt.
* **The requirement (K7):** `req~keep-a-workspace-applications-connections-alive~1` with the use case
  `workspace-application`.
* **Security (K8):** the secret comes only from the environment and is never logged; a setting's `toString` hides it;
  tokens stay in memory.
* **From the admin UI to a running application (K9):** the admin UI's copy button writes the
  `semantic-graph.gateway.*` settings, with the secret's place named, so they paste into `application.properties`.

## Dependencies

* `log-a-workspace-in-with-its-clients-token`

## Acceptance Criteria

* An application runs longer than two token lifetimes through the gateway without a failed statement.
* A refused token (a disabled client) is an error with its code and next step, not an endless retry.
* SQL Gateway Composer ends a session at its token's expiry, and the pool retires each connection before then; a session that ends between statements logs in again with a fresh token, without an error; tokens are fetched only for new logins. (maintainer, 2026-12-23, K1)
* While the token endpoint does not answer, open connections go on, and a new connection fails with a transient error (SQLSTATE 08001) that names the client and has a mitigation; the pool tries it again later. (maintainer, 2026-12-23)

## Tasks

- [x] Scenarios first; the token-supplying data source; the pool setting; the admin UI's copy button.
- [x] Run the scoped check; record the acceptance evidence.
- [x] A local launcher of the admin UI on the test world (`scripts/run-studio-locally.sh`, maintainer, 2026-12-24).

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| An application runs longer than two token lifetimes through the gateway without a failed statement. | "Keep running statements across two token lifetimes": 60-second tokens, a statement every 5 seconds for 150 seconds through the real gateway, no failure, a new token for each lifetime, connections retired at 45 seconds; `WorkspaceTokensTest`. | Verified |
| A refused token (a disabled client) is an error with its code and next step, not an endless retry. | "Refuse a disabled client's application with its next step": `E-SGR-SPR-27`, SQLSTATE `28000`, next step `FIX_DEPLOYMENT`, and the token endpoint asked once for two attempts (the refusal kept 30 seconds); `WorkspaceTokensTest`. | Verified |
| SQL Gateway Composer ends a session at its token's expiry, and the pool retires each connection before then; a session that ends between statements logs in again with a fresh token, without an error; tokens are fetched only for new logins. | The pool's lifetime from the token's (`SemanticGraphGatewayAutoConfiguration.lifetime`), a token kept until shortly before its expiry (`WorkspaceTokenSupplier`), the driver's `sgc.tokenSupplier`; the two-lifetimes scenario. | Verified |
| While the token endpoint does not answer, open connections go on, and a new connection fails with a transient error (SQLSTATE 08001) that names the client and has a mitigation; the pool tries it again later. | "Keep open connections while the token endpoint does not answer": the open connection runs a statement after the endpoint stopped, and a new login fails with `E-SGR-SPR-26`, SQLSTATE `08001`, naming `ws-kit-app`. `sgc-jdbc` was not involved: the data source asks for the token before the driver logs in, so no gateway finding was needed (K5). | Verified |

"Refuse a pool lifetime longer than the token's": `E-SGR-SPR-25`. `WorkspacesCucumberIT` with the four new scenarios on the real gateway, PostgreSQL 18 with the token validator, and Keycloak 26.7.5.

## Trace Targets

* req~keep-a-workspace-applications-connections-alive~1

## Planning Audit

Overall: PENDING

Sources read: none yet; the first workflow step of this issue completes the audit.
