# Developer Guide

## Development workflow

1. Read `PLAN.md`; the next issue is the lowest-numbered file in `doc/backlog/`.
2. Complete the issue's `## Planning Audit` (`Overall: PASS`) before any code; update the requirements and the design
   before changing behavior.
3. Follow `implement-issue`: scenarios, domain model, Cucumber glue (red), code (green).
4. Place implementation and test trace tags on the narrow methods and tests that give the evidence.
5. Run `./mvnw verify` while working, and `scripts/local-ci.sh` before the merge (ADR-37).
6. Record the `## Acceptance Evidence` of every acceptance criterion; every row must be `Verified`.
7. Move the issue to `doc/changesets/<version>/` and add its line to `doc/changes/changes_<version>.md`.

## Source layout

* `pom.xml`: the root aggregator, with the module list and the OpenFastTrace trace over `doc/` and every module.
* `parent/pom.xml`: `semantic-graph-parent`, with the version (`revision`), every library and plugin version (the
  Spring Boot and Cucumber BOMs), and the test configuration.
* `semantic-graph-annotations/`, `semantic-graph-model/`, `semantic-graph-processor/`, `semantic-graph-sql-spi/`,
  `semantic-graph-sql-postgresql/`, `semantic-graph-translator/`, `semantic-graph-hibernate/`, `semantic-graph-spring/`,
  `semantic-graph-maven-plugin/`: see the [building block view](design/building_block_view.md).
* `doc/design/domain/`: the domain model of each bounded context, with its requirements and executable scenarios.
* `doc/backlog/`, `doc/changesets/`, `doc/changes/`: planned, completed, and released work.
* `doc/reference-material/`: the log of the book's chapters and what each changed.

## Build

* JDK 25 and the Maven Wrapper: `./mvnw verify` compiles for Java 21, runs every unit and Cucumber test, and the trace.
* `./mvnw -q verify -DskipTests -pl .` runs only the trace, for a documentation change.
* The trace report is `target/tracing-report.html`.
* `scripts/local-ci.sh` is the check of every change before its merge (ADR-37): `clean install -Psql-gateway-composer`
  and the demo through the real gateway, about 7 minutes, under `guarded-run` when it is installed; `--affected` runs
  only the trace when nothing but documents or skills changed since `origin/main` (a changed scenario counts as code).
  Otherwise `--affected` runs every unit test, and of the tests through the gateway and the demo only those that the
  coverage map of the last full run links to the change (ADR-49): a full run records, per test class, the library
  classes it ran in `.coverage-map/` (never committed); the report names the classes it runs and skips and the time
  saved. Everything runs when the selection is unsure: no map, a map older than the merge base with `origin/main`, a
  changed build file, script, or test kit, or a class no test through the gateway is known to run. Run
  `scripts/local-ci.sh` without `--affected` for everything, as before a release; the daily build always runs
  everything. The test kit starts the gateway once per test JVM and keeps it until the JVM ends. GitHub Actions runs no check on a
  pull request or a push: `daily-ci.yml` enables the disabled `ci-build.yml` and starts it on `main` once a day, and `daily-ci-result.yml` reports its result and disables it again (as the reference project does);
  start a build by hand by running `daily-ci.yml`.

## Staging Proposed Trace Items

Requirements, constraints, decisions, and scenarios are specified before they are implemented. They stay in the trace
with fewer needs:

* New items use `Status: proposed`. A proposed `dsn` declares only `Covers`, no `Needs`.
* A proposed scenario declares `# Covers:` but no `# Needs:`, and its feature file is tagged `@pending`.
* Requirements declare `Needs: scn` from the start; constraints `Needs: dsn`.

The issue that implements an item, in the same change:

1. changes a `dsn` to `Status: draft` and adds `Needs: impl, utest` (or `itest`);
2. adds `# Needs: at` to each scenario and removes `@pending` from its feature file;
3. adds the `[impl -> ...]`, `[utest -> ...]`, and `[at -> scn~...]` tags; the `at` tag goes above the `@When` step
   method of the scenario's glue, never into the feature file.

## Acceptance tests (Cucumber)

