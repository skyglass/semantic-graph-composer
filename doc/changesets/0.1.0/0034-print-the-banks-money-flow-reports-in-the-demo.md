# GH-34 Print the Bank's Money Flow Reports in the Demo

**Milestone:** OS-1

## Goal

Money Trail's `demo.sh` prints the four analytical reports of the client's issue "report the bank's money flows":
native SQL queries of the client run through the gateway, checked against the semantic model at build time, each
proven by a scenario on fixed seed data (split from `demonstrate-a-client-application-generated-from-its-backlog`,
G6, maintainer, 2026-12-18).

## Design (moved from `demonstrate-a-client-application-generated-from-its-backlog`)

* **Reports (maintainer, 2026-12-16):** the backlog's issue "report the bank's money flows" brings four analytical
  reports, native SQL queries of the client run through the gateway on the configured database (PostgreSQL for now),
  checked against the semantic model at build time and printed by `demo.sh` (ADR-33, `apply-the-relational-schema-through-the-gateway`). Each report is an acceptance criterion
  with a scenario on fixed seed data, so its numbers are proven, not just printed:
  1. **Monthly cash flow:** inflow, outflow, and net per customer and month, with a running balance (a window sum)
     and each customer's rank in the month (`RANK`). *Scenario:* Anna receives 1000 in January and sends 300 and 200;
     then her January row reads inflow 1000, outflow 500, net 500, running balance 500, and she ranks first.
  2. **Counterparty concentration:** the share of each customer's outgoing money that goes to their largest
     counterparty (a CTE, a join of transfers to accounts and customers, `GROUP BY`, a ratio); a share above 80 % is
     a mule signal. *Scenario:* Ben sends 900 to Carl and 100 to Dana; then Ben's concentration is 90 % with Carl, and
     Ben is listed as a mule signal.
  3. **Personal and business accounts compared:** per month and account kind, the number of transfers, their total,
     their average, and their median (`percentile_cont`), where business accounts come from the narrower concept
     `BusinessAccount`. *Scenario:* two business transfers of 100 and 300 and one personal of 50 in March; then the
     business row has count 2, total 400, average 200, median 200, and the personal row count 1, total 50.
  4. **Dormant accounts that wake up:** accounts whose transfer comes more than 30 days after their previous one
     (`LAG`) and is more than five times their average transfer before it (a join to a per-account aggregate).
     *Scenario:* Eva sends 20 every week, then nothing for 45 days, then 500; then Eva is listed with a gap of 45 days
     and a ratio of 25.
  The reports read only through the gateway; from OS-3 the same queries run on the analytical database
  (`query-current-state-and-history-in-the-analytical-database`).
* **Gap review before merging GH-32 (maintainer, 2026-12-18: "confirm all"):**
  * **N2, no Reports page:** Money Trail has no web application before OS-2, so `demo.sh` prints the reports; a page
    joins with the workspace studio.
  * **N3, how `demo.sh` prints them:** each report's scenario attaches its rows (`scenario.log`), tagged
    `@demo-reports`; `demo.sh` prints them from Cucumber's messages in a part "Reports" after step 7, and alone with
    `demo.sh reports`.
  * **N4, the SQL through the gateway first:** window sums, `RANK`, CTEs, `percentile_cont`, and `LAG` are each proven
    through the pinned gateway by an integration test, red first, before the reports use them; a feature the gateway
    refuses or changes is a gateway finding (`report-gateway-behaviour`).
  * **N5, months in UTC:** the reports group `bookedAt` by its UTC month, whatever the session's time zone.
  * **N6, seed data:** seeded through `MoneyTrailBank.booking(…, Instant)` at fixed moments, each key's outcome checked
    with `awaitOutcome`; report 4: eight weekly transfers of 20, 45 days without one, then 500.
  * **N7, the build check:** the Maven plugin's native-query check (`NativeQueriesCucumberTest`) refuses a report with a
    column the semantic model does not have; Money Trail proves it with a `@build` scenario.
  * **G1, the customer of a transfer (maintainer, 2026-12-18):** report 1 reaches the customer through the account's
    `beneficialOwner`, never the deprecated `ownerName`; every seeded account has an owner, and an account without one
    is listed as "no owner", not dropped.
  * **G2, business accounts:** `BusinessAccount` has no table of its own; report 3 groups by the account's `kind`, and
    `model.md` says that a `BusinessAccount` is an Account whose `kind` is `business`.
  * **G3, rounding:** shares are percentages with one decimal, ratios and averages have two decimals, rounded half up.
  * **G4, ties:** customers with the same net amount in a month share a rank and are ordered by name.
  * **N8, product review:** persona: the bank's analyst; outcome: four reports whose numbers are proven on seed data;
    measure: each report's numbers equal its scenario's, and a wrong column fails the build.

## Dependencies

* `demonstrate-a-client-application-generated-from-its-backlog` (`demo.sh`)

## Acceptance Criteria

* `demo.sh` prints the four reports (alone with `demo.sh reports`), and each report's scenario passes on its seed data
  through the gateway (N3, N6).
