# Architecture Decisions

This chapter records the technical decisions that a client application does not see, with their rationale. Behavior a
client application sees is a requirement with scenarios, never an ADR.

Each decision is an OpenFastTrace `dsn` item that covers the [constraint](constraints.md) it answers. A decision
starts `Status: proposed` with only `Covers`; the changeset that enforces it changes it to `draft` and adds
`Needs` with its evidence: `[impl -> ...]` tags and tests (developer guide, "Staging Proposed Trace Items"). The
numbers never change; skills and backlog issues refer to them.

## Build and Distribution

#### ADR-1: A multi-module Maven library with one module per concern
`dsn~multi-module-maven-library~1`

One root aggregator and `parent/pom.xml` build the modules `semantic-graph-annotations`, `semantic-graph-model`,
`semantic-graph-processor`, `semantic-graph-sql-spi`, `semantic-graph-sql-postgresql`, `semantic-graph-translator`,
`semantic-graph-hibernate`, `semantic-graph-spring`, and `semantic-graph-maven-plugin`.
A client application takes only what it uses: the annotations and the processor at build time, the translator at run
time, and the adapter of its ORM and framework. The library compiles for Java 21 (`java.release`), so applications
that are not yet on Java 25 can use it; the build itself needs JDK 25, as the reference project does. The artifacts
use the group `net.skycomposer.semanticgraph` and the prefix `semantic-graph-`, because SQL Gateway Composer
already uses `sgc-`. Error codes are `E-SGR-*` for the same reason.

Status: proposed

Covers:
- `constr~java-library-for-client-applications~1`

#### ADR-2: Annotations that depend on nothing but the jMolecules markers
`dsn~annotations-without-runtime-dependencies~1`

`semantic-graph-annotations` holds only annotations and their enums. They are meta-annotated with the jMolecules
markers of domain-driven design (`@AggregateRoot`, `@Entity`, `@ValueObject`, `@Identity`), so architecture
tools that know jMolecules recognize the building blocks. A domain model depends on nothing else of the library.

Status: proposed

Covers:
- `constr~java-library-for-client-applications~1`

#### ADR-15: Errors with codes and mitigations
`dsn~errors-with-codes-and-mitigations~1`

Every refusal of the library, at build time or at run time, is one message of the form
`E-SGR-<module>-<n>: <what happened, naming the class, member, or statement>. Mitigation: <what to change>`
(`ErrorMessage`). The modules are `MOD` (model), `PROC` (processor), `TRN` (translator), `HIB` (Hibernate), and
`SPR` (Spring); numbers are never reused. The developer guide lists the highest number in use per module. A warning
has the same form with `W-`.

SGC is the prefix of SQL Gateway Composer (`E-SGC-<n>`, the `sgc:` markers); this library is never shortened to SGC:
its names say "semantic graph", its codes `SGR`, and a refusal of the gateway it passes on keeps the gateway's code as
its cause, for example `E-SGR-HIB-2 ... (caused by E-SGC-94)`. `ErrorMessage` refuses any other code
(`ErrorMessageTest`), and `GatewayCodesArchitectureTest` finds a gateway code in a string only where the test kit
quotes the gateway.

Every code the library raises while the application runs (`SPR`, `HIB`, `TRN`, and the triggers' `SQL-6`, `SQL-7`,
`SQL-9`) also carries one next step (`NextStep`: `RETRY`, `FIND_AGAIN`, `FIX_INPUT`, `FIX_DEPLOYMENT`), so a caller
acts without reading the text; a build code carries none, and `NextStepArchitectureTest` fails for a run-time code
without one. `RETRY` is only for a read or a write under its idempotency key; an unknown outcome and a database error
the library does not know are `FIND_AGAIN` (GH-67, maintainer, 2026-12-23).

Status: draft

Needs: impl, utest

Covers:
- `constr~java-library-for-client-applications~1`

#### ADR-11: Spring Boot auto-configuration that gives way to the application
`dsn~spring-boot-auto-configuration~1`

`semantic-graph-spring` auto-configures the semantic model from the class path, the PostgreSQL dialect, the
translator, and, with a single data source, the `SemanticGraphTemplate`. With Hibernate on the class path it adds a
`HibernatePropertiesCustomizer` that applies ADR-9 and ADR-10. Every bean is `@ConditionalOnMissingBean`, so an
application replaces any of them, and the Hibernate side is optional.

Status: draft

Needs: impl, utest

Covers:
- `constr~java-library-for-client-applications~1`


## The Semantic Model

#### ADR-3: The semantic model is compiled from the annotations at build time
`dsn~semantic-model-compiled-at-build-time~1`

The annotation processor `SemanticModelProcessor` collects the annotated classes of every round. In the last round
it builds the semantic model and validates it (`SemanticModelValidator`: unique names, an identity per stored concept,
known targets, an acyclic taxonomy, inverses declared once). It writes the model as
`META-INF/semantic-graph/semantic-model.json` into the application's jar. A model that cannot be stored or
translated fails the build, with errors that name the class and member. At run time the library reads only the
compiled model (`SemanticModels.load`), never the classes by reflection, so every check happens before deployment.
Fields of superclasses count, so a generated base class (ADR-20) carries the annotations.

Status: draft

Needs: impl, utest

Covers:
- `constr~one-semantic-model-for-every-store~1`
- `constr~orm-neutral-core~1`

#### ADR-4: The ontology is published as OWL 2 in Turtle
`dsn~ontology-published-as-owl-turtle~1`

Beside the JSON model, the build writes `META-INF/semantic-graph/semantic-model.ttl` (`TurtleWriter`):
* a concept is an `owl:Class` with `rdfs:label`, `skos:definition`, and `rdfs:subClassOf` for its broader concepts;
* an attribute is an `owl:DatatypeProperty` named `<Concept>.<attribute>` with an XML Schema range;
* a relationship is an `owl:ObjectProperty` named `<Concept>.<relationship>`. At most one target makes it
  `owl:FunctionalProperty`. Its inverse, transitivity, and symmetry are `owl:inverseOf`,
  `owl:TransitiveProperty`, and `owl:SymmetricProperty`.
* the kind in domain-driven design, the rules, and the domain events use the vocabulary
  `urn:semantic-graph-composer:vocabulary#` (`sg:`).

Properties are scoped by their concept, because two concepts may name different relationships alike. Turtle was chosen
over RDF/XML because domain experts read it in a review, and every ontology tool imports it.

Status: draft

Needs: impl, utest

Covers:
- `constr~one-semantic-model-for-every-store~1`

#### ADR-20: The annotated model is generated with a generation gap
`dsn~generated-model-with-generation-gap~1`

