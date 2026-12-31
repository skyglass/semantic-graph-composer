# Building Block View

```text
semantic-graph-annotations   @Ontology @Aggregate @DomainEntity @ValueObject @Concept @Identity @Attribute
          ▲                  @Relation @DomainEvent @Rule @AsynchronousWrites, Datatype, Cardinality
semantic-graph-model         SemanticModel, Concept, Attribute, Relationship, BusinessRule, EventType,
          ▲   ▲              SemanticModelValidator, SemanticModelJson, SemanticModels, owl.TurtleWriter
          │   └── semantic-graph-processor   SemanticModelProcessor (annotation processor)
          ▲                  Names, query.{SemanticQuery, QueryPath, GraphQuery}: neutral to every database
semantic-graph-sql-spi       SqlDatabase, SqlDialect, SqlQuery, AggregateStatements, WriteMarker (ADR-33)
          ▲   └── semantic-graph-sql-postgresql   PostgresqlDatabase, PostgresqlDialect, RelationalSchemaTranslator,
          │                                       SqlQueryTranslator, NativeQueryCheck
semantic-graph-translator    SemanticGraphTranslator, query.CypherQueryTranslator
semantic-graph-opencypher    OpenCypherLanguage (a QueryLanguage plugin of the model's query package, ADR-57)
semantic-graph-hibernate     SemanticGraphStatementInspector, SemanticGraphHibernateProperties
          ▲
semantic-graph-spring        SemanticGraphAutoConfiguration, SemanticGraphTemplate, SemanticGraphProperties,
                             SemanticGraphMigrations
semantic-graph-maven-plugin  goals generate, check, migration: ModelGenerator, SqlArtifacts
```

The SQL modules use no ORM: `SqlModulesArchitectureTest` fails the build when `semantic-graph-sql-spi` or
`semantic-graph-sql-postgresql` depends on Hibernate, JPA, EclipseLink, jOOQ, or MyBatis (ADR-33).

Nothing below `semantic-graph-hibernate` depends on an ORM or a framework (`constr~orm-neutral-core~1`).
