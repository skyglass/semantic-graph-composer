# Translation Model

Translation turns the one semantic model into the storage of both worlds: a relational schema in the dialect of the database behind SQL Gateway Composer and a property graph on the same database, and turns one semantic query (start at a concept, filter, follow relationships, select) into SQL and into openCypher, so the client application asks in the words of the domain and each store answers what it answers best.

The terms are defined in the [glossary](../glossary.md); the requirements are listed in the [feature](feature.md).

## Code Mapping

| Domain element | Java | Module | Status |
|---|---|---|---|
| Relational schema | `RelationalSchemaTranslator`, `PostgresqlDialect` (`SqlDatabase`, `SqlDialect` of the SPI) | semantic-graph-sql-postgresql, semantic-graph-sql-spi | IMPLEMENTED |
| Property graph | `graph.GraphSchemaTranslator` | semantic-graph-translator | IMPLEMENTED |
| Semantic query | `query.SemanticQuery`, `query.QueryPath` | semantic-graph-model | IMPLEMENTED |
| Path length | `query.PathLength` | semantic-graph-model | IMPLEMENTED |
| Reached set | `SqlQueryTranslator` | semantic-graph-sql-postgresql | IMPLEMENTED |
| Query limits | `QueryLimits` | semantic-graph-spring | IMPLEMENTED |
| Query language | `query.QueryLanguage` (the service interface of a language plugin) | semantic-graph-model | PLANNED |
| Semantic graph query language | `OpenCypherLanguage` | semantic-graph-opencypher | PLANNED |
| SQL query | `SqlQueryTranslator` (`SqlQuery` of the SPI) | semantic-graph-sql-postgresql, semantic-graph-sql-spi | IMPLEMENTED |
| Property graph creation | `SemanticGraphTemplate.createGraphSchema` (E-SGR-SPR-32 for a database without Apache AGE) | semantic-graph-spring | IMPLEMENTED |
| Graph query | `query.CypherQueryTranslator` (semantic-graph-translator), `AgeQueryTranslator` (`GraphSqlQuery` of the SPI) | semantic-graph-sql-postgresql, semantic-graph-translator, semantic-graph-sql-spi | IMPLEMENTED |
| Change of the semantic model, model version | `change.ModelChange`, `change.ModelChangeStep`, `change.ModelVersion`, `change.ChangeKind` | semantic-graph-model | IMPLEMENTED |
| Migration of a change | `RelationalSchemaTranslator.change` (`SqlDatabase.schemaChange`, `SqlDatabase.migration(ModelChange, ModelVersion)`) | semantic-graph-sql-postgresql, semantic-graph-sql-spi | IMPLEMENTED |
| Released models and their migrations | `ModelReleases`, `MigrationMojo` | semantic-graph-maven-plugin | IMPLEMENTED |
| Uses of deprecated members per release | `DeprecatedUses`, `ModelReleases.ReleasedUses` | semantic-graph-maven-plugin | IMPLEMENTED |
| History replay | `MigrationHistory` | semantic-graph-test-gateway | IMPLEMENTED |
