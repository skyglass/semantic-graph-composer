# Demonstrate a Client Application Generated from Its Backlog: Money Trail

**Milestone:** OS-1

## Goal

Demo 1, the OS-1 demo (maintainer, 2026-12-16): the reference project's demo, run the same way, with one difference: its
client application is generated from the acceptance criteria of its own backlog issues. A developer adds a backlog
issue; the pipeline derives the scenarios and the domain model, generates the annotated model, the SQL, and the Flyway
migration, and rolls the new version out through the gateway while the old one keeps writing.

## Design (proposed, to be confirmed with the maintainer)

* **Like the reference project's demo:** the same kind of script, `demo.sh`, with numbered steps that each print what
  happened and check it, on PostgreSQL (with Apache AGE) and the gateway built from the pinned commit of the reference
  project, which Testcontainers starts (no Compose file, maintainer, 2026-12-18).
  The demo is **Money Trail** (maintainer, 2026-12-16): "follow the money, ask the graph, rewind the past".
* **The client's own backlog:** `semantic-graph-demo/doc/backlog/` holds the client's issues in this project's format,
  with acceptance criteria and nothing else written by hand but the rules' behaviour.
* **Generated from the specification:**
  1. the acceptance criteria become Gherkin scenarios (`derive-scenarios-from-backlog-acceptance-criteria`);
  2. the scenarios become the context's domain model, `model.md` (the `specify-the-backlog-changes` skill);
  3. `model.md` becomes the annotated base classes (`generate-the-semantic-model-from-the-specification`, ADR-20);
  4. the annotated model becomes the schema, the writes, and the queries through the PostgreSQL SQL module, and the
     next Flyway migration (`apply-the-relational-schema-through-the-gateway`,
     `generate-the-migration-from-the-change-of-the-semantic-model`, ADR-33);
  5. the rules' behaviour is written red first against the scenarios (`implement-the-specified-changes`), by the
     developer or the agent, and Cucumber proves it.
* **The story of `demo.sh`** (maintainer, 2026-12-16). Every step names the issue that makes it work; OS-1 runs steps
  1, 2, 6, and 7 (G1, maintainer, 2026-12-18), and the others join as their OS-2 issues are done, as every issue makes its slice of the driving example
  work:
  1. **The backlog writes the bank:** the issues "open an account", "transfer money", and "flag suspicious transfers"
     become the scenarios, the model, the code, and migration V1; version 1 starts through the gateway (OS-1).
  2. **One question, two languages:** "which accounts received money from Anna?" answered in SQL and in Cypher with
     the same rows, one hop in OS-1; "directly or through others" with `follow-transitive-relationships-with-recursive-sql`.
  3. **The ontology reasons:** a query about accounts finds business accounts; "co-owner of" is symmetric
     (`follow-inverse-and-symmetric-relationships-in-queries`).
  4. **Same words, same meaning:** a search for "client" finds customers
     (`describe-concepts-with-synonyms-in-several-languages`).
  5. **The ring:** the transfers A → B → C → A are found by one graph query, and the rule flags the three accounts
     (`follow-transitive-relationships-with-recursive-sql`).
  6. **Change without a pause:** a new issue adds "beneficial owner" and deprecates "owner name"; version 2 rolls out
     while clerks keep opening accounts, and removing "owner name" too early fails the build naming the client code (OS-1).
  7. **Who said so?** The trail of one transfer: who wrote it and when, from its domain events
     (`record-the-domain-events-of-every-aggregate`, done): the rows of `transfer_event` with their `recorded_by` and
     `recorded_at` (OS-1); the `prov:Activity` triples join with `separate-schema-instances-and-provenance-into-named-graphs`.
* **Reports:** the four analytical reports of the client's issue "report the bank's money flows" are the slice
  `print-the-banks-money-flow-reports-in-the-demo` (G6, maintainer, 2026-12-18).
