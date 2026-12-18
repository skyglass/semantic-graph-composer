# GH-36 Guide Client Developers through the Aggregate Repository

**Milestone:** OS-1

## Goal

Give a client developer one user-guide page on the library's own aggregate repository, in Money Trail's words: save,
find, and delete; asynchronous writes and their idempotency keys; `outcome` and `awaitOutcome` of a refused save; and
`registerEvent` with `@RecordedAt` for domain events (consistency review before merging GH-30, maintainer,
2026-12-18).

## Design (proposed, to be confirmed with the maintainer)

* A page `doc/user-guide/aggregate-repository.md`, linked from `doc/user-guide/README.md`, with Money Trail's
  examples: open an account, book a transfer, answer a conflicting booking (GH-25), close an account with its closing
  event (GH-30).
* Every error code of `E-SGR-SPR-1` to `-11` with what it means and its mitigation, the same text as its
  `ErrorMessage`; `E-SGR-SPR-1` (a missing native query) under native queries (N5).
* **Clients of earlier releases (review of the plan before merging GH-32, maintainer, 2026-12-18):** the page shows
  `schemaGeneration(int)` for a client of an earlier release, which records no events into a schema without event
  tables (ADR-39); that one transaction never mixes aggregates with asynchronous and synchronous writes
  (`E-SGR-SPR-3`); and that an aggregate with asynchronous writes needs a version (ADR-35, `E-SGR-PROC-11`).
* **A write refused for a missing grant (handoff of SQL Gateway Composer, maintainer, 2026-12-18):** after the DBA's
  grant, a write refused with `E-SGC-122` is taken again at once, or after one second on the same gateway instance;
  the page says to retry it then.
* The page's Java snippets compile: a test in `semantic-graph-demo` extracts them and compiles them against the
  library and Money Trail's classes, so the page cannot drift from the API (N2).
* **Gap review before merging GH-34 (maintainer, 2026-12-18: "confirm all"):**
  * **N1, native queries:** a section on the client's own SQL: one `SELECT` per `semanticgraph/queries/<name>.sql`,
    checked at build time (`E-SGR-SQL-1` to `-5`), and every value a named parameter, also constants such as the
    time zone (`:zone`), with `monthly-cash-flow` as the example.
  * **N3, bookings in a row:** a booking that reads an account another booking just changed waits for that booking's
    `awaitOutcome`, or retries `E-SGR-SPR-7` as `Clerk.book` does.
  * **N4, the gateway version:** the page names the gateway version it was checked against; until a version with the
    fix of GF-1, a synchronous and an asynchronous aggregate are saved on sessions of their own
    (`pin-the-gateway-that-refuses-a-different-resend` updates the page).
  * **Product review:** persona: a client developer new to the library; outcome: books a Money Trail
    transfer, reads its events, and writes a native report by following the page alone; measure: every snippet
    compiles, every error code matches its `ErrorMessage`.

## Dependencies

* `record-the-domain-events-of-every-aggregate` (done)

## Demo Slice (the driving example)

A developer new to the library books a Money Trail transfer and reads its events by following the page alone.

## Acceptance Criteria

* The page covers save, find, delete, asynchronous writes, the outcome of a key, and domain events, each with a Money
  Trail example.
* The page shows a client of an earlier release (`schemaGeneration`), the separate transactions of asynchronous and
  synchronous aggregates, and the version an asynchronous aggregate needs, each with a Money Trail example.
* Every `E-SGR-SPR` code (`-1` to `-11`) is listed with its meaning and mitigation, matching its `ErrorMessage` (N5).
* The page shows a native query with its build check and its named parameters, and `E-SGR-SQL-1` to `-5` with their
  mitigations (N1).
* The page shows two bookings from one account in a row, the second after the first's outcome (N3).
* The page names the gateway version it was checked against and when sessions of their own are needed (N4).
* A test in `semantic-graph-demo` compiles every Java snippet of the page against the library and Money Trail's
  classes; a snippet that no longer compiles fails the build (N2).

## Tasks

