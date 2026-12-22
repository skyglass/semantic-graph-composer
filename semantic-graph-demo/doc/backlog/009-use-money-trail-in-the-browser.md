# Use Money Trail in the Browser

## Story

A clerk of the bank uses Money Trail in the browser instead of `curl`: opens accounts, sends transfers and sees whether
they were booked, reads balances and the money flow reports, and sees which release answered.

## Acceptance Criteria

* The page lets the clerk open an account, send a transfer, look up a balance, and read a report, on the service's
  own endpoints.
* A transfer shows as pending until the bank stores it, and as booked then; one the bank refused shows its reason.
* The page names the release of the instance that answered, so during a rollout it shows release 1 or 2.
* At release 1 the reports answer that they come with release 2, never a server error.
* A form-encoded write from a page of another site is refused, and the service allows no other site.
* The local deployment publishes Money Trail on this machine only, until the token login exists.
