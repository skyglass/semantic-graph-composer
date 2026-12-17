# Write Aggregates Asynchronously with Idempotency Keys

`req~write-aggregates-asynchronously-with-idempotency-keys~1`

An asynchronous write of an aggregate must carry an idempotency key derived from the aggregate's identity and the version it writes, so that a write the client application resends after a lost answer takes effect once: every save writes the version it loaded plus one, and the transaction that saves it is sent with the key `<Aggregate>:<identity>:<version>`, the identity percent-encoded. A transaction that saves several aggregates takes the key of the first one it saves. An aggregate with asynchronous writes needs a version, and the build refuses one without it.

Status: proposed

Covers:
- `feat~persistence~1`

Needs: scn
