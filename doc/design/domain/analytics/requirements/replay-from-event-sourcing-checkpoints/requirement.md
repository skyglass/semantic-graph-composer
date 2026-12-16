# Replay from Event-Sourcing Checkpoints

`req~replay-from-event-sourcing-checkpoints~1`

The analytical database must be rebuilt from a checkpoint of the current state and the domain events after it, replayed from the gateway's transaction log, so that a new or corrected database reaches the current state without replaying the whole history.

Status: proposed

Covers:
- `feat~analytics~1`

Needs: scn
