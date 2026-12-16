# Record the Domain Events of Every Aggregate

`req~record-the-domain-events-of-every-aggregate~1`

Every change of an aggregate must record its domain events, with their version, in the same transaction, through SQL Gateway Composer, so that the gateway's transaction log in S3-compatible storage holds every fact that the analytical database derives its state from.

Status: proposed

Covers:
- `feat~analytics~1`

Needs: scn