When the model is generated from the specification (`generate-the-semantic-model-from-the-specification`), the
generator writes an annotated `<Concept>Base` per concept and never the developer's `<Concept> extends
<Concept>Base`, which holds the behaviour. A generated file is never edited; the specification is changed and the
build generates again.

Evidence (GH-11): `semantic-graph-maven-plugin`'s `generate` goal writes the abstract, annotated `*Base` classes,
the domain events, and the package's `@Ontology` from `model.md` into `target/generated-sources/semantic-graph`;
`ModelGeneratorTest` and the scenarios of `semantic-model-generator` prove it, and Money Trail's generated model equals
its reviewed golden files.

Status: draft

Covers:
- `constr~spec-driven-development~1`

Needs: impl, utest


#### ADR-22: The generated ontology stays within the OWL 2 RL profile
`dsn~generated-ontology-within-owl-2-rl~1`

The ontology the build publishes uses only constructs of the OWL 2 RL profile: classes, subclasses, domains and
ranges, inverse, functional, transitive and symmetric properties, and `skos` annotations. Every inference it licenses
is then a rule that the stores can execute: a recursive SQL query or a Cypher path of any length. Axioms that need a
tableau reasoner, such as an existential restriction on the superclass side ("a consulting firm has some client"),
are written as business rules (`@Rule`) and SHACL shapes, not as OWL axioms. OWL Full is never generated. The book
(chapters 9 and 12) recommends staying within a profile and keeping closed-world checks in SHACL.

Status: proposed

Covers:
- `constr~one-semantic-model-for-every-store~1`

## Translation

#### ADR-5: Concepts map to tables, reference columns, link tables, and JSON columns
`dsn~concepts-mapped-to-tables-and-link-tables~1`

`RelationalSchemaTranslator` maps an aggregate or entity to a table named in snake case and keyed by its identity, and
an attribute to a column of its datatype in the dialect (`SqlDialect`, `PostgresqlDialect` first). It maps:
* a relationship to at most one aggregate or entity to a reference column `<relationship>_id` with an index;
* a relationship to many to a link table `<source>_<relationship>` (`source_id`, `target_id`), keyed by both;
* a relationship to a value object to a JSON column of the owner.

Link tables, rather than foreign-key columns on the target, keep one shape for every relationship to many, which the
graph's edges mirror one to one. Every statement uses `IF NOT EXISTS`, so it can be applied again.

Status: draft

Needs: impl, utest

Covers:
- `constr~one-semantic-model-for-every-store~1`

#### ADR-6: Aggregates refer to each other by identity only
`dsn~references-between-aggregates-by-identity-only~1`

No generated table has a foreign-key constraint. Aggregates are consistency boundaries: an aggregate refers to another
by its identity and never locks or cascades into it. Asynchronous writes (ADR-9) and replication by SQL Gateway Composer
apply the writes of different aggregates in batches and on other databases, where a foreign key would turn a valid
order of writes into a failure.

Status: draft

Needs: impl, utest

Covers:
- `constr~one-semantic-model-for-every-store~1`
- `constr~sql-gateway-composer-as-the-database~1`

#### ADR-7: The property graph lives in PostgreSQL through Apache AGE
`dsn~property-graph-on-postgresql-with-apache-age~1`

The graph is created and queried with Apache AGE, inside the same PostgreSQL that SQL Gateway Composer serves. Every
graph statement is SQL: `ag_catalog.create_graph`, `create_vlabel`, `create_elabel`, and
`ag_catalog.cypher('<graph>', $$ <openCypher> $$, ?)` with the parameters as one JSON map. So the graph reaches the
database through the gateway, its logins, and its routing like any table, without a second database protocol. A vertex
label is a concept's name, an edge label a relationship's name in upper snake case, and a value object a property map
of its owner. Graph statements are guarded by `WHERE NOT EXISTS` over `ag_catalog`, so they can be applied again.
A native graph database (Neo4j, or an ISO GQL store) would need a database provider of SQL Gateway Composer first. It
is a later option, with `GraphQuery`, the openCypher form, as the bridge.

Rejected, superseded by ADR-57 (maintainer, 2026-12-27; GH-107): graph questions are asked in a subset of openCypher
and answered by each plugin's SQL over the tables the model generates; Apache AGE is removed from the library, the test
kit (PostgreSQL 19), and the deployment, with no graph extension in the database and no second copy of the data.

Status: rejected

Covers:
- `constr~one-semantic-model-for-every-store~1`
- `constr~sql-gateway-composer-as-the-database~1`

#### ADR-8: One semantic query, two translations
`dsn~one-semantic-query-two-translations~1`

A `SemanticQuery` (start at a concept, filter by attributes, follow relationships, select attributes) is resolved
once against the model (`QueryPath`). `SqlQueryTranslator` and `CypherQueryTranslator` then read the same path, so
both answer the same question, with the same parameters and result column names. SQL is the default for current
state. A step of more than one, such as a transitive relationship, is a recursive SQL query that keeps the set of
identities it reached (`follow-transitive-relationships-with-recursive-sql`, GH-105); `E-SGR-TRN-6` refuses a path
that starts after its first step.

Status: draft

Needs: impl, utest

Covers:
- `constr~one-semantic-model-for-every-store~1`

#### ADR-42: Declared queries in read-only graph query languages over the ontology's names
`dsn~semantic-graph-query-language-over-the-ontologys-names~1`

A client application reads its data with queries in the words of its ontology, never in raw SQL (maintainer,
2026-12-19). The library answers each query language as a plugin that parses it into the one `SemanticQuery`: first
the read-only openCypher subset of ADR-57, then the same subset in SPARQL (`SELECT DISTINCT` over one basic graph
pattern of the ontology's own IRIs, one-or-more paths); SQL/PGQ when a supported database ships it. An application
lists the languages it allows, and a declared query names its language; one query is in one language, never a mix.
Each database plugin answers every language with its own SQL (ADR-57). Writes, `SERVICE`, and constructs outside the
subset are refused with an `E-SGR` error. Options weighed: openCypher alone (simplest, but leaves out the RDF
developers the ontology already speaks to); SPARQL alone (fits the OWL output, but not a property graph developer);
several languages with their own execution paths (each needs its own translator per database); one subset parsed from
several languages (chosen: the probe of `research-sparql-and-cypher-as-query-languages-of-the-semantic-graph` answered
the same rows from both languages through one translation; maintainer, 2026-12-27, "confirm all"). Enforced by
`declare-semantic-graph-queries-on-the-librarys-own-repositories` and `answer-graph-queries-in-a-subset-of-sparql`.

Status: proposed

Covers:
- `constr~one-semantic-model-for-every-store~1`

#### ADR-18: The property graph is a projection of the relational state
`dsn~property-graph-is-a-projection-of-the-relational-state~1`

The relational tables are the state; the property graph is derived from them and can be rebuilt from them at any time. So SQL Gateway Composer's transaction log carries only
relational writes, which it can buffer, replicate, and replay. Each database, reference or subscriber, projects its own
graph, and AGE's `cypher()` writes never pass through the log. To be confirmed against the gateway's statement support
catalog (open issue OI-2). Settled (maintainer, 2026-12-27, `create-the-property-graph-through-the-gateway`): each database projects its own
graph; for an exclusive schema the gateway's log is the only record, and every database, its graph included, is a view
rebuilt from it. With ADR-57 (maintainer, 2026-12-27) the graph becomes a view of the tables themselves, answered by
each database plugin's SQL, so there is no projection left to rebuild.

Evidence (GH-101): the scenarios of `graph-schema-creator` create the graph through the gateway twice, changing
nothing the second time, and refuse a database without Apache AGE before any statement of the graph (`E-SGR-SPR-32`).

Status: proposed

Covers:
- `constr~one-semantic-model-for-every-store~1`
- `constr~sql-gateway-composer-as-the-database~1`


#### ADR-21: Schema, quality levels, and provenance in named graphs of their own
`dsn~one-named-graph-per-layer~1`

In Apache AGE a named graph is a graph of its own (`ag_catalog.create_graph`). The library projects the semantic
model into `<ontology>_schema` (concepts and relationships as vertices and edges), the instances into
`<ontology>_raw`, `<ontology>_validated`, and `<ontology>_published` by the quality level their shapes give them, and
the provenance of every write into `<ontology>_provenance`. A consumer reads the published graph; a data steward reads
the others. Like the instance graph, every named graph is a projection of the relational state (ADR-18), so it can be
rebuilt at any time and never passes through the gateway's transaction log on its own.

Status: proposed; to be replaced (R1, maintainer, 2026-12-27): AGE is removed by ADR-57, and
`separate-schema-instances-and-provenance-into-named-graphs` tells the layers apart in the relational tables.

Covers:
- `constr~one-semantic-model-for-every-store~1`

#### ADR-23: Migrations generated from the difference of two semantic models, removals only after deprecation
`dsn~migrations-from-the-difference-of-two-semantic-models~1`

The library only writes the scripts; the client application's Spring Boot runs them at startup with Flyway through
its data source, which names the gateway (maintainer, 2026-12-16). The scripts are in a location of their own,
`db/migration/semanticgraph`, numbered `V1`, `V2`, ..., and keep a Flyway history table of their own,
`semantic_graph_schema_history`, so their versions never meet the application's own migrations (maintainer,
2026-12-17, option A of the gap review of `apply-the-relational-schema-through-the-gateway`).
`semantic-graph-spring` runs them after the application's own Flyway migrations: Flyway refuses a schema that is not
empty and has no history table of its own, so the generated scripts baseline such a schema at version 0, and the
application's first migration still finds an empty schema. When the application names a separate migration login
(`spring.flyway.user`), the library runs them as that login, as Spring Boot's Flyway does, and then leaves the
application's login only inserts and reads of the append-only aggregates (ADR-43).

**Released models (maintainer, 2026-12-17, G2 and G3 of the gap review of
`generate-the-migration-from-the-change-of-the-semantic-model`).** The plugin goal `migration` keeps every released
model in the application's sources, `META-INF/semantic-graph/releases/model-<major>.<minor>.json`, with the
application release that released it, and its migration beside the others,
`db/migration/semanticgraph/V<n>__semantic_graph_<major>_<minor>.sql`; the developer commits both. It compares the
compiled model with the model of the last earlier application release and writes only the difference: `V1` is the
whole relational schema, a later version only the statements of the change, and a version that leaves the tables as
they are gets a model file but no migration. The files of the current release (`semanticGraph.release`, the
project's version without `-SNAPSHOT` by default) are written again on every build while the release is the same, so
the development of a release ends in one migration (maintainer, 2026-12-17, confirmed after GH-15); the files of an earlier release are never written again, and the
build fails (`E-SGR-MIG-6`) when they differ from what their models give, because Flyway refuses a migration that
changed after it ran. A migration of the current release that a deployment applied, recorded with Flyway's checksum in
`applied-<release>.json` beside the released models by the deployment, is never changed or removed either
(`E-SGR-MIG-10`, GH-65, maintainer, 2026-12-22). The model version is computed, never written by the developer: `1.0` first, a new major
version for a change that removes something, otherwise a new minor version, so the version tells a client whether
it can keep running.

A model changes safely in steps, like a deprecation in a programming language (maintainer, 2026-12-16):

1. **Compatible:** an added concept, an added optional attribute or relationship, a required attribute made optional.
2. **Deprecating:** an attribute or relationship to be removed or replaced is marked with Java's own
   `@Deprecated(since = "<release>", forRemoval = true)`, and `@Attribute(replacedBy = ...)` or
   `@Relation(replacedBy = ...)` names its successor; in `model.md`, `deprecated since <release>` and `replaced by
   <member>`. Its column stays; the ontology marks it `owl:deprecated true` with `sg:deprecatedSince` and
   `sg:replacedBy`; every client that still uses it compiles with javac's removal warning. When an attribute replaces
   an attribute, the migration copies the values into the successor's column, cast when the datatype differs.
3. **Breaking:** a later release removes only members that the released model deprecated; their columns and link
   tables are dropped.

The build refuses, each with an `E-SGR-MIG` error naming the element and the mitigation: a removal or rename of a
member the released model has not deprecated (1), a removal of a concept (2), a change of a concept's kind, an
identity, a datatype, or a relationship's target or cardinality (3), a required attribute or a relationship to exactly
one target added to a stored concept, or an attribute made required (4), a successor the concept does not have (5),
a released migration that changed (6), and a removal of a member the last earlier release still used (7). Fixing the deprecations before the release that removes them is the
client's responsibility (maintainer, 2026-12-16): a release removes a member only when the last earlier release no
longer used it, because that release's instances still run while the next one rolls out (maintainer, 2026-12-17,
GH-17). The goal `migration` reads the module's compiled classes with ASM for every read or write of a deprecated
member's field and every call of its getter or setter outside the declaring class, and the native queries for its
column or link table; it keeps them per release in `META-INF/semantic-graph/releases/uses-<release>.json`, also when there are none
(maintainer, 2026-12-17, confirmed after GH-17), under the same rule as the model files, and refuses the removal with `E-SGR-MIG-7`, naming every use. SQL built at run time is
not seen. The property
graph is still created at start (backlog 008). The test kit's `MigrationHistory` replays the migrations through the
gateway from an empty schema and from every earlier version, with a row in every table, and checks that they give
the newest model's relational schema and keep the rows.

Evidence (GH-15, GH-17): `DeprecatedUsesTest`, `ModelChangeTest`, `SchemaChangeTest`, `ModelReleasesTest`, `TurtleWriterTest`,
`SemanticModelProcessorTest`, `ModelGeneratorTest`, the scenarios of `migration-generator`, and Money Trail's
`MoneyTrailSchemaIT` through the gateway.

Status: draft

Covers:
- `constr~one-semantic-model-for-every-store~1`

Needs: impl, utest

## SQL Gateway Composer

#### ADR-32: Tests of a library on a deployed gateway
`dsn~tests-of-a-library-on-a-deployed-gateway~1`

The library is proven at three edges: its annotations and generated output, the gateway it does not own, and the
deployments it produces. Ten levels, each with its place and cadence:

1. **Unit:** rules, naming, translators, refusals; golden files of the generated DDL, Cypher, OWL, and Flyway scripts;
   property-based tests (jqwik) that every generated schema runs twice and no value escapes its literal.
2. **Annotation processor:** in-memory compilation; every refusal with its `E-SGR` code.
3. **Component:** Hibernate and Spring Boot wiring without Docker, against a recording stand-in of the gateway.
4. **Contract with the gateway:** one gateway contract kit (markers, answers, refusals, routing, checks) that runs
   against the stand-in on every build and against the real gateway daily and on every change of the pinned gateway
   commit, so the stand-in cannot drift from the gateway; on the real gateway, before every merge and daily on `main`
   (ADR-37).
5. **Integration:** the generated statements on a real gateway with PostgreSQL and Apache AGE (Testcontainers, one
   shared reusable container, a schema and role per test, the gateway built from the pinned commit of
   `sql-gateway-composer.commit` by `scripts/build-pinned-gateway.sh` and cached by that commit).
6. **Migration:** history replay (every migration from empty and from every deployed version equals the schema of the
   model), the previous client's scenarios against the new database, rollback by one version, data kept.
7. **Acceptance:** Cucumber glue at two levels: against the stand-in on every build, against the real gateway when
   tagged `@gateway`.
8. **End-to-end rollout:** the driving example with two gateway instances under write load through a new version
   with a migration: no write lost, the log applied in order, a gateway instance killed on the way, and the state
   replayed from the transaction log equal to the database.
9. **Architecture and API:** ArchUnit (the core free of every ORM, hexagonal layering, jMolecules, naming,
   `ErrorMessage`), API compatibility of the published jars and of the semantic model's JSON.
10. **Quality:** mutation testing of the translators and the migration generator, a coverage ratchet, vulnerability
    and secret scans, the trace.

The harness ships to client applications as `semantic-graph-test` (the recording stand-in, the contract kit, golden
files, random semantic models, and later the migration assertions) and `semantic-graph-test-gateway` (a
`@SemanticGraphTest` extension with a gateway and its database).

Evidence (GH-3): `semantic-graph-test` holds `GatewayStandIn` and `GatewayContract`; the contract passes against the
stand-in (`GatewayStandInContractTest`) and against the real gateway (`RealGatewayContractIT`); the scenarios tagged
`@gateway` run at both levels (`PersistenceCucumberTest`, `PersistenceThroughTheGatewayCucumberIT`);
`CoreArchitectureTest` fails a core class that depends on Hibernate or Spring; `.github/workflows/ci-build.yml` runs
them.

Evidence (GH-5): `@SemanticGraphTest` of `semantic-graph-test-gateway` starts the gateway and gives each test class
its schema (`SemanticGraphExtension`, scenarios of `test-gateway-provider` in `ClientTestsThroughTheGatewayCucumberIT`)
and refuses a missing jar with `E-SGR-TEST-1` (`GatewayEnvironment.gatewayJar`); the integration tests of
`semantic-graph-gateway-it` run through it; golden files of the DDL, Cypher, and OWL (`GoldenFile`,
`GeneratedStatementsGoldenTest`); jqwik properties over a thousand random models (`RandomModels`,
`GeneratedStatementsPropertyTest`) and fifty random schemas applied twice through the gateway
(`RandomSchemasThroughTheGatewayIT`); PIT of the translators weekly (`mutation.yml`). The migration assertions and the
golden files of the Flyway scripts follow in `generate-the-migration-from-the-change-of-the-semantic-model`.

Status: draft

Needs: impl, utest, itest

Covers:
- `constr~spec-driven-development~1`
- `constr~sql-gateway-composer-as-the-database~1`

#### ADR-37: Every change is checked locally, and GitHub Actions runs once a day
`dsn~local-checks-daily-ci~1`

`scripts/local-ci.sh` checks every change before its merge, on the maintainer's machine: the library with every unit,
Cucumber, and integration test through the pinned gateway, the trace, and the demo (about 7 minutes); with
`--affected`, a change of documents or skills only runs the trace. GitHub Actions builds
only `main`, once a day, the same way as the reference project's ADR-34 (maintainer, 2026-12-18: "the same way as in
SQL Gateway Composer"): `ci-build.yml`, the full build (every module, the trace, and every integration test and the
demo through the pinned gateway), starts only by hand and stays disabled between runs; `daily-ci.yml` (03:00 UTC)
enables it, starts it on `main`, and checks that GitHub runs it, every day, also when `main` has not changed (as the
reference project keeps it); `daily-ci-result.yml` (04:45 UTC) reports its result as a run of its own and
disables it again. A pull request or a push starts no run, so the project spends GitHub Actions minutes only on what
was merged. `mutation.yml` stays weekly. A red daily run is fixed first.

Status: proposed

Covers:
- `constr~spec-driven-development~1`

#### ADR-33: SQL generated by a module per database, not by an ORM
`dsn~sql-generated-by-a-module-per-database~1`

The library generates every statement itself: the schema, the writes of an aggregate with the gateway's markers,
semantic and native analytical queries, the graph, and the migrations, through `semantic-graph-sql-spi`, implemented
once per database (`semantic-graph-sql-postgresql` first). The model and the semantic query stay database-neutral: the
semantic query (`SemanticQuery`, `QueryPath`, `GraphQuery`) and the naming of tables and labels (`Names`) are in
`semantic-graph-model` (maintainer, 2026-12-17, option C), the SPI `SqlDatabase` depends only on them, and
`semantic-graph-translator` composes a database module with the neutral openCypher. No ORM generates SQL for the
library: it enforces more than an ORM does (every column of the model, every marker, every parameter bound), and
databases without an ORM are served the same way. An ORM such as Hibernate is an optional adapter on
top (ADR-17). A native analytical query of the application is checked against the model at build time: one
`SELECT`, only tables and columns of the model, every value a named parameter (`E-SGR-SQL-1` to `-5`). The modules
are plugins, found with `ServiceLoader` on the client's class path and on the build plugin's (GH-97): the build chooses
by the `database` parameter of its goals or the only plugin there and records the database with the migrations; the
application chooses by `semantic-graph.database`, the only plugin, or the product its connection reports, and refuses
a database other than the recorded one; a plugin names the version of `semantic-graph-sql-spi` it was compiled
against (`SqlDatabase.SPI_VERSION`, copied into its class by the compiler). Plugins may later be built in repositories
of their own (`release-a-database-plugin-from-a-repository-of-its-own`).

Evidence (GH-13): the relational schema, the SQL and graph queries, the migration, and the native-query check come
from `PostgresqlDatabase` through `SqlDatabase`; `SqlModulesArchitectureTest` fails either SQL module that depends on
an ORM; `NativeQueryCheckTest` and `SqlArtifactsTest` prove the check and the migration; the scenarios of
`relational-schema-migrator` apply the migration and run a native query through a real gateway. GH-97: the scenarios
of `database-plugin-chooser`, `DatabasePluginOfTheBuildTest`, and the auto-configuration test choose and refuse
plugins.

Status: draft

Covers:
- `constr~orm-neutral-core~1`
- `constr~one-semantic-model-for-every-store~1`

Needs: impl, utest

#### ADR-16: Every statement goes through SQL Gateway Composer
`dsn~every-statement-through-sql-gateway-composer~1`

The library opens no connection of its own: it uses the application's data source, whose URL names the gateway
(`jdbc:sgc://<gateway>/<database>` with `sgc-jdbc`, or `jdbc:postgresql://<gateway>:5432/<database>` with
PostgreSQL's driver) or, on the second connection of ADR-53, the database itself, chosen by the client's JDBC URL. It adds only what the gateway reads: its leading `sgc:` markers (ADR-9) and, later, idempotency
keys. Integration tests run against a real gateway built from the reference project
(`prove-the-generated-statements-through-a-real-gateway`).

