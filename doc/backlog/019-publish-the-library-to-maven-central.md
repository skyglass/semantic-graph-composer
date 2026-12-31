# Publish the Library to Maven Central

**Milestone:** OS-4

## Goal

Publish the modules to Maven Central once `sgc-jdbc` is published by the reference project, so client applications add them like Hibernate.

## Design (proposed, to be confirmed with the maintainer)

* Sources and Javadoc jars, signatures, and a release workflow, only when the maintainer asks.
* **Security:** signing keys come from the release environment, never from the repository.

## Dependencies

* `publish-the-client-modules-on-request-with-a-version-tag` (the release on request and the client modules; this issue adds
  `sgc-jdbc` and the modules that need it)
* `define-an-orm-neutral-persistence-port-and-a-second-orm-adapter`

## Demo Slice (the driving example)

The demo builds against the published artifacts. The example is chosen in `specify-the-driving-example-from-the-book`; until then this slice is written in neutral terms.

## Acceptance Criteria

* A client application builds against the published artifacts and `sgc-jdbc` without a local checkout of either project.
* Every Java snippet of every user-guide page compiles against a model that exists: `UserGuideSnippetsTest` covers every page (review of the plan before merging GH-36, maintainer, 2026-12-18).

## Tasks

- [ ] Add the release configuration and a release skill.
- [ ] Run `./mvnw verify`; record the acceptance evidence.
- [ ] Promote ADR-40 (`dsn~the-user-guides-code-compiles-in-the-build~1`) to `draft` with a test of every guide page that the library's trace reads (consistency review before merging GH-36, maintainer, 2026-12-18).

## Trace Targets

* dsn~multi-module-maven-library~1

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
