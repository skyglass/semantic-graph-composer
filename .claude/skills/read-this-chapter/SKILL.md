---
name: read-this-chapter
description: Analyze a supplied book chapter or other substantial reference material with a Socratic review against the current OpenFastTrace evidence, domain model, and unresolved backlog; propose improvements and wait for the user's confirmation before applying them.
---

> **Adopted from SQL Gateway Composer** (`../domain-driven-composer/.claude/skills/read-this-chapter/SKILL.md`, the official reference
> project). Where this skill cites an ADR by number, a script under `scripts/`, an architecture test, a module, or a
> document this project does not have yet, it means the reference project's; this project's own decisions are its
> `dsn~` items in `doc/design/architecture_decisions.md`. The mapping is in `doc/developer_guide.md` ("Skills
> adopted from the reference project"). Ask the maintainer before acting on a rule that has no counterpart here.

# Read This Chapter

Use this workflow when the user says "read this chapter", supplies a chapter
or substantial reference material, and asks for analysis or suggestions. It
is a focused form of `review-reference-material`: do not merely summarize
the source.

## Analyze

Read every relevant claim in the supplied material. Compare it with the
current repository evidence:

* OpenFastTrace requirements, constraints, and design decisions in
  `doc/system_requirements.md`, `doc/design/constraints.md`,
  `doc/design_index.md`, and the design chapters it references; inspect the
  existing implementation and test trace tags where they are evidence for a
  claimed behavior.
* The complete domain model: `doc/design/domain/README.md`, context map,
  shared kernel, global glossary, every bounded context's model, glossary,
  entity relationship model, use cases, and Gherkin specifications.
* The domain model against the Java code: the Code Mapping tables and the
  `sync-domain-model` skill. A suggestion that changes a domain concept also
  names the Java types and mapping rows it changes.
* Unresolved work only: `doc/backlog/`, `PLAN.md`, and
  `doc/design/open_issues.md`. Use resolved changesets and
  `doc/design/resolved_issues.md` only to understand decisions already made;
  do not reopen them without a concrete contradiction.

Review every name the material touches with the `naming` skill (ADR-23),
in the API, the domain model, the specifications, the trace items, and the
code. Conduct a Socratic review of every affected concept. Challenge its purpose,
assumptions, ownership, vocabulary, lifecycle, invariants, failure and
recovery paths, security, observability, ordering/concurrency, and
dependencies. Check that each proposed backlog slice is dependency-closed
and does not rely on later unresolved work.

## Report and confirmation gate

Report:

1. What is already covered, with the applicable trace IDs and unresolved
   backlog slugs.
2. Real gaps or inconsistencies in a table. Give each a short ID, source
   idea, concrete scenario, affected trace/domain/backlog artifacts, and a
   specific proposed change.
3. Useful suggestions that are not strict gaps, with benefit and cost.
4. Ideas not pursued and why.

For every proposed change, say whether it is a general decision; if so,
name the ADR or constraint (new or existing, with its trace ID) that will
record it, and the evidence that will enforce it (ArchUnit, a build check,
or tests), as "Traceable decisions" in `AGENTS.md` requires.

Do not edit the backlog, requirements, design, or resolved-issues record in
this workflow's analysis step. Ask the user to confirm the identified items
before applying any suggestion. After confirmation, follow
`review-reference-material`'s Apply section and the backlog numbering and
dependency-closure rules in `manage-issues`.


## In this project

This project's own version of the rules above, kept from before the skill was adopted; where they differ, this section wins for semantic graph composer work (AGENTS.md).

The maintainer sends the book chapter by chapter; the ideas and the backlog of the product are drawn from it. Do not
merely summarize the chapter.

### Analyze

Read every relevant claim of the chapter and compare it with the repository:

* the requirements, constraints, and decisions: `doc/system_requirements.md`, `doc/design/constraints.md`,
  `doc/design/architecture_decisions.md`, and the chapters of `doc/design_index.md`, and the trace tags in the code
  where they are evidence;
* the domain model: `doc/design/domain/README.md`, the glossary, every context's `feature.md`, `model.md` (Code
  Mapping), requirements, and Gherkin scenarios;
* the unresolved work: `doc/backlog/`, `PLAN.md`, `doc/design/open_issues.md`; resolved changesets only to understand
  decisions already made;
* SQL Gateway Composer, the reference project (`follow-the-reference-project`), for anything that touches storage,
  replication, transactions, or the transaction log.

Ask, for every concept the chapter touches: its purpose, its place in the ontology (concept, relationship, attribute,
rule, taxonomy), its kind in domain-driven design, its ownership and lifecycle, its invariants, how it is stored in SQL
and in the graph, how it is queried, how it evolves, and how it is validated. Name everything with `naming`. Check that
each proposed backlog slice is dependency-closed.

### Report

1. What is already covered, with trace IDs and backlog slugs.
2. The real gaps, in a table: ID (`GC1`, ...), the chapter's idea (with its section), a concrete scenario, the affected
   requirements, scenarios, glossary terms, model elements, and backlog issues, and the proposed change.
3. Useful suggestions that are not gaps, with benefit and cost.
4. Ideas not pursued, and why.

For every proposed change say whether it is a general decision, and name the ADR or constraint that will record it and
the evidence (test, build check) that will enforce it.

### Confirmation gate

Change nothing in the analysis step. Ask the maintainer to confirm the items. After confirmation, apply them with
`review-reference-material` ("Apply") and `manage-issues`, and add the chapter's row to
`doc/reference-material/README.md` with what it changed.

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.
