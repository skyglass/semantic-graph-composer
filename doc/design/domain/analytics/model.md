# Analytics Model

Analytics keeps the facts: every change of an aggregate records its domain events through SQL Gateway Composer, whose transaction log in S3-compatible storage, ordered by Raft, is the log of an analytical PostgreSQL database. The analytical database is rebuilt from event-sourcing checkpoints and the events after them, and answers the current state and the state as of any past time.

The terms are defined in the [glossary](../glossary.md); the requirements are listed in the [feature](feature.md).

## Code Mapping

| Domain element | Java | Module | Status |
|---|---|---|---|
| Event table | none yet | planned | PLANNED |
| Checkpoint | none yet | planned | PLANNED |
| History table | none yet | planned | PLANNED |
