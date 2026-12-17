# GH-17 Refuse Removing a Deprecated Element the Client Still Uses

**Milestone:** OS-1

## Goal

Make fixing the deprecations the client's responsibility before the version that removes them (maintainer, 2026-12-16): the build records which deprecated elements the client's own code still uses, and fails a version that removes one of them, naming the code to fix. Split from `generate-the-migration-from-the-change-of-the-semantic-model` (G1 of its gap review, maintainer, 2026-12-17), because it reads the client's method bodies at compile time.

## Design

Confirmed in the gap review G1 to G8 (maintainer, 2026-12-17), with option B for G2.

* **The rule (G1):** a release may remove a deprecated member only when the last earlier application release no longer
  used it: its instances still run while the new release rolls out, and would fail on the dropped column. The safe
  order is three releases: deprecate, stop using, remove (expand and contract).
* **The scan (G2, option B):** the `migration` goal reads the compiled classes of the module with ASM: every class but
  the one that declares the member, the generated `*Base` classes' subclasses included, with the line numbers of the
  class files. It sees every class on every build, also after an incremental compilation.
* **A use (G3):** reading or writing the member's field, or calling its getter or setter (`get`, `set`, `is` and the
  member's name), on the concept's class or a subclass, also under `@SuppressWarnings("removal")`; and a native query
  in `semanticgraph/queries` that names the member's column or link table. SQL built at run time is not seen; the
  error says so.
* **The uses file (G4):** `META-INF/semantic-graph/releases/uses-<release>.json`, one per application release, written
  again while the release is the current one and never afterwards, as the model files (GH-15).
* **The error (G5):** `E-SGR-MIG-7` names the member, the release that still used it, and every use as
  `Class.method:line` or `query <name>:line`; the mitigation is a release that no longer uses it, then the removal.
* **Warnings (G7):** Money Trail's deliberate use carries `@SuppressWarnings("removal")` with its reason.
* **Mutation testing (G8):** the scan is a PIT target of `semantic-graph-maven-plugin`.
* **Further decisions (confirmed, maintainer, 2026-12-17, after GH-17):** every release with released models gets its
  `uses-<release>.json`, also with no uses, so a release that only stops using a member is known and the removal after
  it passes; Money Trail depends on `semantic-graph-maven-plugin` in test scope, its Cucumber dependencies are outside
  the gateway profile so that its `@build` scenarios run in every build, and the gateway suite excludes `@build`.
* **Security:** none; the scan reads only the client's own compiled classes and queries at build time.

## Dependencies

* `generate-the-migration-from-the-change-of-the-semantic-model`

## Demo Slice (the driving example)

Money Trail's release 2 still reads the owner name in a report (`OwnerReport`, with `@SuppressWarnings("removal")`).
A release 3 that removes `ownerName` fails the build and names the report's method and line; once a release stops
reading it, the next release may remove it (G6).

## Acceptance Criteria

* A release that removes a member the last earlier release still used fails the build with `E-SGR-MIG-7`, naming the
  member and the client code to fix.
* A release that removes a member the last earlier release no longer used passes.
* The scenarios `migration-generator-fail-the-build-while-the-deployed-version-still-uses-a-deprecated-element` and
  `migration-generator-remove-an-element-once-no-release-uses-it` pass, and Money Trail's
  `add-a-beneficial-owner.refuses-an-early-removal`.
* PIT reports the mutation score of the scan.

## Tasks

- [x] Scan the compiled classes and the native queries for uses of deprecated members; keep them per release; refuse the removal.
- [x] Money Trail's report that still reads the owner name, and its scenario.
- [x] Run `./mvnw verify`; record the acceptance evidence.

## Trace Targets

* req~generate-the-migration-from-the-change-of-the-semantic-model~1
* dsn~migrations-from-the-difference-of-two-semantic-models~1

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, this changeset, the GH-15 changeset, ADR-23, the requirement and the scenarios
of `migration-generator`, Money Trail's backlog `006` and its scenarios, and the plugin's sources.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Each criterion maps to a scenario, Money Trail's scenario, or the mutation workflow. | |
| trace-targets-exist | REQUIRED | PASS | The requirement and ADR-23 exist; the trace passes. | |
| dependencies-done | REQUIRED | PASS | `generate-the-migration-from-the-change-of-the-semantic-model` is GH-15. | |
| open-questions-resolved | REQUIRED | PASS | G1 to G8 confirmed, with option B for G2, and the two decisions of the implementation (maintainer, 2026-12-17). | |
| scope-stays-in-bounds | FLAG | PASS | SQL built at run time stays unchecked, and the error says so. | |
| failure-paths-tested | FLAG | PASS | `E-SGR-MIG-7` for an attribute, a relationship, and a native query. | |
| one-semantic-model-for-every-store | FLAG | PASS | The deprecated members, their fields, and their columns come from the semantic model. | |
| through-the-gateway | FLAG | PASS | A build check; it changes no statement that runs through the gateway. | |

## Acceptance Evidence

| Criterion | Evidence | Result |
|---|---|---|
| A release that removes a member the last earlier release still used fails the build with `E-SGR-MIG-7`, naming the member and the client code to fix. | Scenario `migration-generator-fail-the-build-while-the-deployed-version-still-uses-a-deprecated-element` (`MigrationGeneratorCucumberTest`) and `ModelReleasesTest.keepsTheUsesOfEveryReleaseAndRefusesRemovingARelationshipTheLastReleaseStillUsed`. | Verified |
| A release that removes a member the last earlier release no longer used passes. | Scenario `migration-generator-remove-an-element-once-no-release-uses-it`: release 3 stops reading it, release 4 drops the column. | Verified |
| The scenarios pass, and Money Trail's `add-a-beneficial-owner.refuses-an-early-removal`. | `MigrationGeneratorCucumberTest` (8 scenarios) and Money Trail's `ReleasesCucumberTest`: release 3 is refused, naming `OwnerReport.ownerOf`. | Verified |
| PIT reports the mutation score of the scan. | `DeprecatedUses` is a `mutation.targets` entry of `semantic-graph-maven-plugin`, run weekly by `mutation.yml`. | Verified |
