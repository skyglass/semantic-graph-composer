# Publish the Library to Maven Central

**Milestone:** SG-3

## Goal

Publish the modules to Maven Central once `sgc-jdbc` is published by the reference project, so client applications add them like Hibernate.

## Design (proposed, to be confirmed with the maintainer)

* Sources and Javadoc jars, signatures, and a release workflow, only when the maintainer asks.
* **Security:** signing keys come from the release environment, never from the repository.

## Dependencies

* `define-an-orm-neutral-persistence-port-and-a-second-orm-adapter`

## Demo Slice (the driving example)

The demo builds against the published artifacts. The example is chosen in `specify-the-driving-example-from-the-book`; until then this slice is written in neutral terms.

## Acceptance Criteria

* A client application builds against the published artifacts and `sgc-jdbc` without a local checkout of either project.

## Tasks

- [ ] Add the release configuration and a release skill.
- [ ] Run `./mvnw verify`; record the acceptance evidence.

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