Evidence (GH-1): `GeneratedStatementsThroughTheGatewayIT` runs against a real gateway in front of PostgreSQL 18 with
Apache AGE 1.8.0: the relational schema and the property graph apply twice through `sgc-jdbc`, a semantic query
answers the same rows from SQL and from the graph, and Hibernate's asynchronous writes reach the gateway's write log
and are applied. The gateway reads the `sgc:` markers only on its PostgreSQL protocol (RI-10), so asynchronous writes
use PostgreSQL's driver through the gateway until `sgc-jdbc` carries them.

Status: draft

Needs: impl, itest

Covers:
- `constr~sql-gateway-composer-as-the-database~1`

#### ADR-9: Asynchronous writes by the gateway's leading marker
`dsn~asynchronous-writes-by-the-gateways-leading-marker~1`

An aggregate annotated `@AsynchronousWrites` has every `INSERT`, `UPDATE`, `DELETE`, and `MERGE` of its table and
link tables prefixed with SQL Gateway Composer's leading comment `/* sgc: async */`. The writes the library generates
itself, from the SQL module of the database (ADR-33), are sent by `SemanticGraphRepository`, whose first write of a
transaction carries the idempotency key (ADR-35) and the later ones the plain marker (maintainer, 2026-12-16, P4). For
the optional Hibernate adapter the `StatementInspector` `SemanticGraphStatementInspector` does the same, and it puts the
marker ahead of Hibernate's own SQL comments, because the gateway reads only a leading `sgc:` comment. A statement that already leads with an `sgc:`
comment keeps it. The gateway answers once the write is durable in its write log and applies the buffered writes in
batches. The marker chooses the write mode of the statement's transaction, so a transaction that writes an
asynchronous and a synchronous aggregate is an open question (OI-3).

