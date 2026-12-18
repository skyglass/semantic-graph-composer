# Report the Bank's Money Flows

## Story

The bank reads four reports of its money flows.

## Acceptance Criteria

* Monthly cash flow per customer with a running balance and a rank; a customer is an account's beneficial owner, an
  account without one is listed as "no owner", a month is taken in UTC whatever the session's time zone, customers
  with the same net share a rank, and a report that names a column the bank does not have fails the build.
* Counterparty concentration, with a share above 80 % listed as a mule signal.
* Personal and business accounts compared per month, with the median.
* Dormant accounts that wake up with an unusually large transfer.