* Each SQL feature the reports use (window sums, `RANK`, CTEs, `percentile_cont`, `LAG`) is proven through the gateway
  by its own integration test before a report uses it (N4).
* A transfer at the end of a month counts in its UTC month, whatever the session's time zone (N5).
* Report 1 groups by the account's beneficial owner, lists an account without one as "no owner", and never reads the
  deprecated `ownerName` (G1).
* Report 3 groups by the account's `kind`, and `model.md` defines `BusinessAccount` as the Account whose `kind` is
  `business` (G2).
* Shares print as percentages with one decimal and ratios and averages with two, rounded half up; customers with the
  same net amount share a rank and are ordered by name (G3, G4).
* A report that names a column the semantic model does not have fails the build with an `E-SGR` error naming the
  report and the column (N7).

## Tasks

- [x] Prove each SQL feature through the gateway, red first (N4).
- [x] Seed data and one scenario per report, plus the UTC month and the unknown column; the reports' queries checked
  at build time.
- [x] Print the reports in `demo.sh` (N3).
- [x] Run `./mvnw verify`; record the acceptance evidence.

## Acceptance Evidence

| Criterion | Evidence | Result |
|---|---|---|
| `demo.sh` prints the four reports (alone with `demo.sh reports`), and each report's scenario passes on its seed data through the gateway (N3, N6). | `semantic-graph-demo/demo.sh --no-install reports`: the part "Reports" prints its sentence, then each scenario with the rows it read through the pinned gateway (Anna's January row 1000, 500, 500, 500, rank 1; Ben 90.0 % with Carl, a mule signal; business 2, 400, 200.00, 200.00 and personal 1, 50; Eva 45 days, 25.00), 6 scenarios passed, "Every step of the demo is green". The seed bookings are each applied (`awaitOutcome`) before the next. | Verified |
| Each SQL feature the reports use is proven through the gateway by its own integration test before a report uses it (N4). | `AnalyticalSqlThroughTheGatewayIT` (semantic-graph-gateway-it): window sum, `RANK`, CTE, `percentile_cont`, `LAG`, and the UTC month in a Tokyo session, read through `sgc-jdbc`: 6 tests, 0 failures. No gateway finding. | Verified |
| A transfer at the end of a month counts in its UTC month, whatever the session's time zone (N5). | `scn~report-the-banks-money-flows.counts-a-transfer-in-its-utc-month~1`: 100 booked at 23:30 UTC on 31 January, read in a session in `Asia/Tokyo`, counts in January and gives no February row; the integration test shows the session's own month would be the next. | Verified |
| Report 1 groups by the account's beneficial owner, lists an account without one as "no owner", and never reads `ownerName` (G1). | `monthly-cash-flow.sql` joins `beneficial_owner_id`; the demo's output lists "no owner" rows; the build's deprecated-use check scans the queries and finds no use of `owner_name`. | Verified |
| Report 3 groups by `kind`, and `model.md` defines `BusinessAccount` as the Account whose `kind` is `business` (G2). | `account-kinds-compared.sql`; `semantic-graph-demo/doc/model.md`. | Verified |
| Shares with one decimal, ratios and averages with two, rounded half up; equal net amounts share a rank, ordered by name (G3, G4). | The scenarios assert the printed values `90.0`, `200.00`, `25.00`; `RANK()` with `ORDER BY ... month_rank, customer`. | Verified |
| A report that names a column the semantic model does not have fails the build with an `E-SGR` error naming the report and the column (N7). | `scn~report-the-banks-money-flows.refuses-a-report-with-an-unknown-column~1` (`@build`, `ReleasesCucumberTest`): the four reports pass the check, then `c.branch_code` in `monthly-cash-flow` is refused with `E-SGR-SQL-4` naming both. | Verified |

## Trace Targets

* req~describe-the-domain-with-semantic-annotations~1
* dsn~sql-generated-by-a-module-per-database~1

## Planning Audit

Overall: PASS

Sources read: this issue, Money Trail's issue `005-report-the-banks-money-flows` and its four scenarios, the GH-32
changeset and `demo.sh`, the native-query check of the Maven plugin, ADR-33; gap review N1-N8 confirmed by the
maintainer, 2026-12-18.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | the four report scenarios exist (`report-the-banks-money-flows`); the UTC month and the unknown column get scenarios, the SQL features integration tests | |
| trace-targets-exist | REQUIRED | PASS | both exist | |
| dependencies-done | REQUIRED | PASS | GH-32 done with this merge | |
| open-questions-resolved | REQUIRED | PASS | N1-N8 decided; whether the gateway takes each SQL feature is the issue's first task (N4) | |
| scope-stays-in-bounds | FLAG | PASS | no Reports page (N2); the analytical database stays OS-3 | |
| failure-paths-tested | FLAG | PASS | unknown column, UTC month boundary, a refused SQL feature becomes a gateway finding | |
| one-semantic-model-for-every-store | FLAG | PASS | the reports are checked against the semantic model at build time | |
| through-the-gateway | FLAG | PASS | the seed data and the reports go through the gateway | |
