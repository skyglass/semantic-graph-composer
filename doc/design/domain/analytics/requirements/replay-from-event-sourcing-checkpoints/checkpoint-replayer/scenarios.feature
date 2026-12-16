@pending
Feature: checkpoint-replayer
  The analytical database must be rebuilt from a checkpoint of the current state and the domain events after it, replayed from the gateway's transaction log, so that a new or corrected database reaches the current state without replaying the whole history.

  @id:scn~analytics.checkpoint-replayer-rebuilds-the-state-from-a-checkpoint-and-the-events-after-it~1
  # Covers: req~replay-from-event-sourcing-checkpoints~1
  Scenario: Rebuild the state from a checkpoint and the events after it
    Given a checkpoint of the analytical state at log position 1000
    And 20 domain events after it in the transaction log
    When the operator replays into a new analytical database
    Then the new database holds the same current state as the reference