Status: draft

Needs: impl, utest, itest

Covers:
- `constr~sql-gateway-composer-as-the-database~1`

#### ADR-35: Idempotency keys from the aggregate's identity and version
`dsn~idempotency-keys-from-the-aggregates-identity-and-version~1`

A save of an aggregate writes the version it loaded plus one, in the field annotated `@AggregateVersion` (a `BIGINT`
column, `NOT NULL DEFAULT 0`; a version added to a released aggregate is `NOT NULL DEFAULT 1`, so a row stored before,
or inserted later by a client of an earlier release, counts as saved once and its next save updates it instead of
inserting it again, maintainer, 2026-12-20), and a transaction of asynchronous writes is sent with the key
`<Aggregate>:<identity>:<version>` of the first aggregate it saves, the identity percent-encoded, because the gateway
reads a key only without spaces and quotes. A resend after a lost answer has the same key and the gateway applies it
once; the next change has the next version and so a new key. The annotation processor refuses an aggregate with
asynchronous writes and no version (`E-SGR-PROC-11`). A synchronous save changes the row only at the loaded version
and is refused when another instance changed it (`E-SGR-SPR-2`); an asynchronous save has no row count, so its version
guard refuses a stale one at apply (ADR-36), and two instances that change one version send one key, which the gateway
takes as a resend until it compares the statements (note for SQL Gateway Composer). Hibernate's statements carry no values, so its key is
`give-hibernate-writes-their-idempotency-keys` (maintainer, 2026-12-17, GH-19). A key whose transaction was refused
is never applied again, so after the repositories read a refusal of a key, the next save of that aggregate at that
version is sent under the retry key `<Aggregate>:<identity>:<version>:<n>` (n from 2), and a resend without a refusal
read keeps the key it was sent under; the attempts live in memory, so after a restart the application reads the
outcome before it saves again (GH-42, maintainer, 2026-12-19: D4 option A). Every transaction also carries a deadline
on its keyed marker (`semantic-graph.async.deadline`, 30 s by default), after which the gateway never applies it.
A resend is the same transaction only when every value it writes is the same, so the generated asynchronous writes bind
every value and call no function the database chooses at apply (`now()`, `random()`, `gen_random_uuid()`,
`nextval`, an identity): a tombstone's `deleted_at` is the time of the closing event's `@RecordedAt` or the time passed
to `delete(aggregate, at)`, and an asynchronous deletion with neither is refused before anything is sent
(`E-SGR-SPR-23`); `DeterministicAsynchronousWritesTest` checks every generated write (GH-61, maintainer, 2026-12-22).

Status: draft

Needs: impl, utest, itest

Covers:
- `constr~sql-gateway-composer-as-the-database~1`

#### ADR-36: A version guard refuses a stale asynchronous save when the gateway applies it
`dsn~stale-asynchronous-saves-refused-at-apply~1`

An asynchronous save has no row count, and at `0a4ef5e` the gateway counts an `UPDATE` that changes no row as applied,
so a save from a version another instance already changed would be lost unnoticed (probe, GH-25). The table of an
aggregate with asynchronous writes and a version therefore gets a version guard: a trigger `BEFORE UPDATE OF version`
that refuses a row whose version is not the stored version plus one (`E-SGR-SQL-6`), and the asynchronous `UPDATE`
names the identity only. The gateway keeps the refused transaction as a dead letter with its idempotency key and applies
none of its writes, so a booking is applied whole or not at all. An asynchronous delete first sets the next version,
which the guard checks, then deletes at it. An update that does not write the version column, such as a migration's
backfill, passes. The guard is one idempotent `DO` statement under an advisory lock. From schema generation 4 (ADR-39) the
generated migration creates it, with the table of a new aggregate or for every released table when the generation
advances, so it is reviewed, recorded by Flyway, and needs no right of the application's login; the application's start
(`SemanticGraphRepositories.guardVersions()`, or a repository asked for outside a transaction) only checks that each
table has the guard function of this library's version and its triggers, and refuses to start without them
(`E-SGR-SPR-24`). A changed guard body is the next function version and the next schema generation, which a unit test
of its digest enforces, so the next migration brings it also without a model change. Repositories of an earlier
generation still create the guard at start, on a connection of their own, committed at once, and leave a guard the
migration created in place (GH-63, maintainer, 2026-12-22).
`SemanticGraphRepositories.outcome(key)` reads the outcome of the key from the gateway (its dead letters until GH-40)
and answers `E-SGR-SPR-7` for a conflict,
`E-SGR-SPR-8` for another refusal, so the application finds the aggregates again and saves anew, never resending the
refused transaction (maintainer, 2026-12-17, GH-25 option A). Two instances that change one version of the same first
aggregate send one key: since the pin `7d81688` the gateway keeps a digest of each key's first transaction and refuses
another under the key at `COMMIT` (`E-SGC-131`), applying none of it; the repository maps the refusal to `E-SGR-SPR-12`
when it commits itself, and `SemanticGraphTransactionManager`, the JDBC transaction manager the Spring Boot
auto-configuration provides, maps it when an application's transaction commits, since only the transaction manager sees
that commit (GH-38, maintainer, 2026-12-18: "confirm a"). Since GH-40 the outcome is read with the gateway's
`SHOW GATEWAY OUTCOME` on a connection of its own, outside any transaction, waiting in the gateway in steps of at most
5 s; it answers a dead letter's SQLSTATE without the database's message, so the guard raises its own, `SGR06`, which
the outcome maps to `E-SGR-SPR-7`, and a guard created before it is replaced. A stale update of a row already deleted
changes nothing and is no refusal: the outcome compares the applied row counts with what each statement this process
sent had to change and answers unchanged (`E-SGR-SPR-13`) when one changed no row.

Since GH-44 a delete of such an aggregate keeps its row as a tombstone: one guarded `UPDATE` writes its next version
and `deleted_at`, clears its optional attributes, and keeps its identity, version, and required values. The guard
checks the mark before the version, so a stale save of a tombstone raises `SGR07` (`E-SGR-SQL-7`), never `SGR06`, and
a `BEFORE INSERT` check of the same guard refuses a new aggregate with a deleted identity; the outcome maps `SGR07` to
`E-SGR-SPR-19`, and a guard without `SGR07` is replaced in place. `findById` and the semantic queries leave
tombstones out of what a query asks for but follow references into them (D6); a native query must name `deleted_at` for
every table with tombstones it reads, except one joined only on its identity, following a reference (`E-SGR-SQL-8`).
Instances of an earlier release would read a tombstone as live, so deletes leave tombstones only when the schema has
the mark (generation 3, ADR-39) and the release before the client's has it too (or no earlier release is on the class
path), or once the operator turns them on after the rollout (`SemanticGraphRepositories.tombstones(boolean)`); until
then they remove the row and a stale save is answered unchanged (D4 option A, maintainer, 2026-12-19). Evidence
(GH-44): `AggregateStatementTranslatorTest`, `SchemaChangeTest`, `TombstonesInQueriesTest`, `NativeQueryCheckTest`,
`TombstoneRuleTest`, `SaveOutcomeThroughTheGatewayTest`, the scenarios `keeps-a-deleted-aggregate-as-a-tombstone` and
`refuses-a-new-aggregate-with-the-identity-of-a-deleted-one` through the gateway, and `MoneyTrailClosedAccountIT`.

Status: draft

Needs: impl, utest, itest

Covers:
- `constr~sql-gateway-composer-as-the-database~1`

#### ADR-43: Append-only aggregates are refused changes by the database
`dsn~append-only-aggregates-refused-changes-by-the-database~1`

An aggregate declared append-only is only inserted, and the database itself refuses every update or delete of its rows,
not only the library: every table of it (and of its relationships to many) gets a trigger `BEFORE UPDATE OR DELETE`
that raises SQLSTATE `SGR08` (`E-SGR-SQL-9`), created by the generated migration with its table, because the client's Flyway runs with the application's own login, which owns the tables, so
grants alone would bind nothing (ADR-23). When the application configures a separate migration login
(`spring.flyway.user`), the library runs the migrations as it and then revokes `UPDATE`, `DELETE`, and `TRUNCATE` on
those tables from the application's login and grants it `INSERT` and `SELECT` only, after every migration, since a DBA
usually grants a client every change by default privileges (option B, maintainer, 2026-12-20). The repository answers `SGR08` and a duplicate identity as
`E-SGR-SPR-20`; migrations never change a stored row of such an aggregate. Enforced by
`refuse-changes-to-an-append-only-aggregate` (gap review before merging GH-44, maintainer, 2026-12-19, D1 option A).
Evidence: `SchemaChangeTest` (the triggers), `ModelChangeTest` (`E-SGR-MIG-8`), `SaveOutcomeThroughTheGatewayTest`
(`SGR08` as `E-SGR-SPR-20`), and the append-only scenarios of `aggregate-repository` through the gateway (GH-46).

Status: draft

Needs: impl, utest, itest

Covers:
- `constr~sql-gateway-composer-as-the-database~1`


#### ADR-44: Enumerations are attributes with allowed values
`dsn~enumerations-are-attributes-with-allowed-values~1`

