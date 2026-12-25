# Constraints

The constraints are the root items of the trace: they cover nothing, and each needs the decisions that answer it
(`dsn`, in [Architecture Decisions](architecture_decisions.md)).

#### A Java library for client applications
`constr~java-library-for-client-applications~1`

Semantic Graph Composer is a set of Maven jars that a client application adds to its own build and runtime, the way it
adds Hibernate or Spring Data: no server, no process, and no network endpoint of its own. It is built with JDK 25 and
runs on Java 21 and later, beside Hibernate 7 and Spring Boot 4. It sends no telemetry and opens no connection other
than the application's own data source.

Status: proposed

Needs: dsn

#### No secret in the repository, the CI configuration, or the agent's context
`constr~no-secrets-in-the-repository-ci-or-agent-context~1`

No password, token, key, or certificate private key is ever in a file git tracks, in GitHub (code, issues, Actions
secrets, or logs), in a command line, or in anything an AI agent reads or prints. They live only in a secret store and
in the memory of the processes that need them; people enter them, and code, CI, and agents handle only their names.

Status: proposed

Needs: dsn

#### Every workspace is isolated to its account
`constr~every-workspace-isolated-to-its-account~1`

In the workspace studio, an account's application, schema, builds, agent runs, specification, logs, and address are
reachable only by that account's members and by nothing of another account, even when a user's code or an agent run
is hostile. Users' code is untrusted.

Status: proposed

Needs: dsn

#### SQL Gateway Composer is the database
`constr~sql-gateway-composer-as-the-database~1`

Every statement the library generates reaches the database through SQL Gateway Composer, the reference project, with
its JDBC driver `sgc-jdbc` (`jdbc:sgc:`) or with the database's own driver pointed at the gateway. The gateway makes
the database replicable and replayable: it buffers asynchronous transactions, orders them with Raft across its
instances, keeps them in its transaction log in S3-compatible storage, and replicates them to any database. The library
never duplicates what it does, and bypasses it only on the second connection a client chooses by its JDBC URL, the
database's own driver straight to the database, which writes every aggregate synchronously (ADR-53).

Status: proposed

Needs: dsn

#### One semantic model for every store
`constr~one-semantic-model-for-every-store~1`

The semantic model compiled from the annotations is the one source of the ontology, the relational schema, the
property graph, and every generated statement. No store has a schema or a query that the model does not explain.

Status: proposed

Needs: dsn

#### An ORM-neutral core
`constr~orm-neutral-core~1`

The annotations, the semantic model, the processor, and the translators depend on no object-relational mapper. A
framework (Spring Boot first) is an adapter in a module of its own, and so is an ORM; the product persists aggregates
with its own repository, and Hibernate is an experiment outside the product in this phase (maintainer, 2026-12-17).

Status: proposed

Needs: dsn

#### Spec-driven development
`constr~spec-driven-development~1`

The specification is the source of truth: backlog acceptance criteria become Gherkin scenarios of requirements, the
domain model is derived from them, Cucumber proves every implemented scenario, and OpenFastTrace traces every
requirement, constraint, decision, and scenario to the code and the tests that prove it.

Status: proposed

Needs: dsn
