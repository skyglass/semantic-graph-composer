# Translation Model

Translation turns the one semantic model into the storage of both worlds: a relational schema in the dialect of the database behind SQL Gateway Composer and a property graph on the same database, and turns one semantic query (start at a concept, filter, follow relationships, select) into SQL and into openCypher, so the client application asks in the words of the domain and each store answers what it answers best.

The terms are defined in the [glossary](../glossary.md); the requirements are listed in the [feature](feature.md).

## Code Mapping

| Domain element | Java | Module | Status |
|---|---|---|---|
| Relational schema | `sql.RelationalSchemaTranslator`, `sql.SqlDialect` | semantic-graph-translator | IMPLEMENTED |
| Property graph | `graph.GraphSchemaTranslator` | semantic-graph-translator | IMPLEMENTED |
| Semantic query | `query.SemanticQuery` | semantic-graph-translator | IMPLEMENTED |
| SQL query | `query.SqlQueryTranslator`, `query.SqlQuery` | semantic-graph-translator | IMPLEMENTED |
| Graph query | `query.CypherQueryTranslator`, `graph.AgeQueryTranslator` | semantic-graph-translator | IMPLEMENTED |