* **Gap review before merging GH-30 (maintainer, 2026-12-18: "confirm all"):**
  * **G2, the released models are inputs:** the release history (`META-INF/semantic-graph/releases/model-*.json`)
    records each release's schema generation (ADR-39); it is committed and never regenerated, and the migrations are
    written again from it and from `model.md`.
  * **G3, GF-1 under write load:** at `0a4ef5e` the gateway loses a session's next asynchronous transaction after a
    committed synchronous one, without an error (gateway finding GF-1, OI-14); until the pinned gateway has its fix
    (`pin-the-gateway-that-refuses-a-different-resend`; the cause was pgjdbc's prepared `COMMIT`), the demo writes
    customers (synchronous) and accounts and transfers (asynchronous) on separate sessions, and checks every key of
    its load with `awaitOutcome`.
  * **G4, a refused booking is retried:** under concurrent writers a stale booking is refused (`E-SGR-SPR-7`, GH-25);
    the demo's writer finds the accounts again and books again, so the count of applied bookings equals the count of
    bookings asked for.
  * **G5, CI once a day:** the demo runs in the daily CI build (`ci-build.yml`, started by `daily-ci.yml`) when `main` changed and in
    `scripts/local-ci.sh` before every merge (ADR-37), not on every push.
  * **G8, the story is readable:** each step prints one sentence of what it showed, in Money Trail's words, then its
    check (`product-discovery`).
* **Scenarios of the demo (maintainer, 2026-12-18: "confirm all"):** `demo.sh`'s steps are proven by Money Trail's
  own scenarios, which it runs and whose sentences it prints, so `demo.sh` has no requirement of its own: step 1
  `open-an-account` 1 and `transfer-money` 1-2; step 2 `follow-the-money` 1; step 6 `add-a-beneficial-owner` 1-2 and
  `transfer-money` 3-4 (G3, G4); step 7 the new client issue `007-see-who-booked-a-transfer` (G1). Reproducibility is the
  library scenario `semantic-model-generator-generates-the-same-files-again` (G2). The criteria on `demo.sh` running
  on a clean machine and in the daily workflow are proven by the demo's recorded output in the Acceptance Evidence.
* **Security:** generated passwords handed over as owner-only files (as the integration tests do); nothing secret in
  the demo's repository, its output, or the agent's context.

## Dependencies

* `specify-the-driving-example-from-the-book`
* `derive-scenarios-from-backlog-acceptance-criteria`
* `generate-the-semantic-model-from-the-specification`
* `apply-the-relational-schema-through-the-gateway`
* `generate-the-migration-from-the-change-of-the-semantic-model`
* `write-aggregates-asynchronously-with-idempotency-keys`
* `switch-a-client-application-to-a-new-model-version-through-the-gateway`

## Demo Slice (the driving example)

This issue is the OS-1 demo: every step above runs on the driving example.

## Acceptance Criteria

* `demo.sh` runs steps 1, 2, 6, and 7 (the OS-1 steps) on a clean machine with JDK 25 and Docker or podman, building
  the pinned gateway when it is missing, and ends with every check green; each step can be run on its own, and each prints one sentence of what it showed, in Money Trail's
  words, before its check (G1, G8).
* The deterministic generators are reproducible: deleting the annotated base classes, the SQL, and the migrations and
  running them again on the committed `model.md` and the committed released models (`model-*.json`) gives the same
  files byte for byte; the scenarios, `model.md`, and the released models are committed and reviewed in pull
  requests (P3, maintainer, 2026-12-16; G2).
* Step 6 rolls version 2 out while clerks of version 1 open accounts, and no account is lost or opened twice (G3);
  with version 2, concurrent clerks booking from one account have every booking applied exactly once, a booking
  refused as stale is booked again, and every key's outcome is checked (G4). Version 1 cannot book under load: its
  accounts are synchronous and unversioned, so a transfer and its balances cannot share one transaction
  (`E-SGR-SPR-3`), and its transfer is asynchronous without a version, which ADR-35 refuses (`E-SGR-PROC-11`)
  (maintainer, 2026-12-18).
* Removing "owner name" too early fails the build with an `E-SGR` error that names the client code to fix.
* Step 7 prints the trail of one transfer from its event rows: who booked it (the client's login) and when (its
  recording time) (G1).
* The daily CI build runs the demo when `main` changed, and `scripts/local-ci.sh` runs it before every
  merge (G5, ADR-37).

## Tasks

- [x] Write the client's backlog and `demo.sh`; no Compose file: Testcontainers starts PostgreSQL and the gateway
  from Docker or podman, and a build inside a container would have to reach their socket (maintainer, 2026-12-18).
- [x] Run the pipeline from the backlog and check the generated files are reproducible.
- [x] Run the demo in the daily workflow and in the local check; record the demo's output as the acceptance evidence.
- [x] Run `./mvnw verify`; record the acceptance evidence.

## Trace Targets

* req~describe-the-domain-with-semantic-annotations~1
* req~generate-the-semantic-model-from-the-specification~1 (reproducible generation, G2)
* req~record-the-domain-events-of-every-aggregate~1 (step 7, G7)
* req~switch-a-client-application-to-a-new-model-version-through-the-gateway~1 (step 6, G7)
* dsn~sql-generated-by-a-module-per-database~1

## Planning Audit

Overall: PASS

Sources read: this issue, Money Trail's backlog (001-007) and specification, the GH-23, GH-25, and GH-30 changesets,
ADR-37, ADR-38, ADR-39, gateway finding GF-1; gap review G1-G8 and the scenarios confirmed by the maintainer,
2026-12-18.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | every criterion maps to a Money Trail or library scenario, or to the demo's recorded output | |
| trace-targets-exist | REQUIRED | PASS | the three requirements and ADR-33 exist | |
| dependencies-done | REQUIRED | PASS | all seven dependencies are done | |
| open-questions-resolved | REQUIRED | PASS | G1-G8 decided; GF-1 is a note for the gateway | |
| scope-stays-in-bounds | FLAG | PASS | the reports moved to `print-the-banks-money-flow-reports-in-the-demo` (G6) | |
| failure-paths-tested | FLAG | PASS | a stale booking booked again, early removal refused, no lost account under rollout, every booking once under load | |
| one-semantic-model-for-every-store | FLAG | PASS | every file generated from `model.md` | |
| through-the-gateway | FLAG | PASS | the demo runs only through the gateway | |

## Acceptance Evidence

| Criterion | Evidence | Result |
|---|---|---|
| `demo.sh` runs steps 1, 2, 6, and 7 on a clean machine with JDK 25 and Docker or podman, each on its own too, each printing its sentence before its check. | `semantic-graph-demo/demo.sh --no-install`: the four steps print their sentences and 9 scenarios, 9 passed ("Every step of the demo is green", Maven 1:59); `demo.sh --no-install 6` runs step 6 alone (4 scenarios passed); it builds the pinned gateway when `~/.m2` lacks it. The daily workflow runs it on a fresh GitHub runner (below). | Verified |
| The generators are reproducible: deleting the base classes, the SQL, and the migrations and generating them again gives the same files byte for byte. | "The semantic model generator generates the same files again" (`semantic-model.semantic-model-generator-generates-the-same-files-again`) in `SemanticModelGeneratorCucumberTest`: release 1 then 2, the files deleted, generated again, equal (red first: the released V1 and V2 were missing, `924dc94`); `ModelReleases` writes a missing released migration again (ADR-39). | Verified |
| Step 6 rolls version 2 out while version-1 clerks open accounts, none lost or twice; version-2 clerks booking at once have every booking applied once, a stale one booked again, every key's outcome checked. | "Roll out version 2 without a pause": 100 accounts opened by two clerks of release 1 while the migration of release 2 runs, each stored once; "Book every transfer once under load": 100 bookings of two clerks, each key `APPLIED` by `awaitOutcome`, the refused ones (`E-SGR-SPR-7`) booked again, `MT-01` 99000 and `MT-02` 1000; "Book again a transfer refused as stale". Release-1 clients record no events (`RepositoriesOfASchemaGenerationTest`, ADR-39). | Verified |
| Removing "owner name" too early fails the build with an `E-SGR` error naming the client code. | "Refuse to remove the owner name too early" in `ReleasesCucumberTest`: `E-SGR-MIG-7` naming `Account.ownerName` and `net.skycomposer.moneytrail.OwnerReport.ownerOf`. | Verified |
| Step 7 prints the trail of one transfer: who booked it and when. | "Name the clerk and the moment of a transfer": one `MoneyTransferred` row of `transfer_event` with `recorded_by` the client's login (never `sgc_apply`) and `recorded_at` the booking's moment. | Verified |
| The daily CI build runs the demo when `main` changed, and `scripts/local-ci.sh` before every merge. | Its job `gateway-integration-tests` of `ci-build.yml` (until 2026-12-18 `gateway-it.yml`, maintainer: the daily CI of the reference project) runs `semantic-graph-demo/demo.sh --no-install` and writes its story into the run's summary (run on issue32, 2026-12-18: [50289541035](https://github.com/skyglass/semantic-graph-composer/actions/runs/50289541035), success); `scripts/local-ci.sh`'s step `demo` runs `demo.sh --no-install` (passed: library 309 s, demo 115 s, no warnings). | Verified |
