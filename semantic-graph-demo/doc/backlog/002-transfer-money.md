# Transfer Money

## Story

A customer sends money from one of their accounts to another account.

## Acceptance Criteria

* A transfer moves an amount from a source account to a target account at a moment, and is recorded as the fact
  "money transferred".
* A transfer is written asynchronously through the gateway, and a resent transfer takes effect once.
* Two clerks booking from one account at once never lose a transfer: the one refused because the account changed
  meanwhile reads the accounts again and books again.

The fact "money transferred" is recorded with the library's domain events (`record-the-domain-events-of-every-aggregate`);
the scenario `books-a-transfer` checks the balances until then.
