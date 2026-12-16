package net.skycomposer.semanticgraph.translator.graph;

import java.util.Optional;

/**
 * An openCypher query wrapped in SQL for Apache AGE, ready for a JDBC prepared statement.
 *
 * @param sql        the SQL that calls {@code ag_catalog.cypher}
 * @param parameters the JSON map of the Cypher parameters, bound to the statement's one {@code ?}; empty without
 *                   parameters
 */
public record AgeQuery(String sql, Optional<String> parameters) {
}
