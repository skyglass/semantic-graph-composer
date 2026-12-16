# Translate a Semantic Query into SQL and Cypher

`req~translate-a-semantic-query-into-sql-and-cypher~1`

A client application must be able to ask one question in the words of the semantic model (start at a concept, filter by attributes, follow relationships, select attributes) and get it as SQL over the relational schema and as openCypher over the property graph, with the same filters as parameters and the same result columns; a question the relational schema cannot answer must be refused with the way to ask the graph.

Status: proposed

Covers:
- `feat~translation~1`

Needs: scn
