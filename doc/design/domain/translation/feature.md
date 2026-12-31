# Translation

`feat~translation~1`

Translation turns the one semantic model into the storage of both worlds: a relational schema in the dialect of the database behind SQL Gateway Composer and a property graph on the same database, and turns one semantic query (start at a concept, filter, follow relationships, select) into SQL and into openCypher, so the client application asks in the words of the domain and each store answers what it answers best.

Status: proposed

Covers:
- `feat~semantic-graph-composer~1`

Needs: req

## Requirements

| Requirement | Scenarios (use case) |
|-------------|----------------------|
| [`req~translate-the-semantic-model-into-relational-tables~1`](requirements/translate-the-semantic-model-into-relational-tables/requirement.md) Translate the Semantic Model into Relational Tables | [relational-schema-translator](requirements/translate-the-semantic-model-into-relational-tables/relational-schema-translator/scenarios.feature) |
| [`req~translate-the-semantic-model-into-a-property-graph~1`](requirements/translate-the-semantic-model-into-a-property-graph/requirement.md) Translate the Semantic Model into a Property Graph | [graph-schema-translator](requirements/translate-the-semantic-model-into-a-property-graph/graph-schema-translator/scenarios.feature), [graph-schema-creator](requirements/translate-the-semantic-model-into-a-property-graph/graph-schema-creator/scenarios.feature) |
| [`req~translate-a-semantic-query-into-sql-and-cypher~1`](requirements/translate-a-semantic-query-into-sql-and-cypher/requirement.md) Translate a Semantic Query into SQL and Cypher | [semantic-query-translator](requirements/translate-a-semantic-query-into-sql-and-cypher/semantic-query-translator/scenarios.feature) |
| [`req~follow-transitive-relationships-with-recursive-sql~1`](requirements/follow-transitive-relationships-with-recursive-sql/requirement.md) Follow Transitive Relationships with Recursive SQL | [transitive-query-translator](requirements/follow-transitive-relationships-with-recursive-sql/transitive-query-translator/scenarios.feature) |
| [`req~answer-graph-queries-in-a-subset-of-opencypher~1`](requirements/answer-graph-queries-in-a-subset-of-opencypher/requirement.md) Answer Graph Queries in a Subset of openCypher | [opencypher-query-parser](requirements/answer-graph-queries-in-a-subset-of-opencypher/opencypher-query-parser/scenarios.feature) |
| [`req~follow-inverse-and-symmetric-relationships-in-queries~1`](requirements/follow-inverse-and-symmetric-relationships-in-queries/requirement.md) Follow Inverse and Symmetric Relationships in Queries | [relationship-direction-translator](requirements/follow-inverse-and-symmetric-relationships-in-queries/relationship-direction-translator/scenarios.feature) |
| [`req~derive-relationships-by-rules~1`](requirements/derive-relationships-by-rules/requirement.md) Derive Relationships by Rules | [rule-relationship-translator](requirements/derive-relationships-by-rules/rule-relationship-translator/scenarios.feature) |
| [`req~translate-relationships-that-carry-their-own-facts~1`](requirements/translate-relationships-that-carry-their-own-facts/requirement.md) Translate Relationships That Carry Their Own Facts | [qualified-relationship-translator](requirements/translate-relationships-that-carry-their-own-facts/qualified-relationship-translator/scenarios.feature) |
| [`req~separate-schema-instances-and-provenance-into-named-graphs~1`](requirements/separate-schema-instances-and-provenance-into-named-graphs/requirement.md) Separate Schema, Instances, and Provenance into Named Graphs | [named-graph-translator](requirements/separate-schema-instances-and-provenance-into-named-graphs/named-graph-translator/scenarios.feature) |
| [`req~generate-the-migration-from-the-change-of-the-semantic-model~1`](requirements/generate-the-migration-from-the-change-of-the-semantic-model/requirement.md) Generate the Migration from the Change of the Semantic Model | [migration-generator](requirements/generate-the-migration-from-the-change-of-the-semantic-model/migration-generator/scenarios.feature) |

Model: [model](model.md).
