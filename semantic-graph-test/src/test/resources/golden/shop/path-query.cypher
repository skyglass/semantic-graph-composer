MATCH (n0:Customer)-[:PLACED]->(n1:Order)-[:CONTAINS]->(n2:Product)
WHERE n0.fullName = $p0
RETURN DISTINCT n2.title AS title
// parameters: {p0=Ada}
// columns: [title]
// through Apache AGE:
SELECT * FROM ag_catalog.cypher('shop_graph', $$
MATCH (n0:Customer)-[:PLACED]->(n1:Order)-[:CONTAINS]->(n2:Product)
WHERE n0.fullName = $p0
RETURN DISTINCT n2.title AS title
$$, ?) AS ("title" ag_catalog.agtype)
// parameter map: {"p0": "Ada"}
