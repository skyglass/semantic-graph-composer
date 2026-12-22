# Clean Up and Rebuild the Demo Data

## Story

A presenter of Money Trail starts each demo from known data: one button deletes every account and transfer, another
writes the sample accounts and transfers again, through the gateway like a clerk's writes. A deployment that is not a
demo has neither button.

## Acceptance Criteria

* Rebuild deletes every account and transfer, opens five sample accounts, and, from release 2 on, books eight sample
  transfers between them, each through the gateway; the reports read them.
* Rebuild works again and again: the gateway takes each write key once, also after its row was deleted, so every
  rebuild opens its accounts under numbers of its own.
* Clean up deletes every account, customer, transfer, their links, and their events.
* At release 1, which refuses transfers, rebuild opens the accounts only.
* The tools are off unless the deployment turns them on (`money-trail.demo-data`); then the page has no tools and the
  service answers 404; when on, a toggle on the page shows or hides them.
* A form-encoded rebuild from a page of another site is refused, as every write of the service.
* The local deployment turns the tools on with `MONEY_TRAIL_DEMO_DATA=true` and leaves them off otherwise.
