# GH-91 Quote Every Name the Library Writes into Its SQL

**Milestone:** OS-2

## Goal

Every identifier and literal the library writes into a statement goes through one quoting function of its database
module, so a name with a quote or of mixed case never breaks a statement or changes its meaning (H1, maintainer,
2026-12-24).

## Design (confirmed by the maintainer, 2026-12-24)

* **One function per database (ADR-52):** the statement generator already quotes its names through
  `PostgresqlDialect.quote`; the workspace provisioner (`PostgresqlDatabaseAdministrator`) still joins the names of
  its roles, schemas, and grants into `CREATE ROLE`, `CREATE SCHEMA`, `ALTER ROLE`, `GRANT`, and `REVOKE` unquoted.
  Both use the dialect's function: an identifier in double quotes with every double quote doubled, a literal in single
  quotes with every single quote doubled, or a bound parameter where the statement takes one.
* **Configured role names stay plain (Q1, maintainer, 2026-12-24):** the token group must match a line of the
  database's access configuration, so a configured role name (the token group, the gateway's apply login) is a plain
  lowercase name, refused otherwise at start with an error code naming the setting (ADR-15; today the token group's
  check throws a bare `IllegalArgumentException`); the names are quoted anyway, as a second defence.
* **The apply login (Q2):** `database.applyLogin` is checked nowhere today and is joined into five `GRANT` statements
  run as the database administrator; it gets the same check and the quoting.
* **No literal joined into a query (Q3):** the membership check binds the token group as a parameter, as the other
  queries of the provisioner do.
* **Where the function lives (Q4):** the provisioner is PostgreSQL's, so `semantic-graph-workspaces` depends on
  `semantic-graph-sql-postgresql` and uses its dialect; no copy of the function.
* **A source check (Q5):** a test reads the main sources of every module and fails on a statement built by joining a
  variable into SQL outside the allowed builders (the dialect, and the translators that quote through it), naming the
  file and line.
* **Security:** closes an injection through a configured name; no new input.

## Dependencies

* none

## Acceptance Criteria

* A configured token group or apply login that is not a plain lowercase name (such as `x; DROP SCHEMA ws_ada CASCADE`
  or a name with a double quote) is refused at start with an error code naming the setting, and no statement runs.
* Every name the provisioner writes is quoted by the dialect, and the membership check binds its values: proven by
  unit tests of the statements and by provisioning a workspace against PostgreSQL through the gateway.
* The dialect quotes a name with a double quote and upper-case letters so that PostgreSQL creates exactly that name.
* The source check fails on a concatenated statement outside the allowed builders, naming its file and line, and passes
  on the main sources.

## Tasks

- [x] Route every name of the provisioner and the statement generator through the dialect; add the source check.
- [x] Promote ADR-52 to draft with its evidence.
- [x] Run `./mvnw verify`; record the acceptance evidence.

## Implementation Notes

* **The source check found one more place:** the demo application joined its schema and table names into two
  statements unquoted (`Bank`); they are quoted now. The test kits (`semantic-graph-test`,
  `semantic-graph-test-gateway`) stay outside the rule: they build fixtures from constants and generated values.
* **The builders the check trusts** (the statement, schema, query, and graph translators, and the dialect) take every
  name from the model and quote it through the dialect; their own unit tests cover the quoting.
* **The check reads code, not comments:** comments are removed first, literals blanked, and only the operands joined
  into a statement's literal are checked; a name passes only through `q`, `quote`, `literal`, or `qualified`.
* **The quoting changes nothing for the names in use:** every workspace's schema and role, the token group, and the
  apply login are plain lowercase names, which PostgreSQL reads the same quoted or not.

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| A configured token group or apply login that is not a plain lowercase name is refused at start with an error code naming the setting, and no statement runs. | `PostgresqlDatabaseAdministratorTest.refusesAConfiguredRoleNameThatIsNotPlainBeforeAnyStatement` (an injection, upper case, a double quote, a leading digit, empty; no connection taken), `refusesAMissingRoleName`. | Verified |
| Every name the provisioner writes is quoted by the dialect, and the membership check binds its values, proven by unit tests and by provisioning against PostgreSQL through the gateway. | `quotesEveryNameItWritesAndBindsEveryValue` (every statement exactly); the workspace-provisioner scenarios of `WorkspacesCucumberIT` provision through the gateway with the quoted statements. | Verified |
| The dialect quotes a name with a double quote and upper-case letters so that PostgreSQL creates exactly that name. | `QuotedNamesThroughTheGatewayIT.aQuotedNameIsCreatedExactlyAsWritten`. | Verified |
| The source check fails on a concatenated statement outside the allowed builders, naming its file and line, and passes on the main sources. | `SqlStatementsArchitectureTest` (the rule on every module's main sources; its own example of a joined and a quoted name). | Verified |

## Trace Targets

* dsn~every-name-in-generated-sql-quoted-by-the-dialect~1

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
