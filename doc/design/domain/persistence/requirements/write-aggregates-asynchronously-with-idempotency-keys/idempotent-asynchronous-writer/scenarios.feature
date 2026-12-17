Feature: idempotent-asynchronous-writer
  An asynchronous write of an aggregate must carry an idempotency key derived from the aggregate's identity and the version it writes, so that a write the client application resends after a lost answer takes effect once: every save writes the version it loaded plus one, and the transaction that saves it is sent with the key `<Aggregate>:<identity>:<version>`, the identity percent-encoded. A transaction that saves several aggregates takes the key of the first one it saves. An aggregate with asynchronous writes needs a version, and the build refuses one without it.

  @gateway
  @id:scn~persistence.idempotent-asynchronous-writer-takes-a-resent-write-once~1
  # Covers: req~write-aggregates-asynchronously-with-idempotency-keys~1
  # Needs: at
  Scenario: Take a resent asynchronous write once
    Given the aggregate "Payment" with asynchronous writes, identity "paymentId", and attribute "amount" of type "DECIMAL"
    And the application saved the new payment "p 1" of 30 and its answer was lost
    When the application sends the same save again
    Then the gateway answers that the transaction with the key "Payment:p+1:1" was in its write log already
    And the payment "p 1" is stored once, with the amount 30 at version 1

  @gateway
  @id:scn~persistence.idempotent-asynchronous-writer-writes-a-new-version-with-a-new-key~1
  # Covers: req~write-aggregates-asynchronously-with-idempotency-keys~1
  # Needs: at
  Scenario: Write the next change of an aggregate with a new key
    Given the aggregate "Payment" with asynchronous writes, identity "paymentId", and attribute "amount" of type "DECIMAL"
    And the application saved the new payment "p-2" of 30
    When the application changes the amount of "p-2" to 40 and saves it
    Then the gateway takes the transaction with the key "Payment:p-2:2" as a new one
    And the payment "p-2" has the amount 40 at version 2

  @id:scn~persistence.idempotent-asynchronous-writer-refuses-an-asynchronous-aggregate-without-a-version~1
  # Covers: req~write-aggregates-asynchronously-with-idempotency-keys~1
  # Needs: at
  Scenario: Refuse an aggregate with asynchronous writes but no version
    Given the aggregate "Payment" with asynchronous writes and no field annotated with "@AggregateVersion"
    When the annotation processor compiles it
    Then the build fails with "E-SGR-PROC-11" naming "Payment"
