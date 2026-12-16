# Keep the Graph in Step with Committed Aggregates

`req~keep-the-graph-in-step-with-committed-aggregates~1`

Every committed change of an aggregate must reach its vertex and its edges in the property graph, in the order of the commits, so that a graph query sees what a SQL query sees once the change is applied; a graph that fell behind or was lost must be rebuilt from the relational state.

Status: proposed

Covers:
- `feat~persistence~1`

Needs: scn
