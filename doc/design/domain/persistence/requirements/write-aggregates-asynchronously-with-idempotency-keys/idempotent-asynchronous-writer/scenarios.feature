@pending
Feature: idempotent-asynchronous-writer
  An asynchronous write of an aggregate must carry an idempotency key derived from the aggregate's identity and version, so that a write the client application resends after a lost answer takes effect once.

  @id:scn~persistence.idempotent-asynchronous-writer-takes-a-resent-write-once~1
  # Covers: req~write-aggregates-asynchronously-with-idempotency-keys~1
  Scenario: Take a resent asynchronous write once
    Given the order "o-1" at version 3 has asynchronous writes
    When the client application sends its change twice after a lost answer
    Then the gateway receives both with the same idempotency key
    And the order "o-1" changes once
