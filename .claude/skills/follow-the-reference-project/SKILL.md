---
name: follow-the-reference-project
description: Consult SQL Gateway Composer, the official reference project, before designing anything that touches the gateway, its JDBC driver, its markers, asynchronous writes, Raft, the transaction log, replication, or replay. Use at the start of every planning step that touches storage, and when the user mentions the gateway or the reference project.
---

# Follow the Reference Project

SQL Gateway Composer is the official reference project; it may be named anywhere. Local checkout:
`../domain-driven-composer` (modules `sgc-*`; the `ddc-*` folders are left over from a rename). GitHub:
`skyglass/sql-gateway-composer`.

## Steps

1. Read its `README.md`, `AGENTS.md`, `PLAN.md`, and the parts of `doc/user-guide/` and `doc/design/` that the question
   touches; for markers and protocols read the code (for example `WriteModeMarker` for `/* sgc: async */`, `sgc-jdbc`
   for URLs and options).
2. Answer the design question from what it implements; ask the maintainer only what it does not answer.
3. Never change the reference project from here. What it lacks (a graph provider, a statement it refuses) becomes a
   note under "Notes for SQL Gateway Composer" in `doc/design/open_issues.md`.
4. Update the date of `PLAN.md`'s line "Synchronized with the reference project on <date>" and the version of
   `sql-gateway-composer.version` in `parent/pom.xml` when its driver changes.
