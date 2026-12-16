package net.skycomposer.semanticgraph.translator.graph;

import java.util.Optional;

/**
 * An openCypher query wrapped in SQL for Apache AGE, ready for a JDBC statement. Its values are never part of the SQL:
 * they travel as one bound parameter, the map AGE's {@code cypher()} takes as its third argument, so SQL Gateway
 * Composer forwards them, and keeps them in its transaction log, as it does the parameters of any SQL statement.
 *
 * @param sql        the SQL that calls {@code ag_catalog.cypher}, with one {@code ?} for the parameter map when there
 *                   are values
 * @param parameters the parameter map as {@code agtype} text (a JSON object), bound to the {@code ?} without a type so
 *                   that PostgreSQL gives it the type {@code agtype}; empty when the query has no values
 */
public record AgeQuery(String sql, Optional<String> parameters) {
}