- [x] Write the page and its link.
- [x] Add the snippet test.
- [x] Run `./mvnw verify`; record the acceptance evidence.

## Acceptance Evidence

| Criterion | Evidence | Result |
|---|---|---|
| Save, find, delete, asynchronous writes, the outcome of a key, and domain events, each with a Money Trail example. | `doc/user-guide/aggregate-repository.md` sections 2 to 5: Anna Weiss and her account MT-01, a booking of a transfer with its key `Transfer:<id>:1`, `awaitOutcome` with its three states, `MoneyTransferred` with `@RecordedAt`. | Verified |
| A client of an earlier release, the separate transactions, and the version an asynchronous aggregate needs, each with a Money Trail example. | Section 6 (`schemaGeneration(1)`, ADR-39); section 3 "One way only" (`E-SGR-SPR-3`, the customer and its account saved apart) and "A version" (Account's and Transfer's `version`, `E-SGR-PROC-11`). | Verified |
| Every `E-SGR-SPR` code (`-1` to `-11`) with its meaning and mitigation, matching its `ErrorMessage`. | Section 9; `UserGuideSnippetsTest.everyErrorCodeWithItsMitigation` checks that the table lists exactly the codes of `semantic-graph-spring` and `NativeQueryCheck`, and that each mitigation is the text of its `ErrorMessage`; changing "it may be private" to "it may be hidden" makes it fail. | Verified |
| A native query with its build check and named parameters, and `E-SGR-SQL-1` to `-5` with their mitigations. | Section 7 (`monthly-cash-flow`, `:zone` and `:noOwner`), section 9; the same test checks the `E-SGR-SQL` rows, also `E-SGR-SQL-6`, the version guard a client reads inside `E-SGR-SPR-7`. | Verified |
| Two bookings from one account in a row, the second after the first's outcome. | Section 4, "Bookings in a row", with the clerk's retry on `E-SGR-SPR-7` as the alternative. | Verified |
| The gateway version the page was checked against, and when sessions of their own are needed. | Section 8: `sql-gateway-composer.commit` 0a4ef5ec34597b30b1bcadbfe3375c728ef8affb, GF-1, and the retry after a missing grant (`E-SGC-122`). | Verified |
| A test in `semantic-graph-demo` compiles every Java snippet of the page; a snippet that no longer compiles fails the build. | `UserGuideSnippetsTest.everySnippetCompiles` compiles the page's statements in order as one method, and each type as its own class, against the test class path (`semantic-graph-spring` and `spring-jdbc` are now test dependencies of the demo outside the gateway profile); renaming `awaitOutcome` to `awaitResult` in the page makes it fail with "cannot find symbol". | Verified |

## Trace Targets

* req~persist-aggregates-through-the-gateway~1
* req~record-the-domain-events-of-every-aggregate~1

## Planning Audit

Overall: PASS

Sources read: this issue, `SemanticGraphRepository`, `SemanticGraphRepositories`, `SemanticGraphTemplate`, the
`E-SGR-SPR-1` to `-11` codes, `NativeQueryCheck`, Money Trail's `MoneyTrailBank` and `Clerk`, the GH-25, GH-30,
GH-32, and GH-34 changesets, `doc/user-guide/`; gap review N1-N5 confirmed by the maintainer, 2026-12-18.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | each criterion is checked by the snippet test, the code list against `ErrorMessage`, or a review of the page | |
| trace-targets-exist | REQUIRED | PASS | both requirements exist | |
| dependencies-done | REQUIRED | PASS | GH-30 done; native queries done with GH-34 | |
| open-questions-resolved | REQUIRED | PASS | N1-N5 decided | |
| scope-stays-in-bounds | FLAG | PASS | one page and its snippet test; no API change | |
| failure-paths-tested | FLAG | PASS | stale save, mixed transaction, missing version, refused native query, missing grant | |
| one-semantic-model-for-every-store | FLAG | PASS | the examples use Money Trail's model | |
| through-the-gateway | FLAG | PASS | every example writes and reads through the gateway | |
