Feature: add-a-beneficial-owner
  The bank must replace the written owner name by the beneficial owner without a pause, and never remove the owner
  name while a deployed version still uses it.

  # Implemented by: demonstrate-a-client-application-generated-from-its-backlog
  @pending
  @id:scn~add-a-beneficial-owner.rolls-out-version-two-without-a-pause~1
  # Covers: req~add-a-beneficial-owner~1
  # Criterion: add-a-beneficial-owner/1
  # Uses: Account.ownerName, Account.balance, Transfer
  Scenario: Roll out version 2 without a pause
    Given two clerks of version 1 book 50 transfers each from "MT-01" to "MT-02" through the gateway
    When version 2 adds the beneficial owner and deprecates the owner name while they book
    Then every one of the 100 transfers is booked exactly once
    And "MT-01" and "MT-02" hold the sums of those transfers

  # Runs in the build, without the gateway.
  @build
  @id:scn~add-a-beneficial-owner.refuses-an-early-removal~1
  # Covers: req~add-a-beneficial-owner~1
  # Criterion: add-a-beneficial-owner/2
  # Uses: Account.ownerName
  # Needs: at
  Scenario: Refuse to remove the owner name too early
    Given release 2 still reads the owner name in "net.skycomposer.moneytrail.OwnerReport.ownerOf"
    When release 3 removes the owner name
    Then the build fails with "E-SGR-MIG-7" naming "Account.ownerName" and "net.skycomposer.moneytrail.OwnerReport.ownerOf"
