Feature: add-a-beneficial-owner
  The bank must replace the written owner name by the beneficial owner without a pause, and never remove the owner
  name while a deployed version still uses it.

  @release-one
  @demo-step-6
  @id:scn~add-a-beneficial-owner.rolls-out-version-two-without-a-pause~1
  # Covers: req~add-a-beneficial-owner~1
  # Criterion: add-a-beneficial-owner/1
  # Uses: Account.ownerName, Account
  # Needs: at
  Scenario: Roll out version 2 without a pause
    Given two clerks of version 1 open 50 accounts each through the gateway
    When version 2 adds the beneficial owner and deprecates the owner name while they open accounts
    Then every one of the 100 accounts is opened exactly once

  # Runs in the build, without the gateway.
  @build
  @demo-step-6
  @id:scn~add-a-beneficial-owner.refuses-an-early-removal~1
  # Covers: req~add-a-beneficial-owner~1
  # Criterion: add-a-beneficial-owner/2
  # Uses: Account.ownerName
  # Needs: at
  Scenario: Refuse to remove the owner name too early
    Given release 2 still reads the owner name in "net.skycomposer.moneytrail.OwnerReport.ownerOf"
    When release 3 removes the owner name
    Then the build fails with "E-SGR-MIG-7" naming "Account.ownerName" and "net.skycomposer.moneytrail.OwnerReport.ownerOf"
