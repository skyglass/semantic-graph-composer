# Quote Every Name the Library Writes into Its SQL

**Milestone:** OS-2

## Goal

Every identifier and literal the library writes into a statement goes through one quoting function of its database
module, so a name with a quote or of mixed case never breaks a statement or changes its meaning (H1, maintainer,
2026-12-24).

## Design (confirmed by the maintainer, 2026-12-24)

* **One function per database (ADR-52):** the statement generator already quotes its names through
  `PostgresqlDialect.quote`; the workspace provisioner (`PostgresqlDatabaseAdministrator`) still joins the names of
  its roles, schemas, and grants into `CREATE ROLE`, `CREATE SCHEMA`, and `GRANT` unquoted, among them the
  configured token group. Both use the dialect's function: an identifier in double quotes with every double quote
  doubled, a literal in single quotes with every single quote doubled, or a bound parameter where the statement takes
  one.
* **How a configured name is read:** as the database reads it: a plain name folded to the database's case (lower case
  in PostgreSQL), a quoted name kept as written, the same in every store and migration.
* **A source check:** a test reads the main sources and fails on a statement built by joining a variable into SQL
  outside the allowed builders, naming the file and line.
* **Security:** closes an injection through a configured name; no new input.

## Dependencies

* none

## Acceptance Criteria

* A configured token group, schema, and role whose names contain a double quote and upper-case letters are created,
  granted, and dropped correctly against PostgreSQL through the gateway.
* A plain configured name and the same name in lower case reach the same role; a quoted mixed-case name keeps its case.
* The source check fails on a concatenated statement outside the allowed builders, naming its file and line, and passes
  on the main sources.

## Tasks

- [ ] Route every name of the provisioner and the statement generator through the dialect; add the source check.
- [ ] Promote ADR-52 to draft with its evidence.
- [ ] Run `./mvnw verify`; record the acceptance evidence.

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
