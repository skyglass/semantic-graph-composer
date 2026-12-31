# Context and Scope

```text
 Domain experts ──read──▶ OWL ontology (Turtle) ◀──publishes── build of the client application
                                                                 │  annotated DDD classes
                                                                 │  + semantic-graph-processor
                                                                 ▼
 Client application (Hibernate / Spring Data JPA + semantic-graph-* jars)
        │  SQL, for semantic queries and openCypher questions alike
        ▼  sgc-jdbc (jdbc:sgc:) or PostgreSQL's driver
 SQL Gateway Composer instances (Raft, buffered asynchronous writes, transaction log in S3-compatible storage)
        │                                   │ replication and replay
        ▼                                   ▼
 Reference PostgreSQL                    Analytical PostgreSQL and other subscriber databases
```

| Neighbour | What crosses the boundary |
|---|---|
| Developer | annotations, the processor's errors, generated migrations |
| Domain expert | the OWL ontology, the glossary, the Gherkin scenarios |
| Client application | `SemanticQuery`, `SemanticGraphTemplate`, Hibernate sessions |
| SQL Gateway Composer | SQL with `sgc:` markers through `sgc-jdbc`; nothing else |
| Analyst | SQL and openCypher on the analytical database |

Out of scope: a server of our own, a database protocol of our own, and changes to SQL Gateway Composer (proposed to it
as notes in [Open Issues](open_issues.md)).
