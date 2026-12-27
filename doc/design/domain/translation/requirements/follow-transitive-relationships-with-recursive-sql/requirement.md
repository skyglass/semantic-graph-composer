# Follow Transitive Relationships with Recursive SQL

`req~follow-transitive-relationships-with-recursive-sql~1`

A semantic query that follows a relationship over any number of steps must translate into a recursive SQL query over the relational schema that keeps the set of identities it reached, so that a database without a graph extension answers it, a cycle ends it, and the client application may bound its length (GH-105).

Status: proposed

Covers:
- `feat~translation~1`

Needs: scn
