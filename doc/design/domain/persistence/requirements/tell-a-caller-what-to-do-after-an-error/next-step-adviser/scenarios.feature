Feature: next-step-adviser
  A client application must learn from every error the library raises while it runs what to do next, without reading the error's text: retry the same call, find the aggregate again and apply the change to what is stored, fix the input, or fix the deployment. Only a read or a write sent under its idempotency key is retried; an unknown outcome, a conflict, and a database error the library does not know are found again; a build error carries no next step.

  @id:scn~persistence.next-step-adviser-finds-again-after-another-instance-changed-the-aggregate~1
  # Covers: req~tell-a-caller-what-to-do-after-an-error~1
  # Needs: at
  Scenario: Find the aggregate again after another instance changed it
    Given a save refused with "E-SGR-SPR-2"
    When the caller asks for its next step
    Then the next step is "FIND_AGAIN"

  @id:scn~persistence.next-step-adviser-finds-again-when-the-outcome-is-unknown~1
  # Covers: req~tell-a-caller-what-to-do-after-an-error~1
  # Needs: at
  Scenario: Find the aggregate again when the outcome of a save is unknown
    Given a save refused with "E-SGR-SPR-16"
    When the caller asks for its next step
    Then the next step is "FIND_AGAIN"

  @id:scn~persistence.next-step-adviser-finds-again-after-the-version-guard-refused-a-stale-save~1
  # Covers: req~tell-a-caller-what-to-do-after-an-error~1
  # Needs: at
  Scenario: Find the aggregate again when the version guard refused a stale save inside a Spring exception
    Given a database error with SQLSTATE "SGR06" inside a Spring data access exception
    When the caller asks for its next step
    Then the next step is "FIND_AGAIN"

  @id:scn~persistence.next-step-adviser-finds-again-after-a-dropped-connection~1
  # Covers: req~tell-a-caller-what-to-do-after-an-error~1
  # Needs: at
  Scenario: Find the aggregate again after the connection dropped
    Given a database error with SQLSTATE "08006" inside a Spring data access exception
    When the caller asks for its next step
    Then the next step is "FIND_AGAIN"

  @id:scn~persistence.next-step-adviser-fixes-the-input-for-a-value-outside-an-enumeration~1
  # Covers: req~tell-a-caller-what-to-do-after-an-error~1
  # Needs: at
  Scenario: Fix the input for a value outside an enumeration
    Given a save refused with "E-SGR-SPR-22"
    When the caller asks for its next step
    Then the next step is "FIX_INPUT"

  @id:scn~persistence.next-step-adviser-fixes-the-deployment-for-a-table-without-its-version-guard~1
  # Covers: req~tell-a-caller-what-to-do-after-an-error~1
  # Needs: at
  Scenario: Fix the deployment for a table without its version guard
    Given a start refused with "E-SGR-SPR-24"
    When the caller asks for its next step
    Then the next step is "FIX_DEPLOYMENT"

  @id:scn~persistence.next-step-adviser-retries-reading-the-outcome-of-a-transaction~1
  # Covers: req~tell-a-caller-what-to-do-after-an-error~1
  # Needs: at
  Scenario: Retry reading the outcome of a transaction
    Given a read refused with "E-SGR-SPR-5"
    When the caller asks for its next step
    Then the next step is "RETRY"

  @id:scn~persistence.next-step-adviser-gives-no-next-step-for-a-build-error~1
  # Covers: req~tell-a-caller-what-to-do-after-an-error~1
  # Needs: at
  Scenario: Give no next step for a build error
    Given a build refused with "E-SGR-MIG-1"
    When the caller asks for its next step
    Then there is no next step
