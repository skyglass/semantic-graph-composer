MATCH (n0:Customer)-[:PLACED]->(n1:Order)-[:CONTAINS]->(n2:Product)
WHERE n0.fullName = $p0
RETURN DISTINCT n2.title AS title
// parameters: {p0=Ada}
// columns: [title]