A module that implements a use case runs its scenarios from `doc/` with a suite `<Context>CucumberTest`
(`@SelectDirectories("../doc/design/domain/<context>/...")`, `@ExcludeTags("pending")`) and one glue class per
context in its `bdd` test package (ADR-13). Cucumber expressions read `{string}` in double or single quotes; use
single quotes for a step value that holds double quotes, such as a SQL statement.

## Integration tests through a real gateway

The test framework follows ADR-32. Two levels run the same rules:

* **Every build** (`./mvnw verify`, `scripts/local-ci.sh` before every merge, and `ci-build.yml` daily on `main`): the unit tests, the
  Cucumber scenarios against `GatewayStandIn` of `semantic-graph-test`, the gateway contract against the stand-in
  (`GatewayStandInContractTest`), the architecture rules (`CoreArchitectureTest`, `GatewayCodesArchitectureTest`), and
  the trace.
  Also on every build: the golden files of the generated DDL, Cypher, and OWL (`GeneratedStatementsGoldenTest`), and
  the jqwik properties over a thousand random semantic models each (`GeneratedStatementsPropertyTest`).
* **Through a real gateway** (module `semantic-graph-gateway-it`, profile `sql-gateway-composer`, and
  `scripts/local-ci.sh` before every merge, and `ci-build.yml` daily on `main`): the same contract against the real gateway
  (`RealGatewayContractIT`), the generated statements (`GeneratedStatementsThroughTheGatewayIT`), fifty random schemas
  each applied twice (`RandomSchemasThroughTheGatewayIT`), the scenarios tagged `@gateway`
  (`PersistenceThroughTheGatewayCucumberIT`), and the scenarios of `@SemanticGraphTest`
  (`ClientTestsThroughTheGatewayCucumberIT`), and the SQL features of a client's analytical reports
  (`AnalyticalSqlThroughTheGatewayIT`). Without the profile, the tests of `semantic-graph-gateway-it` and the
  code of `semantic-graph-test-gateway` neither compile nor run; both modules stay in the build so the trace sees
  their tags.
* **Weekly** (`mutation.yml`, or `./mvnw verify -Pmutation -pl <module> -am`): mutation testing with PIT of the
  translators (`semantic-graph-translator`, `semantic-graph-sql-postgresql`) and the migration generator
  (`semantic-graph-model`'s `model.change`, `semantic-graph-maven-plugin`'s `ModelReleases`); a module takes part
  by setting `mutation.skip` to `false` and `mutation.targets` to its packages. The report is
  `<module>/target/pit-reports/index.html`.

```bash
# once, and whenever sql-gateway-composer.commit changes: build the pinned gateway, its driver, and its test support
scripts/build-pinned-gateway.sh            # SQL_GATEWAY_COMPOSER_REPOSITORY=<clone> to build from a local clone
source scripts/testcontainers-env.sh       # finds Docker, or the user's podman socket
./mvnw verify -Psql-gateway-composer
```

`sql-gateway-composer.commit` names the one commit of the reference project the tests run against; the script refuses
a commit whose version differs from `sql-gateway-composer.version`. Move the pin in a pull request of its own, so
`scripts/local-ci.sh` proves it before the merge. A rule the library learns from the gateway goes into `GatewayContract`, and so to
the stand-in and the real gateway alike.

`GatewayEnvironment` of `semantic-graph-test-gateway` starts PostgreSQL 18 with Apache AGE and the gateway's own jar
once per test JVM, while a test class or scenario holds a lease (`acquire`, `release`), and gives each test class a
schema and a role of its own (`isolated("shop")`); `@SemanticGraphTest` does both for a JUnit test class. Every password a test or the gateway logs in with is
generated for the run and handed over as an owner-only file; only the container's superuser keeps Testcontainers'
default, as in the reference project. With `testcontainers.reuse.enable=true` in `~/.testcontainers.properties` the
database container is reused between runs and purged at the start of each; remove it with the `manage-test-docker`
skill. Each start of the gateway logs to `target/semantic-graph-gateway/gateway-<n>-<first class>.log` of the module whose tests run it, the n-th start of that test JVM named after the class that started it; a failing test or scenario names the log of the gateway it used, a gateway that ends before it is ready fails with its last 40 log lines, and one that found a port taken is started once more on new ports. Asynchronous writes go through
the gateway's PostgreSQL port with PostgreSQL's driver (RI-10); schemas and queries through `sgc-jdbc`.

