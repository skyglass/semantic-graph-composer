# Transfer Money

## Story

A customer sends money from one of their accounts to another account.

## Acceptance Criteria

* A transfer moves an amount from a source account to a target account at a moment, and is recorded as the fact
  "money transferred".
* A transfer is written asynchronously through the gateway, and a resent transfer takes effect once.
