# Persistence Model

Persistence runs the client application's object-relational mapping through SQL Gateway Composer, and applies the relational schema the library generates as Flyway migrations: Hibernate (and later other ORMs) with the gateway's JDBC driver and the dialect of the database behind it, asynchronous writes for the aggregates that ask for them, Spring Boot auto-configuration and Spring Data JPA repositories, and a property graph that stays in step with the committed aggregates.

The terms are defined in the [glossary](../glossary.md); the requirements are listed in the [feature](feature.md).

## Code Mapping

| Domain element | Java | Module | Status |
|---|---|---|---|
| Statement inspector | `SemanticGraphStatementInspector` | semantic-graph-hibernate | IMPLEMENTED |
| Hibernate settings | `SemanticGraphHibernateProperties` | semantic-graph-hibernate | IMPLEMENTED |
| Spring Boot configuration | `SemanticGraphAutoConfiguration`, `SemanticGraphTemplate` | semantic-graph-spring | IMPLEMENTED |
| Aggregate repository | `SemanticGraphRepositories`, `SemanticGraphRepository` | semantic-graph-spring | IMPLEMENTED |
| Database plugin | `SqlDatabases`, `DatabasePlugins`, `SqlArtifacts#database`, `ModelReleases#recordTheDatabase`, `semantic-graph-sql-postgresql/src/main/resources/META-INF/services/net.skycomposer.semanticgraph.sql.spi.SqlDatabase` | semantic-graph-sql-spi, semantic-graph-spring, semantic-graph-maven-plugin, semantic-graph-sql-postgresql | IMPLEMENTED (GH-97) |
| Connection kind | `ConnectionKind`, `SemanticGraphRepositories#connection`, `SemanticGraphProperties` | semantic-graph-spring | IMPLEMENTED (GH-95) |
| Next step | `NextStep`, `SemanticGraphException.nextStep()` | semantic-graph-model | IMPLEMENTED |
| Append-only aggregate | `@Aggregate(appendOnly = true)`, `Concept.appendOnly`, `SemanticGraphRepositories.appendOnly` | semantic-graph-spring, semantic-graph-annotations, semantic-graph-model | IMPLEMENTED |
| Tombstone | `AggregateStatements.tombstone`, `SemanticGraphRepositories.tombstones`, `Names.keepsTombstones` | semantic-graph-spring, semantic-graph-sql-spi, semantic-graph-model | IMPLEMENTED |
| Refused commit of a different transaction under a used key | `SemanticGraphTransactionManager`, `GatewayAnswers` | semantic-graph-spring | IMPLEMENTED |
| Aggregate statements | `AggregateStatements`, `AggregateStatementTranslator` (semantic-graph-sql-postgresql) | semantic-graph-sql-spi, semantic-graph-sql-postgresql | IMPLEMENTED |
| Idempotent asynchronous writer | `WriteMarker`, `SemanticGraphRepository.save` | semantic-graph-sql-spi, semantic-graph-spring | IMPLEMENTED |
| Semantic repository method | none yet | semantic-graph-spring | PLANNED |
| Graph projector | none yet | semantic-graph-hibernate | PLANNED |
| Relational schema migrator | `SqlArtifacts`, `MigrationMojo` (semantic-graph-maven-plugin), `SemanticGraphMigrations` | semantic-graph-spring, semantic-graph-maven-plugin | IMPLEMENTED |
| Model version switcher | `SemanticGraphMigrations.refuseADatabaseTooFarAhead`, `ReleaseUses`, `AggregateStatementTranslator` (leaves out unused deprecated attributes) | semantic-graph-spring, semantic-graph-sql-postgresql | IMPLEMENTED |
| Native analytical query | `NativeQueryCheck` (semantic-graph-sql-postgresql), `CheckMojo`, `SemanticGraphTemplate.nativeQuery` | semantic-graph-spring, semantic-graph-sql-postgresql, semantic-graph-maven-plugin | IMPLEMENTED |
| Test gateway provider | `@SemanticGraphTest`, `GatewayEnvironment` | semantic-graph-test-gateway | PLANNED |
