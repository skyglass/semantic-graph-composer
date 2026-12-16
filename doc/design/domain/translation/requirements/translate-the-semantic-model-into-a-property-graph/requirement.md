# Translate the Semantic Model into a Property Graph

`req~translate-the-semantic-model-into-a-property-graph~1`

The semantic model must translate into a property graph on the database behind the gateway: a vertex label per aggregate and entity and an edge label per relationship between them, created through SQL so that the graph is reached through the gateway like any table, with statements that can run again without effect.

Status: proposed

Covers:
- `feat~translation~1`

Needs: scn
