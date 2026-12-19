# Declare Semantic Graph Queries on Repositories

`req~declare-semantic-graph-queries-on-repositories~1`

A client application must be able to declare a read of its data as a method of the library's own repository, written
in a semantic graph query language in the words of its ontology (concepts, relationships, attributes) instead of raw
SQL, checked against the semantic model when the application starts, and answered interchangeably from the relational
schema, the property graph, or the analytical database; the same language queries the semantic model itself.

Status: proposed

Covers:
- `feat~persistence~1`

Needs: scn
