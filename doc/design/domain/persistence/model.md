# Persistence Model

Persistence runs the client application's object-relational mapping through SQL Gateway Composer: Hibernate (and later other ORMs) with the gateway's JDBC driver and the dialect of the database behind it, asynchronous writes for the aggregates that ask for them, Spring Boot auto-configuration and Spring Data JPA repositories, and a property graph that stays in step with the committed aggregates.

The terms are defined in the [glossary](../glossary.md); the requirements are listed in the [feature](feature.md).

## Code Mapping

| Domain element | Java | Module | Status |
|---|---|---|---|
| Statement inspector | `SemanticGraphStatementInspector` | semantic-graph-hibernate | IMPLEMENTED |
| Hibernate settings | `SemanticGraphHibernateProperties` | semantic-graph-hibernate | IMPLEMENTED |
| Spring Boot configuration | `SemanticGraphAutoConfiguration`, `SemanticGraphTemplate` | semantic-graph-spring | IMPLEMENTED |
| Semantic repository method | none yet | semantic-graph-spring | PLANNED |
| Graph projector | none yet | semantic-graph-hibernate | PLANNED |
| Test gateway provider | `@SemanticGraphTest`, `GatewayEnvironment` | semantic-graph-test-gateway | PLANNED |
