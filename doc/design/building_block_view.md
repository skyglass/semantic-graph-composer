# Building Block View

```text
semantic-graph-annotations   @Ontology @Aggregate @DomainEntity @ValueObject @Concept @Identity @Attribute
          ▲                  @Relation @DomainEvent @Rule @AsynchronousWrites, Datatype, Cardinality
semantic-graph-model         SemanticModel, Concept, Attribute, Relationship, BusinessRule, EventType,
          ▲   ▲              SemanticModelValidator, SemanticModelJson, SemanticModels, owl.TurtleWriter
          │   └── semantic-graph-processor   SemanticModelProcessor (annotation processor)
semantic-graph-translator    Names, sql.{SqlDialect, PostgresqlDialect, RelationalSchemaTranslator},
          ▲                  graph.{GraphSchemaTranslator, AgeQueryTranslator}, query.{SemanticQuery,
          │                  SqlQueryTranslator, CypherQueryTranslator}, SemanticGraphTranslator
semantic-graph-hibernate     SemanticGraphStatementInspector, SemanticGraphHibernateProperties
          ▲
semantic-graph-spring        SemanticGraphAutoConfiguration, SemanticGraphTemplate, SemanticGraphProperties
```

Nothing below `semantic-graph-hibernate` depends on an ORM or a framework (`constr~orm-neutral-core~1`).