### Golden files

A golden file holds the reviewed output of a generator. After an intended change of the generated DDL, Cypher, or OWL,
write the golden files again and review their difference in the change:

```bash
./mvnw test -pl semantic-graph-test -Dtest=GeneratedStatementsGoldenTest -Dgolden.update=true
git diff semantic-graph-test/src/test/resources/golden
```

### Trying the admin UI locally

`scripts/run-studio-locally.sh` starts the test world of the workspace scenarios (Keycloak, PostgreSQL 18 with the
token validator, the real gateway, a local cluster) and the studio's admin UI at `http://localhost:8081/`, and prints
two people with passwords generated for that run; Ctrl+C stops everything. Keycloak names itself `keycloak:8080`, so
the browser needs the line `127.0.0.1 keycloak` in `/etc/hosts`, and port 8080 must be free. Run it through
`guarded-run --name studio --cap 6G --`. It is not part of any check.

The chart `workspace-studio` is linted and rendered by `WorkspaceStudioChartIT` (Helm in a container of its own), and
the workspace scenarios run under its ServiceAccount and ClusterRole on the control-plane-only local cluster. Installing
it with a running pod needs a k3s node, which needs the cpuset cgroup; rootless Podman does not delegate it by default.
`WorkspaceStudioInstallationIT` runs in the Maven profile `installed-studio`, which the daily CI enables
(`./mvnw verify -Psql-gateway-composer,installed-studio -pl semantic-graph-gateway-it`); where the cgroup is missing,
it is skipped with that reason. To run it locally with rootless Podman, delegate the controllers to your user once
(as root: a drop-in `/etc/systemd/system/user@.service.d/delegate.conf` with `[Service]` and
`Delegate=cpu cpuset io memory pids`, then `systemctl daemon-reload` and a new login).

## Testing a client application through the gateway

A client application tests its aggregates against a real gateway with `@SemanticGraphTest` of
`semantic-graph-test-gateway` (ADR-32):

```java
@SemanticGraphTest(schema = "shop")
class OrdersIT {
    @Test
    void storesAnOrder(TestSchema shop) {
        DataSource dataSource = shop.dataSource();       // sgc-jdbc, through the gateway's WebSocket protocol
        DataSource marked = shop.postgresqlDataSource(); // PostgreSQL's driver, where the gateway reads the sgc: markers
        // ...
    }
}
```