An attribute may name the only values it takes (maintainer, 2026-12-20). The values are literals of the attribute's
datatype, written once in the semantic model; the relational schema checks them (`CHECK ... IN`), the ontology gives
the attribute an `owl:oneOf` range, the generated classes carry them, and the repository refuses another value before
sending it. Adding a value is compatible; removing one is deprecated first and removed when no row holds it. Options
weighed: allowed values on the attribute (chosen: one list, every store, no extra table); a concept per value in the
taxonomy (wrong meaning: a tier is no kind of customer); a lookup table with a foreign key (a second aggregate for a
fixed list, and a join on every read). Enforced by `declare-enumerations-in-the-semantic-model`.

Evidence: `Enumerations` (checks of the values), `ModelReader` (`E-SGR-PROC-15`), `ModelGenerator` (the
`model.md` grammar), `RelationalSchemaTranslator` (the named `CHECK`, replaced on a change and validated against
the stored rows, so a migration fails while a row holds a removed value), `TurtleWriter` (`owl:oneOf`), `ModelChange` (`E-SGR-MIG-9`), and
`SemanticGraphRepository` (`E-SGR-SPR-22`); `EnumerationsTest` and the repository's scenarios through a real gateway.

Status: draft

Covers:
- `constr~one-semantic-model-for-every-store~1`

Needs: impl, utest, itest


#### ADR-45: Business model patterns are client applications shown in one gallery
`dsn~business-model-patterns-as-client-applications-in-one-gallery~1`

