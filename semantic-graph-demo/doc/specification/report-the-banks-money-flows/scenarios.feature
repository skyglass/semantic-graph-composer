Feature: report-the-banks-money-flows
  The bank must read four reports of its money flows, computed through the gateway from its own data.

  @demo-reports
  @id:scn~report-the-banks-money-flows.reports-the-monthly-cash-flow~1
  # Covers: req~report-the-banks-money-flows~1
  # Criterion: report-the-banks-money-flows/1
  # Uses: Customer, Account.beneficialOwner, Transfer.amount, Transfer.bookedAt
  # Needs: at
  Scenario: Report the monthly cash flow
    Given "Anna Weiss" receives 1000 in January and sends 300 and 200
    When the bank reads the monthly cash flow
    Then Anna's January row reads inflow 1000, outflow 500, net 500, running balance 500, and rank 1

  @demo-reports
  @id:scn~report-the-banks-money-flows.reports-the-counterparty-concentration~1
  # Covers: req~report-the-banks-money-flows~1
  # Criterion: report-the-banks-money-flows/2
  # Uses: Customer, Account.beneficialOwner, Transfer.amount, Transfer.target
  # Needs: at
  Scenario: Report the counterparty concentration
    Given "Ben Okafor" sends 900 to "Carl Mendez" and 100 to "Dana Pike"
    When the bank reads the counterparty concentration
    Then Ben's concentration is 90 % with Carl, and Ben is listed as a mule signal

  @demo-reports
  @id:scn~report-the-banks-money-flows.compares-personal-and-business-accounts~1
  # Covers: req~report-the-banks-money-flows~1
  # Criterion: report-the-banks-money-flows/3
  # Uses: Account.kind, BusinessAccount, Transfer.amount, Transfer.bookedAt
  # Needs: at
  Scenario: Compare personal and business accounts
    Given two business transfers of 100 and 300 and one personal transfer of 50 in March
    When the bank compares personal and business accounts
    Then the business row has count 2, total 400, average 200, and median 200
    And the personal row has count 1 and total 50

  @demo-reports
  @id:scn~report-the-banks-money-flows.lists-dormant-accounts-that-wake-up~1
  # Covers: req~report-the-banks-money-flows~1
  # Criterion: report-the-banks-money-flows/4
  # Uses: Account, Account.beneficialOwner, Transfer.amount, Transfer.bookedAt
  # Needs: at
  Scenario: List dormant accounts that wake up
    Given "Eva Lind" sends 20 every week, then nothing for 45 days, then 500
    When the bank lists dormant accounts that wake up
    Then Eva is listed with a gap of 45 days and a ratio of 25

  @demo-reports
  @id:scn~report-the-banks-money-flows.counts-a-transfer-in-its-utc-month~1
  # Covers: req~report-the-banks-money-flows~1
  # Criterion: report-the-banks-money-flows/1
  # Uses: Customer, Account.beneficialOwner, Transfer.amount, Transfer.bookedAt
  # Needs: at
  Scenario: Count a transfer in its month in UTC
    Given "Anna Weiss" receives 100 at 23:30 UTC on the last day of January
    When the bank reads the monthly cash flow in a session in the time zone "Asia/Tokyo"
    Then Anna's January row reads inflow 100, and she has no February row

  @build
  @demo-reports
  @id:scn~report-the-banks-money-flows.refuses-a-report-with-an-unknown-column~1
  # Covers: req~report-the-banks-money-flows~1
  # Criterion: report-the-banks-money-flows/1
  # Uses: Customer
  # Needs: at
  Scenario: Refuse a report that names a column the bank does not have
    Given the report "monthly-cash-flow" names the column "branch_code" of a customer
    When the build checks the bank's reports
    Then the build refuses the report with "E-SGR-SQL-4" naming "monthly-cash-flow" and "branch_code"
