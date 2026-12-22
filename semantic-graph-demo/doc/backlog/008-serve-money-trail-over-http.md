# Serve Money Trail over HTTP

## Story

A clerk of the bank opens accounts and books transfers through Money Trail's service, which runs one release of the
bank's semantic model; a new release starts beside the old one without stopping it.

## Acceptance Criteria

* The service opens an account and answers once the gateway applied it.
* The service books a transfer once, even when it is sent again with the same identity.
* An instance of release 1 refuses a transfer, whose release has no version to key it with (`E-SGR-SPR-14`).
* An instance of release 2 starts beside one of release 1 and applies release 2's migration while release 1 keeps
  opening accounts; every account release 1 acknowledged is found, and release 2 books between accounts of release 1.
