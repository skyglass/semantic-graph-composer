# Money Trail Model

The domain model of the bank, derived from the scenarios in [`specification/`](specification/). It is written in the
format of a domain model of the semantic graph composer: `semantic-graph-maven-plugin` generates the annotated
`*Base` classes from it, and the classes in `src/main/java/net/skycomposer/moneytrail` extend them.

Ontology: `https://money-trail.example/ontology`, prefix `mt`

## Concepts

| Concept | Kind | Identity | Attributes | Relationships | Broader | Definition |
|---|---|---|---|---|---|---|
| Customer | aggregate | `customerId`: TEXT | `fullName`: TEXT, required | `owns` many Account; `coOwnerOf` many Customer, symmetric | none | A person or company that owns accounts at the bank. |
| Account | aggregate, asynchronous writes | `accountNumber`: TEXT | `kind`: TEXT, required; `ownerName`: TEXT, deprecated since 2, replaced by beneficialOwner; `balance`: DECIMAL; `version`: BIGINT, aggregate version | `paidTo` many Account; `beneficialOwner` optional Customer | none | An account at the bank that holds money and sends and receives transfers. |
| BusinessAccount | concept | none | none | none | Account | An account held by a company. |
| Transfer | aggregate, asynchronous writes | `transferId`: UUID | `amount`: DECIMAL, required; `bookedAt`: TIMESTAMP, required; `version`: BIGINT, aggregate version | `source` one Account; `target` one Account | none | An amount of money sent from one account to another at a moment. |

An account's `kind` is `personal` or `business`; a `BusinessAccount` is an Account whose `kind` is `business`, kept in
the account's table, so the reports group accounts by `kind`; release 2 deprecates `ownerName` for the `beneficialOwner`, a later
release removes it;
`paidTo` holds the accounts an account sent money to directly. Since release 2 (1.1), a transfer and the two accounts it
changes are written asynchronously in one transaction, with the transfer's idempotency key, so a resent booking takes effect once.

## Rules

* `dom~money-trail.transfer-ring~1` on Transfer: Transfers that come back to the account they started from within 30 days form a ring, and every account of the ring is flagged.

## Events

| Event | Aggregate | Version | Fields |
|---|---|---|---|
| MoneyTransferred | Transfer | 1 | `transferId`: UUID; `source`: TEXT; `target`: TEXT; `amount`: DECIMAL; `bookedAt`: TIMESTAMP, recording time |
| AccountClosed | Account | 1 | `accountNumber`: TEXT; `closedAt`: TIMESTAMP, recording time |

## Questions

| Question | SQL | Graph | Scenario |
|---|---|---|---|
| Which accounts received money from Anna? | joins over `customer_owns` and `account_paid_to` | `(:Customer)-[:OWNS]->(:Account)-[:PAID_TO]->(:Account)` | `follow-the-money` |
| Directly or through others? | recursive SQL (later) | `-[:PAID_TO*1..]->` | `follow-the-money` |
| What is each customer's monthly cash flow? | native `monthly-cash-flow.sql` | none | `report-the-banks-money-flows` |
| How concentrated is each customer's outgoing money? | native `counterparty-concentration.sql` | none | `report-the-banks-money-flows` |
| How do personal and business accounts compare? | native `account-kinds-compared.sql` | none | `report-the-banks-money-flows` |
| Which dormant accounts woke up? | native `dormant-accounts-that-wake-up.sql` | none | `report-the-banks-money-flows` |

## Releases

* Release 1 (semantic model 1.0): customers and accounts are written synchronously, transfers asynchronously, and no
  aggregate has a version; a client of release 1 opens accounts but cannot book a transfer with its balances, since a
  transaction never mixes asynchronous and synchronous writes and an asynchronous aggregate needs a version (ADR-35).
* Release 2 (semantic model 1.1): accounts and transfers are written asynchronously with their version; it adds the
  beneficial owner and deprecates `ownerName` (`add-a-beneficial-owner`), and rolls out while clerks of release 1
  keep opening accounts.
* Planned: a later release removes `ownerName`, once no deployed release uses it
  (`refuse-removing-a-deprecated-element-the-client-still-uses`).
