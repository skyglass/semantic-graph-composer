# AGENTS.md

The project's workflows are skills in `.claude/skills/<name>/SKILL.md`. Read `PLAN.md` for the milestone and the next
issue before planning.

## What the product is

Semantic Graph Composer is a Java library for client applications of SQL Gateway Composer
(https://github.com/skyglass/sql-gateway-composer), its official reference project. It merges semantic knowledge
graph theory, based on ontology models, with the domain-driven composer's ideas:

* **A formal, logical blueprint.** The annotated domain-driven design classes of an application compile into one
  semantic model (concepts, relationships, rules) and its OWL ontology. The model is the one source of every schema
  and statement (`constr~one-semantic-model-for-every-store~1`, ADR-3, ADR-4).
* **SQL and graph.** The model translates into a relational schema; the graph is a view of its tables, asked as a
  semantic query or in a read-only subset of openCypher and answered by each database plugin's SQL (ADR-5, ADR-8,
  ADR-57).
* **Query standards that evolve.** One semantic model, queried in the standard a client configures (SPARQL,
  openCypher, ISO GQL, SQL/PGQ) or a combination of them, each a pluggable translation through the one semantic query,
  added or retired as the converging standards of semantic and property graphs change (maintainer, 2026-12-20;
  `research-sparql-and-cypher-as-query-languages-of-the-semantic-graph`).
* **Through the gateway.** Every statement goes through SQL Gateway Composer, which makes the database replicable and
  replayable: buffered asynchronous transactions, Raft, S3-compatible storage as the transaction log of an analytical
  database with event-sourcing checkpoints and current state (`constr~sql-gateway-composer-as-the-database~1`,
  ADR-9, ADR-16, ADR-19). The gateway is the recommended connection; the database's own driver is the second one,
  chosen by the JDBC URL alone, on which every aggregate is written synchronously (ADR-53).
* **An ORM, not a server.** It is distributed like Hibernate: jars that generate their own SQL per database
  (ADR-33), with Spring Boot support and its own aggregate repository on its own annotations, on `sgc-jdbc`
  (`constr~java-library-for-client-applications~1`, `constr~orm-neutral-core~1`). Hibernate is used only in tests and
  experiments in this phase (`semantic-graph-hibernate`, maintainer, 2026-12-17).
* **Knowing, deciding, and acting kept apart.** A language model may interpret a request and propose a query or a
  command, but it never holds the authority to act: the ontology defines what things mean, the database behind the
  gateway holds the authoritative facts, the semantic model's rules, the permissions its annotations give the caller's roles, and
  then the caller's database rights decide whether a proposal may run, and the repositories run it through the gateway and report its outcome (ADR-55, maintainer,
  2026-12-25; `ask-the-semantic-graph-in-natural-language`,
  `let-a-language-model-propose-a-command-the-library-checks-and-runs`).
* **Spec-driven.** Backlog acceptance criteria become Gherkin scenarios; the domain model is derived from them;
  Cucumber proves them; OpenFastTrace traces everything (`constr~spec-driven-development~1`).

## The reference project

SQL Gateway Composer is the official reference project and may be named in code, documents, and commits. Its local
checkout is `../domain-driven-composer` (the `sgc-*` modules); its GitHub repository is `skyglass/sql-gateway-composer`.
Answer design questions about the gateway, its JDBC driver, its markers, and its transaction log from its code and
documents before asking the maintainer (`follow-the-reference-project`). Never change the reference project from here;
propose what it needs (for example a graph provider) as a note in `doc/design/open_issues.md`.

## The book

The maintainer sends a book chapter by chapter. Each chapter goes through `read-this-chapter`: a Socratic review
against the requirements, the domain model, and the backlog, with proposals that wait for the maintainer's
confirmation. Record every reviewed chapter in `doc/reference-material/README.md`. Ideas and backlog issues are drawn
from the book; quote it only as much as a review needs.

## Asking and acting

* Ask before any decision of your own: renaming, restructuring, keeping or removing more than the request says. Apply
  explicit requests exactly as given.
* Never start subagents without the maintainer's explicit yes.
* Commit, push, open pull requests, or merge only when asked. Chain commit and push with `&&`.
* No secrets in the repository or on a command line; no telemetry; no personal data in external requests.

## Delivering a request

A request in the maintainer's own words goes through `deliver-a-request`: backlog changes
(`turn-a-request-into-backlog-changes`), scenarios and model (`specify-the-backlog-changes`), code
(`implement-the-specified-changes`), the Flyway migration (`generate-the-schema-migration`), and the rollout through
every gateway instance (`roll-out-a-new-version-through-the-gateway`). Its paths and commands are in
`doc/delivery_profile.md` (`set-up-the-delivery-pipeline`). Removals are deprecated first and removed in a later
version; every version rolls out without a pause; the client's Spring Boot Flyway runs the scripts.

## Spec-Driven Development

* The sources of truth are `doc/system_requirements.md`, `doc/design_index.md` with the chapters it references, the
  domain model of each bounded context (`doc/design/domain/<context>/`), and the backlog (`doc/backlog/`).
* Implement every issue in this order (`implement-issue`):
  1. the acceptance scenarios, from the issue's acceptance criteria (`derive-scenarios-from-acceptance-criteria`);
  2. the domain model, from the scenarios (`derive-the-semantic-model-from-scenarios`);
  3. the Cucumber glue, red first;
  4. the annotated model and the code, green (`annotate-the-semantic-model`).
* Keep OpenFastTrace IDs stable unless their meaning changes. Put trace tags (`[impl -> dsn~...]`,
  `[utest -> dsn~...]`, `[at -> scn~...]`) next to the smallest relevant method or test; never tag a `req~`.
* A requirement (`req~`) covers its feature and needs `scn`. A constraint (`constr~`) covers nothing and needs
  `dsn`. A decision (`dsn~`) covers the constraint it answers; a draft decision needs `impl` and `utest`.
  Behavior a client application sees is a requirement with scenarios, never only an ADR.
* Every general decision gets an ADR in `doc/design/architecture_decisions.md` with a stable number, starting
  `Status: proposed`; the issue that enforces it promotes it to `draft` with its evidence.
* Build every error message with `ErrorMessage`: `E-SGR-<module>-<n>`, what happened, and a mitigation (ADR-15).
* Name everything with the `naming` skill: concepts in the words of the domain experts.

## Checks

* `./mvnw verify` builds every module, runs the unit and Cucumber tests, and the OpenFastTrace trace; it must pass
  before a commit. A documentation-only change runs at least `./mvnw -q verify -DskipTests -pl .` (the trace).
* Scenarios tagged `@pending` are specified but not implemented; they do not run.
