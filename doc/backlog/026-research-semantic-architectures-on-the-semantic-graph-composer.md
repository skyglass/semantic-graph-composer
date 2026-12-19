# Research Semantic Architectures on the Semantic Graph Composer

**Milestone:** OS-5

**Kind:** research (maintainer, 2026-12-19). The result is a report, proposed ADRs, and proposed demo issues for the
maintainer to confirm, not product code.

## Goal

Find out how the semantic graph composer serves the common applications of semantic knowledge graphs, each as a
semantic architecture with a demo project of its own (maintainer, 2026-12-19): Data Fabric, Data Mesh, data-driven
(data-centric) architecture, recommendation systems, data lakes and lakehouses, data virtualization, data catalogs,
and retrieval-augmented generation. Language models change both the interface (natural language) and the modelling of
meaning (vectors beside the explicit knowledge of the graph), so every architecture is weighed with them in mind.

## Research questions

1. **Capabilities.** Which capabilities of the library each architecture needs (semantic model, relational schema,
   property graph, declared queries, analytical database, provenance, governance, the gateway's transaction log), which
   exist, which are planned, and which are missing; a table of architectures against capabilities.
2. **Vectors beside the graph (maintainer, 2026-12-19).** Whether embeddings live beside the graph in the same
   PostgreSQL, for example with pgvector, written through the gateway like any column, and how a question combines
   vector similarity with graph paths and declared queries; what the gateway's buffered asynchronous writes and replay
   mean for embeddings that a model computes.
3. **Order of the demos.** Which demo comes first, by value to a persona and by the backlog issues it needs, so every
   demo is dependency-closed.

## Slices

* `research-semantic-data-fabric-on-the-semantic-graph-composer`
* `research-a-semantic-data-mesh-on-the-semantic-graph-composer`
* `research-a-data-centric-architecture-on-the-semantic-graph-composer`
* `research-semantic-recommendations-on-the-semantic-graph-composer`
* `research-a-semantic-lakehouse-on-the-semantic-graph-composer`
* `research-semantic-data-virtualization-on-the-semantic-graph-composer`
* `research-semantic-data-catalogs-on-the-semantic-graph-composer`
* `research-graph-retrieval-augmented-generation-on-the-semantic-graph-composer`

## Deliverables

* A report `doc/research/semantic-architectures.md`: the capability table, the vector question, and one section per
  slice, marking what is measured, cited, and assumed.
* Proposed ADRs (for example on vectors beside the graph) and the proposed demo issues of the slices, for the
  maintainer to confirm.

## Design notes

* **AWS (maintainer's rule):** no agent runs anything on AWS, and no agent locates, reads, or uses AWS credentials or
  their configuration; the maintainer runs every step on AWS.

## Dependencies

* `research-a-linked-data-knowledge-graph-as-training-data-for-hosted-language-models`
* `declare-semantic-graph-queries-on-the-librarys-own-repositories`

## Acceptance Criteria

* The report answers the three research questions and holds a section for every slice.
* The maintainer has decided on the proposed ADRs and demo issues.

## Tasks

- [ ] Write the capability table and the vector question.
- [ ] Collect the sections of the slices; propose the order of the demos.
- [ ] Propose the ADRs and demo issues; apply what the maintainer confirms.

## Trace Targets

* none until the maintainer confirms the proposed ADRs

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
