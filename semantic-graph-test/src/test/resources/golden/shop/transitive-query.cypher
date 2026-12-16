MATCH (n0:Category)-[:PART_OF*1..]->(n1:Category)
WHERE n0.title = $p0
RETURN DISTINCT n1.title AS title
