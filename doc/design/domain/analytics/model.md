# Analytics Model

Analytics keeps the facts: every change of an aggregate records its domain events through SQL Gateway Composer, whose transaction log in S3-compatible storage, ordered by Raft, is the log of an analytical PostgreSQL database. The analytical database is rebuilt from event-sourcing checkpoints and the events after them, and answers the current state and the state as of any past time.

The terms are defined in the [glossary](../glossary.md); the requirements are listed in the [feature](feature.md).

## Recording domain events (`record-the-domain-events-of-every-aggregate`)

Derived from the scenarios of `domain-event-recorder`, in Money Trail's words (`MoneyTransferred` of a Transfer,
`AccountClosed` of an Account):

* **Event table, one per aggregate with events** (`<aggregate>_event`), append-only, generated from the semantic
  model's events (`EventType`) by the SQL module of the database (ADR-33). An **event row** holds:

  | Column | Datatype | From |
  |---|---|---|
  | the aggregate's identity | the identity's datatype | the saved aggregate |
  | `aggregate_version` | BIGINT | the version the change writes (ADR-35) |
  | `sequence` | INTEGER | the event's place in the change, from 1 |
  | `event_type` | TEXT | the event's name in the semantic model |
  | `event_version` | INTEGER | `@DomainEvent(version)` |
  | `recorded_at` | TIMESTAMP | the recording time: the client's, never the gateway's apply time (G4) |
  | `recorded_by` | TEXT | the client's login, written by the library, since the gateway applies with its own (G3) |
  | `payload` | JSON | the event's fields |

  Its primary key is the aggregate's identity, `aggregate_version`, and `sequence`, so a second row of the same event
  refuses its whole transaction (G2); the version guard refuses a stale change with its events (G1, ADR-36).
* **Events registered on the aggregate:** the aggregate registers the events of a change; its repository's save writes
  the state rows and the event rows in one transaction, under the transaction's idempotency key, and clears them. No
  method writes an event without its change (G9).
* **Closing event:** deleting an aggregate advances its version first (GH-25) and records the registered closing event
  at that version (`AccountClosed` of an Account, G6).
* **Provenance:** every event row is a `prov:Activity` associated with `recorded_by` that generated the aggregate's
  new version; `separate-schema-instances-and-provenance-into-named-graphs` puts it in a named graph.

## Decisions (maintainer, 2026-12-18)

* **Registering events:** the generated `<Concept>Base` offers `registerEvent(event)`; the repository's save writes the
  registered events with the change and clears them. Not the Spring Data convention: the library's repository is no
  Spring Data repository, and one method keeps "no event without its change" checkable by an architecture test.
* **Recording time:** a time field of the event, set by the client once per business operation (`bookedAt`,
  `closedAt`), so a resend repeats it; never the library's clock at the send. How the field is marked is decided with
  the code.
* **Provenance in this issue:** proven by the `recorded_by` column; the `prov:Activity` triples come with
  `separate-schema-instances-and-provenance-into-named-graphs`.

## Code Mapping

| Domain element | Java | Module | Status |
|---|---|---|---|
| Event table | `RelationalSchemaTranslator`, `Names.eventTable` | semantic-graph-sql-postgresql, semantic-graph-model | IMPLEMENTED |
| Event row | `AggregateStatements.recordEvent` | semantic-graph-sql-spi | IMPLEMENTED |
| Events registered on the aggregate | `@RegisteredEvents`, `SemanticGraphRepository` | semantic-graph-spring, semantic-graph-annotations | IMPLEMENTED |
| Recording time | `@RecordedAt` | semantic-graph-annotations | IMPLEMENTED |
| Closing event | `SemanticGraphRepository.delete` | semantic-graph-spring | IMPLEMENTED |
| Schema generation | `SqlDatabase.SCHEMA_GENERATION`, `ModelReleases.ReleasedModel` | semantic-graph-sql-spi, semantic-graph-maven-plugin | IMPLEMENTED |
| Checkpoint | none yet | planned | PLANNED |
| History table | none yet | planned | PLANNED |
