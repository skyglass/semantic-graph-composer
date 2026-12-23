# GH-69 Keep Every Test Away from the Developer's Cloud Credentials

**Milestone:** OS-2

## Goal

No test of this project can load a developer's real cloud credentials (handoff review before merging GH-65, maintainer, 2026-12-23). The test kit starts the gateway as a child
process that inherits the whole environment, so an object-storage client in it, or in a test JVM, could read the
developer's credential files or variables without anyone noticing.

## Design

Confirmed C1 to C6 (maintainer, 2026-12-23), recorded as ADR-48 (`dsn~tests-never-load-cloud-credentials~1`).

* **Every credential source of the usual SDK lookup (C1):** the test JVMs drop the variables of keys, session token,
  profiles (`AWS_PROFILE`, `AWS_DEFAULT_PROFILE`, `AWS_SDK_LOAD_CONFIG`), web identity, and container credentials,
  and set the config and credential files and the metadata switch as variables and as system properties.
* **The gateway's process starts from an empty environment (C2):** it needs nothing of the shell (Java by its path,
  object storage in a directory), and a developer's own gateway variables can no longer change the test gateway.
* **One empty tracked file (C3):** `parent/no-cloud-credentials`, for both files; the test kit writes an empty file
  of its own for the gateway, since client applications use it outside this repository.
* **Checked without real credentials (C4):** `NoCloudCredentialsInTestsTest` reads the parent's settings and every
  module's pom; `GatewayEnvironmentTest` asserts the environment the test kit builds. Neither reads a running JVM's
  environment or any credential source.
* **A decision, not a requirement (C5):** no client application sees it.
* **Scope (C6):** the deployment scripts are not tests and stay as they are; Testcontainers containers inherit no
  variable of the shell; `scripts/local-ci.sh` gets the settings through Maven.

## Dependencies

* none

## Acceptance Criteria

* Every test JVM and the gateway's child process run with empty credential files, instance metadata turned off, and no
  credential variable.
* A unit test fails when a module's test settings lose one of them.
* The test of `GatewayEnvironment` shows the child's environment built without the credential variables.

## Tasks

- [x] The parent's Surefire and Failsafe settings; `GatewayEnvironment`'s environment; the two tests.
- [x] Run the scoped check; record the acceptance evidence.

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| Every test JVM and the gateway's child process run with empty credential files, instance metadata turned off, and no credential variable. | `parent/pom.xml` (Surefire and Failsafe); `GatewayEnvironment.startGateway` clears the environment and adds `gatewayProcessEnvironment` and `noCloudCredentialProperties`; the gateway tests and the demo pass through the real gateway with it. | Verified |
| A unit test fails when a module's test settings lose one of them. | `NoCloudCredentialsInTestsTest` (3 tests) failed before the parent's settings and passes after them; it also fails for a module pom that changes them. | Verified |
| The test of `GatewayEnvironment` shows the child's environment built without the credential variables. | `GatewayEnvironmentTest.startsTheGatewayWithAnEnvironmentOfItsOwnThatHasNoCloudCredentials`. | Verified |

## Trace Targets

* dsn~tests-never-load-cloud-credentials~1

## Planning Audit

Overall: PASS

Sources read: `parent/pom.xml`, the demo's pom, `GatewayEnvironment` and its test, the gateway's object storage
configuration in the reference project, `constr~no-secrets-in-the-repository-ci-or-agent-context~1`; the gap review
C1 to C6 (maintainer, 2026-12-23).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Each criterion names its test. | |
| trace-targets-exist | REQUIRED | PASS | ADR-48. | |
| dependencies-done | REQUIRED | PASS | None. | |
| open-questions-resolved | REQUIRED | PASS | C1 to C6 confirmed. | |
| scope-stays-in-bounds | FLAG | PASS | Test settings and the test kit only (C6). | |
| failure-paths-tested | FLAG | PASS | The settings test fails for a lost setting or an overriding module. | |
| one-semantic-model-for-every-store | FLAG | PASS | Not touched. | |
| through-the-gateway | FLAG | PASS | The gateway's process starts from an empty environment (C2); the gateway tests prove it. | |