Each common business model pattern (party and accountability, observation and measurement, account and posting rule,
plan, contract and portfolio, and the shapes of a relationship) is shown as a client application of the library of its
own, laid out like Money Trail and running through a real gateway, and one web UI shows every pattern with its model,
its ontology, its questions in every query language, and its live data (maintainer, 2026-12-20). A pattern the library
cannot express becomes a feature issue before the pattern, never a workaround in a demo. Options weighed: one
application per pattern group with one gallery (chosen: one UI to maintain, each group's model stays small); one
application with every pattern (one model too large to read, and groups that conflict); a UI per demo (the same pages
built many times). Enforced by `build-the-business-model-pattern-gallery`.

Status: proposed

Covers:
- `constr~one-semantic-model-for-every-store~1`


#### ADR-46: Reusable business patterns are annotations of the library
`dsn~reusable-business-patterns-are-annotations-of-the-library~1`

A business pattern that recurs across domains (a knowledge level of types, quantities in units, effective periods,
the shape of a relationship, accounts of append-only entries, states and transitions, identifiers in schemes and
merges, members defined by a query) becomes an annotation of the library (maintainer, 2026-12-20). Each annotation
compiles into the one semantic model, has its meaning in the ontology, its `model.md` grammar, and its SQL and
openCypher translations, and is checked by the repository and, where it can be, by the database. It is never a
separate runtime or a class to extend. Options weighed: annotations on the domain classes (chosen: one model, every
store, the developer keeps their own classes); base classes per pattern (inheritance locks the domain's own taxonomy);
documented recipes only (every application maps the pattern by hand, and the stores drift). Enforced by the feature
issues `027.0.1` to `027.0.8`, each promoting this ADR for its annotations.

Status: proposed

Covers:
- `constr~one-semantic-model-for-every-store~1`

#### ADR-38: Domain events are recorded with their change, in one append-only table per aggregate
`dsn~events-recorded-with-their-change~1`

An aggregate with domain events registers the events of a change (`registerEvent(event)` of its generated base, a list
marked `@RegisteredEvents`); its repository's save or delete writes them in the change's transaction, under the
change's idempotency key, and clears the list once the transaction commits. No method writes an event without its
change. Each aggregate with events gets the table `<aggregate>_event`, generated by the SQL module of the database
(ADR-33): the aggregate's identity, `aggregate_version` (the version the change writes, ADR-35), `sequence` (the
event's place in the change), `event_type`, `event_version`, `recorded_at`, `recorded_by`, and the event's fields
as JSON, keyed by the identity, the version, and the sequence, so a second row of the same event refuses its whole
transaction and the version guard refuses a stale change with its events (ADR-36). `recorded_at` is the event's one
field marked `@RecordedAt` (`, recording time` in `doc/model.md`), set by the client once per business operation so
that a resend repeats it, never the gateway's apply time; `recorded_by` is the login the client connected with, since
the gateway applies an asynchronous write with its own. The build refuses an event without exactly one recording time
(`E-SGR-PROC-13`, `E-SGR-GEN-8`) and an event of an aggregate without a version (`E-SGR-MOD-11`); the repository
refuses an event the semantic model does not give its aggregate (`E-SGR-SPR-10`) (maintainer, 2026-12-18, GH-30).
Limits: the `prov:Activity` triples of provenance come with `separate-schema-instances-and-provenance-into-named-graphs`.
It details the event tables of ADR-19.

Status: draft

Needs: impl, utest, itest

Covers:
- `constr~sql-gateway-composer-as-the-database~1`

#### ADR-39: Released models keep the schema generation their migrations were written with
`dsn~released-models-keep-their-schema-generation~1`

A released migration never changes (ADR-23, `E-SGR-MIG-6`), but a newer library may write more for the same model:
the event tables of ADR-38 are the first case, since a model released before them already had events. The library
therefore numbers what its SQL module writes as a schema generation (`SqlDatabase.SCHEMA_GENERATION`: 1, tables, link
tables, and indexes; 2, also the event tables; 3, also the column `deleted_at` of the tables of aggregates with
asynchronous writes and a version, the mark of a tombstone, GH-44; 4, the version guards in the migration, GH-63), and every released model records the generation its migration was
written with (`schemaGeneration` in `model-<major>.<minor>.json`; a file without it is generation 1). The build writes
every released migration again with its recorded generation, so it stays as released, and the next migration both
applies the model's change and brings the released tables up to the current generation, such as the event tables of
every aggregate whose events a released model already had. A model that did not change but whose tables a newer
generation extends gets a new compatible version with that migration, so a client never misses it (maintainer,
2026-12-18, option 1, GH-30). A client of a released model writes to the schema of its generation: its repositories
are told the generation (`SemanticGraphRepositories.schemaGeneration(int)`) and record domain events only from
generation 2, where the event tables exist, so a client of an earlier release keeps writing while a later one rolls
out; the build also writes a released migration again when it is missing (maintainer, 2026-12-18, option 1, GH-32).
Limits: a generation only adds; one that would change or drop what an earlier generation
wrote needs a decision of its own.

Status: draft

Needs: impl, utest

Covers:
- `constr~one-semantic-model-for-every-store~1`

#### ADR-10: The PostgreSQL dialect for sgc-jdbc URLs
`dsn~postgresql-dialect-for-sgc-jdbc-urls~1`

Hibernate cannot always tell the database behind `sgc-jdbc` from its metadata, so for a URL `jdbc:sgc:` whose
`provider` option is `postgresql` or absent, `SemanticGraphHibernateProperties` sets
`org.hibernate.dialect.PostgreSQLDialect`, unless the application set a dialect itself. Other providers get their
dialect when SQL Gateway Composer supports them.

Status: draft

Needs: impl, utest

Covers:
- `constr~sql-gateway-composer-as-the-database~1`

#### ADR-19: Event-sourcing checkpoints on the gateway's transaction log
`dsn~event-sourcing-checkpoints-on-the-gateways-transaction-log~1`

The analytical database is not written by the library directly. It is a database that SQL Gateway Composer replicates
from its transaction log in S3-compatible storage, ordered by Raft. Domain events are recorded in the same transaction
as the change. A checkpoint is the current state at a log position. Replay starts from the latest checkpoint and
applies the events after it. The library contributes the event tables and checkpoint layout of the semantic model; the
gateway contributes the log, the order, and the replay.

Status: proposed

Covers:
- `constr~sql-gateway-composer-as-the-database~1`


#### ADR-24: Every model version switches without a pause
`dsn~every-model-version-switches-without-a-pause~1`

Every version of the semantic model, breaking ones included, switches the same way (maintainer, 2026-12-16): the new
client starts, its Spring Boot Flyway applies the generated scripts through the client's data source, that is through
the gateway, so the DDL is in the transaction log, and clients of the previous version keep writing until they are
replaced. Nothing pauses and nothing is drained. It is safe because a version removes only elements that the previous
deployed version no longer uses (ADR-23): fixing a deprecation before the next version is the client's responsibility,
and the build fails a removal the deployed version still depends on. So every write of the previous version, buffered
asynchronous ones included, is valid under the new schema. Idempotency keys (ADR-9,
`write-aggregates-asynchronously-with-idempotency-keys`) make a write retried during the rollout take effect once. A
client starts against a database of its own version or the next one (an old instance during a rollout), and refuses a
database two or more versions ahead (maintainer, 2026-12-16).

A version counts as a release, a Flyway version of `semantic_graph_schema_history`: `SemanticGraphMigrations` refuses a
database two or more releases ahead of the client's migrations with `E-SGR-SPR-6` before it migrates (G1). A
release's statements name no attribute deprecated for removal that its client no longer uses, by the uses file of its
release (`ReleaseUses`), so a next release may drop the column while it still runs (G9). Evidence, through a real
gateway at `0a4ef5e` (`switch-a-client-application-to-a-new-model-version-through-the-gateway`, maintainer,
2026-12-17): a breaking release drops a column while two clients of the previous release write 200 asynchronous (every
tenth resent) and 200 synchronous writes, each applied once, and the gateway orders the buffered writes before the
migration's DDL (OI-6); two clients that start together migrate once (Flyway's lock holds through the gateway); Money
Trail switches from release 1 to 2 under writes, and a client of release 1 answers its question on release 2.

Status: draft

Needs: impl, utest, itest

Covers:
- `constr~sql-gateway-composer-as-the-database~1`

#### ADR-25: Secrets in AWS SSM Parameter Store, fetched on the host, never seen by git, CI, or the agent
`dsn~secrets-fetched-on-the-host-from-a-secret-store~1`

The deployment pipeline (`deploy-the-demo-and-its-gateways-through-a-safe-pipeline`, guide
[Deploy Safely](../user-guide/deploy-safely.md)) keeps every secret as a `SecureString` in AWS SSM Parameter Store
under `/semantic-graph/<environment>/`, written by a person with a script that reads it hidden from the terminal or
generates it, never from a command line. The EC2 host reads them with its instance role at deployment into files on
a root-only `tmpfs`, which Docker Compose mounts as secrets. Images come from ECR through the instance role, so no
registry token exists; the host is reached by SSM Run Command, so there is no SSH key and no open port 22; GitHub
Actions assumes an AWS role by OIDC, so GitHub stores no cloud credential. The AI agent has no AWS identity at all and runs no AWS command (maintainer, 2026-12-20): only the
maintainer deploys, from their own terminal or through the release workflow they approve; the agent writes and tests
the scripts and Terraform offline and against the local deployment with generated secrets, and the project's Claude
Code settings deny it the files and commands that could show one. Adapted from the movie-stream workshop's pipeline, which keeps the same
modes (`infra`, `images`, `app`, `all`, `destroy`) but holds its secrets in a local `.env.prod` and copies them to the
host.

Status: proposed

Covers:
- `constr~no-secrets-in-the-repository-ci-or-agent-context~1`

#### ADR-47: A secret is stopped before it reaches git
`dsn~a-secret-is-stopped-before-git~1`

A secret is stopped on its way into the repository at three gates, each catching what the one before misses: a
gitleaks pre-commit hook on the maintainer's machine (installed by a script with a pinned, checksum-verified gitleaks),
a gitleaks step of the local CI and the CI build that fails when gitleaks is missing instead of skipping, and GitHub's
push protection, which the maintainer turns on and which also stops a commit made with `--no-verify`. Allowed findings
are listed with their reason in `.gitleaks.toml`. The agent is kept away from secret files by Claude Code deny rules
the maintainer adds (the local deployment's generated secrets, `~/.ssh/`, `~/.aws/`, Terraform state)
(maintainer, 2026-12-22).

Status: proposed

Covers:
- `constr~no-secrets-in-the-repository-ci-or-agent-context~1`

## Spec-Driven Development

#### ADR-12: Specifications filed by feature, requirement, and use case
`dsn~specifications-filed-by-feature-requirement-use-case~1`

A bounded context is a feature (`doc/design/domain/<context>/feature.md`); its requirements live in
`requirements/<requirement>/requirement.md`, and their scenarios in `requirements/<requirement>/<use-case>/scenarios.feature`.
`doc/system_requirements.md` indexes every requirement.

Evidence (GH-9): `SpecificationLayout` in `semantic-graph-test` refuses a requirement folder that
`system_requirements.md` or its `feature.md` does not index with each use case, an indexed link to nothing, and a
feature file that does not parse (`E-SGR-SPEC-1`, `-8`, `-9`); `SpecificationLayoutTest` runs it on the library's
`doc/`.

Status: draft

Covers:
- `constr~spec-driven-development~1`

Needs: impl, utest

#### ADR-13: Gherkin scenarios proven by Cucumber in the module that implements them
`dsn~scenarios-proven-by-cucumber~1`

Each module that implements a use case runs its scenarios from `doc/` with a Cucumber suite
(`*CucumberTest`, `@SelectDirectories`, `@ExcludeTags("pending")`) and one glue class per context. The trace tag
`[at -> scn~...]` sits above the `@When` step that runs the behaviour.

Evidence (GH-9): `SpecificationLayout` refuses a scenario that is not `@pending` and does not need `at`
(`E-SGR-SPEC-10`), so OpenFastTrace asks for its test; `SpecificationLayoutTest` checks that every Cucumber suite of
the library and the demo excludes `@pending`.

Status: draft

Covers:
- `constr~spec-driven-development~1`

Needs: impl, utest

#### ADR-14: One OpenFastTrace trace over the documents and every module
`dsn~one-openfasttrace-trace~1`

The root build runs OpenFastTrace over `doc/` and every module in `verify` and fails on any defect. Requirements need
scenarios; implemented scenarios need `at`; draft decisions need `impl` and `utest`; constraints need decisions.

The trace from the specification to the code goes past the trace items (GH-93): the `check` goal of
`semantic-graph-maven-plugin` fails when the domain models and the compiled semantic model list different concepts,
members, relationships, or rules (`E-SGR-GEN-9`, `E-SGR-GEN-10`), and when a row of a Code Mapping breaks its grammar
or an implemented row names a type or path its modules do not have (`E-SGR-GEN-11`, `E-SGR-GEN-12`).

Evidence (GH-93): the root build's OpenFastTrace run in `verify`; `SemanticTrace` with `SemanticTraceTest` (the
library's own six Code Mappings included) and the scenarios of `semantic-trace-checker`; Money Trail's build passes
the check.

Status: draft

Needs: impl, utest

Covers:
- `constr~spec-driven-development~1`

#### ADR-17: ORM adapters in modules of their own
`dsn~orm-adapters-in-modules-of-their-own~1`

Hibernate is an ORM adapter, in `semantic-graph-hibernate`, for applications that already use JPA; it never generates the library's SQL (ADR-33). In this phase it is an experiment outside the product, used in tests only, and its idempotency keys are deferred (`give-hibernate-writes-their-idempotency-keys`, maintainer, 2026-12-17). Another ORM (EclipseLink, jOOQ, MyBatis) gets a module of
its own on the same model and translator. Nothing in `annotations`, `model`, `processor`, or `translator` imports
an ORM or a framework; `define-an-orm-neutral-persistence-port-and-a-second-orm-adapter` adds the ArchUnit test.

Status: proposed

Covers:
- `constr~orm-neutral-core~1`

#### ADR-40: The user guide's code is compiled by the build
`dsn~the-user-guides-code-compiles-in-the-build~1`

A page of the user guide that shows the library's API is checked by a test of a client application: its Java snippets
are compiled, in the order of the page, against the library and the client's classes, and its table of error codes is
compared with the codes and mitigations of the library's `ErrorMessage`s, so the page cannot drift from the API. The
first page is `doc/user-guide/aggregate-repository.md`, checked by `UserGuideSnippetsTest` of `semantic-graph-demo`
against Money Trail (GH-36); every page follows before the library is published (`publish-the-library-to-maven-central`).
The test lives in the demo, whose trace is its own, so the library's trace cannot see it yet; the issue that covers every
page promotes this decision to `draft` with a test the library's trace reads.

Status: proposed

Covers:
- `constr~spec-driven-development~1`

#### ADR-41: The build reasons over the specification and refuses an inconsistent one
`dsn~build-reasons-over-the-specification~1`

The specification is stated knowledge, like an ontology's axioms: scenarios, `model.md`, rules, and processes. The
build acts as its reasoner. It infers what the statements imply (the domain model from the scenarios; the inferred
model under OWL 2 RL, written apart from the stated one) and refuses a specification that contradicts itself, naming
the smallest set of statements that conflict, so one contradiction is found and explained when it is written, not
later by a failing test. Code and schema are inferences written out ahead of time; a model change writes them again
(the migration). Stores answer closed-world: a missing fact is false there, as in Gherkin, SQL, and shapes.
Enforced by `check-the-ontologys-quality-in-the-build` (review of chapter 1 again, maintainer, 2026-12-18).

Status: proposed

Covers:
- `constr~spec-driven-development~1`

## Workspace Studio

The decisions of the [workspace studio blueprint](saas_blueprint.md), confirmed by the maintainer on 2026-12-16; each
stays `proposed` until the issue that enforces it promotes it with its evidence.

#### ADR-26: One Kubernetes namespace per workspace
`dsn~one-kubernetes-namespace-per-workspace~1`

Every workspace's application runs in a namespace of its own, `ws-<slug>`, with a resource quota and limit range, a
default-deny NetworkPolicy that lets it reach only the gateway service and DNS, a service account without API rights,
and an ingress `https://<slug>.apps.<studio-domain>` that admits only the account's Keycloak group. The gateway
cluster, Keycloak, the studio, and the builds run in namespaces of their own. Kubernetes is chosen over Docker Compose
(no quotas or network isolation between tenants), Nomad, and ECS (no namespace-scoped policies and ingress
authentication in one place). It starts as k3s on one EC2 host, deployed by the pipeline of
`deploy-the-demo-and-its-gateways-through-a-safe-pipeline`, and moves to a managed cluster without changing the
manifests.

The first slice (GH-73, maintainer, 2026-12-23) creates the namespace, its resource quota (requests 1 CPU and 1 GiB,
limits 2 CPU and 2 GiB, 10 pods, configurable), its limit range, a default-deny NetworkPolicy that admits only the
ingress controller's namespace and lets the workspace reach only the gateway's namespace and DNS, and the Secret
`workspace-login`; each object only when it is missing, so a run over a complete workspace changes nothing. The service
account and the ingress come with `install-a-self-hosted-workspace-studio-with-its-helm-chart`, which also proves on a
cluster with a node that the policy blocks traffic. Evidence: `WorkspaceProvisionerTest` (every step, a stop before
each step finished by the next run, nothing changed by a second run) and the scenarios of `workspace-provisioner` on
k3s's control plane (`WorkspaceProvisionerCucumberIT`).

Status: draft

Needs: impl, utest

Covers:
- `constr~every-workspace-isolated-to-its-account~1`

#### ADR-27: One schema per workspace behind SQL Gateway Composer
`dsn~one-schema-per-workspace-behind-the-gateway~1`

Every workspace gets the schema `ws_<slug>` in the database behind SQL Gateway Composer and a database role of the same
name that owns that schema and nothing else; the gateway needs no configuration for it: it admits the login, and
PostgreSQL's grants decide what the login may do (maintainer, 2026-12-22, answering OI-10). The provisioner sends its
`CREATE ROLE`, `CREATE SCHEMA`, and `GRANT` statements to PostgreSQL directly, as the database administrator, as the
reference project's operators set up logins; the gateway's apply login gets the use of the schema, so asynchronous
writes apply. Everything the workspace writes goes through the gateway: its Spring Boot Flyway migrates `ws_<slug>` at
startup through the gateway, so the schema change is in the transaction log and reaches every replica (ADR-24). The
application logs in with an OpenID token of its workspace's Keycloak client, as SQL Gateway Composer's clients do, and
holds no database password (maintainer, 2026-12-23, GH-73; done in GH-77):

* **The role has no password:** every `ws_<slug>` role is a member of the group role `workspace_logins`; one
  `pg_hba.conf` line, written once at the database's setup, lets that group log in only with a token of the realm and
  the scope `sgc-database`, and one `pg_ident.conf` line maps every `ws_...` role from the claim `database_role`,
  which PostgreSQL's token validator reads instead of the subject (`pg_oidc_validator.authn_field`). A new workspace
  changes no file of the database.
* **The client:** `ws-<slug>-app` is confidential, holds the scope `sgc-database` and the gateway's admission role
  `sgc-gateway-client`, and its tokens last one hour; the namespace keeps its ID, secret, token endpoint, the gateway's
  URL, and the role in the Secret `workspace-client`.
* **An earlier workspace** loses its password and its Secret `workspace-login` at the provisioner's next run.

Evidence (GH-73): `WorkspaceNameTest` (the names of the schema, the role, and the namespace; a refused name,
`E-SGR-WSP-1`), `WorkspaceProvisionerTest`, and the scenarios of `workspace-provisioner` through the real gateway: a
workspace's login creates, writes, and reads its own schema and is refused on another workspace's (`permission
denied`). The client `ws-<slug>-app` that `AccountRegistrar` creates gives its access tokens the claim
`database_role` = `ws_<slug>`, which the token login of `log-a-workspace-in-with-its-clients-token` maps to the role
(GH-75, `AccountRegistrarTest` and the scenarios of `account-registrar`). GH-77: the scenarios of
`workspace-provisioner` and `workspace-isolator` through the real gateway with token logins (PostgreSQL 18 with the
token validator, Keycloak 26.7.5): a workspace's token writes its own schema and is refused on another's, a token of
another workspace's client is refused for this role, and an earlier workspace is converted; `WorkspaceProvisionerTest`.

Status: draft

Needs: impl, utest

Covers:
- `constr~sql-gateway-composer-as-the-database~1`
- `constr~every-workspace-isolated-to-its-account~1`

#### ADR-28: A GitHub App with short-lived installation tokens
`dsn~github-app-with-short-lived-installation-tokens~1`

The studio connects to GitHub as a GitHub App that the user installs on one repository. It asks for contents (read
and write, for edits and agent branches), pull requests (write), checks (write), and metadata (read), and receives
`push`, `pull_request`, and `installation` webhooks, each verified by its HMAC signature. It works with installation
tokens that live one hour and reach only that repository. No user token or personal access token is stored; the
App's private key and webhook secret live in the secret store (ADR-25) and only the studio backend reads them.

Status: proposed

Covers:
- `constr~no-secrets-in-the-repository-ci-or-agent-context~1`
- `constr~every-workspace-isolated-to-its-account~1`

#### ADR-29: Untrusted builds in ephemeral, isolated pods
`dsn~untrusted-builds-in-ephemeral-isolated-pods~1`

Every pushed version is built in a new pod of the `build` namespace: a sandboxed runtime class (gVisor), no service
account token, no secret but a push credential for the workspace's own registry path, egress only to GitHub, Maven
Central, and the registry, a CPU, memory, and time limit, and a cache of its own workspace. It runs the standard checks
(blueprint, section 6), builds the image rootless, signs it, and stores the reports and the specification snapshot.
Only signed images of the workspace's own registry path are admitted into its namespace.

Status: proposed

Covers:
- `constr~every-workspace-isolated-to-its-account~1`

#### ADR-30: The canonical specification format
`dsn~canonical-specification-format~1`

A repository the studio deploys follows one format, the one this project specifies itself with: `doc/system_requirements.md`
as the index, one folder per bounded context with `feature.md`, `model.md` (the Concepts, Domain events, Processes,
and Code Mapping tables), `glossary.md`, and `requirements/<requirement>/<use-case>/scenarios.feature`; OpenFastTrace
IDs; decisions in `doc/design/architecture_decisions.md`; processes as BPMN 2.0 or Mermaid; backlog issues in
`doc/backlog/`; the delivery profile; the annotated model compiled into the semantic model and its ontology. A
template repository starts every workspace with it, and the standard checks refuse a version that breaks it.

Status: proposed

Covers:
- `constr~spec-driven-development~1`

#### ADR-31: The AI agent proposes pull requests and never deploys
`dsn~ai-agent-proposes-pull-requests-only~1`

A member's request runs the delivery skills (`deliver-a-request`) in a sandbox pod like a build (ADR-29), with an
installation token of the workspace's repository only and a model API reached through the studio's proxy, which holds
the API key and meters the use. The run ends with a pull request; a member merges it, and the merge's push is what
deploys. The agent has no cluster, registry, gateway, or secret store access.

Status: proposed

Covers:
- `constr~no-secrets-in-the-repository-ci-or-agent-context~1`
- `constr~every-workspace-isolated-to-its-account~1`

#### ADR-34: Processes are specified, never designed
`dsn~processes-specified-never-designed~1`

Unlike workflow tools with a visual designer (n8n, compared on 2026-12-16), the studio has no process designer: a
process is specified in the account's configured repository, in `model.md` and its scenarios, with a fixed vocabulary
of triggers (a domain event, a command, a schedule, an incoming webhook) and actions (a command, a domain event, a call
to a connector). The studio draws its diagrams from the specification and shows them read-only; a process changes
only through a commit or a pull request to the repository (the studio's text editor and the AI agent open pull
requests too), and goes live only as a verified version with its migration. A local folder that a member previews
live (`preview-a-local-specification-folder-live-in-the-studio`) is read-only and never deployed. Steps exchange
concepts of the semantic model, checked at build time, and run exactly once through the gateway; each run can be shown and replayed from the
transaction log.

Adopted from such tools: triggers and actions, connector plugins from a community, a run history, a pro-code escape
hatch (generated base classes and plugins), self-hosting or the managed service from one chart, a template gallery,
and process runs as the unit of metering.

Status: proposed

Covers:
- `constr~spec-driven-development~1`
- `constr~every-workspace-isolated-to-its-account~1`

#### ADR-48: Tests never load a developer's cloud credentials
`dsn~tests-never-load-cloud-credentials~1`

No test of this project can load a developer's real cloud credentials. Every test JVM (Surefire and Failsafe, set once
in the parent) runs with the cloud SDK's config and credential files pointing at the empty, tracked
`parent/no-cloud-credentials`, instance metadata turned off, the same as system properties (`aws.configFile`,
`aws.sharedCredentialsFile`, `aws.disableEc2Metadata`), and none of the credential variables of the usual SDK lookup
(keys, session token, profiles, web identity, container credentials). The test kit starts the gateway with an
environment built from nothing, so it inherits no variable of the developer's shell, and the same settings on its
command line, pointing at an empty file of its own. The checks read only the build settings and the environment the
test kit builds, never a running JVM's environment or a credential source (maintainer, 2026-12-23, GH-69).

Status: draft

Needs: impl, utest

Covers:
- `constr~no-secrets-in-the-repository-ci-or-agent-context~1`

#### ADR-49: Select the tests through the gateway by recorded coverage
`dsn~select-the-tests-through-the-gateway-by-recorded-coverage~1`

The scoped check runs every unit test, and of the tests through the gateway and the demo only those a change can
affect: every full run records, per test class through the gateway, the library classes it ran, and the scoped check
runs the classes that ran a changed class. The trace cannot select them, since production code's tags name design
decisions and scenarios cover requirements. When the selection is unsure (no map, a stale one, a changed build file or
test kit, a class the map does not know), everything runs; the skipped classes are named, and the daily build runs
everything (maintainer, 2026-12-23, `run-only-the-scenarios-a-change-can-affect`). The map is recorded by the
JaCoCo agent, read over JMX after each test class by `semantic-graph-coverage-map` (`CoverageMapListener`), in
`.coverage-map/`, never committed; `AffectedTests` selects; `scripts/local-ci.sh --affected` runs the selection.

Status: draft

Needs: impl, utest

Covers:
- `constr~spec-driven-development~1`

#### ADR-50: Ontology axioms state the domain; shapes state policies
`dsn~ontology-axioms-state-the-domain-shapes-state-policies~1`

A published ontology module states only what holds in its domain for as long as the domain itself does: its taxonomy,
its relationships with their inverses, symmetry, and transitivity, and its labels and definitions. A business policy
(exactly one employee number, a pass mark of 70, one billing account per customer) is a shape of the module that
consumes the concept, with its owner, its date, and the condition to revisit it, checked closed-world against the stored
data; it is never published as an OWL cardinality restriction, which under the open world would infer that two
individuals are one, or make the ontology inconsistent, once the policy changes. A fact is reported as stated, unknown
(not recorded), or contradicting a rule, and the absence of a fact is never read as its falsity outside a shape that
requires it (maintainer, 2026-12-23).

Status: proposed

Covers:
- `constr~one-semantic-model-for-every-store~1`

#### ADR-51: A lean upper module shared by every ontology module
`dsn~a-lean-upper-module-shared-by-every-ontology-module~1`

Every ontology module of an application imports one small upper module, or the part of it that it uses. The upper
module standardizes metadata (one label, one definition, the source, the version) and defines only the few concepts
nearly every module needs, in plain words. It imports no philosophical upper model, imposes no design constraint such
as a ban on multiple inheritance, and holds no axiom without a use in a scenario, so it costs a reasoner nothing before
a domain's first concept. A philosophical upper model's guidelines (definitions by genus and difference, kinds of
parthood) are applied as modeling guidance, not imported (maintainer, 2026-12-23).

Status: proposed

Covers:
- `constr~one-semantic-model-for-every-store~1`

#### ADR-57: Graph queries in a read-only subset of openCypher, translated by each database plugin into its own SQL
`dsn~graph-queries-in-a-subset-of-opencypher-translated-into-the-sql-of-each-database~1`

A graph query is written in a read-only subset of openCypher's own syntax: `MATCH` a path of the ontology's labels and
relationships, equality filters with bound parameters, a variable-length step (`-[:PAID_TO*1..]->`), and `RETURN` of
attributes, exactly what `SemanticQuery` expresses (maintainer, 2026-12-27). It is parsed into the one
`SemanticQuery`, and each database plugin translates it into its own SQL: joins for a fixed path, a recursive query
with set semantics that stops at cycles for a variable-length one. Each plugin declares the constructs it answers; any
other is refused at build time or at start with an `E-SGR` error naming it. Writes stay commands on aggregates
(ADR-55). The graph is a view of the tables the model generates: no graph extension in the database, no second copy of
the data, nothing to keep in step, and no untyped parameter map. A query in the subset also runs unchanged on an
openCypher engine, so SQL/PGQ, where a database has it, or a native graph database can become another plugin's
translation later. This replaces Apache AGE as the store of the property graph (ADR-7, ADR-18): AGE is removed with
the subset's translation, without a deprecation first, since no release has shipped
(`answer-graph-queries-in-a-subset-of-opencypher-with-the-sql-of-each-database`).

Considered: Apache AGE (kept so far: openCypher inside PostgreSQL; rejected as the default: its own dialect, type, and
catalog, a server preload that managed services often refuse, a second copy of the data, and a release that trails
PostgreSQL's, so no released AGE runs on PostgreSQL 19); SQL/PGQ (the ISO standard, a view over the tables, but in no
released PostgreSQL); a language of the project's own (rejected: no tools, no standard; the subset stays openCypher).

Evidence (GH-107): `OpenCypherLanguage` and `QueryLanguages` parse the subset into `SemanticQuery`; the scenarios of
`opencypher-query-parser` and `OpenCypherLanguageTest` prove each answer and refusal; a plugin declares paths of any
length (`SqlDatabase.followsPathsOfAnyLength`, `E-SGR-SQL-13`); `RecursiveQueriesThroughTheGatewayIT` answers
openCypher as the same semantic query through the gateway.

Status: draft

Needs: impl, utest, itest

Covers:
- `constr~one-semantic-model-for-every-store~1`
- `constr~orm-neutral-core~1`

#### ADR-56: Load first, transform after, with only lossless conversions at intake
`dsn~load-first-transform-after-with-only-lossless-conversions-at-intake~1`

A data pipeline that ingests (`@DataPipeline` with a loading step) keeps every input row first as it arrived, as text, with its run, its input batch, and its line
(the raw record), and derives the typed facts from the raw records afterwards (ELT), so the raw data is the audit trail
of what a transformation made of it and several readings of the same raw data need no second load (maintainer,
2026-12-27). Before loading, only conversions that are deterministic, local to one row or file, and lose nothing run
(ETL at intake): checking the header, decoding the file's encoding, trimming surrounding spaces. Anything that may lose
information (a placeholder such as `N/A` against an empty field, strings becoming things, merging duplicates) runs
after the load, and a row its shapes refuse stays raw with the shape's message. A run publishes its typed facts only
after its audit passes (write, audit, publish); each source has a contract for added, removed, renamed, and retyped
columns; and the build derives the order of the derivations and the lineage of every typed attribute from the model.
A run is started by a request row the library reads from the transaction log, inserted through the gateway by the
application's scheduler, its REST endpoint, its code, or an operator's SQL, never by a job in the database. Every
derivation is per row, per set, or across sources: a per-row one may run per chunk or streaming window, a set-based one
runs only on a loaded batch, and the build refuses it in a window. The transformations are set-based
statements the library generates from the model and sends through the gateway, never triggers or functions in the
database (`no business logic in the database`, maintainer, 2026-12-25).

Considered: transforming everything before loading (rejected: a transformation's errors become the load's errors, a
dropped value cannot be traced, and each reading needs its own load); loading raw data without semantics (rejected: the
data swamp; every raw row here belongs to a run, a batch, and the model's raw record).

Status: proposed

Covers:
- `constr~one-semantic-model-for-every-store~1`

#### ADR-55: A language model proposes, the library decides and acts
`dsn~a-language-model-proposes-the-library-decides-and-acts~1`

A language model is an interface of the semantic graph, never its system of record or its authority: it receives the
ontology's vocabulary and a person's request and returns a proposal, a `SemanticQuery` or a command on one aggregate,
as data constrained by a schema generated from the semantic model (maintainer, 2026-12-25). The library decides: it
validates the proposal against the model, its shapes, its governance policies, and the permissions its annotations
give the asking person's roles (`declare-roles-and-permissions-of-aggregates-in-annotations`), runs it only with the database rights of that person, a command only after that person approves it or a policy allows it without approval,
and acts through the repositories and the gateway with an idempotency key; the gateway's outcome (taken, refused,
unknown) is the check of what happened. Every fact an answer shows is labelled stored, derived (by a rule and its
version), or proposed by the model, and a proposal is never shown as a fact. The same holds for a match of an entity
found by a recognizer: it stays a proposed candidate until it passes the library's threshold and shapes
(`resolve-entities-from-their-mentions`). The checks run in the library, never as
rules in the database (`no business logic in the database`, maintainer, 2026-12-25).

Considered: letting the model write SQL or call the repositories itself (rejected: its non-deterministic choices would
act with the application's rights, unchecked); a separate policy engine (rejected: the model's rules and the database's
grants already decide, and a second rule store would drift from the model).

Status: proposed

Covers:
- `constr~one-semantic-model-for-every-store~1`
- `constr~sql-gateway-composer-as-the-database~1`

#### ADR-54: Change events of every table from the transaction log
`dsn~change-events-of-every-table-from-the-transaction-log~1`

An application reacts to committed changes only through change events the library translates from the gateway's
transaction log, one stream per table of a replicable schema, typed by the semantic model, and delivered to annotated
event handlers in the application, once per handler through a processed mark in the handler's transaction (maintainer,
2026-12-25, `handle-the-change-events-of-every-table-of-a-replicable-schema`). Only applied entries become change events; a statement the library cannot translate stops
its group instead of being skipped. No trigger or function in the database reacts to a change.

