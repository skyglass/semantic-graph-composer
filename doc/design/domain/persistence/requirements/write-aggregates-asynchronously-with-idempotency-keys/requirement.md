# Write Aggregates Asynchronously with Idempotency Keys

`req~write-aggregates-asynchronously-with-idempotency-keys~1`

An asynchronous write of an aggregate must carry an idempotency key derived from the aggregate's identity and version, so that a write the client application resends after a lost answer takes effect once.

Status: proposed

Covers:
- `feat~persistence~1`

Needs: scn
