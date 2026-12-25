# Persistence

`feat~persistence~1`

Persistence runs the client application's object-relational mapping through SQL Gateway Composer, and applies the relational schema the library generates as Flyway migrations: Hibernate (and later other ORMs) with the gateway's JDBC driver and the dialect of the database behind it, asynchronous writes for the aggregates that ask for them, Spring Boot auto-configuration and Spring Data JPA repositories, and a property graph that stays in step with the committed aggregates.

Status: proposed

Covers:
- `feat~semantic-graph-composer~1`

Needs: req

## Requirements

| Requirement | Scenarios (use case) |
|-------------|----------------------|
| [`req~persist-aggregates-through-the-gateway-with-hibernate~1`](requirements/persist-aggregates-through-the-gateway-with-hibernate/requirement.md) Persist Aggregates through the Gateway with Hibernate | [gateway-persistence-configurer](requirements/persist-aggregates-through-the-gateway-with-hibernate/gateway-persistence-configurer/scenarios.feature) |
| [`req~persist-aggregates-through-the-gateway~1`](requirements/persist-aggregates-through-the-gateway/requirement.md) Persist Aggregates through the Gateway | [aggregate-repository](requirements/persist-aggregates-through-the-gateway/aggregate-repository/scenarios.feature) |
| [`req~configure-the-semantic-graph-in-a-spring-boot-application~1`](requirements/configure-the-semantic-graph-in-a-spring-boot-application/requirement.md) Configure the Semantic Graph in a Spring Boot Application | [spring-boot-configurer](requirements/configure-the-semantic-graph-in-a-spring-boot-application/spring-boot-configurer/scenarios.feature) |
| [`req~query-the-semantic-graph-from-spring-data-repositories~1`](requirements/query-the-semantic-graph-from-spring-data-repositories/requirement.md) Query the Semantic Graph from Spring Data Repositories | [semantic-repository-query-runner](requirements/query-the-semantic-graph-from-spring-data-repositories/semantic-repository-query-runner/scenarios.feature) |
| [`req~declare-semantic-graph-queries-on-repositories~1`](requirements/declare-semantic-graph-queries-on-repositories/requirement.md) Declare Semantic Graph Queries on Repositories | [semantic-graph-query-runner](requirements/declare-semantic-graph-queries-on-repositories/semantic-graph-query-runner/scenarios.feature) |
| [`req~keep-the-graph-in-step-with-committed-aggregates~1`](requirements/keep-the-graph-in-step-with-committed-aggregates/requirement.md) Keep the Graph in Step with Committed Aggregates | [graph-projector](requirements/keep-the-graph-in-step-with-committed-aggregates/graph-projector/scenarios.feature) |
| [`req~write-aggregates-asynchronously-with-idempotency-keys~1`](requirements/write-aggregates-asynchronously-with-idempotency-keys/requirement.md) Write Aggregates Asynchronously with Idempotency Keys | [idempotent-asynchronous-writer](requirements/write-aggregates-asynchronously-with-idempotency-keys/idempotent-asynchronous-writer/scenarios.feature) |
| [`req~switch-a-client-application-to-a-new-model-version-through-the-gateway~1`](requirements/switch-a-client-application-to-a-new-model-version-through-the-gateway/requirement.md) Switch a Client Application to a New Model Version through the Gateway | [model-version-switcher](requirements/switch-a-client-application-to-a-new-model-version-through-the-gateway/model-version-switcher/scenarios.feature) |
| [`req~apply-the-relational-schema-through-the-gateway~1`](requirements/apply-the-relational-schema-through-the-gateway/requirement.md) Apply the Relational Schema through the Gateway | [relational-schema-migrator](requirements/apply-the-relational-schema-through-the-gateway/relational-schema-migrator/scenarios.feature) |
| [`req~test-a-client-application-through-the-gateway~1`](requirements/test-a-client-application-through-the-gateway/requirement.md) Test a Client Application through the Gateway | [test-gateway-provider](requirements/test-a-client-application-through-the-gateway/test-gateway-provider/scenarios.feature) |
| [`req~choose-the-sql-generation-of-the-database~1`](requirements/choose-the-sql-generation-of-the-database/requirement.md) Choose the SQL Generation of the Database | [database-plugin-chooser](requirements/choose-the-sql-generation-of-the-database/database-plugin-chooser/scenarios.feature) |
| [`req~switch-between-the-gateway-and-the-databases-own-driver~1`](requirements/switch-between-the-gateway-and-the-databases-own-driver/requirement.md) Switch between the Gateway and the Database's Own Driver | [connection-detector](requirements/switch-between-the-gateway-and-the-databases-own-driver/connection-detector/scenarios.feature) |
| [`req~tell-a-caller-what-to-do-after-an-error~1`](requirements/tell-a-caller-what-to-do-after-an-error/requirement.md) Tell a Caller What to Do after an Error | [next-step-adviser](requirements/tell-a-caller-what-to-do-after-an-error/next-step-adviser/scenarios.feature) |

Model: [model](model.md).
