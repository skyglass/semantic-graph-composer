Feature: aggregate-repository
  A client application must save, find, and delete its annotated aggregates through SQL Gateway Composer without an ORM, with statements the SQL module of its database generates from the semantic model: its attributes, its references, and the link tables of its relationships to many. A save of an aggregate with synchronous writes changes it only at the version the application loaded and refuses it when another instance changed it since; a save of an aggregate with asynchronous writes that another instance changed since is refused when the gateway applies it, none of its transaction's writes take effect, and the application reads the refusal from the outcome of its transaction's idempotency key and saves again after finding the aggregate again; a transaction that saves an aggregate with asynchronous writes and one without is refused before a statement is sent. A read after a synchronous save sees the saved aggregate, and after an asynchronous one once the gateway applied it. A delete of an aggregate with asynchronous writes and a version keeps it as a tombstone, which no read finds as what it asks for and which refuses every later save of it and every new aggregate with its identity. An append-only aggregate is only inserted, once: a second save of its identity and every delete are refused, and the database itself refuses every update or delete of its rows, also by SQL that bypasses the library.

  @gateway @both-connections
  @id:scn~persistence.aggregate-repository-saves-and-finds-an-aggregate~1
  # Covers: req~persist-aggregates-through-the-gateway~1
  # Needs: at
  Scenario: Save and find an aggregate with its relationships
    Given the aggregate "Customer" with identity "customerId", attribute "fullName" of type "TEXT", and the relationship "knows" to many "Customer"
    When the application saves the customer "c-1" named "Ada" who knows "c-2" and "c-3"
    Then finding "c-1" in the same session gives "Ada" who knows "c-2" and "c-3", at version 1

  @gateway @both-connections
  @id:scn~persistence.aggregate-repository-refuses-saving-an-aggregate-another-instance-changed~1
  # Covers: req~persist-aggregates-through-the-gateway~1
  # Needs: at
  Scenario: Refuse saving an aggregate that another instance changed
    Given the aggregate "Customer" with identity "customerId", attribute "fullName" of type "TEXT", and the relationship "knows" to many "Customer"
    And the application saved the customer "c-1" named "Ada", and another instance renamed it "Ada Lovelace"
    When the application saves its copy of "c-1" named "Ada King"
    Then the save fails with "E-SGR-SPR-2" naming "Customer" and "c-1"
    And "c-1" is still named "Ada Lovelace", at version 2

  @gateway @both-connections
  @id:scn~persistence.aggregate-repository-deletes-an-aggregate~1
  # Covers: req~persist-aggregates-through-the-gateway~1
  # Needs: at
  Scenario: Delete an aggregate with its relationships
    Given the aggregate "Customer" with identity "customerId", attribute "fullName" of type "TEXT", and the relationship "knows" to many "Customer"
    And the application saved the customer "c-1" named "Ada" who knows "c-2"
    When the application deletes "c-1"
    Then "c-1" is not found, and no relationship of "c-1" is left

  @gateway
  @id:scn~persistence.aggregate-repository-refuses-mixing-write-modes-in-one-transaction~1
  # Covers: req~persist-aggregates-through-the-gateway~1
  # Needs: at
  Scenario: Refuse a transaction that saves an asynchronous and a synchronous aggregate
    Given the aggregate "Customer" with identity "customerId", attribute "fullName" of type "TEXT", and the relationship "knows" to many "Customer"
    And the aggregate "Payment" with asynchronous writes, identity "paymentId", and attribute "amount" of type "DECIMAL"
    When the application saves the payment "p-1" and then the customer "c-1" in one transaction
    Then the save of "c-1" fails with "E-SGR-SPR-3" naming "Payment" and "Customer"
    And neither "p-1" nor "c-1" is stored

  @gateway
  @id:scn~persistence.aggregate-repository-refuses-a-stale-asynchronous-save-when-the-gateway-applies-it~1
  # Covers: req~persist-aggregates-through-the-gateway~1
  # Needs: at
  Scenario: Refuse a stale asynchronous save when the gateway applies it
    Given the aggregates "Payment" and "Wallet" with asynchronous writes
    And the wallet "w-1" holds 100
    And two instances loaded the wallet "w-1" at version 1
    When the first instance pays 30 from "w-1" with the payment "p-1", and then the second pays 50 with the payment "p-2"
    Then the outcome of the payment "p-2" is refused with "E-SGR-SPR-7" naming its key
    And the wallet "w-1" holds 70 at version 2, and the payments "p-1" are stored, but not "p-2"

  @gateway
  @id:scn~persistence.aggregate-repository-saves-again-after-reading-a-refused-save-again~1
  # Covers: req~persist-aggregates-through-the-gateway~1
  # Needs: at
  Scenario: Save again after finding the aggregate of a refused save again
    Given the aggregates "Payment" and "Wallet" with asynchronous writes
    And the wallet "w-1" holds 100
    And two instances loaded the wallet "w-1" at version 1
    And the first instance pays 30 from "w-1" with the payment "p-1", and then the second pays 50 with the payment "p-2"
    When the second instance finds "w-1" again and pays 50 with the payment "p-3"
    Then the outcome of the payment "p-3" is applied
    And the wallet "w-1" holds 20 at version 3, and the payments "p-1, p-3" are stored, but not "p-2"

  @gateway
  @id:scn~persistence.aggregate-repository-reports-a-save-that-changed-no-row~1
  # Covers: req~persist-aggregates-through-the-gateway~1
  # Needs: at
  Scenario: Report a save that changed no row of an aggregate deleted meanwhile
    Given the aggregates "Payment" and "Wallet" with asynchronous writes
    And the wallet "w-1" holds 100
    And two instances loaded the wallet "w-1" at version 1
    And their deletes remove rows, because an instance of the release before theirs may still run
    When the first instance deletes "w-1", and then the second pays 50 from "w-1" with the payment "p-2"
    Then the outcome of the payment "p-2" is unchanged with "E-SGR-SPR-13" naming its statement 2
    And the payment "p-2" is stored, and the wallet "w-1" is not

  @gateway
  @id:scn~persistence.aggregate-repository-keeps-a-deleted-aggregate-as-a-tombstone~1
  # Covers: req~persist-aggregates-through-the-gateway~1
  # Needs: at
  Scenario: Keep a deleted aggregate as a tombstone and refuse a stale save of it
    Given the aggregates "Payment" and "Wallet" with asynchronous writes
    And the wallet "w-1" holds 100
    And two instances loaded the wallet "w-1" at version 1
    When the first instance deletes "w-1", and then the second pays 50 from "w-1" with the payment "p-2"
    Then the outcome of the payment "p-2" is refused with "E-SGR-SPR-19" naming its key
    And "w-1" is not found, its tombstone keeps version 2 without its balance, and the payment "p-2" is not stored

  @gateway
  @id:scn~persistence.aggregate-repository-takes-a-resent-deletion-once~1
  # Covers: req~persist-aggregates-through-the-gateway~1
  # Needs: at
  Scenario: Take a resent deletion once, at the time the application chose
    Given the aggregates "Payment" and "Wallet" with asynchronous writes
    And the wallet "w-1" holds 100
    And the application deleted "w-1" at "2026-12-22T10:15:30Z", and its answer was lost
    When the application sends the same deletion again
    Then the gateway answers that the deletion with the key "Wallet:w-1:2" was in its write log already
    And the tombstone of "w-1" keeps version 2, deleted at "2026-12-22T10:15:30Z"

  @gateway
  @id:scn~persistence.aggregate-repository-refuses-an-asynchronous-deletion-without-a-time~1
  # Covers: req~persist-aggregates-through-the-gateway~1
  # Needs: at
  Scenario: Refuse an asynchronous deletion without a time
    Given the aggregates "Payment" and "Wallet" with asynchronous writes
    And the wallet "w-1" holds 100
    When the application deletes "w-1" with neither a closing event nor a time
    Then the deletion fails with "E-SGR-SPR-23" naming "Wallet" and "w-1", and nothing was sent
    And the wallet "w-1" still holds 100 at version 1

  @gateway
  @id:scn~persistence.aggregate-repository-refuses-a-new-aggregate-with-the-identity-of-a-deleted-one~1
  # Covers: req~persist-aggregates-through-the-gateway~1
  # Needs: at
  Scenario: Refuse a new aggregate with the identity of a deleted one
    Given the aggregates "Payment" and "Wallet" with asynchronous writes
    And the wallet "w-1" holds 100
    And the application deleted "w-1"
    When another instance saves the new payment "p-9" and a new wallet "w-1" holding 10 in one transaction
    Then the outcome of the payment "p-9" is refused with "E-SGR-SPR-19" naming its key
    And "w-1" is not found, its tombstone keeps version 2 without its balance, and the payment "p-9" is not stored

  @gateway
  @id:scn~persistence.aggregate-repository-reports-an-outcome-the-gateway-does-not-answer-as-unknown~1
  # Covers: req~persist-aggregates-through-the-gateway~1
  # Needs: at
  Scenario: Report the outcome of a key the gateway does not answer as unknown
    Given the aggregate "Payment" with asynchronous writes, identity "paymentId", and attribute "amount" of type "DECIMAL"
    When the application asks for the outcome of the key "Payment:p-none:1"
    Then the outcome is unknown

  @gateway
  @id:scn~persistence.aggregate-repository-refuses-the-repository-of-an-asynchronous-aggregate-without-a-version~1
  # Covers: req~persist-aggregates-through-the-gateway~1
  # Needs: at
  Scenario: Refuse the repository of an asynchronous aggregate without a version
    Given a released model whose aggregate "Payment" has asynchronous writes and no version
    When the application asks for the repository of "Payment"
    Then it fails with "E-SGR-SPR-14" naming "Payment" and "ADR-35"

  @gateway
  @id:scn~persistence.aggregate-repository-refuses-a-save-the-gateway-did-not-apply-by-its-deadline~1
  # Covers: req~persist-aggregates-through-the-gateway~1
  # Needs: at
  Scenario: Refuse a save the gateway did not apply by its deadline
    Given the aggregates "Payment" and "Wallet" with asynchronous writes
    And the wallet "w-1" holds 100
    When the application pays 30 from "w-1" with the payment "p-1" under a deadline of 1 ms
    Then the outcome of the payment "p-1", awaited without a timeout, is refused with "E-SGR-SPR-17" naming its key
    And the wallet "w-1" holds 100 at version 1, and the payment "p-1" is not stored

  @gateway
  @id:scn~persistence.aggregate-repository-saves-again-under-a-retry-key-after-a-refusal~1
  # Covers: req~persist-aggregates-through-the-gateway~1
  # Needs: at
  Scenario: Save again under a retry key after a refusal
    Given the aggregates "Payment" and "Wallet" with asynchronous writes
    And the wallet "w-1" holds 100
    And the application paid 30 from "w-1" with the payment "p-1" under a deadline of 1 ms, and read its refusal
    When it finds "w-1" again and pays 30 with the payment "p-1" again
    Then the payment "p-1" was sent under its key with the attempt 2, and its outcome is applied
    And the wallet "w-1" holds 70 at version 2, and the payment "p-1" is stored

  @gateway @both-connections
  @id:scn~persistence.aggregate-repository-refuses-deleting-an-append-only-aggregate~1
  # Covers: req~persist-aggregates-through-the-gateway~1
  # Needs: at
  Scenario: Refuse deleting an append-only aggregate
    Given the append-only aggregate "Receipt" with identity "receiptId" and attribute "amount" of type "DECIMAL"
    And the application saved the receipt "r-1" of 10
    When the application deletes the receipt "r-1"
    Then it fails with "E-SGR-SPR-20" naming "Receipt" and "r-1"
    And the receipt "r-1" is stored with the amount 10

  @gateway @both-connections
  @id:scn~persistence.aggregate-repository-refuses-a-second-append-only-aggregate-with-the-same-identity~1
  # Covers: req~persist-aggregates-through-the-gateway~1
  # Needs: at
  Scenario: Refuse a second append-only aggregate with the same identity
    Given the append-only aggregate "Receipt" with identity "receiptId" and attribute "amount" of type "DECIMAL"
    And the application saved the receipt "r-1" of 10
    When the application saves another receipt "r-1" of 20
    Then it fails with "E-SGR-SPR-20" naming "Receipt" and "r-1"
    And the receipt "r-1" is stored with the amount 10

  @gateway @both-connections
  @id:scn~persistence.aggregate-repository-refuses-changing-an-append-only-aggregate-past-the-library~1
  # Covers: req~persist-aggregates-through-the-gateway~1
  # Needs: at
  Scenario: Refuse changing an append-only aggregate past the library
    Given the append-only aggregate "Receipt" with identity "receiptId" and attribute "amount" of type "DECIMAL"
    And the application saved the receipt "r-1" of 10
    When the application's login sets the amount of "r-1" to 20 with its own SQL
    Then the database refuses it with the SQLSTATE "SGR08"
    And the receipt "r-1" is stored with the amount 10

  @gateway
  @id:scn~persistence.aggregate-repository-refuses-an-asynchronous-change-of-an-append-only-aggregate-when-the-gateway-applies-it~1
  # Covers: req~persist-aggregates-through-the-gateway~1
  # Needs: at
  Scenario: Refuse an asynchronous change of an append-only aggregate when the gateway applies it
    Given the append-only aggregate "Receipt" with asynchronous writes, identity "receiptId", and attribute "amount" of type "DECIMAL"
    And the application saved the receipt "r-1" of 10, and the gateway applied it under the key "Receipt:r-1:1"
    When the application's login sets the amount of "r-1" to 20 asynchronously under the key "Receipt:r-1:own"
    Then the outcome of the key "Receipt:r-1:own" is refused with "E-SGR-SPR-20"
    And the receipt "r-1" is stored with the amount 10

  @gateway
  @id:scn~persistence.aggregate-repository-refuses-a-second-asynchronous-append-only-aggregate-under-its-used-key~1
  # Covers: req~persist-aggregates-through-the-gateway~1
  # Needs: at
  Scenario: Refuse a second asynchronous append-only aggregate under its used key
    Given the append-only aggregate "Receipt" with asynchronous writes, identity "receiptId", and attribute "amount" of type "DECIMAL"
    And the application saved the receipt "r-1" of 10, and the gateway applied it under the key "Receipt:r-1:1"
    When another instance saves another receipt "r-1" of 20
    Then the save fails with "E-SGR-SPR-12" naming the key "Receipt:r-1:1"
    And the receipt "r-1" is stored with the amount 10

  @id:scn~persistence.aggregate-repository-refuses-a-value-outside-an-enumeration~1
  # Covers: req~persist-aggregates-through-the-gateway~1
  # Needs: at
  Scenario: Refuse saving a value outside an enumeration before it is sent
    Given the aggregate "Member" whose "tier" is one of "basic" and "premium"
    When the application saves the member "m-1" with the tier "gold"
    Then the save fails with "E-SGR-SPR-22" naming "Member.tier", "gold", and the allowed values "basic" and "premium"
    And no statement reached the gateway

  @id:scn~persistence.aggregate-repository-refuses-a-value-outside-an-enumeration-past-the-library~1
  # Covers: req~persist-aggregates-through-the-gateway~1
  # Needs: at
  Scenario: Refuse a value outside an enumeration written past the library
    Given the aggregate "Member" whose "tier" is one of "basic" and "premium"
    When a statement past the library inserts the member "m-2" with the tier "gold" through the gateway
    Then the database refuses it with the SQLSTATE "23514"
