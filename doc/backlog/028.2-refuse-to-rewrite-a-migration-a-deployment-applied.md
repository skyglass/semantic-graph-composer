# GH-65 Refuse to Rewrite a Migration a Deployment Applied

**Milestone:** OS-2

## Goal

A build that regenerates the migration of a release in development (for example after a new schema generation) can
change a script that a deployment's database already ran, and Flyway then refuses that deployment's next start with a
checksum mismatch. The build says so before the change is deployed (P1, pre-merge check of PR #64, maintainer, 2026-12-22).

## Design

* **The record (G1, maintainer, 2026-12-22):** after a start or a redeploy, the deployment writes
  `META-INF/semantic-graph/releases/applied-<release>.json` beside the released models, with each applied migration's
  name and Flyway checksum read from the schema history through the gateway
  (`deployment/record-applied-migrations.sh`); the developer commits it with the release's files. A build never
  connects to a database.
* **The check:** the build computes Flyway's checksum (the CRC-32 of the lines, as Flyway does) of each migration of the
  current release it would write again; one that a record names and that would change or disappear fails the build
  with `E-SGR-MIG-10` before any file is touched.
* **The mitigation (G2):** raise `semanticGraph.release`, so that the change becomes the next migration; or reset the
  development deployment's database on purpose and delete its record. Never `flyway repair`.
* **The release moves on (G3):** a raised release makes the applied one an earlier release, which `E-SGR-MIG-6`
  already guards.
* **Failure paths (G4):** no record means nothing is known to be applied; a record that cannot be read fails with
  `E-SGR-MIG-11`.
* **Money Trail (G5):** its local deployment had applied release 2 without the version guards of GH-63; release 2's
  files are restored as applied, and Money Trail moves to release 3 (model 1.2, `V3`), which adds the guards. No data
  is deleted.
* **Scope (G6):** only the local deployment writes the record; on AWS the same script runs as the maintainer's step.

## Dependencies

* `create-the-version-guard-in-the-generated-migration` (GH-63, done)

## Acceptance Criteria

* A build that changes a migration a deployment applied fails with its error naming the script and both mitigations.
* A build that changes a migration no deployment applied passes, and the next deployment migrates cleanly.
* A build after raising the release writes the change as the next migration (G3).
* A record of applied migrations that cannot be read fails the build with its own error (G4).
* Money Trail's local deployment starts after a library upgrade that changed its release in development, or the build
  told the developer to reset it first (G5: Money Trail moves to release 3).

## Tasks

- [x] Scenarios first; the recorded checksum, the build check, the deployment's record.
- [x] Money Trail to release 3; the developer guide and ADR-23.
- [x] Run the scoped check; record the acceptance evidence.

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| A changed applied migration fails the build. | Scenario `refuse-to-rewrite-a-migration-a-deployment-applied`: `E-SGR-MIG-10` names `V1__semantic_graph_1_0.sql`, `semanticGraph.release`, and the reset; the file is unchanged. | Verified |
| A migration no deployment applied is written again. | Scenario `rewrite-a-migration-no-deployment-applied`. | Verified |
| A raised release writes the next migration. | Scenario `write-the-change-as-the-next-release-after-a-deployment`. | Verified |
| A damaged record fails with its own error. | Scenario `refuse-a-damaged-record-of-applied-migrations` (`E-SGR-MIG-11`). | Verified |
| The checksum is Flyway's. | `ModelReleasesTest.computesTheChecksumOfAMigrationAsFlywayDoes` against Flyway's `ChecksumCalculator` (line breaks, byte order mark, non-ASCII); the scenarios record with Flyway's own class. | Verified |
| Money Trail starts after the upgrade. | Release 2's files restored as applied; release 3 adds `V3__semantic_graph_1_2.sql` with the guards; the demo through the gateway: 13 unit and 39 gateway tests. The record script passes shellcheck; it has not yet run against the kept local deployment. | Verified, except the record script's live run |

## Trace Targets

* req~generate-the-migration-from-the-change-of-the-semantic-model~1
* dsn~migrations-from-the-difference-of-two-semantic-models~1

## Planning Audit

Overall: PASS

Sources read: `ModelReleases`, the migration-generator scenarios, the deployment scripts, ADR-23, the gap review of
GH-65 (maintainer, 2026-12-22).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Each criterion has a scenario or a test. | |
| trace-targets-exist | REQUIRED | PASS | Both exist. | |
| dependencies-done | REQUIRED | PASS | GH-63 is merged. | |
| open-questions-resolved | REQUIRED | PASS | G1 to G6 confirmed. | |
| scope-stays-in-bounds | FLAG | PASS | The build check, the record, Money Trail's release. | |
| failure-paths-tested | FLAG | PASS | No record, a damaged record, a removal. | |
| one-semantic-model-for-every-store | FLAG | PASS | Not touched. | |
| through-the-gateway | FLAG | PASS | The record reads the history through the gateway. | |
