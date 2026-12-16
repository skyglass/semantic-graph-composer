# Write Aggregates Asynchronously with Idempotency Keys

**Milestone:** SG-1

## Goal

Give every asynchronous write of an aggregate the gateway's idempotency key, derived from the aggregate's identity and version, so a resend after a lost answer takes effect once.

## Design (proposed, to be confirmed with the maintainer)

* The marker becomes `/* sgc: async key='<aggregate>:<identity>:<version>' */`, the form the reference project accepts.
* The key needs the aggregate's version: a JPA `@Version` field of the entity, checked at startup.
* Reads of the same session see the session's own asynchronous writes as the reference project defines it.
* **Security:** none beyond the data source's own login.

## Dependencies

* `prove-the-generated-statements-through-a-real-gateway`

## Demo Slice (the driving example)

A demo aggregate is written asynchronously and a retry with the same idempotency key writes it once. The example is chosen in `specify-the-driving-example-from-the-book`; until then this slice is written in neutral terms.

## Acceptance Criteria

* The scenarios of `idempotent-asynchronous-writer` pass against the gateway.
* An aggregate with asynchronous writes but no version fails the start with an error code.

## Tasks

- [ ] Extend the statement inspector and its tests.
- [ ] Run `./mvnw verify`; record the acceptance evidence.

## Trace Targets

* req~write-aggregates-asynchronously-with-idempotency-keys~1
* dsn~asynchronous-writes-by-the-gateways-leading-marker~1

## Planning Audit

Overall: PENDING

Sources read: none yet; the first workflow step of this issue completes the audit.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PENDING | | |
| trace-targets-exist | REQUIRED | PENDING | | |
| dependencies-done | REQUIRED | PENDING | | |
| open-questions-resolved | REQUIRED | PENDING | | |
| scope-stays-in-bounds | FLAG | PENDING | | |
| failure-paths-tested | FLAG | PENDING | | |
| one-semantic-model-for-every-store | FLAG | PENDING | | |
| through-the-gateway | FLAG | PENDING | | |
