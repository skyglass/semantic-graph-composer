# Answer Graph Queries in a Subset of openCypher

`req~answer-graph-queries-in-a-subset-of-opencypher~1`

A client application must be able to ask a read-only question in a subset of openCypher, in the ontology's names, and
get the rows the same semantic query gives: the text is parsed into one semantic query, answered by the database
plugin's SQL through the gateway with every value bound, and a construct outside the subset is refused with its error
and mitigation (GH-107, ADR-57).

Status: proposed

Covers:
- `feat~translation~1`

Needs: scn
