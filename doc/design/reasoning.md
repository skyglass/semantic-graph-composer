# Reasoning in the Semantic Graph Composer

A reasoner takes what was stated and does two things: it infers what follows, and it refuses statements that
contradict each other, naming them. This page shows what plays each part here.

| In a semantic knowledge graph | At design time: the specification | At run time: the running system |
|---|---|---|
| Axioms of the model | `model.md` concepts, relationships, and rules; processes; the schema's constraints | the loaded model version, processes, and rules |
| Facts of the data | the examples in the scenarios' `Given` steps | rows, running process instances |
| Reasoner | the build: scenarios to model to annotations to schema, the processor, the native-query check, the trace, Cucumber (ADR-41) | the translator: OWL 2 RL rules as recursive SQL and Cypher paths (ADR-22); a process engine choosing the next step; the database's constraints and version guard, which only refuse |
| Inferences | the domain model, inferred from the scenarios; code and schema are inferences written out ahead of time | inverses, transitive links, implied concepts, derived relationships (`derive-relationships-by-rules`), a process's next step |
| Consistency check | a contradictory specification fails the build | a refused transaction, such as a stale save at apply (`E-SGR-SPR-7`) |
| Explanation | the trace: column, model row, scenario, criterion | fact tracing: inferred fact, rule, facts (`demonstrate-fact-tracing-with-a-tamper-evident-ledger`) |
| Out of sync | the specification changed, nothing generated yet | the deployed version is behind; demo 5's live apply synchronizes it |

Two choices follow:

* **Closed world.** The published ontology is OWL, open-world: a missing fact is unknown. Every store, test, and shape
  here is closed-world: a missing fact is false. The ontology says so.
* **Computed when asked.** Inferences over data are computed by the queries when asked (ADR-22), never stored ahead of
  time, so they cannot go stale. Code and schema are the exception: they are written out ahead of time, and every model
  change writes them again through a migration.

Logic is brittle: one contradiction stops reasoning. So the build checks after every change and names the first
contradiction (ADR-41), and data is validated before it enters the graph (shapes, intake).
