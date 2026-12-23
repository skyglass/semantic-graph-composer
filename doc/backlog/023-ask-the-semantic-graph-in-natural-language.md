# Ask the Semantic Graph in Natural Language

**Milestone:** OS-5

## Goal

Let a person ask a question in their own words, such as "which customers bought espresso machines last month?", and
get the answer from the application's data, with the semantic query it ran, so the answer can be checked: a language
model translates the question into a `SemanticQuery` in the words of the ontology, never into raw SQL (maintainer,
2026-12-16).

## Design (proposed, to be confirmed with the maintainer)

* **The model proposes, the library decides:** the language model receives the question and the ontology's vocabulary
  (concepts, attributes, relationships, labels, synonyms from `describe-concepts-with-synonyms-in-several-languages`)
  and returns a `SemanticQuery` as JSON, constrained by a JSON schema generated from the semantic model (tool use or
  structured output). The library validates it against the model, translates it with its own translators, and runs it.
  An unknown concept or attribute is refused with an `E-SGR` error and the closest names.
* **Read only:** questions run with a database role that may only read, through the gateway; a question that would
  write is impossible, because `SemanticQuery` has no writes.
* **Shown, not hidden:** the answer shows the semantic query in the domain's words, its SQL or Cypher, and the rows; the
  person can edit the query and run it again.
* **Provider-neutral port:** `QuestionTranslator` with adapters for a hosted model (the latest Claude models, through
  the Anthropic API) and a local model; the choice and key belong to the deployment's secret store.
* **Privacy:** by default only the vocabulary and the question leave the application, never rows; sending sample values
  for better answers is an explicit setting per workspace.
* **Quality:** an evaluation set of questions with their expected semantic queries, per demo, run on every change of
  the prompt or the model; the share of exact matches is reported.
* **Each question a trace (review of a hosted data platform's coding agent, maintainer, 2026-12-22):** every question is an OpenTelemetry trace with spans for the model call, the
  validation, and the statement it ran, with token counts and the asking person's workspace, kept in the deployment's
  own database and queryable with SQL; nothing leaves the deployment (no telemetry).
* **The evaluation set without a person (review of a hosted data platform's coding agent, maintainer, 2026-12-22):** it runs headless in the scoped check, with no tool but the translator,
  and reports only success or failure against its threshold.
* **Where:** a library module `semantic-graph-ask` and a panel in the studio (`view-and-edit-the-canonical-specification`).
* **Security:** a prompt injection in the question can only produce a `SemanticQuery`, which the model validates and
  which cannot write or leave the role's rights; keys never in the repository or on a command line.

## Dependencies

* `describe-concepts-with-synonyms-in-several-languages`
* `query-the-semantic-graph-from-spring-data-repositories`
* `view-and-edit-the-canonical-specification`

## Demo Slice (the driving example)

In Ask Why, a person asks "why was order 42 rejected?" and sees the semantic query, the rule and its version, and the
rows that answer it.

## Acceptance Criteria

* A question in the demo's words returns the expected rows and shows its semantic query and its SQL or Cypher.
* A question naming nothing in the ontology is refused with an `E-SGR` error and the closest concept names.
* No row leaves the application unless the workspace allows sample values.
* The evaluation set reports its exact-match share for every change of prompt or model.
* The evaluation set runs headless in the scoped check and fails the build below its exact-match threshold (review of a hosted data platform's coding agent, maintainer, 2026-12-22).
* Every question can be found with SQL as a trace with its spans and token counts (review of a hosted data platform's coding agent, maintainer, 2026-12-22).
* No question can write, or read beyond the role's rights.
* A proposed query step that follows a relationship from the wrong end (Account owns Customer for Customer owns
  Account) is refused, naming the relationship's direction or its inverse, never answered empty (maintainer, 2026-12-18).
* A question whose nearest facts are below the similarity threshold gets the fixed answer that the graph cannot answer it, never a guess. (maintainer, 2026-12-22)

## Tasks

- [ ] JSON schema of `SemanticQuery` generated from the semantic model; validation with errors.
- [ ] The port, the hosted and local adapters, the evaluation set.
- [ ] The studio panel.

## Trace Targets

* dsn~one-semantic-query-two-translations~1
* a new requirement for natural-language questions, added by this issue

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
