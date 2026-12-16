# Analytics

`feat~analytics~1`

Analytics keeps the facts: every change of an aggregate records its domain events through SQL Gateway Composer, whose transaction log in S3-compatible storage, ordered by Raft, is the log of an analytical PostgreSQL database. The analytical database is rebuilt from event-sourcing checkpoints and the events after them, and answers the current state and the state as of any past time.

Status: proposed

Covers:
- `feat~semantic-graph-composer~1`

Needs: req

## Requirements

| Requirement | Scenarios (use case) |
|-------------|----------------------|
| [`req~record-the-domain-events-of-every-aggregate~1`](requirements/record-the-domain-events-of-every-aggregate/requirement.md) Record the Domain Events of Every Aggregate | [domain-event-recorder](requirements/record-the-domain-events-of-every-aggregate/domain-event-recorder/scenarios.feature) |
| [`req~replay-from-event-sourcing-checkpoints~1`](requirements/replay-from-event-sourcing-checkpoints/requirement.md) Replay from Event-Sourcing Checkpoints | [checkpoint-replayer](requirements/replay-from-event-sourcing-checkpoints/checkpoint-replayer/scenarios.feature) |
| [`req~query-current-state-and-history-in-the-analytical-database~1`](requirements/query-current-state-and-history-in-the-analytical-database/requirement.md) Query Current State and History in the Analytical Database | [analytical-state-reader](requirements/query-current-state-and-history-in-the-analytical-database/analytical-state-reader/scenarios.feature) |

Model: [model](model.md).