1. Add `net.skycomposer.semanticgraph:semantic-graph-test-gateway` with scope `test`, and the gateway's
   `net.skycomposer.sgc:sgc-gateway` jar of the pinned version, which `scripts/build-pinned-gateway.sh` installs in
   the local Maven repository until the gateway is published. The test kit brings its own
   dependencies (`sgc-jdbc`, `sgc-test-support`, Testcontainers, PostgreSQL's driver, Awaitility): its installed POM
   lists those of the profile it was built with.
2. Name the jar in the system property or JUnit configuration parameter `sgc.gateway.jar`, for example in failsafe's
   `systemPropertyVariables`, copied by the dependency plugin as `semantic-graph-gateway-it/pom.xml` does. Without it,
   every test class is refused with `E-SGR-TEST-1`.
3. Run with Docker or podman (`source scripts/testcontainers-env.sh`). The gateway starts once per test JVM and stops
   after the last test class; each test class gets its own schema and role, with a password generated for the run.

Only one build at a time may use a reused database container: each run purges what the previous one left.

A Cucumber run takes the same kit through its lease: `GatewayEnvironment.acquire(...)` in an `@BeforeAll` hook,
`isolated(prefix)` for each scenario's schema, and `GatewayEnvironment.release()` in an `@AfterAll` hook
(`semantic-graph-demo/src/it/java/net/skycomposer/moneytrail/gateway/FollowTheMoneySteps.java`).

## Generating the model and checking the specification

A client application generates its annotated model from its `model.md` and checks its specification with
`semantic-graph-maven-plugin` (ADR-20), as `semantic-graph-demo/pom.xml` does:

```xml
<plugin>
    <groupId>net.skycomposer.semanticgraph</groupId>
    <artifactId>semantic-graph-maven-plugin</artifactId>
    <version>${semantic-graph.version}</version>
    <executions>
        <execution>
            <goals>
                <goal>check</goal>
                <goal>generate</goal>
                <goal>migration</goal>
            </goals>
            <configuration>
                <packageName>com.example.bank</packageName>
            </configuration>
        </execution>
    </executions>
</plugin>
```

* `generate` writes an abstract, annotated `<Concept>Base` per concept, the domain events, and the package's
  `@Ontology` into `target/generated-sources/semantic-graph`; the developer writes `<Concept> extends <Concept>Base`
  with the behaviour. The format of `model.md` is in `doc/design/domain/semantic-model/model.md` ("The format of a
  domain model"); a row outside it fails the build with `E-SGR-GEN-n`, naming the file and the line.
* `check` refuses an acceptance criterion or competency question without a scenario, and a scenario that uses a
  concept the model lacks. Each scenario names its links in comments above `Scenario:`: `# Criterion: follow-the-money/1`,
  `# Question: follow-the-money/1`, and `# Uses: Customer.owns, Account.paidTo`
  (`doc/design/domain/specification/model.md`, "Links of a scenario"). Without the plugin, a test can call
  `SpecificationCheck.of(backlog, scenarios, model).verify()` of `semantic-graph-test`.

* `check` also refuses, after compiling, a native analytical query in `src/main/resources/semanticgraph/queries/<name>.sql`
  that is not one `SELECT`, names a table or column the compiled semantic model lacks, or has a value written into its
  SQL (`E-SGR-SQL-1` to `-5`, naming the query, its line, and the table, column, or value). The application runs it
  with `SemanticGraphTemplate.nativeQuery(name, parameters)`, every value bound to its named parameter (`:account`).
* `migration` releases the compiled semantic model (ADR-23), with the SQL module of the database
  (`semantic-graph-sql-postgresql`, no ORM, ADR-33). It keeps every released model in the sources,
  `src/main/resources/META-INF/semantic-graph/releases/model-<major>.<minor>.json`, and writes only the difference from
  the last earlier release as the next migration, `src/main/resources/db/migration/semanticgraph/V<n>__semantic_graph_<major>_<minor>.sql`
  (`V1` is the whole relational schema); commit both. The files of the current release (`semanticGraph.release`,
  the project's version without `-SNAPSHOT` by default) are written again while the release is the same; the files
  of an earlier release never, and the build fails (`E-SGR-MIG-6`) when one of them changed. A deployment records
  the migrations it applied, with Flyway's checksums, in `releases/applied-<release>.json`
  (`deployment/record-applied-migrations.sh`; commit it); the build then refuses to change or remove one of them
  in the current release too (`E-SGR-MIG-10`: raise `semanticGraph.release`, or reset that development
  deployment's database on purpose), and refuses a record it cannot read (`E-SGR-MIG-11`). The model version is
  computed: a release that removes something is a new major version, any other change a new minor one.
  * **Change a model safely:** add concepts and optional attributes or relationships freely. To remove or rename a
    member, deprecate it first with `@Deprecated(since = "<release>", forRemoval = true)` and name its successor
    with `@Attribute(replacedBy = "...")` or `@Relation(replacedBy = "...")` (in `model.md`: `deprecated since 2,
    replaced by fullName`): its column stays, the migration copies an attribute's values into its successor, the
    ontology marks it `owl:deprecated`, and javac warns every use; remove it in a later release. The build refuses
    everything else with `E-SGR-MIG-1` to `-5`, naming the member and what to do instead; it refuses replacing an attribute
    of an append-only aggregate with copied values with `E-SGR-MIG-8`, since its stored rows never change.
  * **Stop using it before removing it:** the goal records every use of a deprecated member in the module's compiled
    classes (its field, getter, or setter) and native queries (its column) in `uses-<release>.json`; a release that
    removes a member the last earlier release still used fails with `E-SGR-MIG-7`, naming each use as
    `Class.method:line`, because that release's instances still run during the switch. So: deprecate in one release,
    stop using in the next, remove in the one after. SQL built at run time is not checked.
  * With Spring Boot's Flyway on the class path (`spring-boot-starter-flyway` and `flyway-database-postgresql`),
    `semantic-graph-spring` applies the migrations at start through the application's data source, so through the
    gateway, after the application's own migrations and with a history table of its own,
    `semantic_graph_schema_history` (ADR-23); `semantic-graph.migrations.enabled=false` turns it off. Without Spring
    Boot, `SemanticGraphMigrations.apply` does the same.
  * A test through the gateway proves the history with the test kit:
    `MigrationHistory.of(model, classLoader).assertReplays(schema.environment())` replays every migration from an
    empty schema and from every earlier version, with a row in every table, and fails when the schema differs from
    the newest model's or a row is gone.

The library checks its own layout with `SpecificationLayout` (ADR-12, ADR-13).

## Saving aggregates without an ORM

`SemanticGraphRepositories` (`semantic-graph-spring`) gives each aggregate a `SemanticGraphRepository` that saves, finds,
and deletes it with the statements of the database's SQL module (`SqlDatabase.aggregateStatements`), through the
application's data source:

* **Version:** a `long` field annotated `@AggregateVersion` (in `model.md`: `` `version`: BIGINT, aggregate version ``)
  counts the saves; a save writes the loaded version plus one. An `@AsynchronousWrites` aggregate without one fails the
  build (`E-SGR-PROC-11`).
* **Idempotency key:** a transaction of asynchronous writes is sent with `/* sgc: async key='<Aggregate>:<identity>:<version>' */`
  on its first write (ADR-35), so a resend after a lost answer is applied once. In a Spring transaction the first save
  gives the key; saving an aggregate with the other write mode in it fails with `E-SGR-SPR-3`.
* **Conflicts:** a synchronous save of a version another instance changed fails with `E-SGR-SPR-2`. An asynchronous one
  is refused when the gateway applies it, by the table's version guard (`E-SGR-SQL-6`, ADR-36), and none of its
  transaction's writes take effect: call `SemanticGraphRepositories.guardVersions()` once the migrations ran, and ask
  `outcome(key)` or `awaitOutcome(key, timeout)` with the key of the transaction's first save
  (`repository.idempotencyKey(saved)`): applied, pending, unchanged (`E-SGR-SPR-13`, a statement that had to change a
  row changed none), refused with `E-SGR-SPR-7` (another save changed it first; find it again and save anew) or
  `E-SGR-SPR-8`, or unknown. The repositories ask the gateway's `SHOW GATEWAY OUTCOME` on a connection of their own, so
  the login needs no grant on the dead letters; `deadLetters(table)` is deprecated. Each transaction carries a deadline
  (`deadline(Duration)`, 30 s): a late one is refused with `E-SGR-SPR-17`, and after a refusal is read the next save of
  the aggregate at that version goes under a retry key (`<key>:<n>`, ADR-35).
* **Switching releases (ADR-24):** the statements leave out every attribute deprecated for removal that the release's
  uses file (`uses-<release>.json`) says the client no longer uses, so the next release may drop its column while this
  one runs; without a uses file every attribute stays in. A client refuses to start against a database two or more
  releases ahead of its migrations (`E-SGR-SPR-6`).
* **Driver:** aggregates with asynchronous writes go through the gateway's PostgreSQL protocol (RI-10). A read in the
  same session does not wait for the apply on the test gateway yet (note for SQL Gateway Composer), so tests wait for it.
* **Not yet:** relationships to value objects (`E-SGR-SPR-4`). Hibernate is an experiment outside the product in this
  phase; its key is deferred (`give-hibernate-writes-their-idempotency-keys`).

## The driving example: Money Trail

`semantic-graph-demo` is a client application of the library, built on its own after the library is installed, with
its own backlog, specification, model, and trace in `semantic-graph-demo/doc/` (`semantic-graph-demo/doc/README.md`):

```bash
./mvnw install && ./mvnw -f semantic-graph-demo/pom.xml verify
# through a real gateway, after scripts/build-pinned-gateway.sh:
source scripts/testcontainers-env.sh
./mvnw install -Psql-gateway-composer && ./mvnw -f semantic-graph-demo/pom.xml verify -Psql-gateway-composer
# the OS-1 demo: the story of steps 1, 2, 6, and 7 and the money flow reports with their checks (JDK 25 and Docker
# or podman; builds the pinned gateway when it is missing); a step on its own: semantic-graph-demo/demo.sh 6, the
# reports with their rows: semantic-graph-demo/demo.sh reports
semantic-graph-demo/demo.sh
```

Its scenarios are `@pending` until the library issue named in each scenario's comment makes them work. CI builds it in
both workflows, and `scripts/local-ci.sh` through the real gateway. Its annotated `*Base` classes are generated from `doc/model.md`, and
`GeneratedModelGoldenTest` compares them with the reviewed golden files in `src/test/resources/golden`.
`UserGuideSnippetsTest` compiles every Java snippet of `doc/user-guide/aggregate-repository.md` against the library
and Money Trail's classes, and checks the page's error table against the library's `ErrorMessage`s (ADR-40); for it,
`semantic-graph-spring` and `spring-jdbc` are test dependencies of the demo also without the gateway profile.

## Error codes

Every refusal is built with `ErrorMessage.of(code, message, mitigation)` (ADR-15), which accepts only `E-SGR-` and
`W-SGR-` codes. `SGC` is SQL Gateway Composer's prefix: its codes appear only where the test kit quotes the gateway.
Highest number in use:

| Prefix | Module | Highest |
|---|---|---|
| `E-SGR-MOD` | `semantic-graph-model` | 10 |
| `E-SGR-PROC` | `semantic-graph-processor` | 12 |
| `E-SGR-TRN` | `semantic-graph-model` and `semantic-graph-sql-postgresql` (semantic queries) | 5 |
| `E-SGR-HIB` | `semantic-graph-hibernate` | 2 |
| `E-SGR-SPR` | `semantic-graph-spring` (native queries, the aggregate repository, the migrations, a workspace application's token logins) | 27 |
| `E-SGR-TEST` | `semantic-graph-test-gateway` | 1 |
| `E-SGR-SPEC` | `semantic-graph-test` (specification checks) | 10 |
| `E-SGR-GEN` | `semantic-graph-maven-plugin` | 7 |
| `E-SGR-SQL` | `semantic-graph-sql-postgresql` (native queries; 6: the version guard) | 6 |
| `E-SGR-MIG` | `semantic-graph-model` (changes of the semantic model) and `semantic-graph-maven-plugin` (released migrations, uses of deprecated members) | 7 |

## The reference project

SQL Gateway Composer (`../domain-driven-composer`, modules `sgc-*`; GitHub `skyglass/sql-gateway-composer`) is the
reference project. Build its driver for the integration tests with `./mvnw -pl sgc-jdbc -am install -DskipTests` in
its checkout; it installs `net.skycomposer.sgc:sgc-jdbc` in the version of `sql-gateway-composer.version` of
`parent/pom.xml`.

## Skills adopted from the reference project

The skills in `.claude/skills/` are the reference project's skills, adapted (2026-12-15): its milestones OS-1 to OS-3 are
this project's OS-1 to OS-5 (PLAN.md), its driving example reads "the driving example", and its FLAG gates `events-stay-the-source-of-truth` and
`built-as-the-gateways-own-client` read `one-semantic-model-for-every-store` and `through-the-gateway`. Each adopted
skill starts with a note: an ADR number, a script under `scripts/`, an architecture test, a module, or a document it
cites that this project does not have is the reference project's, and its rule applies here only after the maintainer
confirms an equivalent. The six skills this project already had (`read-this-chapter`, `review-reference-material`,
`create-backlog-issue`, `manage-issues`, `implement-issue`, `naming`) keep this project's rules in a section "In this
project", which wins where they differ. `follow-the-reference-project`, `derive-scenarios-from-acceptance-criteria`,
`derive-the-semantic-model-from-scenarios`, and `annotate-the-semantic-model` are this project's own.

## The delivery pipeline

Seven skills carry a request from the maintainer's text to the new version behind every gateway instance:
`deliver-a-request` runs `turn-a-request-into-backlog-changes`, `specify-the-backlog-changes`,
`implement-the-specified-changes`, `generate-the-schema-migration`, and `roll-out-a-new-version-through-the-gateway`;
`set-up-the-delivery-pipeline` writes the delivery profile (`doc/delivery_profile.md`) they read. They name no path or
command of their own, so another project uses them by copying the seven folders of `.claude/skills/` and running
`set-up-the-delivery-pipeline` there.