Status: proposed

Covers:
- `constr~sql-gateway-composer-as-the-database~1`

#### ADR-53: The database's own driver as a second connection
`dsn~the-databases-own-driver-as-a-second-connection~1`

A client application runs unchanged on SQL Gateway Composer or on the database's own JDBC driver straight to the
database, switched by its JDBC URL alone (maintainer, 2026-12-16 and 2026-12-25, `011.1.1`). The repositories tell the
connection once at start: a `jdbc:sgc:` URL is the gateway; on another URL one probe, the gateway's own command
`SHOW GATEWAY SCHEMAS`, which PostgreSQL refuses as a syntax error (`42601`) and the gateway answers (any other
answer is the gateway, also a refusal of the command to a login). `semantic-graph.connection` is a check, not an
override: a setting that disagrees refuses the start (`E-SGR-SPR-28`). On the database the repositories write with a
copy of the model in which every aggregate has synchronous writes, so a save takes the synchronous path in one place:
no idempotency key, no marker, no version guard, the version checked at the save; one warning names the aggregates
whose asynchronous writes became synchronous (`W-SGR-SPR-1`). The gateway stays the recommended connection, the only
one that makes the database replicable and replayable.

Considered: a setting that overrides the probe (rejected: a wrong setting would write without markers through the
gateway, or with markers to the database, unnoticed); asking the driver's product name (rejected: the gateway's
PostgreSQL protocol reports PostgreSQL). Limits: a row that the gateway kept as a tombstone is read as a stored row on
the direct connection, which keeps no tombstones; the contract kit tests the gateway's own contract and runs only
through it.

