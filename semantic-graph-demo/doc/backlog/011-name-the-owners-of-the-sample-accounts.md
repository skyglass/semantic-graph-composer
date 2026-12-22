# Name the Owners of the Sample Accounts

## Story

A presenter rebuilds Money Trail's sample data and reads the reports: every account has a beneficial owner, so the
reports name people and companies instead of "no owner" (pre-merge check of PR #62, maintainer, 2026-12-22).

## Acceptance Criteria

* Rebuild also creates sample customers, each with a made-up name, and makes each sample account owned by one of
  them, through the gateway, under identities of the rebuild's own.
* After a rebuild at release 2, the reports "monthly-cash-flow" and "counterparty-concentration" name the owners and
  no row names "no owner".
* Clean up deletes the customers too.
