# Money Trail Model

The domain model of the bank, derived from the scenarios in [`specification/`](specification/). The annotated model
in `src/main/java/net/skycomposer/moneytrail` is its code; the ontology's namespace is
`https://money-trail.example/ontology`, prefix `mt`.

## Concepts

| Concept | Kind | Identity | Attributes | Relationships |
|---|---|---|---|---|
| Customer | aggregate | `customerId` | `fullName` (required) | `owns` many Account; `coOwnerOf` many Customer, symmetric |
| Account | aggregate | `accountNumber` | `kind` (required: personal or business), `ownerName` (deprecated in version 2), `balance` | `paidTo` many Account (direct transfers) |
| BusinessAccount | concept, narrower than Account | none | none | none |
| Transfer | aggregate, asynchronous writes | `transferId` | `amount` (required), `bookedAt` (required) | `source` one Account; `target` one Account |

## Rules

* `dom~money-trail.transfer-ring~1`: transfers that come back to the account they started from within 30 days form a
  ring, and every account of the ring is flagged (`flag-suspicious-transfers`).

## Events

* `MoneyTransferred` (version 1) of Transfer: `transferId`, `source`, `target`, `amount`, `bookedAt`.

## Questions

| Question | SQL | Graph | Scenario |
|---|---|---|---|
| Which accounts received money from Anna? | joins over `customer_owns` and `account_paid_to` | `(:Customer)-[:OWNS]->(:Account)-[:PAID_TO]->(:Account)` | `follow-the-money` |
| Directly or through others? | recursive SQL (later) | `-[:PAID_TO*1..]->` | `follow-the-money` |

## Planned changes

* Version 2 adds the beneficial owner and deprecates `ownerName` (`add-a-beneficial-owner`).
* "Client" becomes a synonym of Customer once the library describes synonyms
  (`describe-concepts-with-synonyms-in-several-languages`).