Evidence (GH-95): `ConnectionKindTest` (the probe and the setting on stand-in connections), the scenarios of
`connection-detector` on a real gateway and the database behind it, and the scenarios of `aggregate-repository` tagged
`@both-connections`, which run once more on PostgreSQL's own driver (`AggregateRepositoryOnTheDatabaseCucumberIT`). GH-99: the driving
example's scenarios and tests run once more on PostgreSQL's own driver in the daily build
(`FollowTheMoneyOnTheDatabaseCucumberIT`), without the eight cases of the gateway's own behaviour tagged
`gateway-only`; its configuration differs only in the JDBC URL (`MoneyTrailConfiguration` passes
`semantic-graph.connection` to `SemanticGraphRepositories.connection`).

Status: draft

Needs: impl, utest, itest

Covers:
- `constr~sql-gateway-composer-as-the-database~1`

#### ADR-52: Every name in generated SQL quoted by the dialect
`dsn~every-name-in-generated-sql-quoted-by-the-dialect~1`

Every identifier and literal the library writes into a statement, in the statement generator, the migrations, and the
workspace provisioner, goes through the quoting function of its database module: an identifier in double quotes with
every double quote doubled, a literal in single quotes with every single quote doubled, and a value of the client
always as a bound parameter. A configured name is read as the database reads it: a plain name folded to the database's
case, a quoted name kept as written. A test of the sources refuses a statement built by joining a variable into SQL
outside the allowed builders (maintainer, 2026-12-24). A configured role name (the token group, the gateway's apply
login) is a plain lowercase name, refused otherwise at start with `E-SGR-WSP-6`, and quoted anyway.

Evidence (GH-91): `PostgresqlDatabaseAdministratorTest` (every name quoted, every value bound, configured names
refused), `SqlStatementsArchitectureTest` (no production class but the builders joins an unquoted name into its
SQL), and `QuotedNamesThroughTheGatewayIT` (a quoted name reaches PostgreSQL exactly as written).

Status: draft

Needs: impl, utest

Covers:
- `constr~orm-neutral-core~1`
